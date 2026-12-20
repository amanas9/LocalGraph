import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;

class BatchLines {
    static final String NAME="batch_lines";
    static final Map<String,String> patterns=Map.of(
        "callers","(m)<-[:LG_CALLS]-(n:LG21:JavaMethod)",
        "callees","(m)-[:LG_CALLS]->(n:LG21:JavaMethod)",
        "impact","(m)<-[:LG_CALLS*1..8]-(n:LG21:JavaMethod)",
        "trace","(m)-[:LG_CALLS*1..8]->(n:LG21:JavaMethod)",
        "references","(m)<-[:DENOTES]-(n:LG21:Occurrence)");
    static Map<String,Object> schema(){
        return Map.of("name",NAME,"annotations",Map.of("readOnlyHint",true,"openWorldHint",false),
            "description","Batch all Gson line lookups together. Sorted distinct 1-based declaration lines per query in order, omitting paths. impact/trace traverse up to 8 hops. references includes definition and uses. No repeat search needed for complete results.",
            "inputSchema",Map.of("type","object","properties",Map.of("queries",Map.of("type","array","minItems",1,"maxItems",12,
                "items",Map.of("type","string","description","operation Class.method or operation SCIP-id. Operations: callers, callees, impact, trace, references."))),
                "required",List.of("queries"),"additionalProperties",false));
    }
    static String run(String scope,JsonNode args)throws Exception{
        var queries=args.path("queries");
        if(args.size()!=1||!queries.isArray()||queries.isEmpty()||queries.size()>12)throw new IllegalArgumentException();
        var statements=new ArrayList<Object>();
        for(var q:queries){
            String[] parts=q.asText().strip().split("\\s+",2);
            if(parts.length!=2||!patterns.containsKey(parts[0])||parts[1].length()>512)throw new IllegalArgumentException();
            boolean refs=parts[0].equals("references");
            String cypher="""
                MATCH (m:LG21:JavaMethod {scope:$s}) WHERE m.name=$name OR m.id=$name
                WITH collect(m) AS matches
                WITH size(matches) AS hits, CASE WHEN size(matches)=1 THEN matches[0] END AS m
                OPTIONAL MATCH %s WHERE n.scope=$s AND n<>m
                WITH DISTINCT hits, %s AS line ORDER BY line LIMIT 51
                RETURN hits,collect(line)
                """.formatted(patterns.get(parts[0]),refs?"n.line+1":"n.line");
            statements.add(Graph.stmt(cypher,Map.of("s",scope,"name",parts[1])));
        }
        var answer=Graph.JSON.createArrayNode();
        for(var result:Graph.results(statements)){
            var row=result.at("/data/0/row");
            int hits=row.path(0).asInt(-1);
            if(hits<0)throw new IllegalStateException();
            if(hits==0)answer.add("missing");
            else if(hits>1)answer.add("ambiguous");
            else if(row.get(1).size()>50)answer.add("over 50 lines");
            else answer.add(row.get(1));
        }
        return answer.toString();
    }
}
