import java.nio.file.*;
import java.util.*;
class Verify {
    static void check(boolean value,Object detail){
        if(!value)throw new AssertionError(detail);
    }
    static Graph index(Path root)throws Exception{
        long start=System.nanoTime();
        System.out.print(Bench.run(root,Path.of(System.getProperty("java.home"),"bin","java").toString(),"-jar",
            Bench.ROOT.resolve("lib/scip-java.jar").toString(),"index"));
        long scip=System.nanoTime();
        Graph g=new Graph(root);
        System.out.println("SCIP ms "+(scip-start)/1000000+" javac join ms "+(System.nanoTime()-scip)/1000000);
        System.out.println(g.methods.size()+" methods "+g.occurrences.size()+" occurrences "+g.calls.size()+" calls");
        return g;
    }
    public static void main(String[] args)throws Exception{
        check(Runtime.version().feature()==21,"JDK 21 required");
        Path work=Files.createTempDirectory(Path.of("target"),"index");
        String files=Bench.run(Bench.ROOT,"git","ls-tree","--name-only",Bench.REV+":fixture");
        for(String f:files.lines().toList()) Files.writeString(work.resolve(f),Bench.run(Bench.ROOT,"git","show",Bench.REV+":fixture/"+f));
        Graph g=index(work);
        check(g.calls.size()==7&&g.methods.size()==10,g.calls);
        long start=System.nanoTime();
        g.write(Graph.SCOPE);
        System.out.println("Neo4j import ms "+(System.nanoTime()-start)/1000000);
        for(String pair:List.of("Api.submit Service.validate","Worker.retry Service.validate","Service.validate Store.save",
                "Store.save Audit.log","Batch.run Worker.retry","RefundApi.submit Refund.validate","Refund.validate Ledger.save")){
            String[] p=pair.split(" ");
            String result=Graph.query(Graph.SCOPE,"callees",p[0]);
            check(result.split(" ")[0].equals(p[1]),result);
        }
        check(Graph.query(Graph.SCOPE,"callers","Metrics.log").isEmpty(),"unused");
        Path extra=Files.createTempDirectory(Path.of("target"),"branch");
        Files.copy(Path.of("tests/Branch.java"),extra.resolve("Branch.java"));
        Files.copy(work.resolve("scip-java.json"),extra.resolve("scip-java.json"));
        for(int i=0;i<32;i++){
            String next=i==31?"value":"Stage"+(i+1)+".apply(value)";
            Files.writeString(extra.resolve("Stage"+i+".java"),"""
                package branch;
                final class Stage%d {
                    static String apply(String value) {
                        return %s;
                    }
                }
                """.formatted(i,next));
        }
        Graph b=index(extra);
        check(b.calls.stream().anyMatch(c->c.dispatch().equals("virtual")),"virtual");
        check(b.calls.stream().anyMatch(c->c.dst().contains("<init>")),"constructor");
        check(b.calls.stream().filter(c->c.src().contains("#route(")).map(Graph.Call::dst).distinct().count()==3,"overloads");
        String test="localgraph-tests@branch";
        b.write(test);
        check(Graph.query(test,"trace","Stage0.apply").lines().count()==8,"bounded trace");
        check(Graph.query(test,"callers","Stage31.apply").startsWith("Stage30.apply "),"chain");
        try{Graph.query(test,"callers","Branch.send");throw new AssertionError("ambiguous");}
        catch(IllegalArgumentException expected){}
        check(Graph.query(test,"search","Branch.send").lines().count()==2,"search");
        Path changed=Files.createTempDirectory(Path.of("target"),"changed");
        Files.copy(work.resolve("scip-java.json"),changed.resolve("scip-java.json"));
        Files.writeString(changed.resolve("Stage0.java"),"package branch; final class Stage0 { static String apply(String value){ return value; } }");
        index(changed).write(test);
        check(Graph.query(test,"callees","Stage0.apply").isEmpty(),"stale edge");
        check(Graph.query(test,"search","Stage1.apply").isEmpty(),"stale method");
        check(Graph.query(Graph.SCOPE,"callers","Service.validate").lines().count()==2,"scope");
        System.out.println("PASS graph checks");
    }
}
