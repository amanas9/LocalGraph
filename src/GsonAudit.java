import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

/** Reconcile saved provider totals and independently size visible output text. */
class GsonAudit {
    static int count(String value){return Bench.ENC.countTokensOrdinary(value);}
    static final String[] columns={"Cached input","Uncached input","Output","Total","Outer tool calls","Shell output estimate","MCP text estimate","Combined text estimate"};
    static int[] audit(JsonNode summary,Path log)throws Exception{
        int[] v=new int[columns.length];
        int commands=0,mcp=0,turns=0;
        for(String line:Files.readAllLines(log)){
            var event=Bench.JSON.readTree(line);
            switch(event.path("type").asText()){
                case "turn.completed" -> {
                    turns++;
                    var usage=event.get("usage");
                    Verify.check(usage.equals(summary.get("usage")),log);
                    v[0]=usage.get("cached_input_tokens").asInt();
                    v[1]=usage.get("input_tokens").asInt()-v[0];
                    v[2]=usage.get("output_tokens").asInt();
                    v[3]=v[0]+v[1]+v[2];
                }
                case "item.completed" -> {
                    var item=event.get("item");
                    switch(item.get("type").asText()){
                        case "tool_call" -> v[4]++;
                        case "command_execution" -> {
                            commands++;
                            v[5]+=count(item.get("aggregated_output").asText());
                        }
                        case "mcp_tool_call" -> {
                            mcp++;
                            for(var part:item.at("/result/content"))v[6]+=count(part.get("text").asText());
                        }
                    }
                }
            }
        }
        var events=summary.get("events");
        Verify.check(turns==1&&commands==events.path("command_execution").asInt()&&mcp==events.path("mcp_tool_call").asInt()&&v[4]==events.path("tool_call").asInt(),log);
        v[7]=v[5]+v[6];
        return v;
    }
    public static void main(String[] args)throws Exception{
        var dir=GsonTrial.out;
        var data=new TreeMap<String,int[]>();
        try(var files=Files.newDirectoryStream(Path.of("target"),"gson-run*.ms")){
            for(var ms:files){
                for(String arm:List.of("baseline","graph"))for(int i=1;i<=3;i++){
                    String key=arm+i;
                    var summary=Bench.JSON.readTree(dir.resolve(key+".json").toFile());
                    if(summary.get("elapsedMs").asLong()==Long.parseLong(Files.readString(ms).strip())){
                        var log=Path.of(ms.toString().replace(".ms",".jsonl"));
                        Verify.check(data.put(key,audit(summary,log))==null,key);
                    }
                }
            }
        }
        Verify.check(data.size()==6,"Need original six local CLI event logs with timing sidecars");
        var s=new StringBuilder("# Gson token audit\n\n| Trial | "+String.join(" | ",columns)+" |\n|---|"+"---:|".repeat(columns.length)+"\n");
        int[] delta=new int[columns.length];
        for(String arm:List.of("baseline","graph")){
            int[] sum=new int[columns.length];
            for(int i=1;i<=3;i++){
                var v=data.get(arm+i);
                row(s,arm+i,v);
                for(int j=0;j<v.length;j++)sum[j]+=v[j];
            }
            row(s,arm,sum);
            for(int j=0;j<sum.length;j++)delta[j]+=arm.equals("graph")?sum[j]:-sum[j];
        }
        row(s,"Graph minus baseline",delta);
        s.append("\nThe first four numbers per row come from Codex usage. Cached input is counted once. Outer calls count completed tool_call events, which may group several operations. The last three columns use CL100K_BASE on individual shell aggregated_output and MCP content text fields only. They exclude prompts, schemas, wrappers and file_change events. They cannot be added to or subtracted from provider usage.\n");
        var index=Bench.JSON.readTree(dir.resolve("index.json").toFile());
        int verbose=0;
        var compact=new ArrayList<List<Integer>>();
        for(int i=0;i<4;i++){
            String text=index.get(GsonIndex.names[i]).asText();
            verbose+=count(text);
            var lines=text.lines().map(line->Integer.parseInt(line.split(":")[1].split(" ")[0])).distinct().sorted().toList();
            Verify.check(Bench.JSON.valueToTree(lines).equals(Bench.JSON.readTree(GsonIndex.expected).get("ABCD".substring(i,i+1))),lines);
            compact.add(lines);
        }
        s.append("\nOffline projection for the four navigation questions in prompt order. Four full graph text results cost "+verbose+" estimated tokens. One array of sorted declaration lines costs "+count(Bench.JSON.writeValueAsString(compact))+" and matches all four keys. This omits file identity and is specific to this prompt. No model usage savings were measured for this projection.\n");
        Files.writeString(dir.resolve("AUDIT.md"),s);
        System.out.print(s);
    }
    static void row(StringBuilder s,String name,int[] values){
        s.append("| "+name+" |");
        for(int v:values)s.append(" "+v+" |");
        s.append("\n");
    }
}
