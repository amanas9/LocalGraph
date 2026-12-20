import java.nio.file.*;
import java.util.*;
import static java.util.Map.of;

class SnapshotExport {
    static void export(String repo)throws Exception{
        long started=System.nanoTime();
        String scope=SpringSources.scope(repo);
        var p=of("s",scope);
        var data=Graph.results(List.of(
            Graph.stmt("MATCH (m:JavaMethod {scope:$s}) RETURN elementId(m),m.name,m.file,m.line",p),
            Graph.stmt("MATCH (m:JavaMethod {scope:$s})-[:LG_CALLS|LG_HTTP]->(n:JavaMethod {scope:$s}) RETURN DISTINCT elementId(m),elementId(n)",p),
            Graph.stmt("MATCH (r:Occurrence {scope:$s})-[:DENOTES]->(m:JavaMethod {scope:$s}) RETURN elementId(m),r.file,r.line+1",p)));
        var ids=new HashMap<String,SpringSnapshot.Node>();
        for(var item:data.get(0).get("data")){
            var row=item.get("row");
            ids.put(row.get(0).asText(),new SpringSnapshot.Node(row.get(1).asText(),row.get(2).asText(),row.get(3).asInt(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>()));
        }
        var nodes=new ArrayList<>(ids.values());
        var order=Comparator.comparing(SpringSnapshot.Node::name).thenComparing(SpringSnapshot.Node::file).thenComparingInt(SpringSnapshot.Node::line);
        nodes.sort(order);
        var index=new IdentityHashMap<SpringSnapshot.Node,Integer>();
        for(int i=0;i<nodes.size();i++)index.put(nodes.get(i),i);
        for(var item:data.get(1).get("data")){
            var row=item.get("row");
            var src=ids.get(row.get(0).asText());var dst=ids.get(row.get(1).asText());
            src.down().add(index.get(dst));dst.up().add(index.get(src));
        }
        int count=nodes.size();
        for(var item:data.get(2).get("data")){
            var row=item.get("row");
            ids.get(row.get(0).asText()).refs().add(nodes.size());
            nodes.add(new SpringSnapshot.Node("\uffff",row.get(1).asText(),row.get(2).asInt(),List.of(),List.of(),List.of()));
        }
        var expected=Bench.JSON.readTree(SpringSources.results.resolve(repo+"-index.json").toFile());
        Verify.check(count==expected.get("methods").asInt()&&nodes.size()-count==expected.get("refs").asInt(),count);
        SpringSnapshot.write(scope,nodes);
        var stats=of("bytes",Files.size(SpringSnapshot.location(scope)),"exportMs",SpringTiming.time(started),"methods",count,"references",nodes.size()-count);
        System.out.println(repo+" "+stats);
        Bench.JSON.writeValue(SpringSources.results.resolve(repo+"-snapshot.json").toFile(),stats);
    }
    public static void main(String[] args)throws Exception{
        for(String repo:SpringSources.sites)export(repo);
    }
}
