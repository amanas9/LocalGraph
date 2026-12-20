import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import static java.nio.file.Files.*;

class SpringSources {
    static final Path results=Path.of("results/spring"), deps=Path.of("target/spring-deps");
    static final List<String> sites=List.of("spring","clinic");
    static String rev(String repo){return switch(repo){
        case "spring" -> "502b31a7f2b9710571bf973249ccb90c413982d0";
        case "clinic" -> "68549f192d730d9967c6fcde58cdcbb1ffb07e8c";
        default -> throw new IllegalArgumentException(repo);
    };}
    static Path base(String repo){return Path.of("target",repo+"-public").toAbsolutePath();}
    static String scope(String repo){return "bench-"+repo+"@"+rev(repo);}
    static List<String> classpath()throws Exception{
        try(var files=list(deps)){return files.filter(f->f.toString().endsWith(".jar")).map(f->f.toAbsolutePath().toString()).sorted().toList();}
    }
    static List<String> sources(String repo)throws Exception{
        var root=base(repo);
        Verify.check(Runtime.version().feature()==21&&Bench.run(root,"git","rev-parse","HEAD").strip().equals(rev(repo))
            &&Bench.run(root,"git","status","--porcelain").isBlank(),"Expected unchanged public revision");
        return Bench.run(root,"git","ls-files","*/src/main/java/*.java").lines()
            .filter(f->repo.equals("spring")?f.matches("spring-(beans|context|expression|aop|core|tx|web|webflux)/.*"):
                f.matches("spring-petclinic-(api-gateway|customers-service|visits-service)/.*")&&!f.matches(".*(Application|MetricConfig|FallbackController).java"))
            .toList();
    }
    static List<String> selected(String repo)throws Exception{return readAllLines(results.resolve(repo+".files"));}
    static Path stage(String repo,boolean git)throws Exception{
        var root=base(repo);
        var work=createTempDirectory(Path.of("target"),repo+"-stage").toAbsolutePath();
        for(String name:selected(repo)){
            var dest=work.resolve(name);createDirectories(dest.getParent());copy(root.resolve(name),dest);
        }
        if(git){Bench.run(work,"git","init","-q");Bench.run(work,"git","add",".");}
        return work;
    }
    static void discover(String repo)throws Exception{
        var files=sources(repo);
        var compiler=ToolProvider.getSystemJavaCompiler();
        var errors=new DiagnosticCollector<JavaFileObject>();
        try(var fm=compiler.getStandardFileManager(errors,null,null)){
            var task=(com.sun.source.util.JavacTask)compiler.getTask(null,fm,errors,List.of("-proc:none","--release","21","-Xmaxerrs","5000","-cp",String.join(":",classpath())),null,
                fm.getJavaFileObjectsFromPaths(files.stream().map(base(repo)::resolve).toList()));
            task.parse();task.analyze();
            var bad=new TreeSet<String>();
            for(var d:errors.getDiagnostics())if(d.getKind()==Diagnostic.Kind.ERROR){
                if(d.getSource()==null)throw new Exception(d.toString());
                var f=base(repo).relativize(Path.of(d.getSource().toUri())).toString();
                if(bad.add(f))System.out.println(f+" "+d.getMessage(null).lines().findFirst().get());
            }
            var retained=files.stream().filter(f->!bad.contains(f)&&!f.contains("/aop/aspectj/")&&!f.endsWith("/QuickTargetSourceCreator.java")&&!f.endsWith("/BaseDefaultCodecs.java")).toList();
            System.out.println(repo+" kept "+retained.size()+" of "+files.size());
            write(results.resolve(repo+".files"),retained);
        }
    }
    public static void main(String[] args)throws Exception{
        createDirectories(results);
        for(var repo:List.of("clinic","spring")){
            if(args[0].equals("discover")){discover(repo);continue;}
            if(args.length>1&&!args[1].equals(repo))continue;
            sources(repo);
            var w=stage(repo,false);
            writeString(Path.of("target",repo+".path"),w.toString());
            writeString(w.resolve("scip-java.json"),Bench.JSON.writeValueAsString(Map.of("classpath",classpath(),"javaHome",System.getProperty("java.home"))));
            long start=System.nanoTime();
            String output=Bench.run(w,GsonTrial.javaBin(),"-Xmx3g","-jar",Bench.ROOT.resolve("lib/scip-java.jar").toString(),"index");
            System.out.println(output);
            Verify.check(!output.contains("error:"),"SCIP compilation failed");
            writeString(w.resolve("scip.ms"),""+((System.nanoTime()-start)/1000000));
        }
    }
}
