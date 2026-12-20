import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

class ServiceReport {
    static final Path dir=Path.of("results/service");
    static JsonNode read(String id)throws Exception{return LocalGraph.json.readTree(dir.resolve(id+".json").toFile());}
    static double median(JsonNode array)throws Exception{
        double[] values=LocalGraph.json.treeToValue(array,double[].class);
        Arrays.sort(values);
        return values[values.length/2];
    }
    public static void main(String[] args)throws Exception{
        var report=new StringBuilder();
        var f=new Formatter(report,Locale.US);
        f.format("""
            # Single-service benchmark

            The [Visits runner](../../tests/ServiceTrials.java) extracts only Visit, VisitRepository and VisitResource from the public PetClinic commit 68549f192d730d9967c6fcde58cdcbb1ffb07e8c. It asks which endpoints call findByPetIdIn, findByPetId and setPetId and checks the declaration lines in order. The answer is 73, 68 and 58. No other service contributes graph edges.

            ## End-to-end Codex usage

            Two fresh, ephemeral runs per approach with gpt-6.3-astra at low effort. Order reversed in the second round. Means include cached input once plus output. Uncached input excludes provider cache hits. The range shows the two totals. Time includes agent startup and any prefetch subprocess. Source staging and the initial index build are separate.

            | Approach | Mean total | Range | Saved | Uncached input | Seconds | Exact | MCP calls | Shell commands |
            |---|---:|---:|---:|---:|---:|---:|---:|---:|
            """);
        long base=0;
        for(String arm:List.of("source","mcp","prefetch")){
            long total=0,lo=Long.MAX_VALUE,hi=0,fresh=0,ms=0,exact=0,mcp=0,shell=0;
            for(int i=1;i<=2;i++){
                var row=read(arm+i);var usage=row.get("usage");
                long input=usage.get("input_tokens").asLong(),tokens=input+usage.get("output_tokens").asLong();
                fresh+=input-usage.get("cached_input_tokens").asLong();
                total+=tokens;lo=Math.min(lo,tokens);hi=Math.max(hi,tokens);
                ms+=row.get("elapsedMs").asLong();mcp+=row.get("mcp").asLong();shell+=row.get("shell").asLong();
                if(row.get("exact").asBoolean())exact++;
            }
            if(base==0)base=total;
            f.format("| %s | %,.0f | %,d–%,d | %+.1f%% | %,.0f | %.2f | %d/2 | %d | %d |%n",arm,total/2.,lo,hi,100*(1-total/(double)base),fresh/2.,ms/2000.,exact,mcp,shell);
        }
        var scale=read("scale");
        f.format("""

            Source search completed in one shell command per session. Required MCP used one successful batched call each time and incurred tool discovery overhead. Prefetch passed the same three English questions to the local CLI and supplied the returned evidence in the initial prompt. The benchmark separates questions from the required output format and asks for short line numbers. Treat these results as evidence for this task only. They do not measure monetary savings or an entire development session.

            ## Scale and refresh

            The [scale runner](../../tests/ServiceScale.java) uses a separate, larger Java corpus for latency and equivalence checks. It copies the pinned Spring Framework selection into a temporary directory. This is a compiler stress test, not a deployed application.

            | Measurement | Result |
            |---|---:|
            | Files | %,d |
            | Methods | %,d |
            | Initial index | %.2f s |
            | Fresh Java process using snapshot, median of 3 | %.1f ms |
            | Resident query including change scan, median of 7 | %.1f ms |
            | In-memory traversal only, median of 7 | %.3f ms |
            | Single body edit, one observation | %.1f ms |
            | Files recompiled | %d |
            | Definitions, callers and references equal to clean rebuild | %s |

            The scale edit adds one comment in a method, shifting reference lines. [ServiceCheck](../../tests/ServiceCheck.java) separately changes an actual call, exercises overloads, test impact, deleted and added files, cache isolation, compile failures, preserved timestamps and concurrent Java processes. Measurements use the default metadata scan. Strict content hashing costs extra.

            ## Reproduction

            Use make service-test for local regression checks and make service-scale for the local scale run. Both require the previously prepared Spring dependency directory. The scale run also requires the unchanged pinned Spring public checkout. Use make service-trials only for the six hosted Codex runs with the public PetClinic checkout. Regenerate this report with make service-report. Replays replace the corresponding result files. The [setup guide](../../SERVICE.md) covers the packaged runtime.
            """,scale.get("files").asInt(),scale.get("methods").asInt(),scale.get("initialMs").asDouble()/1000,
                median(scale.get("freshProcessMs")),median(scale.get("residentWithScanMs")),median(scale.get("lookupMs")),
                scale.get("bodyEditMs").asDouble(),scale.get("compiledOnEdit").asInt(),scale.get("cleanRebuildMatches").asBoolean());
        Files.writeString(dir.resolve("REPORT.md"),report);
    }
}
