import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Stages exactly the pinned public Visits sources. No caller-supplied checkout. */
class ServiceTrials {
    static final Path home=Path.of("").toAbsolutePath(),jar=home.resolve("target/localgraph/localgraph.jar"),
        state=home.resolve("target/trials-state"),output=home.resolve("results/service");
    static final String java=Path.of(System.getProperty("java.home"),"bin","java").toString();
    static final String questions="Which endpoints call VisitRepository.findByPetIdIn?; Which endpoints call VisitRepository.findByPetId?; Which endpoints call Visit.setPetId?";
    static final String task=questions+" Return only a JSON array of three controller method declaration line numbers in question order. Read-only. Use local evidence, no installs, network or subagents.";
    static Path stage()throws Exception{
        var repo=home.resolve("target/clinic-public");
        var git=new ProcessBuilder("git","rev-parse","HEAD").directory(repo.toFile()).start();
        if(!git.inputReader().readLine().equals("68549f192d730d9967c6fcde58cdcbb1ffb07e8c")||git.waitFor()!=0)throw new Exception("Wrong revision");
        var root=Files.createTempDirectory(home.resolve("target"),"visits-trial");
        for(String path:Files.readAllLines(home.resolve("results/spring/clinic.files")))if(path.startsWith("spring-petclinic-visits-service/")){
            var dest=root.resolve(path.substring(path.indexOf('/')+1));
            Files.createDirectories(dest.getParent());
            if(new ProcessBuilder("git","show","HEAD:"+path).directory(repo.toFile()).redirectOutput(dest.toFile()).start().waitFor()!=0)throw new Exception(path);
        }
        var init=new ProcessBuilder(java,"-Dlocalgraph.state="+state,"-jar",jar.toString(),"init",root.toString(),"--libs",home.resolve("target/spring-deps").toString()).inheritIO().start();
        if(init.waitFor()!=0)throw new Exception("Service preparation");
        return root;
    }
    public static void main(String[] args)throws Exception{
        Path root=stage();
        for(int round=1;round<=2;round++)for(String arm:round==1?List.of("source","mcp","prefetch"):List.of("prefetch","mcp","source")){
            String key=arm+round;
            var log=home.resolve("target/service-"+key+".jsonl");
            var cmd=new ArrayList<>(List.of("codex","exec","--skip-git-repo-check","--json","--ephemeral","--ignore-user-config","--no-subagents","-s","read-only","-m","gpt-6.3-astra","-c","model_reasoning_effort=\"low\""));
            String prompt=task;
            long start=System.nanoTime();
            if(arm.equals("mcp")){
                cmd.addAll(List.of("-c","mcp_servers.localgraph_service={command='"+java+"',args=['-Dlocalgraph.state="+state+"','-jar','"+jar+"','mcp','"+root+"']}"));
                prompt="Use localgraph_service navigate first, batching all three questions in one call separated with semicolons. "+task;
            }
            if(arm.equals("prefetch")){
                var proc=new ProcessBuilder(java,"-Dlocalgraph.state="+state,"-jar",jar.toString(),"ask",root.toString(),questions).start();
                String context=new String(proc.getInputStream().readAllBytes());
                if(proc.waitFor()!=0)throw new Exception("lookup failed");
                prompt="Local graph evidence in question order, hop count and controller declaration location. Use directly if sufficient.\n"+context+"\n"+task;
            }
            cmd.add(prompt);
            var p=new ProcessBuilder(cmd).directory(root.toFile()).redirectOutput(log.toFile()).redirectError(home.resolve("target/service-"+key+".err").toFile()).start();
            p.getOutputStream().close();
            if(!p.waitFor(180,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout");}
            long ms=(System.nanoTime()-start)/1000000;
            if(p.exitValue()!=0)throw new Exception("failed "+key);
            var result=LocalGraph.json.createObjectNode().put("arm",arm).put("round",round).put("elapsedMs",ms);
            int mcp=0,shell=0;
            for(String line:Files.readAllLines(log)){
                var e=LocalGraph.json.readTree(line);
                if(e.path("type").asText().equals("turn.completed"))result.set("usage",e.get("usage"));
                if(!e.path("type").asText().equals("item.completed"))continue;
                var item=e.path("item");
                if(item.path("type").asText().equals("mcp_tool_call")&&item.path("error").isNull())mcp++;
                if(item.path("type").asText().equals("command_execution"))shell++;
                if(item.path("phase").asText().equals("final_answer"))result.put("answer",item.path("text").asText());
            }
            result.put("mcp",mcp).put("shell",shell).put("exact",result.path("answer").asText().replaceAll("\\s","").equals("[73,68,58]"));
            LocalGraph.json.writerWithDefaultPrettyPrinter().writeValue(output.resolve(key+".json").toFile(),result);
            System.out.println(result);
        }
    }
}
