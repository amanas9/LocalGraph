import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.Files.*;
import com.fasterxml.jackson.databind.JsonNode;

class LuceneTrials {
    static final String prompt="""
        Apache Lucene 10.1.0 cross-module navigation benchmark. Work only on the staged public Java sources under the current directory.
        Use localgraph_lucene MCP if available, otherwise conventional local source search (rg, git grep, targeted reads).
        No network, installs, other agents, edits, or custom analysis scripts. Batch independent lookups when possible.
        Use compile-time resolved Java calls across modules, including explicit constructor calls, overloads and methods of anonymous classes.
        Ignore external code, runtime dispatch, implicit calls, overrides as edges and method references. Count direct calls as one hop.
        For impact follow callers upstream. For trace follow callees downstream. Include every reachable declaration through the inclusive hop limit,
        once at its shortest distance. Apply the file prefix only to returned declarations, never to intermediate hops. ! means exclude.
        A impact QueryBuilder.analyzePhrase (core util), 5 hops, prefix queryparser/
        B impact DocumentsWriter.updateDocuments, 8 hops, prefix !core/
        C trace SearchFiles.addSemanticQuery, 6 hops, prefix core/src/java/org/apache/lucene/analysis/
        D trace DrillDownQuery.term, 5 hops, prefix core/src/java/org/apache/lucene/util/
        E trace SpanNearBuilder.getSpanQuery, 2 hops, prefix queries/
        Avoid redundant verification when results are complete. Return only a JSON object keyed A,B,C,D,E with arrays of strings
        "FileStem:line:depth", omitting directory and .java. Use the 1-based declaration name line, including for nested types. Order is irrelevant.
        """;
    static void score(String arm,int round,Path log,long ms)throws Exception{
        var json=Bench.JSON;
        var events=new TreeMap<String,Integer>();
        var usage=json.createObjectNode();
        var answer=json.createObjectNode();
        var tools=json.createArrayNode();
        int visible=0;
        for(String line:readAllLines(log)){
            var event=json.readTree(line);
            if(event.path("type").asText().equals("turn.completed"))
                event.get("usage").fields().forEachRemaining(e->usage.put(e.getKey(),usage.path(e.getKey()).asLong()+e.getValue().asLong()));
            if(!event.path("type").asText().equals("item.completed"))continue;
            var item=event.path("item");
            String type=item.path("type").asText();
            events.merge(type,1,Integer::sum);
            if(type.equals("command_execution"))visible+=Bench.ENC.countTokensOrdinary(item.path("aggregated_output").asText());
            if(type.equals("mcp_tool_call")){
                tools.add(item);
                for(var part:item.at("/result/content"))visible+=Bench.ENC.countTokensOrdinary(part.path("text").asText());
            }
            if(item.path("phase").asText().equals("final_answer")){
                var text=item.path("text").asText();
                try{var parsed=json.readTree(text.substring(text.indexOf('{'),text.lastIndexOf('}')+1));if(parsed!=null&&parsed.isObject())answer.setAll((com.fasterxml.jackson.databind.node.ObjectNode)parsed);}
                catch(Exception bad){System.out.println("Invalid answer format");}
            }
        }
        Verify.check(usage.has("input_tokens")&&usage.has("output_tokens"),log);
        var key=json.readTree(Lucene.out.resolve("expected.json").toFile());
        int passed=0,correct=0,attempted=0;
        var perTask=new TreeMap<String,Object>();
        for(String k:List.of("A","B","C","D","E")){
            var got=new ArrayList<String>();
            answer.path(k).forEach(v->got.add(v.asText()));
            Collections.sort(got);
            boolean exact=json.valueToTree(got).equals(key.get(k));
            if(exact)passed++;
            var wanted=new HashSet<String>();
            key.get(k).forEach(v->wanted.add(v.asText()));
            wanted.retainAll(got);
            correct+=wanted.size();
            attempted+=got.size();
            perTask.put(k,Map.of("exact",exact,"correct",wanted.size(),"returned",got.size(),"expected",key.get(k).size()));
        }
        var record=json.createObjectNode();
        record.put("arm",arm).put("round",round).put("model",Compare.model).put("agentMs",ms).put("passed",passed)
            .put("correct",correct).put("attempted",attempted).put("visibleEstimate",visible);
        record.set("usage",usage);record.set("answer",answer);record.set("events",json.valueToTree(events));record.set("mcp",tools);
        record.set("scores",json.valueToTree(perTask));
        json.writerWithDefaultPrettyPrinter().writeValue(Lucene.out.resolve(arm+round+".json").toFile(),record);
        System.out.println(arm+round+" "+usage+" "+events+" "+passed+"/5 "+correct+" correct of "+attempted+" returned");
    }
    static void run(String arm,int round)throws Exception{
        var dir=Lucene.prepare();
        Bench.run(dir,"git","init","-q");
        Bench.run(dir,"git","add",".");
        var cmd=new ArrayList<>(List.of("codex","exec","--json","--ephemeral","--ignore-user-config","--no-subagents","-s","read-only","-m",Compare.model,"-c","model_reasoning_effort=\"low\""));
        if(!arm.equals("baseline")){
            cmd.add("-c");
            cmd.add("mcp_servers.localgraph_lucene={command='"+GsonTrial.javaBin()+"',args=['-Dgraph.mode="+arm+"','-Dgraph.home="+Bench.ROOT+"','-Dgraph.scope="+Lucene.scope+"','-cp','"+Bench.ROOT+"/target/classes:"+Bench.ROOT+"/lib/*','Server']}");
        }
        cmd.add(prompt);
        var log=Path.of(dir+".events");
        System.out.println(arm+round+" "+log);
        long start=System.nanoTime();
        var p=new ProcessBuilder(cmd).directory(dir.toFile()).redirectOutput(log.toFile()).redirectError(Path.of(dir+".stderr").toFile()).start();
        p.getOutputStream().close();
        if(!p.waitFor(600,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout");}
        long elapsed=(System.nanoTime()-start)/1000000;
        writeString(Path.of(dir+".elapsed"),""+elapsed);
        Verify.check(p.exitValue()==0,log);
        score(arm,round,log,elapsed);
    }
    public static void main(String[] args)throws Exception{
        writeString(Lucene.out.resolve("prompt.txt"),prompt);
        for(int r=0;r<3;r++)for(int j=0;j<3;j++){
            String arm=Compare.arms.get((r+j)%3);
            if(args.length==0||List.of(args).contains(arm+(r+1)))run(arm,r+1);
        }
    }
}
