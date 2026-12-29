import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Map.of;

/** Remove only this experiment's scratch graphs after exporting each trial's board. */
class Cleanup {
    public static void main(String[] args)throws Exception{
        System.setProperty("localgraph.env",".env");
        System.setProperty("localgraph.state",ReturnsBench.root.resolve("state").toString());
        var arms=args.length>0&&args[0].equals("single")?List.of("graph","recall"):List.of("team","memory");
        for(int i=1;i<=3;i++)for(String arm:arms){
            var trial=ReturnsBench.root.resolve(i+"-"+arm);
            var info=LocalGraph.json.readTree(trial.resolve("result.json").toFile());
            var ws=new Workspace(trial.resolve("app"));
            var memory=new GraphMemory(ws);
            var id=Set.of("memory","recall").contains(arm)?"T2":"T1";
            var expected=ws.dir.resolve("runs").resolve(id);
            if(!info.get("finished").asBoolean()||!expected.equals(ReturnsBench.root.resolve(info.get("run").asText()))
                ||!readString(GraphMemory.marker(ws)).equals(memory.space)||!exists(trial.resolve("score.log")))throw new AssertionError();
            var board=memory.load();
            if(board.tickets.size()!=(id.equals("T2")?2:1)
                ||!board.tickets.getLast().symbol.equals("StoreApp.update"))throw new AssertionError();
            LocalGraph.json.writeValue(trial.resolve("graph-export.json").toFile(),of("board",board,"retrieval",memory.evidence(id)));
            var params=of("space",memory.space,"scope",memory.scope,"version",memory.version);
            var result=memory.query("""
                MATCH (b:LGBoard {space:$space,scope:$scope,version:$version})
                OPTIONAL MATCH (b)-[:HAS_TICKET]->(t:LGTask)
                OPTIONAL MATCH (t)-[:RECORDED|HAS_STEP]->(x)
                WITH b,collect(distinct t)+collect(distinct x) AS nodes
                OPTIONAL MATCH (m:LocalGraphServiceMethod {scope:$scope})
                WITH b,nodes,collect(distinct m) AS methods
                OPTIONAL MATCH (g:LGServiceSnapshot {scope:$scope})
                WITH b,nodes,methods,collect(distinct g) AS extra
                UNWIND ([b]+nodes+methods+extra) AS v DETACH DELETE v
                RETURN count(*)
                """,params);
            System.out.println(trial.getFileName()+" exported and cleaned: "+result.at("/0/row/0"));
        }
    }
}
