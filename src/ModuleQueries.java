import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.nio.file.*;
import static java.util.Map.of;

class ModuleQueries {
    static final List<String> classic=List.of("search","callers","callees","impact","trace");
    static final String batch="batch_paths";
    static final Map<String,Object> querySchema=of("type","object","properties",of(
        "name",of("type","string","description","Class.method or SCIP ID"),
        "depth",of("type","integer","minimum",1,"maximum",8,"description","Maximum hops, default 8"),
        "prefix",of("type","string","description","Optional result file path prefix. Start with ! to exclude. Traversal always crosses modules.")),
        "required",List.of("name"),"additionalProperties",false);
    static Object schema(String op){
        boolean compact=batch.equals(op);
        var item=Graph.JSON.valueToTree(querySchema).deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode)item.get("properties")).set("op",Graph.JSON.valueToTree(of("type","string","enum",List.of("impact","trace","callers","callees"))));
        ((com.fasterxml.jackson.databind.node.ArrayNode)item.get("required")).add("op");
        String help=compact?"Batch independent lookups together. Returns [fileStem:declarationLine:minDepth] per query in order.":
            "Find "+op+" with source path, declaration line and shortest depth for traversals.";
        return of("name",op,"description",help+" Lucene 10.1 compile-time calls. impact goes upstream, trace downstream, up to 8 hops. 50 results per query.",
            "annotations",of("readOnlyHint",true,"openWorldHint",false),"inputSchema",compact?
            of("type","object","properties",of("queries",of("type","array","minItems",1,"maxItems",10,"items",item)),"required",List.of("queries"),"additionalProperties",false):querySchema);
    }
    static Object statement(String op,JsonNode a){
        int max=a.path("depth").asInt(8);
        String name=a.path("name").asText(),prefix=a.path("prefix").asText("");
        if(!a.path("name").isTextual()||name.isBlank()||name.length()>512||prefix.length()>256||max<1||max>8||
            !classic.contains(op)||op.equals("search"))throw new IllegalArgumentException();
        if(op.equals("callers")||op.equals("callees"))max=1;
        boolean up=op.equals("impact")||op.equals("callers");
        String rel="[:LG_CALLS*1.."+max+"]";
        String pattern=up?"<-"+rel+"-":"-"+rel+"->";
        boolean exclude=prefix.startsWith("!");
        String cypher="""
            MATCH (m:JavaMethod {scope:$s}) WHERE m.name=$q OR m.id=$q
            WITH collect(m) AS matches
            WITH size(matches) AS hits, CASE WHEN size(matches)=1 THEN matches[0] END AS m
            CALL (m) {
                MATCH p=(m)%s(n:JavaMethod {scope:$s})
                WHERE n<>m AND (n.file STARTS WITH $prefix)<>$exclude
                WITH n,min(length(p)) AS d ORDER BY d,n.file,n.line LIMIT 51
                RETURN collect([n.name,n.file,n.line,d]) AS rows
            }
            RETURN hits,rows
            """.formatted(pattern);
        return Graph.stmt(cypher,of("s",Lucene.scope,"q",name,"prefix",exclude?prefix.substring(1):prefix,"exclude",exclude));
    }
    static String run(boolean compact,String op,JsonNode args)throws Exception{
        var statements=new ArrayList<Object>();
        if(compact){
            var list=args.path("queries");
            if(!op.equals(batch)||!list.isArray()||list.isEmpty()||list.size()>10)throw new IllegalArgumentException();
            for(var q:list)statements.add(statement(q.path("op").asText(),q));
        }else{
            if(op.equals("search"))return Graph.query(Lucene.scope,op,args.path("name").asText());
            statements.add(statement(op,args));
        }
        var answers=Graph.JSON.createArrayNode();
        for(var result:Graph.results(statements)){
            var row=result.at("/data/0/row");
            if(row.path(0).asInt()!=1){answers.add(row.path(0).asInt()==0?"missing":"ambiguous");continue;}
            if(row.get(1).size()>50){answers.add("over 50 results; narrow prefix or depth");continue;}
            var lines=answers.addArray();
            for(var hit:row.get(1)){
                String file=hit.get(1).asText();
                lines.add(compact?Path.of(file).getFileName().toString().replace(".java","")+":"+hit.get(2)+":"+hit.get(3)
                    :hit.get(0).asText()+" "+file+":"+hit.get(2)+" depth="+hit.get(3));
            }
        }
        if(compact)return answers.toString();
        if(answers.get(0).isTextual())return answers.get(0).asText();
        var lines=new ArrayList<String>();
        answers.get(0).forEach(x->lines.add(x.asText()));
        return lines.isEmpty()?"(none)":String.join("\n",lines);
    }
    public static void main(String[] args)throws Exception{
        var queries=new ArrayList<Object>();
        var expected=Graph.JSON.readTree(Lucene.out.resolve("expected.json").toFile());
        for(var t:LuceneOracle.tasks){
            var arg=of("name",t.root(),"prefix",t.filter(),"depth",t.depth(),"op",t.direction());
            var full=run(false,t.direction(),Graph.JSON.valueToTree(arg));
            System.out.println(full);
            var got=full.lines().map(s->s.substring(s.lastIndexOf('/')+1).replace(".java:",":").replace(" depth=",":")).sorted().toList();
            Verify.check(expected.get("ABCDE".substring(queries.size(),queries.size()+1)).equals(Graph.JSON.valueToTree(got)),got);
            queries.add(arg);
        }
        var result=Graph.JSON.readTree(run(true,batch,Graph.JSON.valueToTree(of("queries",queries))));
        for(int i=0;i<5;i++){
            var got=new ArrayList<String>();result.get(i).forEach(v->got.add(v.asText()));
            Collections.sort(got);
            Verify.check(expected.get("ABCDE".substring(i,i+1)).equals(Graph.JSON.valueToTree(got)),got);
        }
        var probe=Graph.JSON.valueToTree(of("queries",List.of(
            of("op","impact","name","DocumentsWriter.updateDocuments","prefix","!core/","depth",1),
            of("op","impact","name","IndexWriter.updateDocuments"),
            of("op","trace","name","NoSuchType.notPresent"))));
        Verify.check(run(true,batch,probe).equals("[[],\"ambiguous\",\"missing\"]"),probe);
        System.out.println("Both graph modes match javac");
    }
}
