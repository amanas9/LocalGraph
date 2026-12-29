import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import static java.nio.file.Files.*;

/** Verify stimulus isolation, and preserve an audit without duplicating the full prompt logs. */
class SingleProof {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path root=Path.of("target/returns"),out=Path.of("results/returns-single");
        var json=LocalGraph.json;
        var t1=json.readValue(ReturnsBench.original.resolve("team.json").toFile(),Team.Board.class).tickets.getFirst();
        ObjectNode reference=null;
        String impact=null;
        var audit=json.createArrayNode();
        for(String row:readAllLines(out.resolve("trials.csv")).subList(1,10)){
            var name=row.split(",")[0];
            var meta=json.readTree(root.resolve(name+"/result.json").toFile());
            check(meta.get("calls").asInt()==1,"Audit assumes one attempt per run");
            var run=root.resolve(meta.get("run").asText());
            try(var children=list(run)){
                var turn=children.filter(d->d.getFileName().toString().startsWith("implement-")).findFirst().orElseThrow();
                var packet=(ObjectNode)json.readTree(readAllLines(turn.resolve("prompt.txt")).getLast());
                var assignment=(ObjectNode)packet.get("assignment");
                var graph=assignment.remove("graph");
                var history=assignment.remove("relatedHistory");
                check((graph==null)==name.endsWith("plain"),"Unexpected graph");
                check((history!=null)==name.endsWith("recall"),"Unexpected history");
                if(reference==null)reference=packet;
                check(reference.equals(packet),"Other packet fields differ: "+name);
                var record=audit.addObject().put("trial",name);
                if(graph!=null){
                    if(impact==null)impact=graph.asText();
                    check(impact.equals(graph.asText()),"Impact graph differs");
                    record.put("retrievalSeconds",Double.parseDouble(readString(turn.resolve("retrievalSeconds"))));
                }
                var summary=json.readTree(turn.resolve("answer.json").toFile()).get("summary").asText();
                var refs=record.putArray("history");
                if(history!=null){
                    var seen=new HashSet<String>();
                    for(var h:history){
                        String step=h.get("step").asText(),ref=h.get("citation").asText();
                        check(seen.add(step)&&h.get("ticket").asText().equals("T1")&&h.get("source").asText().equals("neo4j"),"Unexpected source");
                        check(h.get("text").asText().equals(t1.done.get(step).text()),"Wrong handoff");
                        check(h.at("/path/0").asText().equals("StoreApp.update")&&h.at("/path/1").asText().equals("Inventory.adjust"),"Wrong code path");
                        refs.addObject().put("reference",ref).put("cited",summary.contains(ref));
                    }
                    check(seen.size()==5,"Missing handoffs");
                }
                record.put("summary",summary);
            }
        }
        var proof=json.createObjectNode().put("sameBasePackets",true).put("impact",impact);
        proof.set("runs",audit);
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve("evidence.json").toFile(),proof);
        System.out.println("PASS all nine base packets equivalent, identical impact evidence, only recall saw T1");
    }
}
