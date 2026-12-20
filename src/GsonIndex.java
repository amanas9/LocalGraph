import java.nio.file.*;
import java.util.*;
class GsonIndex {
    static final String[] tools={"callers","callers","callers","impact","references"};
    static final String[] names={"JsonReader.checkLenient","JsonWriter.writeDeferredName","ReflectionHelper.makeAccessible",
        "ReflectiveTypeAdapterFactory.getFieldNames","JsonReader.skipQuotedValue"};
    static final String expected="{\"A\":[470,756,1053,1136,1374],\"B\":[290,310,413,434,449,468,481,502,521,536,565],\"C\":[228,452],\"D\":[104,228],\"E\":5}";
    public static void main(String[] args)throws Exception{
        var work=GsonTrial.prepare();
        Files.writeString(work.resolve("scip-java.json"),"{\"projects\":[]}");
        long t=System.nanoTime();
        var graph=Verify.index(work);
        long t1=System.nanoTime();
        for(String key:List.of("CodeSymbol(scope,id)","SourceFile(scope,file)","JavaMethod(scope,id)")){
            String label=key.split("\\(")[0];
            String props=key.contains("file")?"n.scope,n.file":"n.scope,n.id";
            Graph.tx(List.of(Graph.stmt("CREATE INDEX lg21_"+label+" IF NOT EXISTS FOR (n:"+label+") ON ("+props+")",Map.of())));
        }
        Graph.tx(List.of(Graph.stmt("CALL db.awaitIndexes(30)",Map.of())));
        graph.write(GsonTrial.SCOPE);
        var stats=Graph.tx(List.of(Graph.stmt("MATCH (a:LG21:JavaMethod {scope:$s})-[r:LG_CALLS]->(b) RETURN count(r)",Map.of("s",GsonTrial.SCOPE))));
        Verify.check(stats.at("/0/row/0").asInt()==graph.calls.size(),stats);
        long t2=System.nanoTime();
        var evidence=new TreeMap<String,Object>();
        evidence.put("scope",GsonTrial.SCOPE);
        evidence.put("buildMs",(t1-t)/1000000);
        evidence.put("writeMs",(t2-t1)/1000000);
        evidence.put("methods",graph.methods.size());
        evidence.put("files",graph.occurrences.stream().map(Graph.Occ::file).distinct().count());
        evidence.put("occurrences",graph.occurrences.size());
        evidence.put("calls",graph.calls.size());
        for(int i=0;i<5;i++){
            String response=Graph.query(GsonTrial.SCOPE,tools[i],names[i]);
            System.out.println(response);
            evidence.put(names[i],response);
            var lines=response.lines().map(s->Integer.parseInt(s.split(":")[1].split(" ")[0])).sorted().toList();
            var answer=Graph.JSON.readTree(expected).get("ABCDE".substring(i,i+1));
            Verify.check(i==4?lines.size()==answer.asInt():answer.equals(Graph.JSON.valueToTree(lines)),names[i]);
        }
        Files.createDirectories(GsonTrial.out);
        Graph.JSON.writerWithDefaultPrettyPrinter().writeValue(GsonTrial.out.resolve("index.json").toFile(),evidence);
    }
}
