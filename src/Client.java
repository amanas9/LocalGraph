import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import com.fasterxml.jackson.databind.JsonNode;

class Client {
    static Process process;
    static BufferedReader reader;
    static PrintWriter writer;
    static int id;
    static final List<String> setup=new ArrayList<>();
    static void launch(String... command)throws Exception{
        process=new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        reader=process.inputReader();
        writer=new PrintWriter(process.outputWriter(),true);
    }
    static JsonNode rpc(String method,Object params)throws Exception{
        writer.println(Bench.JSON.writeValueAsString(Map.of("jsonrpc","2.0","id",++id,"method",method,"params",params)));
        for(String line;(line=reader.readLine())!=null;){
            var resp=Bench.JSON.readTree(line);
            if(resp.path("id").asInt()!=id)continue;
            if(resp.has("error"))throw new IOException(resp.get("error").toString());
            return resp.get("result");
        }
        throw new EOFException();
    }
    static void start()throws Exception{
        launch(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-cp",System.getProperty("java.class.path"),"Server");
        setup.add(rpc("initialize",Map.of("protocolVersion","2025-11-25","clientInfo",Map.of("name","bench","version","1"),"capabilities",Map.of())).toString());
        writer.println("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        var list=rpc("tools/list",Map.of());
        Verify.check(list.path("tools").size()==6,list);
        setup.add(list.toString());
        Files.write(Path.of("results/setup.jsonl"),setup);
        System.out.println("Discovery result tokens "+setup.stream().mapToInt(Bench.ENC::countTokensOrdinary).sum());
    }
    static void stop(){
        if(process!=null){writer.close();process.destroy();}
    }
    static List<String> query(String tool,String name,BiFunction<Object,String,String> record)throws Exception{
        var params=Map.of("name",tool,"arguments",Map.of("name",name));
        String response=rpc("tools/call",params).toString();
        record.apply(params,response);
        return Bench.JSON.readTree(response).at("/content/0/text").asText().lines().map(s->s.split(" ")[0]).toList();
    }
    public static void main(String[] args)throws Exception{
        launch("codex","app-server");
        try{
            rpc("initialize",Map.of("clientInfo",Map.of("name","localgraph-check","version","1.0.0"),"capabilities",Map.of("experimentalApi",true)));
            writer.println("{\"method\":\"initialized\"}");
            var thread=rpc("thread/start",Map.of("ephemeral",true,"sandbox","read-only","cwd",Bench.ROOT.toString()));
            var result=rpc("mcpServer/tool/call",Map.of("threadId",thread.at("/thread/id").asText(),"server","localgraph","tool","callers","arguments",Map.of("name","Service.validate")));
            System.out.println(result);
            Verify.check(result.toString().contains("Api.submit")&&result.toString().contains("Worker.retry"),result);
            if(args.length>0&&args[0].equals("lucene")){
                var paths=rpc("mcpServer/tool/call",Map.of("threadId",thread.at("/thread/id").asText(),
                    "server","localgraph_lucene","tool","batch_paths","arguments",Map.of("queries",List.of(
                        Map.of("op","trace","name","SpanNearBuilder.getSpanQuery","depth",2,"prefix","queries/")))));
                System.out.println(paths);
                var text=paths.at("/content/0/text").asText();
                Verify.check(text.contains("SpanNearQuery:119:1")&&text.contains("SpanQuery:33:2"),paths);
            }
            if(args.length>0&&args[0].equals("gson")){
                var gson=rpc("mcpServer/tool/call",Map.of("threadId",thread.at("/thread/id").asText(),"server","localgraph_gson","tool","impact","arguments",Map.of("name","ReflectiveTypeAdapterFactory.getFieldNames")));
                System.out.println(gson);
                Verify.check(gson.toString().contains("java:228 depth=1")&&gson.toString().contains("java:104 depth=2"),gson);
                var batch=rpc("mcpServer/tool/call",Map.of("threadId",thread.at("/thread/id").asText(),
                    "server","localgraph_gson","tool","batch_lines","arguments",Map.of("queries",List.of(
                        "callers ReflectionHelper.makeAccessible","impact ReflectiveTypeAdapterFactory.getFieldNames",
                        "references JsonReader.skipQuotedValue"))));
                System.out.println(batch);
                Verify.check(batch.at("/content/0/text").asText().equals("[[228,452],[104,228],[1108,1284,1287,1297,1304]]"),batch);
            }
        }finally{stop();}
    }
}
