import java.nio.file.*;
import java.util.*;

class ResumeSuite {
    static final List<String> extra=List.of("spring-1-directClassic","clinic-1-directBatch","spring-1-directBatch","clinic-1-directClassic",
        "clinic-2-directClassic","spring-2-directBatch","clinic-2-directBatch","spring-2-directClassic",
        "spring-1-prefetch","clinic-1-prefetch","clinic-1-prefetchFollow","spring-1-prefetchFollow",
        "spring-2-prefetchFollow","clinic-2-prefetchFollow","clinic-2-prefetch","spring-2-prefetch","clinic-1-directSnapshot","spring-1-directSnapshot","spring-2-directSnapshot","clinic-2-directSnapshot");
    static final List<String> arms=List.of("search","classic","batch","resume","resumeBatch","fresh","freshBatch","memory","markdown","hybrid");
    static List<String> order(int round){
        return round==1?arms:List.of("batch","classic","search","hybrid","markdown","memory","freshBatch","fresh","resumeBatch","resume");
    }
    public static void main(String[] args)throws Exception{
        for(int i=1;i<=2;i++){
            for(String arm:order(i))for(String repo:i==1?SpringSources.sites:SpringSources.sites.reversed()){
                String id=repo+"-"+i+"-"+arm;
                if(Files.exists(ResumeTrial.out.resolve(id+".json")))continue;
                try{ResumeTrial.main(new String[]{id});}
                catch(Exception|AssertionError e){System.err.println("Failed "+id+" "+e);}
            }
        }
        for(String id:extra)if(!Files.exists(ResumeTrial.out.resolve(id+".json")))ResumeTrial.main(new String[]{id});
    }
}
