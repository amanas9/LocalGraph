import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
class SpringTiming {
    static final Map<String,List<String>> queries=Map.of(
        "spring",List.of("impact DefaultListableBeanFactory.determineDefaultCandidate 2 sameFile","impact DefaultListableBeanFactory.findAutowireCandidates 2 sameFile","references DefaultListableBeanFactory.determineDefaultCandidate"),
        "clinic", List.of("impact VisitRepository.findByPetIdIn 3","impact OwnerResource.findOwner 2","references VisitsServiceClient.joinIds"));
    static double time(long start){return Math.round((System.nanoTime()-start)/1000.)/1000.;}
    static void verify(String repo,String result,int count)throws Exception{
        var key=Bench.JSON.readTree(SpringEdit.expected.get(repo));
        var actual=Bench.JSON.readTree(result.lines().toList().getLast());
        Verify.check(actual.size()==count,result);
        for(int i=0;i<count;i++)Verify.check(key.get("ABC".substring(i,i+1)).equals(actual.get(i)),actual);
    }
    static void record(String repo,boolean offline)throws Exception{
        var rows=new TreeMap<String,List<Double>>();
        var qs=queries.get(repo);
        for(int i=0;i<5;i++){
            var home=createTempDirectory(Path.of("target"),"timing").toAbsolutePath();
            // Isolate caches while reading the same local database credential.
            for(String stage:List.of("miss","restart","resume","extend","repeat")){
                String ask=switch(stage){
                    case "resume" -> "resume";
                    case "miss","restart" -> String.join(";",qs.subList(0,2));
                    default -> String.join(";",qs);
                };
                long t=System.nanoTime();
                String answer=Bench.run(Bench.ROOT,GsonTrial.javaBin(),"-Dgraph.live="+!offline,"-Dgraph.cacheHome="+home,"-cp","target/classes:lib/*","SpringLocal",repo,ask);
                rows.computeIfAbsent(stage,k->new ArrayList<>()).add(time(t));
                verify(repo,answer,stage.equals("extend")||stage.equals("repeat")?3:2);
            }
            System.setProperty("graph.cacheHome",home.toString());
            try{
                String scope=SpringSources.scope(repo);
                if(offline){
                    var snapshot=new SpringSnapshot(scope);
                    for(int run=0;run<2;run++){
                        long start=System.nanoTime();
                        String data=qs.stream().map(q->snapshot.query(q,false)).toList().toString();
                        rows.computeIfAbsent(run==0?"openQuery":"sameJVM",k->new ArrayList<>()).add(time(start));
                        verify(repo,data,3);
                    }
                    continue;
                }
                verify(repo,SpringQuick.lookup(scope,qs),3);
                long t=System.nanoTime();
                String answer=SpringQuick.lookup(scope,qs);
                rows.computeIfAbsent("sameJVM",k->new ArrayList<>()).add(time(t));
                verify(repo,answer,3);
                t=System.nanoTime();
                String live=SpringTools.fetch(scope,qs,true);
                rows.computeIfAbsent("liveJVM",k->new ArrayList<>()).add(time(t));
                verify(repo,live,3);
            }finally{System.clearProperty("graph.cacheHome");}
        }
        System.out.println(repo+" "+rows);
        Bench.JSON.writerWithDefaultPrettyPrinter().writeValue(SpringSources.results.resolve(repo+(offline?"-offline":"")+"-timing.json").toFile(),rows);
    }
    public static void main(String[] args)throws Exception{
        for(String repo:SpringSources.sites)record(repo,args.length>0);
    }
}
