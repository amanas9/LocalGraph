import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.file.Files.*;

class GsonTrial {
    static final String REV="2ce6a6106c22bf0cce2e39f68b0da2f117d6e66b";
    static final String SCOPE="google/gson@"+REV;
    static final Path root=Path.of("target/gson"), out=Path.of("results/gson");
    static final String reader="com/google/gson/stream/JsonReader.java";
    static final String prompt="""
        Benchmark on public Gson 2.10.1 production Java sources in the current directory.
        Use localgraph_gson MCP if available for navigation, otherwise Git grep or standard local search. Source reads are allowed in both cases.
        Work only in this directory. No downloads, network, additional agents or installs. Use only Java 21 for any code.
        Find the distinct direct caller declaration line numbers (first line of method signature, constructors included, overloads separately)
        for A JsonReader.checkLenient, B JsonWriter.writeDeferredName, C ReflectionHelper.makeAccessible.
        D Find all transitive upstream caller declaration lines of ReflectiveTypeAdapterFactory.getFieldNames including direct callers.
        E Rename JsonReader.skipQuotedValue to skipQuotedString including all calls, changing nothing else. The harness compiles and tests afterwards.
        Return only one JSON object with keys A,B,C,D and E. A-D are sorted arrays of line numbers, E is the number of changed lines.
        """;
    static Path prepare()throws Exception{
        Verify.check(Runtime.version().feature()==21,"Java 21");
        Verify.check(Bench.run(root,"git","rev-parse","HEAD").strip().equals(REV)&&Bench.run(root,"git","status","--porcelain").isEmpty(),"Gson checkout changed");
        var dir=createTempDirectory(Path.of("target"),"gson-run").toAbsolutePath();
        var src=root.resolve("gson/src/main/java");
        try(var tree=walk(src)){
            for(Path f:tree.filter(p->p.toString().endsWith(".java")&&!p.endsWith("module-info.java")).toList()){
                Path dest=dir.resolve(src.relativize(f));
                createDirectories(dest.getParent());
                copy(f,dest);
            }
        }
        String config="com/google/gson/internal/GsonBuildConfig.java";
        writeString(dir.resolve(config),readString(src.resolveSibling("java-templates").resolve(config)).replace("${project.version}","2.10.1"));
        Bench.run(dir,"git","init","-q");
        writeString(dir.resolve(".git/info/attributes"),"*.java diff=java\n");
        Bench.run(dir,"git","add","com");
        return dir;
    }
    static String javaBin(){return Path.of(System.getProperty("java.home"),"bin","java").toString();}
    static void trial(String arm,int trial)throws Exception{
        var work=prepare();
        String key=arm+trial;
        System.out.println(key+" "+work);
        var cmd=new ArrayList<>(List.of("codex","exec","--json","--ephemeral","--ignore-user-config","--no-subagents","-s","workspace-write","-m","gpt-6.3-astra","-c","model_reasoning_effort=\"low\""));
        if(arm.equals("graph")){
            cmd.add("-c");
            cmd.add("mcp_servers.localgraph_gson={command='"+javaBin()+"',args=['-Dgraph.mode=classic','-Dgraph.home="+Bench.ROOT+"','-Dgraph.scope="+SCOPE+"','-cp','"+Bench.ROOT+"/target/classes:"+Bench.ROOT+"/lib/*','Server']}");
        }
        cmd.add(prompt);
        long start=System.nanoTime();
        var p=new ProcessBuilder(cmd).directory(work.toFile()).redirectOutput(work.resolveSibling(work.getFileName()+".jsonl").toFile())
            .redirectError(work.resolveSibling(work.getFileName()+".err").toFile()).start();
        p.getOutputStream().close();
        if(!p.waitFor(240,TimeUnit.SECONDS)){p.destroyForcibly();throw new Exception("timeout");}
        long ms=(System.nanoTime()-start)/1000000;
        writeString(work.resolveSibling(work.getFileName()+".ms"),""+ms);
        System.out.println("exit "+p.exitValue()+" ms "+ms);
        Verify.check(p.exitValue()==0,"Codex failed");
        GsonScore.score(work,key);
    }
    public static void main(String[] args)throws Exception{
        createDirectories(out);
        writeString(out.resolve("prompt.txt"),prompt);
        for(int i=Integer.parseInt(args[1]);i<=Integer.parseInt(args[2]);i++)trial(args[0],i);
    }
}
