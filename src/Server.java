import java.io.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

class Server {
    static final String mode=System.getProperty("graph.mode",Graph.SCOPE.equals(GsonTrial.SCOPE)?"both":"classic");
    static Map<String,Object> schema(String tool){
        String help=switch(tool){
            case "search" -> "Find methods by substring, including SCIP ids";
            case "references" -> "List definition and reference lines";
            case "impact" -> "List upstream callers by minimum depth up to 8";
            case "trace" -> "List downstream callees by minimum depth up to 8";
            default -> "List direct "+tool;
        };
        return Map.of("name",tool,"description",help+". "+(Graph.SCOPE.equals(GsonTrial.SCOPE)?"Google Gson 2.10.1":"Synthetic example fixture")+". Compile-time targets, 50 rows maximum.",
            "annotations",Map.of("readOnlyHint",true,"openWorldHint",false),
            "inputSchema",Map.of("type","object","properties",Map.of("name",Map.of("type","string","description","Class.method or SCIP id","minLength",1,"maxLength",512)),
                "required",List.of("name"),"additionalProperties",false));
    }
    static Object result(JsonNode req)throws Exception{
        var p=req.path("params");
        return switch(req.path("method").asText()){
            case "initialize" -> {
                String v=p.path("protocolVersion").asText();
                yield Map.of("protocolVersion",Set.of("2024-11-05","2025-03-26","2025-06-18","2025-11-25").contains(v)?v:"2025-11-25",
                    "capabilities",Map.of("tools",Map.of()),"serverInfo",Map.of("name","localgraph","version","1.0.0"));
            }
            case "ping" -> Map.of();
            case "tools/list" -> {
                var tools=new ArrayList<Object>();
                if(SpringTools.enabled()){
                    if(mode.equals("classic"))SpringTools.ops.stream().sorted().map(SpringTools::schema).forEach(tools::add);
                    else tools.add(SpringTools.schema("lookup"));
                    yield Map.of("tools",tools);
                }
                if(Graph.SCOPE.equals(Lucene.scope)){
                    if(!mode.equals("classic"))tools.add(ModuleQueries.schema(ModuleQueries.batch));
                    if(!mode.equals("batch"))tools.addAll(ModuleQueries.classic.stream().map(ModuleQueries::schema).toList());
                    yield Map.of("tools",tools);
                }
                if(!mode.equals("classic"))tools.add(BatchLines.schema());
                if(!mode.equals("batch"))tools.addAll(Graph.tools.stream().map(Server::schema).toList());
                yield Map.of("tools",tools);
            }
            case "tools/call" -> {
                var a=p.path("arguments");
                if(SpringTools.enabled())yield Map.of("content",List.of(Map.of("type","text","text",
                    SpringTools.call(mode,p.path("name").asText(),a))));
                if(Graph.SCOPE.equals(Lucene.scope)){
                    String op=p.path("name").asText();
                    boolean compact=op.equals(ModuleQueries.batch);
                    if(mode.equals(compact?"classic":"batch"))throw new IllegalArgumentException();
                    yield Map.of("content",List.of(Map.of("type","text","text",ModuleQueries.run(compact,op,a))));
                }
                if(!mode.equals("classic")&&BatchLines.NAME.equals(p.path("name").asText()))
                    yield Map.of("content",List.of(Map.of("type","text","text",BatchLines.run(Graph.SCOPE,a))));
                if(mode.equals("batch"))throw new IllegalArgumentException();
                if(!a.path("name").isTextual()||a.size()!=1)throw new IllegalArgumentException();
                String text=Graph.query(Graph.SCOPE,p.path("name").asText(),a.get("name").textValue());
                yield Map.of("content",List.of(Map.of("type","text","text",text.isEmpty()?"(none)":text)));
            }
            default -> throw new UnsupportedOperationException();
        };
    }
    public static void main(String[] args)throws Exception{
        if(Runtime.version().feature()!=21)throw new IllegalStateException("Java 21 required");
        var in=new BufferedReader(new InputStreamReader(System.in));
        for(String line;(line=in.readLine())!=null;){
            var response=Graph.JSON.createObjectNode().put("jsonrpc","2.0").putNull("id");
            try{
                var req=Graph.JSON.readTree(line);
                if(!req.has("id"))continue;
                response.set("id",req.get("id"));
                response.set("result",Graph.JSON.valueToTree(result(req)));
            }catch(UnsupportedOperationException e){
                response.putObject("error").put("code",-32601).put("message","Unknown method");
            }catch(IllegalArgumentException e){
                response.putObject("error").put("code",-32602).put("message","Invalid arguments or ambiguous method. Search for a SCIP id.");
            }catch(com.fasterxml.jackson.core.JsonProcessingException e){
                response.putObject("error").put("code",-32700).put("message","Invalid JSON");
            }catch(Exception e){
                System.err.println(e.getClass().getName());
                response.putObject("error").put("code",-32603).put("message","Local graph unavailable");
            }
            System.out.println(response);
        }
    }
}
