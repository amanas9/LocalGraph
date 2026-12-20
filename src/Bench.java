import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import com.fasterxml.jackson.databind.*;
import com.knuddels.jtokkit.api.*;
import com.knuddels.jtokkit.Encodings;

class Bench {
    static final String REV="5e64882444e1bb1c69473c65fb248a9774c5198d";
    static final ObjectMapper JSON=new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    static final Encoding ENC=Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);
    static final Path ROOT=Path.of("").toAbsolutePath();
    static Path work;
    static List<Object> calls;
    static int tokens;
    record Task(String prompt,String tool,String start,String expected){}
    static final List<Task> tasks=List.of(
        new Task("Find direct callers of Service.validate","callers","Service.validate","Api.submit Worker.retry"),
        new Task("Trace Batch.run downstream to Audit.log","trace","Batch.run","Worker.retry Service.validate Store.save Audit.log"),
        new Task("Find all upstream callers of Store.save","impact","Store.save","Service.validate Api.submit Worker.retry Batch.run"),
        new Task("Trace RefundApi.submit to its terminal method","trace","RefundApi.submit","Refund.validate Ledger.save"),
        new Task("Rename Store.save to persist including callers, keep Ledger.save, compile and test","references","Store.save","Service.java:5 Store.java:3"));
    static String run(Path dir,String... cmd)throws Exception{
        var p=new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        String out=new String(p.getInputStream().readAllBytes());
        if(p.waitFor()!=0 && !(cmd[0].equals("git") && cmd[1].equals("grep") && p.exitValue()==1))
            throw new Exception(Arrays.toString(cmd)+out);
        return out;
    }
    static String recordCall(Object request,String response){
        int n=ENC.countTokensOrdinary(response);
        tokens+=n;
        calls.add(Map.of("request",request,"response",response,"tokens",n));
        return response;
    }
    static String grep(String... args)throws Exception{
        var cmd=new ArrayList<>(List.of("git","grep","--no-color","-n"));
        cmd.addAll(List.of(args));
        return recordCall(cmd,run(work,cmd.toArray(String[]::new)));
    }
    static List<String> conventional(Task task)throws Exception{
        var found=new LinkedHashSet<String>();
        var queue=new ArrayDeque<>(List.of(task.start));
        while(!queue.isEmpty()){
            String current=queue.remove();
            String file=current.split("\\.")[0]+".java";
            switch(task.tool){
                case "references" -> {
                    String hits=grep("-E","Store[.]save[(]|static String save[(]","--","*.java");
                    for(String line:hits.lines().toList()){
                        var parts=line.split(":",3);
                        if(parts[0].equals(file)||parts[2].contains(current+"("))found.add(parts[0]+":"+parts[1]);
                    }
                }
                case "trace" -> {
                    String hits=grep("-F","return ","--",file);
                    var m=Pattern.compile("return (\\w+\\.\\w+)\\(").matcher(hits);
                    while(m.find())if(found.add(m.group(1)))queue.add(m.group(1));
                }
                default -> {
                    String hits=grep("-p","-F",current+"(","--","*.java");
                    var m=Pattern.compile("(\\w+)\\.java=\\d+= +static String (\\w+)").matcher(hits);
                    while(m.find()){
                        String name=m.group(1)+"."+m.group(2);
                        if(found.add(name)&&task.tool.equals("impact"))queue.add(name);
                    }
                }
            }
        }
        return List.copyOf(found);
    }
    static void edit(List<String> locations)throws Exception{
        for(String location:locations){
            var pair=location.split(":");
            Path path=work.resolve(pair[0]);
            var lines=Files.readAllLines(path);
            int i=Integer.parseInt(pair[1])-1;
            lines.set(i,lines.get(i).replace("save(","persist("));
            Files.write(path,lines);
        }
        recordCall("git diff",run(work,"git","diff","--no-color","--no-ext-diff","--abbrev=7","--unified=3"));
        Files.writeString(work.resolve("Check.java"),"""
            package example;
            class Check {
                public static void main(String[] args){
                    for(String id:new String[]{"x","","123"}){
                        assert id.equals(Store.persist(id));
                        assert id.equals(Api.submit(id));
                        assert id.equals(Batch.run(id));
                        assert id.equals(RefundApi.submit(id));
                        assert id.equals(Ledger.save(id));
                    }
                    try { Api.submit(null); throw new AssertionError(); }
                    catch(IllegalArgumentException expected){}
                    System.out.println("PASS");
                }
            }
            """);
        var cmd=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","javac").toString(),"--release","21","-d","."));
        try(var files=Files.list(work)){files.filter(p->p.toString().endsWith(".java")).sorted().forEach(p->cmd.add(p.getFileName().toString()));}
        recordCall("compile",run(work,cmd.toArray(String[]::new)));
        recordCall("test",run(work,Path.of(System.getProperty("java.home"),"bin","java").toString(),"-ea","example.Check"));
        if(!run(work,"git","diff","--name-only").equals("Service.java\nStore.java\n"))throw new Exception("unexpected edits");
    }
    static List<String> graph(Task task)throws Exception{
        return Client.query(task.tool,task.start,Bench::recordCall);
    }
    public static void main(String[] args)throws Exception{
        Verify.check(Runtime.version().feature()==21,"Java 21 required");
        boolean success=true;
        boolean graph=args[0].equals("graph");
        Files.createDirectories(Path.of("results"));
        if(graph)Client.start();
        try{
            for(int trial=0;trial<4;trial++){
                work=Files.createTempDirectory(ROOT.resolve("target"),"trial");
                run(work,"git","init","-q");
                Files.writeString(work.resolve(".git/info/attributes"),"*.java diff=java\n");
                for(String file:run(ROOT,"git","ls-tree","--name-only",REV+":fixture").lines().toList())
                    if(file.endsWith(".java"))Files.writeString(work.resolve(file),run(ROOT,"git","show",REV+":fixture/"+file));
                run(work,"git","add","*.java");
                var result=new ArrayList<Object>();
                for(Task t:tasks){
                    calls=new ArrayList<>(); tokens=0;
                    long start=System.nanoTime();
                    var answer=graph?graph(t):conventional(t);
                    boolean pass=String.join(" ",answer).equals(t.expected);
                    if(t.tool.equals("references")&&pass)edit(answer);
                    success &= pass;
                    long ms=(System.nanoTime()-start)/1000000;
                    result.add(Map.of("task",t,"calls",calls,"answer",answer,"pass",pass,"tokens",tokens,"ms",ms));
                    System.out.println(trial+" "+t.tool+" "+tokens+" "+ms+" "+pass+" "+answer);
                }
                JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of("results",args[0]+trial+".json").toFile(),result);
            }
        } finally {if(graph)Client.stop();}
        Verify.check(success,"Failed benchmark tasks, see results");
    }
}
