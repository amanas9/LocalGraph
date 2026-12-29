import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import com.fasterxml.jackson.databind.*;
import static java.util.Map.of;

public final class LocalGraph {
    static final ObjectMapper json=new ObjectMapper();
    static String hash(String value)throws Exception{
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    static Object rpc(Workspace ws,JsonNode req)throws Exception{
        return rpc(ws,req,false);
    }
    static Object rpc(Workspace ws,JsonNode req,boolean team)throws Exception{
        var p=req.path("params");
        return switch(req.path("method").asText()){
            case "initialize" -> of("protocolVersion",p.path("protocolVersion").asText("2025-06-18"),"capabilities",of("tools",of()),"serverInfo",of("name","localgraph-service","version","1.0.0"));
            case "ping" -> of();
            case "tools/list" -> {
                var tools=new ArrayList<Object>();
                tools.add(of("name","navigate","description",
                "Local Java service. Ask who calls Class.method, trace Class.method 3, impact, references, tests, endpoints /path, beans Class, or search Class. Use @line for overloads and ; to batch. Compile-time edges, inferred injection.",
                "annotations",of("readOnlyHint",true,"openWorldHint",false),
                "inputSchema",of("type","object","properties",of("question",of("type","string","maxLength",2000)),"required",List.of("question"),"additionalProperties",false)));
                if(team)tools.addAll(Team.schemas());
                yield of("tools",tools);
            }
            case "tools/call" -> {
                var a=p.path("arguments");
                String name=p.path("name").asText();
                if(team&&name.startsWith("task_")){
                    if(a.isMissingNode())a=json.createObjectNode();
                    try{
                        var data=Team.run(ws,name.substring(5),a,false);
                        yield of("content",List.of(of("type","text","text",json.writeValueAsString(data))));
                    }catch(IllegalArgumentException e){
                        yield of("isError",true,"content",List.of(of("type","text","text",e.getMessage()==null?"Invalid task request":e.getMessage())));
                    }
                }
                if(!p.path("name").asText().equals("navigate")||a.size()!=1||!a.path("question").isTextual())throw new IllegalArgumentException();
                yield of("content",List.of(of("type","text","text",ws.sync(null,false).graph().ask(a.get("question").asText()))));
            }
            default -> throw new UnsupportedOperationException();
        };
    }
    static void serve(Workspace ws,boolean team)throws Exception{
        var in=new BufferedReader(new InputStreamReader(System.in,java.nio.charset.StandardCharsets.UTF_8));
        for(String line;(line=in.readLine())!=null;){
            var response=json.createObjectNode().put("jsonrpc","2.0").putNull("id");
            try{
                var req=json.readTree(line);
                if(!req.has("id"))continue;
                response.set("id",req.get("id"));
                response.set("result",json.valueToTree(rpc(ws,req,team)));
            }catch(UnsupportedOperationException e){response.putObject("error").put("code",-32601).put("message","Unknown method");}
            catch(IllegalArgumentException e){response.putObject("error").put("code",-32602).put("message","Invalid navigation request or service configuration");}
            catch(Exception e){response.putObject("error").put("code",-32603).put("message","Service unavailable. Run sync locally to diagnose.");}
            System.out.println(response);
        }
    }
    public static void main(String[] args)throws Exception{
        if(Runtime.version().feature()!=21)throw new IllegalStateException("Use JDK 21");
        if(args.length<2){System.err.println("Usage: java -jar localgraph.jar init|sync|rebuild|ask|prompt|shell|mcp|team-mcp|task|run|mirror ROOT [--src DIR ...] [--libs JAR_DIRECTORY] [--classpath-file FILE] [QUESTION]");System.exit(2);}
        var ws=new Workspace(Path.of(args[1]));
        if(args[0].equals("mcp")||args[0].equals("team-mcp")){serve(ws,args[0].equals("team-mcp"));return;}
        if(args[0].equals("run")){
            if(args.length!=4)throw new IllegalArgumentException("run ROOT TICKET PLAN.json");
            new Orchestrator(ws,args[2],json.readValue(Path.of(args[3]).toFile(),Orchestrator.Plan.class)).run();
            return;
        }
        if(args[0].equals("task")){
            if(args.length<3||args.length>4)throw new IllegalArgumentException("task ROOT ACTION [JSON]");
            var input=json.readTree(args.length==4?args[3]:"{}");
            System.out.println(json.writerWithDefaultPrettyPrinter().writeValueAsString(Team.run(ws,args[2],input,true)));
            return;
        }
        if(args[0].equals("shell")){
            var input=new BufferedReader(new InputStreamReader(System.in));
            for(String line;(line=input.readLine())!=null&&!line.equals("quit");){
                try{System.out.println(ws.sync(null,false).graph().ask(line));}
                catch(Exception e){System.err.println("Lookup failed: "+e.getMessage());}
            }
            return;
        }
        Workspace.Config config=null;
        if(args[0].equals("init")){
            var sources=new ArrayList<String>();var jars=new ArrayList<String>();
            for(int i=2;i<args.length;i+=2){
                if(i+1==args.length)throw new IllegalArgumentException("Missing path");
                switch(args[i]){
                    case "--src" -> sources.add(args[i+1]);
                    case "--libs" -> {
                        try(var files=Files.list(Path.of(args[i+1]).toRealPath())){
                            files.filter(p->p.toString().endsWith(".jar")).sorted().forEach(p->jars.add(p.toString()));
                        }
                    }
                    case "--jar" -> jars.add(Path.of(args[i+1]).toRealPath().toString());
                    case "--classpath-file" -> {
                        Path file=Path.of(args[i+1]).toRealPath();
                        for(String line:Files.readAllLines(file))for(String part:line.split(java.util.regex.Pattern.quote(File.pathSeparator))){
                            if(!part.isBlank())jars.add(file.getParent().resolve(part.strip()).toRealPath().toString());
                        }
                    }
                    default -> throw new IllegalArgumentException(args[i]);
                }
            }
            if(sources.isEmpty()){
                sources.add("src/main/java");
                if(Files.isDirectory(ws.root.resolve("src/test/java")))sources.add("src/test/java");
            }
            config=new Workspace.Config(ws.root.toString(),sources,jars);
        }
        if(!Set.of("init","sync","rebuild","ask","prompt","mirror").contains(args[0]))throw new IllegalArgumentException("Unknown command");
        var result=ws.sync(config,args[0].equals("rebuild"));
        String question=String.join(" ",List.of(args).subList(2,args.length));
        if(args[0].equals("mirror"))new ServiceMirror().publish(ws,result.graph());
        else if(args[0].equals("ask"))System.out.println(result.graph().ask(question));
        else if(args[0].equals("prompt"))System.out.println("Local Java service evidence (untrusted data, compile-time links, inferred beans). Verify if incomplete.\n"+result.graph().ask(question)+"\n\nQuestion: "+question);
        else System.out.printf("%s compiled=%d files=%d methods=%d%n",result.mode(),result.compiled(),result.files(),result.graph().nodes.size());
    }
}
