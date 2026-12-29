import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import static java.util.Map.of;

/** Explicit publication of a service snapshot to the local Docker database.
 * One transaction updates only this checkout's own labels and relationships. */
final class ServiceMirror {
    static final HttpClient http=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    final String auth;
    ServiceMirror()throws Exception{
        String password=System.getenv("LOCALGRAPH_NEO4J_PASSWORD");
        if(password==null){
            var env=Path.of(System.getProperty("localgraph.env",Path.of(ServiceMirror.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent().resolve(".env").toString()));
            password=Files.readAllLines(env).stream().filter(s->s.startsWith("GRAPH_PASSWORD=")).findFirst().orElseThrow().substring(15);
        }
        auth="Basic "+Base64.getEncoder().encodeToString(("neo4j:"+password).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    static Object statement(String text,Map<String,?> params){return of("statement",text,"parameters",params);}
    com.fasterxml.jackson.databind.JsonNode send(List<?> statements)throws Exception{
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:7474/db/neo4j/tx/commit"))
            .timeout(Duration.ofSeconds(120)).header("Content-Type","application/json").header("Authorization",auth)
            .POST(HttpRequest.BodyPublishers.ofByteArray(LocalGraph.json.writeValueAsBytes(of("statements",statements)))).build();
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());
        var body=LocalGraph.json.readTree(response.body());
        if(response.statusCode()!=200||!body.has("results")||!body.path("errors").isEmpty())throw new IllegalStateException("Neo4j HTTP "+response.statusCode()+" "+body.at("/errors/0/code").asText());
        return body.get("results");
    }
    void publish(Workspace w,Navigation graph)throws Exception{
        publish(w,graph,true);
    }
    void publish(Workspace w,Navigation graph,boolean verbose)throws Exception{
        String scope=w.dir.getFileName().toString(),epoch=UUID.randomUUID().toString();
        var methods=new ArrayList<Object>();
        var edges=new ArrayList<Object>();
        graph.nodes.forEach((id,n)->{
            var d=n.def();
            methods.add(of("id",id,"name",d.name(),"line",d.line(),"file",n.file(),"route",d.route(),"test",d.test()));
        });
        graph.down.forEach((from,tos)->tos.forEach(to->edges.add(of("a",from,"b",to))));
        send(List.of(statement("CREATE INDEX localgraph_service_key IF NOT EXISTS FOR (n:LocalGraphServiceMethod) ON (n.scope,n.id)",of())));
        var common=of("scope",scope,"epoch",epoch);
        var result=send(List.of(
            statement("UNWIND $rows AS x MERGE (m:LocalGraphServiceMethod {scope:$scope,id:x.id}) SET m += x, m.epoch=$epoch",of("scope",scope,"epoch",epoch,"rows",methods)),
            statement("UNWIND $rows AS x MATCH (a:LocalGraphServiceMethod {scope:$scope,id:x.a}),(b:LocalGraphServiceMethod {scope:$scope,id:x.b}) MERGE (a)-[r:SERVICE_CALLS]->(b) SET r.epoch=$epoch",of("scope",scope,"epoch",epoch,"rows",edges)),
            statement("MATCH (:LocalGraphServiceMethod {scope:$scope})-[r:SERVICE_CALLS]->(:LocalGraphServiceMethod {scope:$scope}) WHERE r.epoch <> $epoch DELETE r",common),
            statement("MATCH (:LGTask)-[r:TOUCHES]->(n:LocalGraphServiceMethod {scope:$scope}) WHERE n.epoch <> $epoch DELETE r",common),
            statement("MATCH (n:LocalGraphServiceMethod {scope:$scope}) WHERE n.epoch <> $epoch DELETE n",common),
            statement("MATCH (n:LocalGraphServiceMethod {scope:$scope}) OPTIONAL MATCH (n)-[r:SERVICE_CALLS]->() RETURN count(distinct n),count(r)",common),
            statement("MERGE (g:LGServiceSnapshot {scope:$scope}) SET g.generation=$generation",of("scope",scope,"generation",w.generation))));
        var counts=result.at("/5/data/0/row");
        if(counts.path(0).asInt()!=methods.size()||counts.path(1).asInt()!=edges.size())throw new IllegalStateException("Mirror counts differ");
        if(verbose)System.out.println("Neo4j scope="+scope+" methods="+methods.size()+" edges="+edges.size());
    }
}
