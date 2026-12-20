import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.Files.*;

class Edits {
    static final Path home=Path.of("").toAbsolutePath(),cp=home.resolve("target/spring-deps"),jar=home.resolve("target/localgraph/localgraph.jar"),
        cache=home.resolve("target/edit-state"),out=home.resolve("results/edits"),local=home.resolve("target/edit-scored");
    static final String jvm=Path.of(System.getProperty("java.home"),"bin","java").toString();
    static final Map<String,String> tasks=Map.of(
        "type","Fix unknown pet type handling in PetResource. On both creation and update throw ResourceNotFoundException containing the missing type ID before changing any owner, pet or collection or saving anything. Preserve valid behavior and existing missing owner/pet error precedence. Share type resolution.",
        "chip","Add optional String microchip to PetRequest, Pet and PetDetails. Persist via @Column(name=\"microchip\") with getMicrochip/setMicrochip. Propagate on create, update and detail reads. Strip surrounding whitespace and map blank or null to null on writes. Preserve the existing 3-argument PetRequest constructor. No schema migration.",
        "name","Introduce Owner.getDisplayName() to join stripped nonblank first and last names with one space. Handle null parts and return empty string when both are absent. Use it for PetDetails.owner and replace ownerFirstname and ownerLastname in Pet.toString with one owner entry. Pet.toString and PetDetails must handle missing owners with an empty owner string. Preserve existing names and all other output fields.");
    static final String instructions="""
        Work only in this isolated Java 21 Spring service. If localgraph_service MCP is available use navigate once first for related classes, then use shell as needed. No downloads, network, subagents or changes outside this directory.
        Use Java 21 exclusively. Edit production Java files only with apply_patch or shell redirection. No Python, Perl, Ruby, JavaScript, or scripts for editing. Run make test (Java 21 compile and smoke test). Do not change tests or build files. Finish with a brief summary and test result.
        """;
    static void run(Path cwd,String... args)throws Exception{
        var p=new ProcessBuilder(args).directory(cwd.toFile()).redirectErrorStream(true).start();
        String s=new String(p.getInputStream().readAllBytes());
        if(p.waitFor()!=0)throw new Exception(s);
    }
    static Path stage()throws Exception{
        Path repo=home.resolve("target/clinic-public");
        Path root=createTempDirectory(local,"customers");
        for(String path:readAllLines(home.resolve("results/spring/clinic.files")))if(path.startsWith("spring-petclinic-customers-service/")){
            var dest=root.resolve(path.substring(path.indexOf('/')+1));createDirectories(dest.getParent());
            if(new ProcessBuilder("git","show","68549f192d730d9967c6fcde58cdcbb1ffb07e8c:"+path).directory(repo.toFile()).redirectOutput(dest.toFile()).start().waitFor()!=0)throw new Exception(path);
        }
        copy(home.resolve("tests/edits/Smoke.java"),root.resolve("Smoke.java"));
        writeString(root.resolve("Makefile"),"""
            .PHONY: test
            test:
            \t@mkdir -p build
            \t@javac -proc:none --release 21 -cp 'DEPS/*' -d build $$(find src -name '*.java') Smoke.java
            \t@java -ea -cp 'build:DEPS/*' org.springframework.samples.petclinic.customers.web.Smoke
            """.replace("DEPS",cp.toString()));
        writeString(root.resolve(".gitignore"),"/build/\n");
        run(root,"git","init","-q");run(root,"git","add",".");
        run(root,"git","-c","user.name=Public Benchmark","-c","user.email=bench@example.invalid","-c","commit.gpgsign=false","commit","-qm","Pinned public Java fixture");
        run(root,"make","test");
        return root;
    }
    static void trial(String task,String arm,int round)throws Exception{
        String key=task+"-"+round+"-"+arm;
        if(exists(out.resolve(key+".json")))return;
        var root=stage();
        writeString(local.resolve(key+".path"),root.toString());
        var cmd=new ArrayList<>(List.of("codex","exec","--json","--ephemeral","--ignore-user-config","--no-subagents","-s","workspace-write","-m","gpt-6.3-astra","-c","model_reasoning_effort=\"low\""));
        long index=0;
        if(!arm.equals("source")){
            long t=System.nanoTime();
            run(root,jvm,"-Dlocalgraph.state="+cache,"-jar",jar.toString(),"init",root.toString(),"--libs",cp.toString());
            index=(System.nanoTime()-t)/1000000;
            String launcher=arm.equals("current")?"'-jar','"+jar+"','mcp'":"'-cp','"+jar+":"+jar.getParent()+"/lib/*:"+home+"/target/edit-classes','EditServer'";
            cmd.addAll(List.of("-c","mcp_servers.localgraph_service={command='"+jvm+"',args=['-Dlocalgraph.state="+cache+"',"+launcher+",'"+root+"']}"));
        }
        cmd.add(instructions+tasks.get(task));
        System.out.println("START "+key);
        Path log=local.resolve(key+".jsonl");
        long start=System.nanoTime();
        var p=new ProcessBuilder(cmd).directory(root.toFile()).redirectOutput(log.toFile()).redirectError(local.resolve(key+".err").toFile()).start();
        p.getOutputStream().close();
        if(!p.waitFor(240,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout "+key);}
        long elapsed=(System.nanoTime()-start)/1000000;
        var r=LocalGraph.json.createObjectNode().put("task",task).put("arm",arm).put("round",round).put("elapsedMs",elapsed).put("indexMs",index).put("exit",p.exitValue());
        int shell=0,mcp=0,error=0,tests=0,reads=0,chars=0,graphChars=0,tools=0,writes=0;
        for(String line:readAllLines(log)){
            var e=LocalGraph.json.readTree(line);
            if(e.path("type").asText().equals("turn.completed"))r.set("usage",e.get("usage"));
            if(!e.path("type").asText().equals("item.completed"))continue;
            var item=e.get("item");
            switch(item.path("type").asText()){
                case "tool_call" -> tools++;
                case "file_change" -> writes++;
                case "command_execution" -> {
                    shell++;
                    String output=item.path("aggregated_output").asText();
                    chars+=output.length();
                    if(item.path("exit_code").asInt()!=0)error++;
                    if(output.contains("PASS smoke")&&item.path("command").asText().contains("make test"))tests++;
                    if(item.path("command").asText().matches("(?s).*\\b(cat|rg|sed|head|tail|grep|awk|nl)\\b.*"))reads++;
                }
                case "mcp_tool_call" -> {
                    mcp++;
                    if(!item.path("error").isNull())error++;
                    graphChars+=item.at("/result/content/0/text").asText().length();
                }
            }
        }
        r.put("shell",shell).put("mcp",mcp).put("tools",tools).put("fileChanges",writes).put("errors",error).put("passedSmoke",tests).put("reads",reads).put("shellChars",chars).put("graphChars",graphChars);
        System.out.println(r);
        if(!r.has("usage"))throw new Exception("missing usage "+key);
        LocalGraph.json.writerWithDefaultPrettyPrinter().writeValue(out.resolve(key+".json").toFile(),r);
    }
    public static void main(String[] args)throws Exception{
        createDirectories(out);createDirectories(local);
        if(args.length>0){System.out.println(stage());return;}
        var arms=List.of("source","current","slices");
        var tasks=List.of("type","chip","name");
        for(int round=1;round<=2;round++)for(String task:round==1?tasks:tasks.reversed()){
            var order=new ArrayList<>(arms);
            Collections.rotate(order,-tasks.indexOf(task));
            for(String arm:round==1?order:order.reversed())trial(task,arm,round);
        }
    }
}
