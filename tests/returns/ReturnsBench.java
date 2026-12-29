import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import static java.nio.file.Files.*;
import static java.util.Map.of;

public class ReturnsBench {
    static final Path root=Path.of("target/returns").toAbsolutePath(),store=Path.of("../cycle-store").toAbsolutePath().normalize();
    static final Path original=Path.of("target/cycle-state",hashRoot());
    static String hashRoot(){
        try{return LocalGraph.hash(store.toRealPath().toString());}catch(Exception e){throw new IllegalStateException(e);}
    }
    static final String edit="src/main/java/shop/StoreApp.java";
    static double seconds(long since){return (System.nanoTime()-since)/1e9;}
    static Orchestrator.Baseline base;
    static Map<String,String> spec;
    static void prepare()throws Exception{
        var old=original.resolve("runs/T2");
        var json=LocalGraph.json;
        base=json.readValue(old.resolve("baseline.json").toFile(),Orchestrator.Baseline.class);
        if(!base.plan().editable().equals(List.of(edit))||base.files().get(edit).contains("case \"Return\""))throw new AssertionError();
        try(var files=list(old)){
            var file=files.filter(f->f.getFileName().toString().startsWith("impact-")).findFirst().orElseThrow();
            var data=json.readTree(readAllLines(file.resolve("prompt.txt")).getLast()).get("assignment");
            spec=of("goal",data.at("/ticket/goal").asText(),"acceptance",data.get("acceptance").asText(),"symbol",data.at("/ticket/symbol").asText());
        }
        var t1=json.readValue(original.resolve("team.json").toFile(),Team.Board.class);
        if(t1.tickets.size()!=1||!t1.tickets.getFirst().symbol.equals("Inventory.adjust"))throw new AssertionError();
        System.setProperty("localgraph.env",".env");
        System.setProperty("localgraph.state",root.resolve("state").toString());
    }
    static void stage(Path cwd)throws Exception{
        createDirectories(cwd.resolve("lib"));
        for(var e:base.files().entrySet()){
            var file=cwd.resolve(e.getKey());createDirectories(file.getParent());writeString(file,e.getValue());
        }
        try(var jars=list(store.resolve("lib"))){
            for(var jar:jars.filter(p->p.toString().endsWith(".jar")).toList())copy(jar,cwd.resolve("lib/"+jar.getFileName()));
        }
        writeString(cwd.resolve("test.sh"),"""
            set -eu
            classes=$(mktemp -d)
            trap 'rm -f "$classes"/shop/*.class; rmdir "$classes"/shop "$classes"' EXIT
            javac -proc:none --release 21 -cp 'lib/*' -d "$classes" src/main/java/shop/*.java src/test/java/shop/*.java
            java -cp "$classes:lib/*" shop.StockTest
            java -cp "$classes:lib/*" shop.StoreTest
            java -cp "$classes:lib/*" shop.ReturnTest
            """);
    }
    static void solo(Orchestrator o,boolean graph,boolean history)throws Exception{
        createDirectories(o.home);
        String test="";
        for(int attempt=0;attempt<=o.plan.retries();attempt++){
            var dir=createTempDirectory(o.home,"implement-");
            var before=o.snapshot();
            var assignment=LocalGraph.json.createObjectNode();
            spec.forEach(assignment::put);
            if(graph){
                long start=System.nanoTime();
                var context=o.call("context",of("step","implement"));
                assignment.set("graph",context.get("graph"));
                if(history)assignment.set("relatedHistory",context.get("relatedHistory"));
                if(context.get("relatedHistory").size()!=(history?5:0))throw new AssertionError("unexpected history");
                writeString(dir.resolve("retrievalSeconds"),Double.toString(seconds(start)));
            }
            var input=of("assignment",assignment,"files",before,"editable",o.plan.editable(),"testProcess",test,
                "instructions","As the sole engineer, inspect the supplied files, plan and implement the change, then self-review against the acceptance criteria. The coordinator runs the fixed test suite after your edit.");
            var answer=o.ask(dir,"implement",LocalGraph.json.writeValueAsString(input));
            if(!answer.verdict().equals("pass"))throw new AssertionError(answer.verdict());
            var after=Orchestrator.proposed(o.plan,before,answer.edits());
            if(!after.get(edit).equals(before.get(edit)))o.replace(edit,before.get(edit),after.get(edit));
            test=o.test(dir);
            if(test.startsWith("exit=0 "))return;
        }
        throw new AssertionError(test);
    }
    static void trial(String name)throws Exception{
        if(!name.matches("[123]-(solo|team|memory|plain|graph|recall)"))throw new IllegalArgumentException(name);
        var dir=root.resolve(name);
        var cwd=dir.resolve("app");
        createDirectory(dir);
        stage(cwd);
        boolean withGraph=name.endsWith("-graph")||name.endsWith("-recall");
        boolean solo=withGraph||name.endsWith("-plain")||name.endsWith("-solo");
        boolean memory=name.endsWith("-memory")||name.endsWith("-recall");
        var ws=new Workspace(cwd);
        var record=LocalGraph.json.createObjectNode().put("trial",name);
        long setup=System.nanoTime();
        String id="T1";
        if(!solo||withGraph){
            List<String> cp;
            try(var jars=list(cwd.resolve("lib"))){cp=jars.map(Path::toString).sorted().toList();}
            ws.sync(new Workspace.Config(ws.root.toString(),List.of("src/main/java","src/test/java"),cp),true);
            if(memory)copy(original.resolve("team.json"),ws.dir.resolve("team.json"));
            Team.run(ws,"connect",LocalGraph.json.createObjectNode(),true);
            var result=Team.run(ws,"create",LocalGraph.json.valueToTree(spec),true);
            JsonNode ticket=LocalGraph.json.valueToTree(result);
            id=ticket.at("/ticket/id").asText();
        }
        var o=new Orchestrator(ws,id,base.plan());
        if(!o.snapshot().equals(base.files()))throw new AssertionError("inconsistent baseline");
        record.put("setupSeconds",seconds(setup)).put("run",root.relativize(o.home).toString());
        long start=System.nanoTime();
        try{
            if(solo)solo(o,withGraph,memory);else o.run();
            record.put("finished",true);
        }catch(Exception|AssertionError error){
            error.printStackTrace();record.put("finished",false).put("error",error.toString());
        }
        record.put("seconds",seconds(start));
        int calls=0,turns=0,retrieved=0,citations=0;
        long input=0,cached=0,output=0;
        if(isDirectory(o.home))try(var logs=walk(o.home)){
            for(var log:logs.filter(p->p.endsWith("events.log")).toList()){
                calls++;
                for(var line:readAllLines(log)){
                    if(!line.startsWith("{"))continue;
                    var e=LocalGraph.json.readTree(line);
                    if(!e.path("type").asText().equals("turn.completed"))continue;
                    turns++;
                    var u=e.get("usage");
                    input+=u.get("input_tokens").asLong();cached+=u.get("cached_input_tokens").asLong();output+=u.get("output_tokens").asLong();
                }
                var packet=LocalGraph.json.readTree(readAllLines(log.resolveSibling("prompt.txt")).getLast());
                var hist=packet.at("/assignment/relatedHistory");
                if(!hist.isEmpty())retrieved++;
                var file=log.resolveSibling("answer.json");
                if(exists(file)&&LocalGraph.json.readTree(file.toFile()).get("summary").asText().contains("[T1:"))citations++;
            }
        }
        record.put("calls",calls).put("turns",turns).put("input",input).put("cached",cached).put("output",output).put("total",input+output)
            .put("priorPackets",retrieved).put("citedPackets",citations);
        writeString(dir.resolve("result.json"),record.toString());
        System.out.println("RESULT "+record);
        if(turns==0||turns!=calls)throw new AssertionError("inspect usage");
        if(memory?retrieved!=calls:retrieved!=0)throw new AssertionError("history mismatch");
    }
    public static void main(String[] args)throws Exception{
        prepare();
        if(args[0].equals("stage")){stage(root.resolve("baseline"));return;}
        for(String name:args){System.out.println("START "+name);trial(name);}
    }
}
