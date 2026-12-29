import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.JsonNode;
import static java.nio.file.Files.*;
import static java.nio.file.StandardOpenOption.*;
import static java.util.Map.of;
import static java.nio.file.StandardCopyOption.*;

/** Invoked by the local CLI only. Never accepts commands from the model or MCP. */
class Orchestrator {
    record Plan(List<String> files,List<String> editable,List<String> test,int retries){}
    record Baseline(Plan plan,Map<String,String> files){}
    final Workspace ws;
    final String id;
    final Plan plan;
    final Path home;
    Map<String,String> baseline;
    Orchestrator(Workspace ws,String id,Plan plan){
        Team.require(id.matches("T[1-9][0-9]*"),"Expected ticket ID");
        this.ws=ws;this.id=id;this.plan=plan;
        home=ws.dir.resolve("runs").resolve(id);
        Team.require(plan.retries>=0&&plan.retries<=2&&!plan.test.isEmpty()&&!plan.editable.isEmpty(),"Invalid run plan");
        for(String file:plan.editable)Team.require(file.endsWith(".java"),"Only existing Java files can be edited");
    }
    Path path(String name)throws Exception{
        var p=ws.root.resolve(name);
        Team.require(!Path.of(name).isAbsolute()&&p.normalize().equals(p)&&p.startsWith(ws.root)
            &&p.toRealPath().equals(p)&&isRegularFile(p)&&ws.root.relativize(p).toString().equals(name)
            &&name.endsWith(".java"),"Use exact Java file names without symlinks");
        return p;
    }
    Map<String,String> snapshot()throws Exception{
        var result=new LinkedHashMap<String,String>();
        long bytes=0;
        for(var names:List.of(plan.files,plan.editable))for(String name:names){
            Path p=path(name);
            bytes+=size(p);
            Team.require(bytes<=120000&&!result.containsKey(name),"Duplicate files or context above 120 KB");
            result.put(name,readString(p));
        }
        return result;
    }
    static Map<String,String> proposed(Plan plan,Map<String,String> before,List<CodexAgent.Edit> edits){
        var after=new LinkedHashMap<>(before);
        for(var edit:edits){
            Team.require(plan.editable.contains(edit.path()),"Outside edit scope");
            String source=after.get(edit.path()),from=edit.before();
            int at=source.indexOf(from);
            Team.require(!from.isEmpty()&&at>=0&&at==source.lastIndexOf(from),"Replacement must match exactly once");
            String updated=source.substring(0,at)+edit.after()+source.substring(at+from.length());
            Team.require(updated.length()<=120000,"Edit too large");
            after.put(edit.path(),updated);
        }
        return after;
    }
    void replace(String name,String from,String to)throws Exception{
        Path p=path(name);
        var temp=createTempFile(p.getParent(),".localgraph-",".tmp");
        try{
            writeString(temp,to);
            if(getFileStore(p).supportsFileAttributeView("posix"))setPosixFilePermissions(temp,getPosixFilePermissions(p));
            Team.require(path(name).equals(p)&&readString(p).equals(from),"File changed during edit");
            move(temp,p,ATOMIC_MOVE,REPLACE_EXISTING);
        }finally{deleteIfExists(temp);}
    }
    JsonNode call(String action,Map<String,String> args)throws Exception{
        var input=LocalGraph.json.createObjectNode().put("id",id);
        args.forEach(input::put);
        return LocalGraph.json.valueToTree(Team.run(ws,action,input,false));
    }
    JsonNode status()throws Exception{return call("resume",of()).get("ticket");}
    String test(Path dir)throws Exception{
        var cmd=new ArrayList<>(List.of("codex","sandbox","-c","sandbox_mode=\"workspace-write\"",
            "-c","sandbox_workspace_write.network_access=false","--"));
        cmd.addAll(plan.test);
        var log=dir.resolve("test.log");
        int exit=CodexAgent.process(ws.root,cmd,writeString(dir.resolve("stdin"),""),log,180);
        String output;
        try(var reader=new java.io.RandomAccessFile(log.toFile(),"r")){
            reader.seek(Math.max(0,reader.length()-4000));
            byte[] tail=new byte[(int)(reader.length()-reader.getFilePointer())];
            reader.readFully(tail);
            output=new String(tail,java.nio.charset.StandardCharsets.UTF_8);
        }
        writeString(dir.resolve("exit"),Integer.toString(exit));
        return "exit="+exit+" command="+plan.test+"\n"+output;
    }
    CodexAgent.Answer ask(Path dir,String role,String prompt)throws Exception{
        return CodexAgent.ask(dir,role,prompt);
    }
    boolean step(String role)throws Exception{
        String actor="codex-"+role;
        var dir=createTempDirectory(home,role+"-");
        System.out.println("Starting "+role+" "+dir.getFileName());
        call("claim",of("step",role,"actor",actor));
        var changed=new ArrayList<String>();
        Map<String,String> before=Map.of(),after=Map.of();
        boolean settled=false;
        try{
            JsonNode context=call("context",of("step",role));
            before=snapshot();
            String tests=role.equals("verify")?test(dir):"";
            Team.require(snapshot().equals(before),"Sources changed during testing");
            var original=new TreeMap<String,String>();
            for(String name:plan.editable)if(!before.get(name).equals(baseline.get(name)))original.put(name,baseline.get(name));
            String prompt=LocalGraph.json.writeValueAsString(of("assignment",context,"files",before,
                "editable",plan.editable,"originalsOfChangedFiles",original,"testProcess",tests));
            var answer=ask(dir,role,prompt);
            Team.require(snapshot().equals(before),"Sources changed during agent turn");
            String summary=answer.summary();
            boolean failed=role.equals("verify")&&!tests.startsWith("exit=0 ");
            if(role.equals("verify"))summary=tests.lines().findFirst().orElseThrow()+" | "+summary;
            if(summary.length()>1200)summary=summary.substring(0,1200);
            if(answer.verdict().equals("blocked")){
                call("note",of("step",role,"actor",actor,"text",summary));
                throw new IllegalStateException("Blocked: "+summary);
            }
            boolean rework=failed||answer.verdict().equals("rework");
            if(rework)Team.require(role.equals("verify")||role.equals("review"),"Unexpected rework");
            if(role.equals("implement")){
                after=proposed(plan,before,answer.edits());
                Team.require(!after.equals(baseline),"No change proposed");
                for(String file:plan.editable)if(!before.get(file).equals(after.get(file))){
                    replace(file,before.get(file),after.get(file));changed.add(file);
                }
                Team.require(snapshot().equals(after),"Concurrent source change");
            }
            call(rework?"rework":"finish",of("step",role,"actor",actor,"text",summary));
            settled=true;
            System.out.println(role+(rework?" requires rework":" complete"));
            return !rework;
        }finally{
            if(!settled){
                try{for(String file:changed.reversed())replace(file,after.get(file),before.get(file));}
                finally{call("release",of("step",role,"actor",actor,"text","Stopped. Inspect "+dir.getFileName()));}
            }
        }
    }
    void run()throws Exception{
        try(var channel=FileChannel.open(ws.dir.resolve("coordinator.lock"),CREATE,WRITE);
            var lock=channel.tryLock()){
            Team.require(lock!=null,"Coordinator already active");
            var ticket=status();
            if(!ticket.get("state").asText().equals("active")){System.out.println(ticket);return;}
            Team.require(ticket.get("claimed").isEmpty(),"Resolve existing claims first");
            var indexed=ws.sync(null,false).graph().facts.keySet();
            Team.require(indexed.containsAll(plan.editable)&&indexed.containsAll(plan.files),"Use indexed Java sources only");
            createDirectories(home);
            System.out.println("Private run records: "+home);
            Path base=home.resolve("baseline.json");
            if(!exists(base)){
                Team.require(!ticket.get("completed").toString().contains("\"implement\""),"Missing original baseline");
                writeString(base,LocalGraph.json.writeValueAsString(new Baseline(plan,snapshot())),CREATE_NEW);
            }
            var saved=LocalGraph.json.readValue(base.toFile(),Baseline.class);
            Team.require(saved.plan.equals(plan),"Run plan changed. Use a new ticket.");
            baseline=saved.files;
            try(var pool=Executors.newFixedThreadPool(2)){
                List<Future<Boolean>> starts=new ArrayList<>();
                for(var next:ticket.get("ready")){
                    String role=next.asText();
                    if(Set.of("impact","testplan").contains(role))starts.add(pool.submit(()->step(role)));
                }
                for(var future:starts)future.get();
            }
            int retries=plan.retries;
            for(int n=0;n<9;n++){
                var state=status();
                if(state.get("state").asText().equals("pending_approval")){
                    System.out.println(state);return;
                }
                Team.require(state.get("ready").size()==1,"Ticket unavailable");
                if(!step(state.at("/ready/0").asText())&&retries--==0)
                    throw new IllegalStateException("Rework budget exhausted. Inspect the ticket.");
            }
            throw new IllegalStateException("Step budget exhausted");
        }
    }
}
