import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

/** Load the pinned public scale corpus and check a body edit against a clean generation. */
class ServiceScale {
    static final String q="impact DefaultListableBeanFactory.determineDefaultCandidate 2";
    static double since(long start){return Math.round((System.nanoTime()-start)/1000d)/1000d;}
    static void check(boolean pass,Object message){if(!pass)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path home=Path.of("").toAbsolutePath(),base=home.resolve("target/spring-public");
        var root=createTempDirectory(home.resolve("target"),"service-scale");
        var cache=createTempDirectory(home.resolve("target"),"scale-cache");
        System.setProperty("localgraph.state",cache.toString());
        var ws=new Workspace(root);
        var files=readAllLines(Path.of("results/spring/spring.files"));
        Path edit=null;
        for(String name:files){
            var dest=root.resolve(name);
            createDirectories(dest.getParent());copy(base.resolve(name),dest);
            if(name.endsWith("/DefaultListableBeanFactory.java"))edit=dest;
        }
        List<String> cp;
        try(var jars=list(home.resolve("target/spring-deps"))){cp=jars.filter(p->p.toString().endsWith(".jar")).map(Path::toString).sorted().toList();}
        var stats=new TreeMap<String,Object>();
        long t=System.nanoTime();
        var result=ws.sync(new Workspace.Config(root.toString(),List.of("."),cp),false);
        stats.put("initialMs",since(t));stats.put("files",result.files());stats.put("methods",result.graph().nodes.size());
        check(result.files()==files.size(),result.files());
        String expected=result.graph().ask(q);
        System.out.println(stats);System.out.println(expected);
        for(int row:new int[]{562,1522,1537,1633,2020})check(expected.contains(".java:"+row),expected);
        var warm=new ArrayList<Double>();var lookup=new ArrayList<Double>();
        for(int i=0;i<7;i++){
            t=System.nanoTime();var graph=ws.sync(null,false).graph();check(graph.ask(q).equals(expected),i);warm.add(since(t));
            t=System.nanoTime();check(graph.ask(q).equals(expected),i);lookup.add(since(t));
        }
        stats.put("residentWithScanMs",warm);stats.put("lookupMs",lookup);
        var process=new ArrayList<Double>();
        for(int i=0;i<3;i++){
            t=System.nanoTime();
            var p=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-Dlocalgraph.state="+cache,"-jar","target/localgraph/localgraph.jar","ask",root.toString(),q).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            String output=new String(p.getInputStream().readAllBytes()).strip();
            check(p.waitFor()==0&&output.equals(expected),output);process.add(since(t));
        }
        stats.put("freshProcessMs",process);
        System.out.println(stats);
        var lines=readAllLines(edit);
        check(lines.get(1573).contains("determineDefaultCandidate"),lines.get(1573));
        lines.add(1573,"\t\t// incremental verification");
        write(edit,lines);
        t=System.nanoTime();
        var delta=ws.sync(null,false);
        stats.put("bodyEditMs",since(t));stats.put("compiledOnEdit",delta.compiled());
        check(delta.compiled()==1,delta.mode());
        String refs=delta.graph().ask("references DefaultListableBeanFactory.determineDefaultCandidate");
        check(refs.contains(":1575"),refs);
        System.out.println(stats);
        var full=ws.sync(null,true);
        check(full.graph().nodes.equals(delta.graph().nodes),"definition mismatch");
        check(full.graph().up.equals(delta.graph().up),"caller mismatch");
        check(full.graph().refs.equals(delta.graph().refs),"reference mismatch");
        stats.put("cleanRebuildMatches",true);
        LocalGraph.json.writerWithDefaultPrettyPrinter().writeValue(Path.of("results/service/scale.json").toFile(),stats);
        System.out.println("PASS "+stats);
        Workspace.discard(root);Workspace.discard(cache);
    }
}
