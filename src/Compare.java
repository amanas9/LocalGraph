import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.JsonNode;
import static java.nio.file.Files.*;

class Compare {
    static final Path out=Path.of("results/compare");
    static final String model="gpt-6.3-astra";
    static final String prompt=GsonTrial.prompt.substring(0,GsonTrial.prompt.indexOf("E Rename"))+"""
        E Identify all lines to rename JsonReader.skipQuotedValue to skipQuotedString, including its declaration and every call.
        The Java harness applies the rename at your lines, then compiles and tests it. Do not edit files yourself.
        Batch independent lookups when possible. Use transitive lookup for upstream callers if available.
        Avoid repeating successful searches. Inspect source if needed to resolve ambiguity.
        Return only one JSON object with keys A,B,C,D,E, each a sorted array of distinct 1-based line numbers.
        """;
    static final List<String> arms=List.of("baseline","classic","batch");
    static boolean rename(Path work,JsonNode locations)throws Exception{
        var file=work.resolve(GsonTrial.reader);
        var lines=readAllLines(file);
        if(!locations.isArray())return false;
        for(var value:locations){
            int i=value.asInt()-1;
            if(!value.isInt()||i<0||i>=lines.size()||!lines.get(i).contains("skipQuotedValue("))return false;
            lines.set(i,lines.get(i).replace("skipQuotedValue(","skipQuotedString("));
        }
        write(file,lines);
        return GsonScore.checkEdit(work);
    }
    static void score(Path work,String arm,int round,long elapsed,Path log)throws Exception{
        var json=Bench.JSON;
        var events=new TreeMap<String,Integer>();
        var tools=new ArrayList<JsonNode>();
        var usage=json.createObjectNode();
        JsonNode answer=json.createObjectNode();
        int visible=0;
        for(String line:readAllLines(log)){
            var event=json.readTree(line);
            if(event.path("type").asText().equals("turn.completed")){
                event.get("usage").fields().forEachRemaining(e->usage.put(e.getKey(),usage.path(e.getKey()).asLong()+e.getValue().asLong()));
            }
            if(!event.path("type").asText().equals("item.completed"))continue;
            var item=event.get("item");
            String type=item.get("type").asText();
            events.merge(type,1,Integer::sum);
            if(type.equals("command_execution"))visible+=Bench.ENC.countTokensOrdinary(item.path("aggregated_output").asText());
            if(type.equals("mcp_tool_call")){
                tools.add(item.deepCopy());
                for(var part:item.at("/result/content"))visible+=Bench.ENC.countTokensOrdinary(part.path("text").asText());
            }
            if(item.path("phase").asText().equals("final_answer")){
                try{answer=json.readTree(item.path("text").asText());}
                catch(com.fasterxml.jackson.core.JsonProcessingException ignored){answer=json.createObjectNode();}
            }
        }
        Verify.check(usage.has("input_tokens")&&usage.has("output_tokens"),log);
        var expected=json.readTree(BatchTest.lines);
        long start=System.nanoTime();
        boolean edit=rename(work,answer.path("E"));
        int passed=0;
        for(String k:List.of("A","B","C","D","E"))
            if(expected.get(k).equals(answer.path(k))&&(!k.equals("E")||edit))passed++;
        var record=json.createObjectNode();
        record.put("arm",arm).put("round",round).put("model",model).put("agentMs",elapsed)
            .put("editTestMs",(System.nanoTime()-start)/1000000).put("passed",passed)
            .put("renameAndSmoke",edit).put("visibleEstimate",visible);
        record.set("usage",usage);
        record.set("answer",answer);
        record.set("events",json.valueToTree(events));
        record.set("mcp",json.valueToTree(tools));
        var key=arm+round;
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve(key+".json").toFile(),record);
        System.out.println(key+" "+usage+" "+events+" "+passed+"/5");
    }
    static void run(String arm,int round)throws Exception{
        var dir=GsonTrial.prepare();
        var cmd=new ArrayList<>(List.of("codex","exec","--json","--ephemeral","--ignore-user-config","--no-subagents","-s","read-only","-m",model,"-c","model_reasoning_effort=\"low\""));
        if(!arm.equals("baseline")){
            cmd.add("-c");
            cmd.add("mcp_servers.localgraph_gson={command='"+GsonTrial.javaBin()+"',args=['-Dgraph.mode="+arm+"','-Dgraph.home="+Bench.ROOT+"','-Dgraph.scope="+GsonTrial.SCOPE+"','-cp','"+Bench.ROOT+"/target/classes:"+Bench.ROOT+"/lib/*','Server']}");
        }
        cmd.add(prompt);
        var log=Path.of(dir+".comparison");
        System.out.println(arm+round+" "+log);
        long start=System.nanoTime();
        var p=new ProcessBuilder(cmd).directory(dir.toFile()).redirectOutput(log.toFile()).redirectError(Path.of(dir+".stderr").toFile()).start();
        p.getOutputStream().close();
        if(!p.waitFor(240,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout");}
        long elapsed=(System.nanoTime()-start)/1000000;
        Verify.check(p.exitValue()==0,log);
        score(dir,arm,round,elapsed,log);
    }
    public static void main(String[] args)throws Exception{
        createDirectories(out);
        writeString(out.resolve("prompt.txt"),prompt);
        for(int r=0;r<3;r++)for(int j=0;j<3;j++){
            String arm=arms.get((r+j)%3);
            if(args.length==0||List.of(args).contains(arm+(r+1)))run(arm,r+1);
        }
    }
}
