import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import javax.tools.*;
import javax.lang.model.element.*;
import com.sun.source.tree.*;
import com.sun.source.util.*;
import org.scip_code.scip.Index;

class Graph {
    static final ObjectMapper JSON=new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    static final HttpClient HTTP=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    static final String SCOPE=System.getProperty("graph.scope","localgraph-fixture@"+Bench.REV);
    static Map<String,Object> stmt(String cypher,Map<String,?> params){
        return Map.of("statement",cypher,"parameters",params);
    }
    static JsonNode tx(List<?> statements)throws Exception{
        return results(statements).get(0).get("data");
    }
    static JsonNode results(List<?> statements)throws Exception{
        String password=Files.readString(Path.of(System.getProperty("graph.home","."),".env")).strip().split("=",2)[1];
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:7474/db/neo4j/tx/commit"))
            .timeout(Duration.ofSeconds(60)).header("Content-Type","application/json")
            .header("Authorization","Basic "+Base64.getEncoder().encodeToString(("neo4j:"+password).getBytes()))
            .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("statements",statements)))).build();
        var response=HTTP.send(request,HttpResponse.BodyHandlers.ofString());
        var body=JSON.readTree(response.body());
        if(response.statusCode()!=200||!body.path("errors").isEmpty())throw new Exception("Neo4j "+response.statusCode()+" "+body.path("errors"));
        return body.get("results");
    }
    record Occ(String file,String id,boolean def,int line,int col,int endLine,int endCol){}
    record Method(String id,String name,String file,int line){}
    record Call(String src,String dst,int line,String dispatch){}
    final List<Occ> occurrences=new ArrayList<>();
    final Map<Element,Method> methods=new HashMap<>();
    final List<Call> calls=new ArrayList<>();
    final List<Runnable> pending=new ArrayList<>();
    Graph(Path root)throws Exception{
        var files=new ArrayList<Path>();
        for(var doc:Index.parseFrom(Files.readAllBytes(root.resolve("index.scip"))).getDocumentsList()){
            String file=doc.getRelativePath();
            if(!file.endsWith(".java"))continue;
            Path path=root.resolve(file).normalize();
            if(!path.startsWith(root)||!Files.isRegularFile(path))throw new IllegalArgumentException(file);
            files.add(path);
            for(var o:doc.getOccurrencesList()){
                String id=o.getSymbol();
                if(id.isEmpty())continue;
                if(id.startsWith("local "))id=file+"::"+id;
                boolean def=(o.getSymbolRoles()&1)!=0;
                if(o.hasSingleLineRange()){
                    var r=o.getSingleLineRange();
                    occurrences.add(new Occ(file,id,def,r.getLine(),r.getStartCharacter(),r.getLine(),r.getEndCharacter()));
                }else if(o.hasMultiLineRange()){
                    var r=o.getMultiLineRange();
                    occurrences.add(new Occ(file,id,def,r.getStartLine(),r.getStartCharacter(),r.getEndLine(),r.getEndCharacter()));
                }else throw new IllegalArgumentException("Rebuild with scip-java v0.14.2");
            }
        }
        var compiler=ToolProvider.getSystemJavaCompiler();
        var diagnostics=new DiagnosticCollector<JavaFileObject>();
        try(var fm=compiler.getStandardFileManager(diagnostics,null,null)){
            var task=(JavacTask)compiler.getTask(null,fm,diagnostics,List.of("-proc:none","--release","21"),null,fm.getJavaFileObjectsFromPaths(files));
            var units=task.parse();
            task.analyze();
            if(diagnostics.getDiagnostics().stream().anyMatch(d->d.getKind()==Diagnostic.Kind.ERROR))
                throw new IllegalArgumentException(diagnostics.getDiagnostics().toString());
            Trees trees=Trees.instance(task);
            var byFile=occurrences.stream().collect(java.util.stream.Collectors.groupingBy(Occ::file));
            var pos=trees.getSourcePositions();
            for(var unit:units){
                String file=root.toAbsolutePath().relativize(Path.of(unit.getSourceFile().toUri())).toString();
                var local=byFile.getOrDefault(file,List.of());
                var source=unit.getSourceFile().getCharContent(true);
                new TreePathScanner<Void,Method>(){
                    long offset(Occ o){return unit.getLineMap().getStartPosition(o.line+1)+o.col;}
                    public Void visitClass(ClassTree node,Method parent){return super.visitClass(node,null);}
                    public Void visitMethod(MethodTree node,Method parent){
                        var el=(ExecutableElement)trees.getElement(getCurrentPath());
                        long start=pos.getStartPosition(unit,node);
                        long end=node.getBody()==null?pos.getEndPosition(unit,node):pos.getStartPosition(unit,node.getBody());
                        boolean ctor=el.getKind()==ElementKind.CONSTRUCTOR;
                        String marker=ctor?"#`<init>`(":"#"+node.getName()+"(";
                        var defs=local.stream().filter(o->o.def&&o.id.endsWith(").")&&o.id.contains(marker)&&offset(o)>=start&&offset(o)<end).toList();
                        if(defs.isEmpty()&&!ctor&&el.getEnclosingElement().getSimpleName().length()==0){
                            defs=local.stream().filter(o->o.def&&o.id.startsWith(file+"::local ")&&offset(o)>=start&&offset(o)<end
                                &&source.subSequence((int)offset(o),(int)offset(o)+o.endCol-o.col).toString().equals(node.getName().toString())).toList();
                        }
                        if(defs.size()!=1)return null;
                        var def=defs.getFirst();
                        String owner=el.getEnclosingElement().getSimpleName().toString();
                        if(owner.isEmpty())owner=Path.of(file).getFileName().toString().replace(".java","")+"$anonymous"+(def.line+1);
                        var m=new Method(def.id,owner+"."+node.getName(),file,def.line+1);
                        methods.put(el,m);
                        scan(node.getBody(),m);
                        return null;
                    }
                    void link(Tree site,Method from){
                        if(from==null)return;
                        Element target=trees.getElement(getCurrentPath());
                        long start=pos.getStartPosition(unit,site),end=pos.getEndPosition(unit,site);
                        pending.add(()->{
                            var to=methods.get(target);
                            if(to==null)return;
                            var hit=local.stream().filter(o->!o.def&&o.id.equals(to.id)&&offset(o)>=start&&offset(o)<end)
                                .max(Comparator.comparingLong(this::offset));
                            boolean fixed=target.getKind()==ElementKind.CONSTRUCTOR||target.getEnclosingElement().getModifiers().contains(Modifier.FINAL)
                                ||!Collections.disjoint(target.getModifiers(),Set.of(Modifier.STATIC,Modifier.PRIVATE,Modifier.FINAL));
                            hit.ifPresent(o->calls.add(new Call(from.id,to.id,o.line+1,fixed?"fixed":"virtual")));
                        });
                    }
                    public Void visitMethodInvocation(MethodInvocationTree n,Method m){link(n.getMethodSelect(),m);return super.visitMethodInvocation(n,m);}
                    public Void visitNewClass(NewClassTree n,Method m){link(n.getIdentifier(),m);return super.visitNewClass(n,m);}
                }.scan(unit,null);
            }
            pending.forEach(Runnable::run);
        }
    }
    void write(String scope)throws Exception{
        if(methods.isEmpty())throw new IllegalArgumentException("No indexed methods");
        var base=Map.of("s",scope);
        tx(List.of(
            stmt("MATCH (n:LG21 {scope:$s}) DETACH DELETE n",base),
            stmt("""
                CREATE (r:LG21:Repository {scope:$s, repo:split($s,'@')[0], revision:split($s,'@')[1]})
                WITH r UNWIND $rows AS x
                MERGE (f:LG21:SourceFile {scope:$s,file:x.file})
                MERGE (r)-[:HAS_FILE]->(f)
                MERGE (m:LG21:CodeSymbol {scope:$s,id:x.id})
                CREATE (o:LG21:Occurrence {scope:$s}) SET o += x
                CREATE (f)-[:HAS_OCCURRENCE]->(o)-[:DENOTES]->(m)
                """,Map.of("s",scope,"rows",occurrences)),
            stmt("UNWIND $rows AS x MATCH (m:LG21:CodeSymbol {scope:$s,id:x.id}) SET m += x, m:JavaMethod",
                Map.of("s",scope,"rows",methods.values())),
            stmt("""
                UNWIND $rows AS x MATCH (a:LG21:JavaMethod {scope:$s,id:x.src}),(b:LG21:JavaMethod {scope:$s,id:x.dst})
                CREATE (a)-[:LG_CALLS {line:x.line,dispatch:x.dispatch}]->(b)
                """,Map.of("s",scope,"rows",calls))));
    }
    static final List<String> tools=List.of("search","callers","callees","impact","trace","references");
    static String query(String scope,String tool,String name)throws Exception{
        if(!tools.contains(tool)||name.isBlank()||name.length()>512)throw new IllegalArgumentException();
        String match="MATCH (m:LG21:JavaMethod {scope:$s}) WHERE ";
        var params=Map.of("s",scope,"name",name);
        String query;
        if(tool.equals("search")){
            query=match+"m.name CONTAINS $name OR m.id CONTAINS $name RETURN m.name+' '+m.file+':'+toString(m.line)+' '+m.id AS result ORDER BY result LIMIT 51";
        }else{
            match+="m.name=$name OR m.id=$name ";
            if(tx(List.of(stmt(match+"RETURN m.id LIMIT 2",params))).size()!=1)
                throw new IllegalArgumentException("Missing or ambiguous method. Search and supply the SCIP id.");
            if(tool.equals("references")){
                query=match+"MATCH (o:LG21:Occurrence {scope:$s})-[:DENOTES]->(m) RETURN o.file+':'+toString(o.line+1) AS result ORDER BY result LIMIT 51";
            }else{
                boolean up=tool.equals("callers")||tool.equals("impact");
                String suffix=tool.equals("trace")||tool.equals("impact")?" + ' depth='+toString(depth)":"";
                String rel="[:LG_CALLS*1.."+(tool.equals("impact")||tool.equals("trace")?8:1)+"]";
                query=match+"MATCH p=(m)"+(up?"<-"+rel+"-":"-"+rel+"->")+"(n:LG21:JavaMethod {scope:$s}) "+
                    "WHERE all(a IN nodes(p) WHERE single(b IN nodes(p) WHERE b=a)) "+
                    "WITH n,min(length(p)) AS depth RETURN n.name+' '+n.file+':'+toString(n.line)"+suffix+" AS result,depth ORDER BY depth,result LIMIT 51";
            }
        }
        var rows=tx(List.of(stmt(query,params)));
        var lines=new ArrayList<String>();
        for(var row:rows)lines.add(row.get("row").get(0).asText());
        if(lines.size()>50)lines.set(50,"[truncated]");
        return String.join("\n",lines);
    }
}
