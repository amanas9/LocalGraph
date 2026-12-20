import java.util.*;

/** Differential tests across unique methods beyond the timed questions. */
class SpringParity {
    static void check(String repo)throws Exception{
        String scope=SpringSources.scope(repo);
        var graph=new SpringSnapshot(scope);
        var methods=new TreeSet<String>();
        for(int i=0;i<graph.size;i++){
            String name=SpringSnapshot.string(graph.at(i));
            if(name.matches("[a-zA-Z0-9_.$<>]+")&&graph.find(name)>=0)methods.add(name);
        }
        var names=new ArrayList<>(methods);
        Collections.shuffle(names,new Random(2100));
        var questions=new ArrayList<String>();
        for(String name:names.subList(0,Math.min(names.size(),100))){
            questions.add("impact "+name+" 2");
            questions.add("trace "+name+" 2 sameFile");
            questions.add("references "+name);
        }
        int nonempty=0,capped=0;
        for(int i=0;i<questions.size();i+=10){
            var qs=questions.subList(i,Math.min(questions.size(),i+10));
            var live=Bench.JSON.readTree(SpringTools.fetch(scope,qs,true));
            for(int j=0;j<qs.size();j++){
                String q=qs.get(j);
                var value=Bench.JSON.readTree(graph.query(q,false));
                Verify.check(value.equals(live.get(j)),q+" snapshot="+value+" live="+live.get(j));
                if(value.isArray()&&!value.isEmpty())nonempty++;
                if(value.isTextual())capped++;
            }
        }
        var summary=Map.of("queries",questions.size(),"matched",questions.size(),"nonempty",nonempty,"limited",capped,"uniqueMethods",names.size(),"seed",2100);
        System.out.println(repo+" "+summary);
        Bench.JSON.writeValue(SpringSources.results.resolve(repo+"-parity.json").toFile(),summary);
    }
    public static void main(String[] args)throws Exception{
        for(String repo:SpringSources.sites)check(repo);
    }
}
