import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

class ResumeReport {
    static final List<String> first=List.of("search","classic","batch","directClassic","directBatch","directSnapshot","prefetch");
    static final List<String> next=List.of("fresh","freshBatch","resume","resumeBatch","memory","markdown","hybrid","prefetchFollow");
    static final StringBuilder report=new StringBuilder();
    static void line(String fmt,Object...args){report.append(String.format(Locale.US,fmt,args)).append("\n");}
    static JsonNode read(String id)throws Exception{
        return Bench.JSON.readTree(ResumeTrial.out.resolve(id+".json").toFile());
    }
    static class Stats {
        long total,uncached,output,ms;
        int n,exact,mcp;
        List<String> failed=new ArrayList<>();
        void add(String repo,String arm,int round)throws Exception{
            String prefix=repo+"-"+round+"-",id=prefix+arm;
            var r=read(id);
            Verify.check(r.path("repo").asText().equals(repo)&&r.path("arm").asText().equals(arm)&&r.path("round").asInt()==round,id);
            JsonNode prev=Bench.JSON.createObjectNode();
            if(arm.startsWith("resume")){
                Verify.check(r.path("sameThreadVerified").asBoolean(),id);
                prev=read(prefix+(arm.equals("resume")?"search":"batch")).get("usage");
            }
            var u=r.get("usage");
            long input=u.get("input_tokens").asLong()-prev.path("input_tokens").asLong();
            long cached=u.get("cached_input_tokens").asLong()-prev.path("cached_input_tokens").asLong();
            long out=u.get("output_tokens").asLong()-prev.path("output_tokens").asLong();
            Verify.check(input>=cached&&cached>=0&&out>0,id);
            n++;total+=input+out;uncached+=input-cached;output+=out;ms+=r.get("elapsedMs").asLong();
            if(r.at("/events/mcp_tool_call").asInt()>0)mcp++;
            var key=Bench.JSON.readTree(SpringEdit.expected.get(repo)).deepCopy();
            if(first.contains(arm))((com.fasterxml.jackson.databind.node.ObjectNode)key).remove("C");
            if(key.equals(r.get("answer")))exact++;else failed.add(id);
        }
    }
    public static void main(String[] args)throws Exception{
        line("# Spring navigation and resumption\n");
        line("Two rounds per project using %s at low reasoning effort. Each row shows arithmetic means per question. Total includes cached input once and output. Fresh input excludes cached tokens. Savings use the first row of each table as baseline. MCP counts sessions with an MCP call. Exact requires all requested arrays to match. See [protocol](../../SPRING.md) and [raw results](runs/).",Compare.model);
        var failed=new ArrayList<String>();
        for(String scope:List.of("Both projects","spring","clinic")){
            line("\n## %s",scope);
            var repos=scope.equals("Both projects")?SpringSources.sites:List.of(scope);
            for(var arms:List.of(first,next)){
                line("\n### %s\n",arms==first?"First question":"Follow-up with additional rename analysis");
                line("| Mode | Total tokens | Saved | Fresh input | Output | Seconds | MCP | Exact |");
                line("|---|---:|---:|---:|---:|---:|---:|---:|");
                double base=0;
                for(String arm:arms){
                    Stats s=new Stats();
                    for(String repo:repos)for(int i=1;i<=2;i++)s.add(repo,arm,i);
                    if(repos.size()==2)failed.addAll(s.failed);
                    double count=s.n;
                    if(base==0)base=s.total/count;
                    line("| %s | %,.0f | %+.1f%% | %,.0f | %,.0f | %.2f | %d/%d | %d/%d |",arm,s.total/count,100*(1-s.total/count/base),s.uncached/count,s.output/count,s.ms/count/1000,s.mcp,s.n,s.exact,s.n);
                }
            }
        }
        line("\n## Incorrect runs\n\n%s",failed.isEmpty()?"None.":String.join(", ",failed));
        line("\n## Combined cost of both questions\n\nMean of four paired sessions per strategy. Follow-up comparisons above exclude the first question.\n");
        line("| First + follow-up | Total tokens | Fresh input | Seconds |\n|---|---:|---:|---:|");
        for(String pair:List.of("search fresh","search resume","search memory","search markdown","batch resumeBatch","prefetch prefetchFollow")){
            Stats s=new Stats();
            for(String repo:SpringSources.sites)for(int i=1;i<=2;i++)for(String arm:pair.split(" "))s.add(repo,arm,i);
            line("| %s | %,.0f | %,.0f | %.2f |",pair.replace(" "," + "),s.total/4.,s.uncached/4.,s.ms/4000.);
        }
        line("\n## Local retrieval latency\n\nMedians in milliseconds across five runs. Miss starts a new JVM with an empty answer cache. Resume reloads the last request in a fresh process. Extend adds the third query. Same JVM repeats the three queries in an open process.\n");
        line("| Project | Backend | Miss | Restart | Resume | Extend | Same JVM |\n|---|---|---:|---:|---:|---:|---:|");
        for(String repo:SpringSources.sites)for(String suffix:List.of("","-offline")){
            var data=Bench.JSON.readTree(SpringSources.results.resolve(repo+suffix+"-timing.json").toFile());
            var row=new StringBuilder();
            for(String k:List.of("miss","restart","resume","extend","sameJVM")){
                double[] times=Bench.JSON.treeToValue(data.get(k),double[].class);
                Arrays.sort(times);row.append(times[times.length/2]).append(" | ");
            }
            line("| %s | %s | %s",repo,suffix.isEmpty()?"Neo4j + cache":"Snapshot",row.toString().strip());
        }
        Files.writeString(SpringSources.results.resolve("REPORT.md"),report);
        System.out.print(report);
    }
}
