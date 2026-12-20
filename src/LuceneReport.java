import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

class LuceneReport {
    static String format(String pattern,Object... args){return String.format(Locale.ROOT,pattern,args);}
    static String savings(long previous,long now){return format("%.1f%%",100.0*(previous-now)/previous);}
    static void row(StringBuilder table,Object... values){
        table.append("|");
        for(Object value:values)table.append(" ").append(value).append(" |");
        table.append("\n");
    }
    static String num(long n){return format("%,d",n);}
    static String seconds(long ms){return format("%.2f",ms/1000.0);}
    public static void main(String[] args)throws Exception{
        var dir=Lucene.out;
        var result=new StringBuilder("""
            # Lucene cross-module benchmark

            | Mode | Total tokens | Savings vs search | Median | Range | Cached input | Uncached input | Output | Median seconds | Exact tasks | Correct / returned | Expected |
            |---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
            """);
        var details=new StringBuilder("""
            ## Sessions

            | Trial | Input | Cached | Output | Total | Outer calls | Shell | MCP | Text estimate | Seconds | Exact | Correct / returned |
            |---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
            """);
        var scores=new StringBuilder("""
            ## Exact matches per question

            | Mode | A · phrase | B · indexing | C · semantic search | D · facet term | E · span query |
            |---|---:|---:|---:|---:|---:|
            """);
        var total=new long[3][3];
        long[] sum=new long[3];
        var expected=Bench.JSON.readTree(dir.resolve("expected.json").toFile());
        int keySize=0;
        for(var key:expected)keySize+=key.size();
        for(int a=0;a<3;a++){
            var arm=Compare.arms.get(a);
            int[] exact=new int[5];
            long[] times=new long[3];
            int passed=0,correct=0,returned=0;
            long cached=0,fresh=0,outputs=0;
            for(int i=0;i<3;i++){
                String name=arm+(i+1);
                var r=Bench.JSON.readTree(dir.resolve(name+".json").toFile());
                Verify.check(r.path("model").asText().equals(Compare.model)&&r.path("round").asInt()==i+1&&r.path("arm").asText().equals(arm),name);
                var t=new CompareReport.Trial(r);
                Verify.check((a==0)==r.get("mcp").isEmpty(),name+" tool exposure");
                for(var m:r.get("mcp"))Verify.check(m.get("server").asText().equals("localgraph_lucene")&&(a==2)==m.get("tool").asText().equals(ModuleQueries.batch),name+" tool mismatch");
                int hits=0,items=0,ok=0;
                for(int j=0;j<5;j++){
                    String k="ABCDE".substring(j,j+1);
                    var wanted=new TreeSet<String>();expected.get(k).forEach(x->wanted.add(x.asText()));
                    var actual=new TreeSet<String>();r.at("/answer/"+k).forEach(x->actual.add(x.asText()));
                    if(actual.equals(wanted)&&actual.size()==r.at("/answer/"+k).size()){ok++;exact[j]++;}
                    actual.retainAll(wanted);
                    hits+=actual.size();items+=r.at("/answer/"+k).size();
                }
                Verify.check(hits==r.get("correct").asInt()&&items==r.get("attempted").asInt()&&ok==r.get("passed").asInt(),name);
                times[i]=r.get("agentMs").asLong();
                total[a][i]=t.total();sum[a]+=t.total();
                cached+=t.cached();fresh+=t.input()-t.cached();outputs+=t.output();
                correct+=hits;returned+=items;passed+=ok;
                row(details,"["+name+"]("+name+".json)",num(t.input()),num(t.cached()),num(t.output()),num(t.total()),
                    t.count("tool_call"),t.count("command_execution"),t.count("mcp_tool_call"),num(r.get("visibleEstimate").asInt()),seconds(times[i]),ok+"/5",hits+"/"+items);
            }
            Arrays.sort(times);
            long[] sorted=total[a].clone();Arrays.sort(sorted);
            row(result,arm,num(sum[a]),a==0?"—":savings(sum[0],sum[a]),num(sorted[1]),num(sorted[0])+"–"+num(sorted[2]),
                num(cached),num(fresh),num(outputs),seconds(times[1]),passed+"/15",correct+"/"+returned,3*keySize);
            row(scores,arm,exact[0]+"/3",exact[1]+"/3",exact[2]+"/3",exact[3]+"/3",exact[4]+"/3");
        }
        result.append("\n## Paired rounds\n\n| Round | Classic vs search | Batch vs search | Batch vs classic |\n|---|---:|---:|---:|\n");
        for(int i=0;i<3;i++)row(result,i+1,savings(total[0][i],total[1][i]),savings(total[0][i],total[2][i]),savings(total[1][i],total[2][i]));
        row(result,"Overall",savings(sum[0],sum[1]),savings(sum[0],sum[2]),savings(sum[1],sum[2]));
        result.append("\nPositive percentages mean fewer total tokens. Each session includes all five questions. Cached tokens are included in input, reasoning in output. Total is input plus output.\n\n")
            .append(scores).append("\n").append(details).append("\nOuter calls may wrap several commands or MCP operations. Text estimates use CL100K_BASE on visible shell output and MCP text only. Timings include CLI startup and exclude source preparation and indexing. See the [protocol](../../LUCENE.md), [prompt](prompt.txt), [javac answer key](expected.json) and [index statistics](index.json).\n");
        writeString(dir.resolve("REPORT.md"),result);
        System.out.print(result);
    }
}
