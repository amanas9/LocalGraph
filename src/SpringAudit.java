import java.nio.file.*;
import java.util.*;

/** Keep only public lookup arguments and whether the requested note was opened. */
class SpringAudit {
    public static void main(String[] args)throws Exception{
        var audit=new TreeMap<String,Object>();
        try(var files=Files.list(ResumeTrial.out)){
            for(var file:files.filter(p->p.toString().endsWith(".json")).toList()){
                String id=file.getFileName().toString().replaceFirst("\\.json$","");
                var result=ResumeReport.read(id);
                var calls=new ArrayList<Object>();
                boolean read=false;
                for(String raw:Files.readAllLines(Path.of("target",id+".jsonl"))){
                    var e=Bench.JSON.readTree(raw);
                    if(!e.path("type").asText().equals("item.completed"))continue;
                    var item=e.path("item");
                    if(item.path("type").asText().equals("command_execution")&&item.path("command").asText().contains("HANDOFF.md")&&item.path("aggregated_output").asText().contains("# Handoff at "))read=true;
                    if(item.path("type").asText().equals("mcp_tool_call")){
                        Verify.check(item.path("server").asText().equals("localgraph_bench"),id);
                        calls.add(Map.of("tool",item.get("tool"),"args",item.get("arguments"),"ok",item.path("error").isNull()));
                    }
                }
                Verify.check(result.at("/events/mcp_tool_call").asInt()==calls.size(),id);
                if(id.endsWith("-markdown"))Verify.check(read,id);
                if(read||!calls.isEmpty())audit.put(id,Map.of("readNote",read,"calls",calls));
            }
        }
        Bench.JSON.writerWithDefaultPrettyPrinter().writeValue(SpringSources.results.resolve("audit.json").toFile(),audit);
    }
}
