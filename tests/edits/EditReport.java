import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.util.function.ToDoubleFunction;
import java.nio.file.*;

class EditReport {
    record Trial(String key,String task,String arm,int round,JsonNode run,JsonNode audit){
        double input(){return run.at("/usage/input_tokens").asDouble();}
        double cached(){return run.at("/usage/cached_input_tokens").asDouble();}
        double output(){return run.at("/usage/output_tokens").asDouble();}
        double total(){return input()+output();}
        double fresh(){return input()-cached();}
        double time(){return run.get("elapsedMs").asDouble()/1000;}
        double tools(){return run.get("tools").asDouble();}
        double reads(){return audit.get("reads").asDouble();}
        boolean pass(){return audit.get("acceptance").asBoolean()&&audit.get("scoped").asBoolean()&&audit.get("smoke").asInt()>0&&run.get("exit").asInt()==0;}
        double value(String field){return audit.get(field).asDouble();}
    }
    static final List<String> tasks=List.of("type","chip","name"),arms=List.of("source","current","slices");
    static final Map<String,List<Trial>> rows=new LinkedHashMap<>();
    static final StringBuilder buf=new StringBuilder();
    static void line(String s,Object...args){buf.append(String.format(Locale.US,s,args)).append("\n");}
    static double mean(List<Trial> list,ToDoubleFunction<Trial> field){return list.stream().mapToDouble(field).average().orElseThrow();}
    static double median(double[] data){Arrays.sort(data);return (data[data.length/2]+data[(data.length-1)/2])/2;}
    static double median(List<Trial> list,ToDoubleFunction<Trial> field){return median(list.stream().mapToDouble(field).toArray());}
    static double savings(double base,double value){return 100*(1-value/base);}
    static double paired(List<Trial> list,ToDoubleFunction<Trial> field){
        var base=rows.get("source");
        var data=new double[base.size()];
        for(int i=0;i<base.size();i++)data[i]=savings(field.applyAsDouble(base.get(i)),field.applyAsDouble(list.get(i)));
        return median(data);
    }
    static int passes(List<Trial> list){return (int)list.stream().filter(Trial::pass).count();}
    static String flag(boolean pass){return pass?"Pass":"Miss";}
    static void load()throws Exception{
        String tree=null;
        for(String arm:arms){
            var list=new ArrayList<Trial>();
            for(String task:tasks)for(int i=1;i<=2;i++){
                String key=task+"-"+i+"-"+arm;
                var r=LocalGraph.json.readTree(Edits.out.resolve(key+".json").toFile());
                var a=LocalGraph.json.readTree(Edits.out.resolve("checks/"+key+".json").toFile());
                if(tree==null)tree=a.get("tree").asText();
                if(!a.get("tree").asText().equals(tree)||!r.get("task").asText().equals(task)||!r.get("arm").asText().equals(arm)
                    ||r.get("round").asInt()!=i||!r.has("usage"))throw new AssertionError(key);
                list.add(new Trial(key,task,arm,i,r,a));
            }
            rows.put(arm,list);
        }
    }
    public static void main(String[] args)throws Exception{
        load();
        line("# PetClinic Customers · complete code changes\n");
        line("Eighteen separate Codex sessions, three tasks and two rounds per mode. Every run starts from the same Git tree. See [protocol](../../EDIT-BENCHMARK.md) for task definitions, limits and replay steps. All scored attempts count, including failures.\n");
        line("## End-to-end results\n");
        line("Means per task. Saved compares the mean total against source search. Total counts cached input once. A larger count of cached tokens can outweigh a reduction in new input. No prices or billing assumptions are applied.\n");
        line("| Mode | Mean total | Saved | Fresh input | Cached input | Output | Seconds | Agent calls | Passed |\n|---|---:|---:|---:|---:|---:|---:|---:|---:|");
        var base=rows.get("source");
        for(var arm:arms){
            var l=rows.get(arm);
            line("| %s | %,.0f | %+.1f%% | %,.0f | %,.0f | %,.0f | %.2f | %.2f | %d/6 |",arm,mean(l,Trial::total),savings(mean(base,Trial::total),mean(l,Trial::total)),mean(l,Trial::fresh),mean(l,Trial::cached),mean(l,Trial::output),mean(l,Trial::time),mean(l,Trial::tools),passes(l));
        }
        line("\n## Paired comparison\n");
        line("Savings are computed for each matching task and round, then summarized by the median. Positive percentages favor MCP. Wins count lower total tokens.\n");
        line("| Mode | Median total | Min–max | Median saved | Fresh input saved | Calls saved | Time saved | Wins |\n|---|---:|---:|---:|---:|---:|---:|---:|");
        for(var arm:arms){
            var l=rows.get(arm);
            int wins=0;for(int i=0;i<6;i++)if(l.get(i).total()<base.get(i).total())wins++;
            var range=l.stream().mapToDouble(Trial::total).summaryStatistics();
            line("| %s | %,.0f | %,.0f–%,.0f | %+.1f%% | %+.1f%% | %+.1f%% | %+.1f%% | %s |",arm,median(l,Trial::total),range.getMin(),range.getMax(),paired(l,Trial::total),paired(l,Trial::fresh),paired(l,Trial::tools),paired(l,Trial::time),arm.equals("source")?"—":wins+"/6");
        }
        line("\n## Latency and cache sensitivity\n\nSeconds per trial. The last column adds initial indexing to the observed agent wall time. It excludes fixture creation and the evaluator. Provider caching was uncontrolled.\n");
        line("| Mode | Cached share of input | Median seconds | Min–max seconds | Mean including index |\n|---|---:|---:|---:|---:|");
        for(var arm:arms){
            var l=rows.get(arm);
            var times=l.stream().mapToDouble(Trial::time).summaryStatistics();
            line("| %s | %.1f%% | %.2f | %.2f–%.2f | %.2f |",arm,100*mean(l,Trial::cached)/mean(l,Trial::input),median(l,Trial::time),times.getMin(),times.getMax(),mean(l,x->x.time()+x.run.get("indexMs").asDouble()/1000));
        }
        line("\n## Task breakdown\n\nTwo-run means.\n");
        line("| Change | Source | Current MCP | Saved | Excerpt MCP | Saved |\n|---|---:|---:|---:|---:|---:|");
        for(int i=0;i<3;i++){
            var b=mean(base.subList(i*2,i*2+2),Trial::total);var c=mean(rows.get("current").subList(i*2,i*2+2),Trial::total);var s=mean(rows.get("slices").subList(i*2,i*2+2),Trial::total);
            line("| %s | %,.0f | %,.0f | %+.1f%% | %,.0f | %+.1f%% |",tasks.get(i),b,c,savings(b,c),s,savings(b,s));
        }
        line("\n## Tool audit\n\nTotals over six runs, except median indexing time. Read commands include file searches and listings. The last two columns are CL100K estimates of returned text only. They exclude tool discovery and framing and are separate from measured Codex usage.\n");
        line("| Mode | Median index ms | MCP successes / attempts | Shell commands | Reads | Reads after MCP | Tool errors | Shell text | Graph text |\n|---|---:|---:|---:|---:|---:|---:|---:|---:|");
        for(var arm:arms){
            var l=rows.get(arm);
            line("| %s | %.0f | %.0f / %.0f | %.0f | %.0f | %.0f | %.0f | %,.0f | %,.0f |",arm,median(l,x->x.run.get("indexMs").asDouble()),sum(l,"mcpSucceeded"),l.stream().mapToDouble(x->x.run.get("mcp").asDouble()).sum(),l.stream().mapToDouble(x->x.run.get("shell").asDouble()).sum(),sum(l,"reads"),sum(l,"readsAfterGraph"),sum(l,"errors"),sum(l,"shellResponseTokens"),sum(l,"graphResponseTokens"));
        }
        var excerpts=rows.get("slices");
        double repeated=sum(excerpts,"rereadLines"),eligible=sum(excerpts,"graphLines");
        line("\nThe excerpt tool returned %,.0f distinct non-path lines of at least 20 characters summed across runs. Later shell output repeated %,.0f (%.1f%%) verbatim after trimming. This misses reformatted and numbered lines. It measures overlap, not token attribution.",eligible,repeated,100*repeated/eligible);
        line("\n## Proposed acceptance thresholds\n");
        line("| Mode | ≥30%% paired token savings | ≥40%% fresh input savings | ≥30%% call savings | No median paired slowdown | At least baseline accuracy |\n|---|---|---|---|---|---|");
        for(String arm:List.of("current","slices")){
            var l=rows.get(arm);
            line("| %s | %s | %s | %s | %s | %s |",arm,flag(paired(l,Trial::total)>=30),flag(paired(l,Trial::fresh)>=40),flag(paired(l,Trial::tools)>=30),flag(paired(l,Trial::time)>=0),flag(passes(l)>=passes(base)));
        }
        line("\n## Individual runs\n\n| Run | Total | Fresh input | Seconds | Agent calls | Smoke + acceptance | Audit | Diff |\n|---|---:|---:|---:|---:|---|---|---|");
        for(int i=0;i<6;i++)for(String arm:arms){
            var t=rows.get(arm).get(i);
            line("| [%s](%s.json) | %,.0f | %,.0f | %.2f | %.0f | %s | [Checks](checks/%s.json) | [Patch](patches/%s.patch) |",t.key,t.key,t.total(),t.fresh(),t.time(),t.tools(),t.pass()?"Pass":"Fail",t.key,t.key);
        }
        Files.writeString(Edits.out.resolve("REPORT.md"),buf);
        System.out.print(buf);
    }
    static double sum(List<Trial> list,String field){return list.stream().mapToDouble(x->x.value(field)).sum();}
}
