import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Map.of;
import static java.util.Objects.requireNonNull;

/** Repeatable read-only check of the saved live experiment. No hosted model calls. */
class ServiceMemoryProof {
    static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        System.setProperty("localgraph.state","target/cycle-state");
        System.setProperty("localgraph.env",".env");
        Workspace ws=new Workspace(Path.of("../cycle-store"));
        var memory=new GraphMemory(ws);
        var board=memory.load();
        var baseline=LocalGraph.json.readValue(ws.dir.resolve("team.json").toFile(),Team.Board.class);
        check(baseline.tickets.size()==1&&board.tickets.size()>=2,"migration backup or ledger missing");
        var ticket=board.tickets.get(1);
        check(Team.memory(baseline,ticket.symbol,ticket.id).isEmpty(),"literal baseline matched");
        check(!ticket.goal.contains("T1")&&!ticket.acceptance.contains("T1"),"ticket named prior work");
        var evidence=memory.evidence(ticket.id);
        check(evidence.size()==5,"graph role count");
        int citations=0;
        for(var row:evidence){
            var role=row.path("role").asText();
            var event=requireNonNull(ticket.done.get(role));
            check(row.path("retrieved").size()==5,"missing history");
            check(row.path("prior").asText().equals("T1"),"wrong prior");
            try(var dirs=list(ws.dir.resolve("runs/T2"))){
                var dir=dirs.filter(d->d.getFileName().toString().startsWith(role+"-")).findFirst().orElseThrow();
                var prompt=readString(dir.resolve("prompt.txt"));
                var packet=LocalGraph.json.readTree(prompt.lines().reduce((a,b)->b).orElseThrow());
                var history=packet.at("/assignment/relatedHistory");
                check(history.size()==5,"packet length");
                for(var h:history){
                    check(h.path("source").asText().equals("neo4j")&&h.path("path").equals(row.get("path")),"provenance");
                    check(h.at("/path/0").asText().equals("StoreApp.update")&&h.at("/path/1").asText().equals("Inventory.adjust"),"wrong call");
                    check(h.path("text").asText().equals(baseline.tickets.getFirst().done.get(h.path("step").asText()).text()),"incorrect history");
                }
                var answer=LocalGraph.json.readTree(dir.resolve("answer.json").toFile());
                var cited=answer.get("summary").asText().contains("[T1:review]");
                check(event.text().contains(answer.get("summary").asText())&&cited==!row.get("cited").isEmpty(),"response mismatch");
                if(cited)citations++;
                System.out.println(role+" retrieved="+history.size()+" cited="+row.get("cited"));
            }
        }
        check(citations==4,"unexpected citation count");
        var counts=memory.query("""
            MATCH (b:LGBoard {space:$space})-[:HAS_TICKET]->(t)-[:HAS_STEP]->(s)
            WHERE t.id IN ['T1','T2']
            OPTIONAL MATCH (s)-[d:DEPENDS_ON]->()
            OPTIONAL MATCH (s)-[p:PRODUCED]->(e)
            RETURN count(distinct s),count(distinct d),count(distinct p)
            """,of("space",memory.space));
        var row=counts.at("/0/row");
        check(row.get(0).asInt()==10&&row.get(1).asInt()==8&&row.get(2).asInt()>=20,"graph structure "+row);
        System.out.println("PASS literal=0, graph=5, agents=5, citations="+citations+", steps/dependencies/events="+row);
    }
}
