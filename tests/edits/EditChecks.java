import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.EncodingType;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import static java.nio.file.Files.*;

class EditChecks {
    static final Path out=Edits.out,local=Edits.local,patches=out.resolve("patches"),checks=out.resolve("checks");
    static final String pkg="org.springframework.samples.petclinic.customers.web.";
    static final com.knuddels.jtokkit.api.Encoding tokens=Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);
    static final Pattern interpreter=Pattern.compile("(?i)\\b(python[23]?|perl|ruby|node|jshell|deno)\\b");
    static void check(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}
    static String git(Path cwd,String... args)throws Exception{
        var cmd=new ArrayList<>(List.of("git"));cmd.addAll(List.of(args));
        var p=new ProcessBuilder(cmd).directory(cwd.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String s=new String(p.getInputStream().readAllBytes());
        check(p.waitFor()==0,"git "+args[0]);return s;
    }
    static void audit(String key,ObjectNode r)throws Exception{
        Path run=Path.of(readString(local.resolve(key+".path")));
        check(run.startsWith(local)&&run.toRealPath().equals(run),"wrong checkout");
        String changed=git(run,"diff","--name-only","HEAD");
        var untracked=git(run,"ls-files","--others","--exclude-standard");
        boolean scoped=!changed.isBlank()&&changed.lines().allMatch(x->x.startsWith("src/main/java/")&&x.endsWith(".java"))&&untracked.isBlank();
        String patch;
        int context=2;
        do{
            patch=git(run,"-c","diff.suppressBlankEmpty=true","diff","--no-ext-diff","--no-color","-U"+context++,"HEAD","--","src");
        }while(patch.endsWith("\n\n")&&context<8);
        check(!patch.contains(Edits.home.toString()),"unexpected absolute path");
        writeString(patches.resolve(key+".patch"),patch);
        r.put("scoped",scoped).put("changedFiles",changed.lines().count()).put("tree",git(run,"rev-parse","HEAD^{tree}").strip())
            .put("sources",git(run,"rev-parse","HEAD:src").strip());
        int shell=0,graph=0,after=0,errors=0,read=0,writes=0,mcp=0,smoke=0,requests=0;
        var evidence=new HashSet<String>();
        var repeated=new HashSet<String>();
        boolean other=false;
        for(String line:readAllLines(local.resolve(key+".jsonl"))){
            var e=LocalGraph.json.readTree(line);
            if(!e.path("type").asText().equals("item.completed"))continue;
            var item=e.get("item");
            switch(item.path("type").asText()){
                case "command_execution" -> {
                    String cmd=item.path("command").asText(),response=item.path("aggregated_output").asText();
                    int n=tokens.countTokensOrdinary(response);shell+=n;
                    response.lines().map(String::strip).filter(evidence::contains).forEach(repeated::add);
                    if(interpreter.matcher(cmd).find())other=true;
                    if(item.path("exit_code").asInt()!=0)errors++;
                    if(cmd.contains("make test")&&item.path("exit_code").asInt()==0&&response.contains("PASS smoke"))smoke++;
                    if(cmd.matches("(?s).*\\b(cat|rg|sed|head|tail|grep|awk|nl|find|ls)\\b.*")){
                        read++;
                        if(mcp>0)after++;
                    }
                }
                case "mcp_tool_call" -> {
                    if(item.path("error").isNull())mcp++;else errors++;
                    graph+=tokens.countTokensOrdinary(item.at("/result/content/0/text").asText());
                    item.at("/result/content/0/text").asText().lines().map(String::strip)
                        .filter(x->x.length()>=20&&!x.startsWith("src/")).forEach(evidence::add);
                    requests+=tokens.countTokensOrdinary(item.path("arguments").toString());
                }
                case "file_change" -> {writes++;if(!item.path("status").asText().equals("completed"))errors++;}
            }
        }
        r.put("graphLines",evidence.size()).put("rereadLines",repeated.size())
            .put("shellResponseTokens",shell).put("graphResponseTokens",graph).put("graphRequestTokens",requests)
            .put("reads",read).put("readsAfterGraph",after).put("mcpSucceeded",mcp).put("smoke",smoke).put("patchEvents",writes)
            .put("interpreterMention",other).put("errors",errors);
    }
    static int execute(Path root,String...cmd)throws Exception{
        var proc=new ProcessBuilder(cmd).directory(root.toFile()).redirectErrorStream(true).redirectOutput(root.resolve("check.log").toFile()).start();
        if(!proc.waitFor(20,TimeUnit.SECONDS)){proc.destroyForcibly();return -1;}
        return proc.exitValue();
    }
    static void compile(Path run)throws Exception{
        var cmd=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","javac").toString(),"--release","21","-proc:none","-cp",Edits.cp+"/*","-d",createDirectories(run.resolve("compiled")).toString(),Edits.home.resolve("tests/edits/Acceptance.java").toString(),Edits.home.resolve("tests/edits/Smoke.java").toString()));
        try(var paths=walk(run.resolve("src"))){paths.filter(p->p.toString().endsWith(".java")).forEach(p->cmd.add(p.toString()));}
        if(execute(run,cmd.toArray(String[]::new))!=0)throw new IllegalStateException("javac failed "+run.getFileName());
    }
    static boolean test(Path run,String task)throws Exception{
        String cp=run.resolve("compiled")+":"+Edits.cp+"/*";
        int status=execute(run,Edits.jvm,"-ea","-cp",cp,pkg+"Acceptance",task);
        return status==0&&readString(run.resolve("check.log")).contains("PASS "+task);
    }
    static boolean replay(String key,Path base,ObjectNode r)throws Exception{
        Path root=createTempDirectory(local,"verify");
        try(var paths=walk(base.resolve("src"))){
            for(var f:paths.filter(Files::isRegularFile).toList()){
                var dest=root.resolve(base.relativize(f));createDirectories(dest.getParent());copy(f,dest);
            }
        }
        var patch=patches.resolve(key+".patch");
        if(size(patch)==0)return false;
        git(root,"init","-q");
        git(root,"apply","-C2",patch.toString());
        try{compile(root);}catch(IllegalStateException failed){r.put("failure","compile");return false;}
        String cp=root.resolve("compiled")+":"+Edits.cp+"/*";
        if(execute(root,Edits.jvm,"-ea","-cp",cp,pkg+"Smoke")!=0){r.put("failure","smoke");return false;}
        if(test(root,key.split("-")[0]))return true;
        String reason=readString(root.resolve("check.log")).lines().filter(x->x.contains("Exception in thread")).findFirst().orElse("test failed");
        r.put("failure",reason);return false;
    }
    public static void main(String[] args)throws Exception{
        createDirectories(checks);createDirectories(patches);createDirectories(local);
        boolean replayOnly=List.of(args).contains("replay");
        Path base=Edits.stage();compile(base);
        for(String task:Edits.tasks.keySet())check(!test(base,task),"negative control passed "+task);
        System.out.println("PASS three negative controls");
        String tree=git(base,"rev-parse","HEAD^{tree}").strip();
        String sourceTree=git(base,"rev-parse","HEAD:src").strip();
        try(var paths=list(out)){
            for(var f:paths.filter(x->x.getFileName().toString().matches("(name|type|chip)-[12]-(source|current|slices).json")).sorted().toList()){
                String key=f.getFileName().toString().replace(".json","");
                var record=checks.resolve(key+".json");
                if(args.length==0&&isRegularFile(record)&&getLastModifiedTime(record).compareTo(getLastModifiedTime(f))>0)continue;
                var r=replayOnly?(ObjectNode)LocalGraph.json.readTree(record.toFile()):LocalGraph.json.createObjectNode();
                if(!replayOnly)audit(key,r);
                check(r.get("sources").asText().equals(sourceTree),"source tree changed");
                if(!replayOnly)check(r.get("tree").asText().equals(tree),"start tree changed");
                boolean pass=replay(key,base,r);
                System.out.println(key+" "+pass+" "+r.path("failure").asText()+" other="+r.get("interpreterMention"));
                if(replayOnly)check(pass==r.get("acceptance").asBoolean(),"verification changed "+key);
                else{r.put("acceptance",pass);LocalGraph.json.writerWithDefaultPrettyPrinter().writeValue(record.toFile(),r);}
            }
        }
    }
}
