import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Map.of;

class LuceneIndex {
    final String scope;
    LuceneIndex(String scope){this.scope=scope;}
    void execute(String q,List<?> rows)throws Exception{
        Graph.tx(List.of(Graph.stmt(q,of("s",scope,"rows",rows))));
    }
    void chunks(String q,List<?> rows)throws Exception{
        for(int i=0;i<rows.size();i+=4000)execute(q,rows.subList(i,Math.min(rows.size(),i+4000)));
    }
    void load(List<Graph.Method> methods,List<Graph.Call> calls)throws Exception{
        for(var ix:List.of("id","name")){
            execute("CREATE INDEX lg21_JavaMethod_"+ix+"_lookup IF NOT EXISTS FOR (n:JavaMethod) ON (n.scope,n."+ix+")",List.of());
        }
        execute("CALL db.awaitIndexes(30)",List.of());
        execute("MATCH (n:LG21 {scope:$s}) DETACH DELETE n",List.of());
        execute("CREATE (:LG21:Repository {scope:$s,repo:split($s,'@')[0],revision:split($s,'@')[1]})",List.of());
        chunks("UNWIND $rows AS x CREATE (m:LG21:JavaMethod:CodeSymbol {scope:$s}) SET m += x",methods);
        chunks("""
            UNWIND $rows AS x
            MATCH (a:JavaMethod {scope:$s,id:x.src}),(b:JavaMethod {scope:$s,id:x.dst})
            CREATE (a)-[:LG_CALLS {line:x.line,dispatch:x.dispatch}]->(b)
            """,calls);
        var counts=Graph.tx(List.of(Graph.stmt("""
            MATCH (a:JavaMethod {scope:$s}) OPTIONAL MATCH (a)-[r:LG_CALLS]->(b)
            RETURN count(distinct a),count(r)
            """,of("s",scope)))).at("/0/row");
        Verify.check(counts.get(0).asInt()==methods.size()&&counts.get(1).asInt()==calls.size(),counts);
    }
    public static void main(String[] args)throws Exception{
        Path work=Path.of(args[0]);
        long start=System.nanoTime();
        var graph=new Graph(work);
        var methods=graph.methods.values().stream().sorted(Comparator.comparing(Graph.Method::id)).toList();
        var calls=graph.calls;
        System.out.println(methods.size()+" methods "+calls.size()+" calls");
        Verify.check(methods.stream().map(Graph.Method::id).distinct().count()==methods.size(),"duplicate symbol");
        var stats=new TreeMap<String,Object>();
        stats.put("scope",Lucene.scope);
        stats.put("scipMs",Long.parseLong(readString(work.resolve("build.ms"))));
        stats.put("joinMs",(System.nanoTime()-start)/1000000);
        stats.put("occurrences",graph.occurrences.size());
        stats.put("methods",methods.size());
        stats.put("calls",calls.size());
        var paths=new HashMap<String,String>();
        for(var m:methods)paths.put(m.id(),m.file().split("/src/")[0]);
        stats.put("crossModuleCalls",calls.stream().filter(c->!paths.get(c.src()).equals(paths.get(c.dst()))).count());
        stats.put("moduleMethods",paths.values().stream().collect(java.util.stream.Collectors.groupingBy(x->x,TreeMap::new,java.util.stream.Collectors.counting())));
        Graph.JSON.writeValue(work.resolve("methods.json").toFile(),methods);
        Graph.JSON.writeValue(work.resolve("calls.json").toFile(),calls);
        System.out.println(stats);
        if(args.length>1)return;
        start=System.nanoTime();
        new LuceneIndex(Lucene.scope).load(methods,calls);
        stats.put("importMs",(System.nanoTime()-start)/1000000);
        createDirectories(Lucene.out);
        Graph.JSON.writerWithDefaultPrettyPrinter().writeValue(Lucene.out.resolve("index.json").toFile(),stats);
        System.out.println(stats);
    }
}
