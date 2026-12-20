import java.util.*;
import java.nio.file.*;
import com.fasterxml.jackson.databind.JsonNode;

class CompareReport {
    record Trial(JsonNode record){
        int count(String type){return record.path("events").path(type).asInt();}
        int usage(String key){return record.get("usage").get(key).asInt();}
        int input(){return usage("input_tokens");}
        int cached(){return usage("cached_input_tokens");}
        int output(){return usage("output_tokens");}
        int total(){return input()+output();}
        int elapsed(){return record.get("agentMs").asInt()+record.get("editTestMs").asInt();}
    }
    static String change(int base,int value){
        return String.format(Locale.ROOT,"%+.1f%%",100.0*(value-base)/base);
    }
    static String fmt(String format,Object... args){return String.format(Locale.ROOT,format,args);}
    public static void main(String[] args)throws Exception{
        var text=new StringBuilder("# Gson three-way comparison\n\n");
        var details=new StringBuilder("""
            | Session | Input | Cached | Uncached | Output | Total | Outer calls | Shell | MCP | Visible¹ | Agent s | With tests s | Passed |
            |---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
            """);
        text.append("""
            | Approach | Total | Change vs search | Median | Range | Cached | Uncached | Output | Median s with tests | Passed |
            |---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
            """);
        int baseline=0,classic=0;
        for(String arm:Compare.arms){
            int[] totals=new int[3],times=new int[3];
            int sum=0,cached=0,uncached=0,output=0,passed=0;
            for(int i=0;i<3;i++){
                String name=arm+(i+1);
                var r=Bench.JSON.readTree(Compare.out.resolve(name+".json").toFile());
                var t=new Trial(r);
                Verify.check(r.get("arm").asText().equals(arm)&&r.get("round").asInt()==i+1&&r.get("model").asText().equals(Compare.model),name);
                Verify.check(arm.equals("baseline")==r.get("mcp").isEmpty(),name);
                for(var m:r.get("mcp")){
                    Verify.check(m.get("server").asText().equals("localgraph_gson")&&arm.equals("batch")==m.get("tool").asText().equals(BatchLines.NAME),name);
                }
                totals[i]=t.total();
                times[i]=t.elapsed();
                sum+=t.total();
                cached+=t.cached();
                uncached+=t.input()-t.cached();
                output+=t.output();
                passed+=r.get("passed").asInt();
                details.append(fmt("| [%s](%s.json) | %,d | %,d | %,d | %,d | %,d | %d | %d | %d | %,d | %.2f | %.2f | %d/5 |%n",
                    name,name,t.input(),t.cached(),t.input()-t.cached(),t.output(),t.total(),t.count("tool_call"),t.count("command_execution"),t.count("mcp_tool_call"),
                    r.get("visibleEstimate").asInt(),r.get("agentMs").asInt()/1000.,t.elapsed()/1000.,r.get("passed").asInt()));
            }
            Arrays.sort(totals);
            Arrays.sort(times);
            if(arm.equals("baseline"))baseline=sum;
            if(arm.equals("classic"))classic=sum;
            text.append(fmt("| %s | %,d | %s | %,d | %,d–%,d | %,d | %,d | %,d | %.2f | %d/15 |%n",
                arm,sum,change(baseline,sum),totals[1],totals[0],totals[2],cached,uncached,output,times[1]/1000.,passed));
            if(arm.equals("batch"))text.append("\nBatch vs classic total token change was "+change(classic,sum)+".\n");
        }
        text.append("\n").append(details).append("""

            Input includes cached tokens. Total equals input plus output. Each row covers one five-task session. Outer calls may group shell and MCP operations. Timings include CLI launch. The last time column adds Java edit, validation, compilation and smoke tests. Staging and the existing graph build are excluded.

            ¹ Visible text uses CL100K_BASE on shell output and MCP text only. This estimate is separate from provider usage. See [protocol](../../GSON.md) and [shared prompt](prompt.txt).
            """);
        Files.writeString(Compare.out.resolve("REPORT.md"),text);
        System.out.print(text);
    }
}
