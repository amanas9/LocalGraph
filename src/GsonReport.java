import java.nio.file.*;
import java.util.*;

class GsonReport {
    static int median(int[] a){return Arrays.stream(a).sorted().toArray()[1];}
    public static void main(String[] args)throws Exception{
        var text=new StringBuilder("# Gson 2.10.1 · measured Codex usage\n\n");
        text.append("| Trial | Input | Cached input | Output | Total | Seconds | Tool calls | Shell commands | MCP calls | Correct |\n|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        var stats=new StringBuilder();
        int previous=0,previousSum=0;
        for(String arm:List.of("baseline","graph")){
            int[] totals=new int[3],times=new int[3],uncached=new int[3];
            for(int i=0;i<3;i++){
                String name=arm+(i+1);
                var entry=Bench.JSON.readTree(GsonTrial.out.resolve(name+".json").toFile());
                var usage=entry.get("usage");
                var events=entry.get("events");
                int in=usage.get("input_tokens").asInt(),cache=usage.get("cached_input_tokens").asInt(),out=usage.get("output_tokens").asInt();
                totals[i]=in+out;
                times[i]=entry.get("elapsedMs").asInt();
                uncached[i]=in-cache;
                text.append(String.format(Locale.ROOT,"| [%s](%s.json) | %d | %d | %d | %d | %.3f | %d | %d | %d | %d/5 |%n",
                    name,name,in,cache,out,totals[i],times[i]/1000.0,events.path("tool_call").asInt(),events.path("command_execution").asInt(),events.path("mcp_tool_call").asInt(),entry.get("passed").asInt()));
            }
            var summary=Arrays.stream(totals).summaryStatistics();
            stats.append(String.format(Locale.ROOT,"%n**%s** had a median of %,d tokens (%,d–%,d), %,d uncached input tokens and %.3f s elapsed (%.3f–%.3f s). Total over three runs was %,d.%n",
                arm,median(totals),summary.getMin(),summary.getMax(),median(uncached),median(times)/1000.0,Arrays.stream(times).min().getAsInt()/1000.0,Arrays.stream(times).max().getAsInt()/1000.0,summary.getSum()));
            if(previous!=0)stats.append(String.format(Locale.ROOT,"%nGraph token change was %+.1f%% by median and %+.1f%% summed across trials.%n",100.0*(median(totals)-previous)/previous,100.0*(summary.getSum()-previousSum)/previousSum));
            previous=median(totals);
            previousSum=(int)summary.getSum();
        }
        text.append(stats).append("\nCached input is included in input. Total equals input plus output. CLI tool calls can wrap multiple shell commands or MCP operations. These event columns overlap. See [protocol and limitations](../../GSON.md).\n");
        Files.writeString(GsonTrial.out.resolve("REPORT.md"),text);
        System.out.print(text);
    }
}
