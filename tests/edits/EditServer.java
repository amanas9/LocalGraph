import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.util.Map.of;
class EditServer {
    public static void main(String[] args)throws Exception{
        var w=new Workspace(Path.of(args[0]));
        var in=new BufferedReader(new InputStreamReader(System.in));
        for(String line;(line=in.readLine())!=null;){
            var req=LocalGraph.json.readTree(line);
            if(!req.has("id"))continue;
            var response=LocalGraph.json.createObjectNode().put("jsonrpc","2.0");
            response.set("id",req.get("id"));
            try{
                Object value=switch(req.path("method").asText()){
                    case "tools/list" -> of("tools",List.of(of("name","navigate","description","Pass space-separated Java class names in question. Returns source excerpts plus direct graph neighbors. Omit imports/comments. Batch classes in one call.",
                        "annotations",of("readOnlyHint",true,"openWorldHint",false),
                        "inputSchema",of("type","object","properties",of("question",of("type","string")),"required",List.of("question")))));
                    case "tools/call" -> {
                        if(!req.at("/params/name").asText().equals("navigate"))throw new IllegalArgumentException();
                        yield of("content",List.of(of("type","text","text",Slices.read(w,req.at("/params/arguments/question").asText()))));
                    }
                    default -> LocalGraph.rpc(w,req);
                };
                response.set("result",LocalGraph.json.valueToTree(value));
            }catch(Exception e){response.putObject("error").put("code",-32603).put("message","Lookup failed");}
            System.out.println(response);
        }
    }
}
