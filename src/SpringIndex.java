import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import static java.nio.file.Files.*;
class SpringIndex {
    static String group(String pattern,String text){
        var m=Pattern.compile(pattern).matcher(text);
        return m.find()?m.group(1):"";
    }
    static String path(String s){return ("/"+s).replaceAll("/+","/").replaceAll("\\{[^}]+}","{}");}
    static void routes(Path root,List<Graph.Method> methods,String scope)throws Exception{
        var endpoints=new HashMap<String,String>();
        var clients=new HashMap<String,String>();
        for(var m:methods){
            var file=root.resolve(m.file());
            String code=readString(file);
            var lines=readAllLines(file);
            if(m.file().endsWith("Resource.java")){
                String prev=lines.get(m.line()-2).strip();
                if(!prev.startsWith("@GetMapping("))continue;
                String prefix=group("@RequestMapping\\(\"([^\"]+)",code);
                String route=path(prefix+"/"+group("\"([^\"]+)",prev));
                String service=m.file().split("/")[0].replace("spring-petclinic-","");
                String key=service+route;
                Verify.check(endpoints.put(key,m.id())==null,"ambiguous route");
            }
            if(m.file().endsWith("ServiceClient.java")){
                String body=String.join("\n",lines.subList(m.line()-1,lines.size())).split("\n    }",2)[0];
                if(!body.contains(".get()")||!body.contains(".uri("))continue;
                String uri=group("\\.uri\\((?:hostname \\+ )?\"([^\"]+)",body);
                if(body.contains(".uri(hostname +"))uri=group("hostname = \"([^\"]+)",code)+uri;
                var url=uri.replace("http://","").split("\\?")[0].split("/",2);
                clients.put(m.id(),url[0]+path(url[1]));
            }
        }
        var rows=new ArrayList<Object>();
        for(var entry:clients.entrySet()){
            String dest=endpoints.get(entry.getValue());
            Verify.check(dest!=null,entry);
            rows.add(Map.of("src",entry.getKey(),"dst",dest,"route","GET "+entry.getValue()));
        }
        Verify.check(rows.size()==2,rows);
        new LuceneIndex(scope).execute("""
            UNWIND $rows AS x MATCH (a:JavaMethod {scope:$s,id:x.src}),(b:JavaMethod {scope:$s,id:x.dst})
            CREATE (a)-[:LG_HTTP {route:x.route,inferred:true}]->(b)
            """,rows);
        Bench.JSON.writerWithDefaultPrettyPrinter().writeValue(SpringSources.results.resolve("routes.json").toFile(),rows);
    }
    public static void main(String[] args)throws Exception{
        String repo=args[0],scope=SpringSources.scope(repo);
        Path root=Path.of(readString(Path.of("target",repo+".path")));
        long start=System.nanoTime();
        var graph=new Graph(root);
        var methods=graph.methods.values().stream().sorted(Comparator.comparing(Graph.Method::id)).toList();
        var ids=new HashSet<String>();for(var m:methods)Verify.check(ids.add(m.id()),m);
        var calls=graph.calls;
        var refs=graph.occurrences.stream().filter(o->ids.contains(o.id())).toList();
        for(var m:methods)if(m.name().matches(".*(determineDefaultCandidate|joinIds|getOwnerDetails|findByPetIdIn|findOwner|VisitsServiceClient.getVisitsForPets)"))System.out.println(m);
        System.out.println(methods.size()+" "+calls.size()+" "+refs.size());
        var t=System.nanoTime();
        var index=new LuceneIndex(scope);
        index.load(methods,calls);
        index.chunks("""
            UNWIND $rows AS x MATCH (m:JavaMethod {scope:$s,id:x.id})
            CREATE (:LG21:Occurrence {scope:$s,file:x.file,line:x.line,def:x.def})-[:DENOTES]->(m)
            """,refs);
        if(repo.equals("clinic"))routes(root,methods,scope);
        var end=System.nanoTime();
        var stats=Map.of("scope",scope,"files",SpringSources.selected(repo).size(),"methods",methods.size(),"calls",calls.size(),"refs",refs.size(),
                "scipMs",Long.parseLong(readString(root.resolve("scip.ms"))),"joinMs",(t-start)/1000000,"loadMs",(end-t)/1000000);
        Bench.JSON.writerWithDefaultPrettyPrinter().writeValue(SpringSources.results.resolve(repo+"-index.json").toFile(),stats);
        System.out.println(stats);
    }
}
