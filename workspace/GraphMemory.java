import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import static java.util.Map.of;
import static java.nio.file.Files.*;
import static java.nio.file.StandardOpenOption.*;

/** Authoritative Neo4j ticket store for explicitly connected workspaces.
 * Ticket snapshots and the searchable evidence graph change in the same commit. */
final class GraphMemory {
    final ServiceMirror db;
    final Workspace ws;
    final String space,scope;
    long version;
    GraphMemory(Workspace ws)throws Exception{
        this.ws=ws;
        scope=ws.dir.getFileName().toString();
        space=LocalGraph.hash(ws.dir.toString());
        db=new ServiceMirror();
    }
    static Path marker(Workspace ws){return ws.dir.resolve("team.neo4j");}
    JsonNode query(String cypher,Map<String,?> params)throws Exception{
        return db.send(List.of(ServiceMirror.statement(cypher,params))).at("/0/data");
    }
    Object connect(Team.Board initial)throws Exception{
        query("CREATE CONSTRAINT lg_board_space IF NOT EXISTS FOR (b:LGBoard) REQUIRE b.space IS UNIQUE",of());
        var row=query("""
            MERGE (b:LGBoard {space:$space})
            ON CREATE SET b.version=0,b.scope=$scope
            RETURN b.version
            """,of("space",space,"scope",scope));
        version=row.at("/0/row/0").asLong();
        if(version==0)save(initial);
        var saved=load();
        if(!exists(marker(ws))&&!initial.tickets.isEmpty()){
            for(var t:initial.tickets){
                var prior=saved.tickets.stream().filter(x->x.id.equals(t.id)).findFirst().orElseThrow();
                Team.require(LocalGraph.json.valueToTree(prior).equals(LocalGraph.json.valueToTree(t)),
                    "Local and Neo4j tickets differ. Inspect both before connecting.");
            }
        }
        refresh(ws.sync(null,false).graph());
        if(!exists(marker(ws)))writeString(marker(ws),space,CREATE_NEW);
        return of("backend","neo4j","space",space,"tickets",saved.tickets.size(),"version",version);
    }
    Team.Board load()throws Exception{
        var rows=query("""
            MATCH (b:LGBoard {space:$space}) OPTIONAL MATCH (b)-[:HAS_TICKET]->(t:LGTask)
            RETURN b.version,t.snapshot ORDER BY t.number
            """,of("space",space));
        if(rows.isEmpty())throw new IllegalStateException("Neo4j board unavailable");
        version=rows.at("/0/row/0").asLong();
        var board=new Team.Board();
        for(var row:rows){
            var json=row.at("/row/1");
            if(!json.isNull())board.tickets.add(LocalGraph.json.readValue(json.asText(),Team.Ticket.class));
        }
        return board;
    }
    void save(Team.Board board)throws Exception{
        var rows=new ArrayList<Object>();
        for(var t:board.tickets){
            var work=new ArrayList<Object>();
            Team.roles.forEach((role,spec)->work.add(of("role",role,"after",spec.after(),
                "owner",t.owners.getOrDefault(role,""),"state",t.done.containsKey(role)?"done":
                t.owners.containsKey(role)?"claimed":t.ready(role)?"ready":"waiting")));
            var events=new ArrayList<Object>();
            int n=0;
            for(var e:t.history){
                events.add(of("seq",++n,"step",e.step(),"actor",e.actor(),"action",e.action(),"text",e.text(),
                    "at",e.at(),"revision",Objects.toString(e.revision(),""),"current",e.equals(t.done.get(e.step()))));
            }
            rows.add(of("id",t.id,"number",rows.size()+1,"goal",t.goal,"symbol",t.symbol,"approved",t.approved,
                "snapshot",LocalGraph.json.writeValueAsString(t),"work",work,"events",events,"acceptance",t.acceptance));
        }
        var response=query("""
            MATCH (b:LGBoard {space:$space})
            SET b.writeLock=true
            REMOVE b.writeLock
            WITH b WHERE b.version=$next-1
            SET b.version=$next
            FOREACH (x IN $rows |
              MERGE (b)-[:HAS_TICKET]->(t:LGTask {id:x.id})
              SET t.number=x.number,t.goal=x.goal,t.acceptance=x.acceptance,t.symbol=x.symbol,
                  t.approved=x.approved,t.snapshot=x.snapshot,t.scope=b.scope
              FOREACH (w IN x.work |
                MERGE (t)-[:HAS_STEP]->(s:LGStep {role:w.role})
                SET s.state=w.state,s.owner=w.owner
                FOREACH (name IN w.after |
                  MERGE (t)-[:HAS_STEP]->(parent:LGStep {role:name})
                  MERGE (s)-[:DEPENDS_ON]->(parent)))
              FOREACH (e IN x.events |
                MERGE (t)-[:RECORDED]->(ev:LGEvent {seq:e.seq}) SET ev+=e
                FOREACH (name IN CASE WHEN e.step='approval' THEN [] ELSE [e.step] END |
                  MERGE (t)-[:HAS_STEP]->(owner:LGStep {role:name})
                  MERGE (owner)-[:PRODUCED]->(ev)))
            )
            RETURN b.version
            """,of("space",space,"next",version+1,"rows",rows));
        if(response.isEmpty())throw new ConcurrentModificationException("Board changed. Retry.");
        version++;
    }
    JsonNode evidence(String id)throws Exception{
        return query("""
            MATCH (b:LGBoard {space:$space})-[:HAS_TICKET]->(t:LGTask {id:$id})-[:HAS_STEP]->(s),
                  (s)-[r:RETRIEVED]->(e:LGEvent)<-[:RECORDED]-(prior:LGTask)<-[:HAS_TICKET]-(b)
            OPTIONAL MATCH (t)-[:RECORDED]->(result:LGEvent)
              WHERE result.step=s.role AND result.current
            WITH s,prior,r,e,result,'['+prior.id+':'+e.step+']' AS ref
            ORDER BY s.role,prior.number,e.seq
            WITH s,prior,r.path AS path,collect(DISTINCT ref) AS retrieved,
              collect(DISTINCT CASE WHEN result.text CONTAINS ref THEN ref END) AS cited
            RETURN collect({role:s.role,prior:prior.id,path:path,retrieved:retrieved,cited:cited})
            """,of("space",space,"id",id)).at("/0/row/0");
    }
    void refresh(Navigation graph)throws Exception{
        if(query("MATCH (:LGServiceSnapshot {scope:$scope,generation:$generation}) RETURN 1",
            of("scope",scope,"generation",ws.generation)).isEmpty())db.publish(ws,graph,false);
        var args=of("space",space,"scope",scope);
        db.send(List.of(
            ServiceMirror.statement("""
                MATCH (:LGBoard {space:$space})-[:HAS_TICKET]->(t)-[r:TOUCHES]->() DELETE r
                """,args),
            ServiceMirror.statement("""
                MATCH (:LGBoard {space:$space})-[:HAS_TICKET]->(t:LGTask),(m:LocalGraphServiceMethod {scope:$scope})
                WHERE t.symbol=m.name OR t.symbol=m.name+'@'+toString(m.line)
                MERGE (t)-[:TOUCHES]->(m)
                """,args)));
    }
    List<JsonNode> related(Team.Ticket current,String role,Navigation graph)throws Exception{
        refresh(graph);
        var data=query("""
            MATCH (b:LGBoard {space:$space})-[:HAS_TICKET]->(t:LGTask {id:$id})-[:TOUCHES]->(a),
                  (t)-[:HAS_STEP]->(s {role:$role})
            MATCH p=(a)-[:SERVICE_CALLS*0..2]-(m:LocalGraphServiceMethod {scope:$scope})
            MATCH (b)-[:HAS_TICKET]->(other:LGTask)-[:TOUCHES]->(m),
                  (other)-[:RECORDED]->(e:LGEvent)
            WHERE other<>t AND (e.current OR e.action='note')
            WITH s,other,e,p ORDER BY length(p),[n IN nodes(p)|n.name]
            WITH s,other,e,head(collect(p)) AS path
            ORDER BY length(path), e.current DESC, e.at DESC, other.id,e.seq LIMIT 6
            MERGE (s)-[r:RETRIEVED]->(e)
            ON CREATE SET r.path=[n IN nodes(path)|n.name],r.snapshot=$snapshot
            RETURN {source:'neo4j',ticket:other.id,symbol:other.symbol,path:[n IN nodes(path)|n.name],
              citation:'['+other.id+':'+e.step+']',step:e.step,action:e.action,text:e.text,
              approved:other.approved,revision:e.revision,currentResult:e.current,
              sameSnapshot:e.revision=$snapshot}
            """,of("space",space,"scope",scope,"id",current.id,"role",role,"snapshot",ws.generation));
        var hits=new ArrayList<JsonNode>();
        data.forEach(row->hits.add(row.at("/row/0")));
        return hits;
    }
}
