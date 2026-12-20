import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.nio.file.*;
import static java.util.Map.of;

class SpringTools {
    static final Set<String> ops=Set.of("impact","trace","references");
    static boolean enabled(){return SpringSources.sites.stream().anyMatch(r->SpringSources.scope(r).equals(Graph.SCOPE));}
    static Object schema(String op){
        boolean batch=op.equals("lookup");
        String desc=" Use Class.method. Depth 1-6. Use sameFile to restrict results to the defining source file. Impact means upstream callers, trace downstream, references includes definition. PetClinic traversals include inferred GET routes.";
        return of("name",op,"annotations",of("readOnlyHint",true,"openWorldHint",false),
            "description",(batch?"Batch line numbers for all tasks in order. Sorted unique lines.":op+" with source lines.")+desc,
            "inputSchema",batch?of("type","object","properties",of("queries",of("type","array","items",of("type","string","description","impact Class.method 2, trace Class.method 3, or references Class.method. Optionally append sameFile, e.g. impact Class.method 2 sameFile. One per string."),"minItems",1,"maxItems",10)),"required",List.of("queries"),"additionalProperties",false):
            of("type","object","properties",of("sameFile",of("type","boolean"),"name",of("type","string"),"depth",of("type","integer","minimum",1,"maximum",6)),"required",List.of("name"),"additionalProperties",false));
    }
    static Object statement(String scope,String q){
        String[] p=q.strip().split("\\s+");
        if(p.length<2||p.length>4||!ops.contains(p[0])||p[1].length()>256)throw new IllegalArgumentException();
        int d=p.length>=3?Integer.parseInt(p[2]):1;
        if(d<1||d>6)throw new IllegalArgumentException();
        boolean refs=p[0].equals("references");
        String edge="[:LG_CALLS|LG_HTTP*1.."+d+"]";
        String path=refs?"(m)<-[:DENOTES]-(n:Occurrence)":p[0].equals("impact")?"(m)<-"+edge+"-(n:JavaMethod)":"(m)-"+edge+"->(n:JavaMethod)";
        String query="""
            MATCH (m:JavaMethod {scope:$s,name:$name})
            WITH collect(m) AS ms
            WITH size(ms) AS hits, CASE WHEN size(ms)=1 THEN ms[0] END AS m
            OPTIONAL MATCH p=%s WHERE n.scope=$s AND n<>m AND (NOT $same OR n.file=m.file)
            WITH hits,n,min(length(p)) AS hops ORDER BY n.line LIMIT 81
            RETURN hits,collect(CASE WHEN n IS NULL THEN null ELSE [n.file,%s,coalesce(n.name,''),hops] END)
            """.formatted(path,refs?"n.line+1":"n.line");
        return Graph.stmt(query,of("s",scope,"name",p[1],"same",p.length==4&&p[3].equalsIgnoreCase("sameFile")));
    }
    static String fetch(String scope,List<String> qs,boolean compact)throws Exception{
        if(qs.isEmpty()||qs.size()>10)throw new IllegalArgumentException();
        var data=Graph.results(qs.stream().map(q->statement(scope,q)).toList());
        var answer=Graph.JSON.createArrayNode();
        for(var entry:data){
            var row=entry.at("/data/0/row");
            if(row.path(0).asInt()!=1){answer.add(row.path(0).asInt()==0?"missing":"ambiguous");continue;}
            if(row.get(1).size()>80){answer.add("limit exceeded");continue;}
            var lines=new TreeSet<Integer>();
            var full=new ArrayList<String>();
            for(var n:row.get(1)){
                lines.add(n.get(1).asInt());
                full.add(n.get(2).asText()+" "+n.get(0).asText()+":"+n.get(1)+" depth="+n.get(3));
            }
            if(compact)answer.add(Graph.JSON.valueToTree(lines));else answer.add(String.join("\n",full));
        }
        return compact?answer.toString():answer.get(0).asText();
    }
    static String call(String mode,String name,JsonNode a)throws Exception{
        if(mode.equals("classic")&&ops.contains(name))return fetch(Graph.SCOPE,List.of(name+" "+a.path("name").asText()+" "+a.path("depth").asInt(1)+(a.path("sameFile").asBoolean()?" sameFile":"")),false);
        if(!name.equals("lookup")||!a.path("queries").isArray()||mode.equals("classic"))throw new IllegalArgumentException();
        var qs=new ArrayList<String>();a.get("queries").forEach(x->qs.add(x.asText()));
        if(mode.equals("snapshot")){
            if(qs.isEmpty()||qs.size()>10)throw new IllegalArgumentException();
            var graph=new SpringSnapshot(Graph.SCOPE);
            return qs.stream().map(q->graph.query(q,false)).toList().toString();
        }
        return SpringQuick.lookup(Graph.SCOPE,qs);
    }
}
