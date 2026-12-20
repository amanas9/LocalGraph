import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

class Lucene {
    static final String rev="884954006de769dc43b811267230d625886e6515", scope="apache/lucene@"+rev;
    static final Path checkout=Path.of("target/lucene"),out=Path.of("results/lucene");
    static final List<String> modules=List.of("core","analysis/common","queries","facet","sandbox","queryparser","demo");
    static Path prepare()throws Exception{
        Verify.check(Runtime.version().feature()==21,"Java 21");
        Verify.check(Bench.run(checkout,"git","rev-parse","HEAD").strip().equals(rev)&&Bench.run(checkout,"git","status","--porcelain").isBlank(),"Lucene checkout changed");
        Path root=createTempDirectory(Path.of("target"),"lucene-run").toAbsolutePath();
        Path src=checkout.resolve("lucene");
        for(String module:modules){
            try(var tree=walk(src.resolve(module+"/src/java"))){
                for(var f:tree.filter(p->p.toString().endsWith(".java")&&!p.endsWith("module-info.java")).toList()){
                    if(f.toString().contains("/demo/facet/"))continue;
                    var dest=root.resolve(src.relativize(f));
                    createDirectories(dest.getParent());
                    copy(f,dest);
                }
            }
        }
        return root;
    }
    public static void main(String[] args)throws Exception{
        Path dir=prepare();
        System.out.println(dir);
        writeString(dir.resolve("scip-java.json"),"{\"projects\":[]}");
        long t=System.nanoTime();
        System.out.println(Bench.run(dir,GsonTrial.javaBin(),"-Xmx3g","-jar",Bench.ROOT.resolve("lib/scip-java.jar").toString(),"index"));
        writeString(dir.resolve("build.ms"),""+((System.nanoTime()-t)/1000000));
        writeString(Path.of("target/lucene-source.path"),dir.toString());
    }
}
