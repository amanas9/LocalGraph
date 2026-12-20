import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.Files.*;
import com.fasterxml.jackson.databind.JsonNode;

class ResumeTrial {
    static final Path out=SpringSources.results.resolve("runs");
    static String question(String r,boolean follow){
        String task=r.equals("spring")?"""
            In DefaultListableBeanFactory.java, analyze dependency resolution. A: give all caller declaration lines upstream of
            DefaultListableBeanFactory.determineDefaultCandidate within two calls. Include direct and indirect callers.
            B: give all caller declaration lines upstream of DefaultListableBeanFactory.findAutowireCandidates within two calls.
            Only include declarations in that file. Resolve overloads. Use explicit compile-time calls.
            """:"""
            Analyze PetClinic owner details across services. Follow explicit Java calls including lambdas and infer GET links
            from client URLs to matching controller routes, counting each HTTP link as one hop.
            A: all upstream caller declaration lines of VisitRepository.findByPetIdIn through three hops.
            B: all upstream caller declaration lines of OwnerResource.findOwner through two hops. Include every intermediate caller.
            """;
        return """
            Read-only public Java benchmark. Use localgraph_bench when available or targeted source searches.
            Use saved context if supplied. Batch independent lookups. No network, changes, installs, scripts or other agents.
            """+task+(follow?r.equals("spring")?
            "C: for renaming determineDefaultCandidate in the same file, give every affected source line, including its definition and calls.\n":
            "C: for renaming VisitsServiceClient.joinIds give every affected source line including definition and calls.\n":"")+
            "Return ONLY a JSON object keyed "+(follow?"A,B,C":"A,B")+" with sorted arrays of distinct 1-based integers. Declaration line means the method name line.\n";
    }
    static void run(String repo,String arm,int round)throws Exception{
        String key=repo+"-"+round+"-",id=key+arm;
        boolean follow=!List.of("search","classic","batch","directClassic","directBatch","directSnapshot","prefetch").contains(arm);
        String origin=arm.equals("resumeBatch")?"batch":"search";
        Path seed=Path.of("target",key+origin+".state");
        boolean resume=arm.startsWith("resume");
        String[] previous=follow?readString(seed).split("\n"):null;
        Path work=follow?Path.of(previous[0]):SpringSources.stage(repo,true);
        String prompt=question(repo,follow);
        long prepare=System.nanoTime();
        if(arm.startsWith("prefetch")){
            prompt=SpringContext.evidence(repo,SpringTiming.queries.get(repo).subList(0,follow?3:2))+prompt;
        }
        long graphMs=(System.nanoTime()-prepare)/1000000;
        String mode=arm.equals("classic")?"classic":Set.of("batch","freshBatch","resumeBatch","hybrid").contains(arm)?"batch":"off";
        if(arm.startsWith("direct")){
            mode=arm.equals("directClassic")?"classic":arm.equals("directSnapshot")?"snapshot":"batch";
            prompt="Required: use the localgraph_bench MCP "+(mode.equals("classic")?"impact tools":"lookup tool")+
                " for this task. Discover the MCP tools before doing anything else. Only use shell search if MCP fails.\n"+prompt;
        }
        String note=follow?"# Handoff at "+SpringSources.rev(repo)+"\nPrevious verified scope: same checkout and questions A and B. Prior session output (check if uncertain):\n"+previous[2]+"\n":"";
        if(arm.equals("memory")||arm.equals("hybrid"))prompt=note+prompt;
        if(arm.equals("markdown")){
            work=SpringSources.stage(repo,true);
            writeString(work.resolve("HANDOFF.md"),note);
            prompt="Read the prior session note in HANDOFF.md first.\n"+prompt;
        }
        var cmd=new ArrayList<>(List.of("codex","exec","--ignore-user-config","--no-subagents","-s","read-only","-m",Compare.model,"-c","model_reasoning_effort=\"low\"","--json"));
        if(!mode.equals("off")){
            cmd.add("-c");
            cmd.add("mcp_servers.localgraph_bench={command='"+GsonTrial.javaBin()+"',args=['-Dgraph.mode="+mode+"','-Dgraph.home="+Bench.ROOT+"','-Dgraph.scope="+SpringSources.scope(repo)+"','-cp','"+Bench.ROOT+"/target/classes:"+Bench.ROOT+"/lib/*','Server']}");
        }
        if(resume){cmd.remove("--no-subagents");cmd.addAll(List.of("resume",previous[1]));}
        else if(follow||arm.equals("classic")||arm.startsWith("direct")||arm.equals("prefetch"))cmd.add("--ephemeral");
        cmd.add(prompt);
        Path log=Path.of("target",id+".jsonl");
        System.out.println(id+" "+mode+" "+work);
        long t=System.nanoTime();
        var p=new ProcessBuilder(cmd).directory(work.toFile()).redirectOutput(log.toFile()).redirectError(Path.of("target",id+".err").toFile()).start();
        p.getOutputStream().close();
        if(!p.waitFor(300,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout");}
        long ms=(System.nanoTime()-t)/1000000;
        Verify.check(p.exitValue()==0,log);
        var json=Bench.JSON;
        var record=json.createObjectNode();
        var calls=new TreeMap<String,Integer>();
        String thread="",finalText="";
        for(var line:readAllLines(log)){
            var e=json.readTree(line);
            switch(e.path("type").asText()){
                case "thread.started" -> thread=e.path("thread_id").asText();
                case "turn.completed" -> record.set("usage",e.get("usage"));
                case "item.completed" -> {
                    var item=e.get("item");
                    calls.merge(item.path("type").asText(),1,Integer::sum);
                    if(item.path("phase").asText().equals("final_answer"))finalText=item.path("text").asText();
                }
            }
        }
        Verify.check(!thread.isBlank()&&record.has("usage"),log);
        if(resume)Verify.check(thread.equals(previous[1]),"wrong thread");
        var answer=json.readTree(finalText.substring(finalText.indexOf('{'),finalText.lastIndexOf('}')+1));
        if(!follow)writeString(Path.of("target",id+".state"),work+"\n"+thread+"\n"+answer+"\n");
        record.put("graphMs",graphMs).put("repo",repo).put("arm",arm).put("round",round).put("elapsedMs",ms+graphMs).put("resumed",resume).put("sameThreadVerified",resume&&thread.equals(previous[1]));
        record.set("events",json.valueToTree(calls));record.set("answer",answer);
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve(id+".json").toFile(),record);
        System.out.println(record);
    }
    public static void main(String[] args)throws Exception{
        createDirectories(out);
        for(var repo:SpringSources.sites){
            SpringSources.sources(repo);
            writeString(SpringSources.results.resolve(repo+"-first.txt"),question(repo,false));
            writeString(SpringSources.results.resolve(repo+"-follow.txt"),question(repo,true));
        }
        for(String arg:args){
            var parts=arg.split("-");
            run(parts[0],parts[2],Integer.parseInt(parts[1]));
        }
    }
}
