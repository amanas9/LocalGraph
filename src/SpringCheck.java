import java.nio.file.*;
import java.util.*;
import static java.util.Map.of;

class SpringCheck {
    static void test(String site)throws Exception{
        SpringSources.sources(site);
        String scope=SpringSources.scope(site);
        var snapshot=new SpringSnapshot(scope);
        var qs=SpringTiming.queries.get(site);
        for(String d:List.of("depth=2","depth 2"))Verify.check(SpringLocal.normalize("impact A.b "+d+" sameFile").equals("impact A.b 2 sameFile"),d);
        var cases=new ArrayList<>(qs);
        cases.add("impact Missing.fictional");
        cases.add(site.equals("clinic")?"trace VisitsServiceClient.getVisitsForPets 2":"trace DefaultListableBeanFactory.determineDefaultCandidate 2");
        if(site.equals("spring"))cases.add("impact DefaultListableBeanFactory.getBean");
        var expected=SpringTools.fetch(scope,cases,true);
        var offline=cases.stream().map(q->snapshot.query(q,false)).toList().toString();
        Verify.check(Bench.JSON.readTree(offline).equals(Bench.JSON.readTree(expected)),offline+" vs "+expected);
        Verify.check(offline.contains("missing"),offline);
        if(site.equals("spring"))Verify.check(offline.contains("ambiguous"),offline);
        for(String bad:List.of("impact A.b 7","trace A.b 0","impact A.b 2 other","drop A.b")){
            try{snapshot.query(bad,false);throw new AssertionError(bad);}catch(IllegalArgumentException ok){}
        }
        Client.launch(GsonTrial.javaBin(),"-Dgraph.scope="+scope,"-Dgraph.mode=snapshot","-cp","target/classes:lib/*","Server");
        try{
            Client.rpc("initialize",of("protocolVersion","2025-11-25"));
            Client.writer.println("{\"method\":\"notifications/initialized\"}");
            Verify.check(Client.rpc("tools/list",of()).at("/tools/0/name").asText().equals("lookup"),site);
            var response=Client.rpc("tools/call",of("name","lookup","arguments",of("queries",qs)));
            SpringTiming.verify(site,response.at("/content/0/text").asText(),3);
        }finally{Client.stop();}
        System.out.println("PASS "+site+" snapshot, live graph, validation and MCP");
    }
    public static void main(String[] args)throws Exception{
        for(String site:SpringSources.sites)test(site);
    }
}
