import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.*;
import javax.lang.model.element.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

/** Independent javac-only reachability check. No SCIP or database inputs. */
class LuceneOracle {
    record Decl(String file,String owner,String method,int line){}
    record Task(String direction,String root,String filter,int depth){}
    static List<Task> tasks=List.of(
        new Task("impact","QueryBuilder.analyzePhrase","queryparser/",5),
        new Task("impact","DocumentsWriter.updateDocuments","!core/",8),
        new Task("trace","SearchFiles.addSemanticQuery","core/src/java/org/apache/lucene/analysis/",6),
        new Task("trace","DrillDownQuery.term","core/src/java/org/apache/lucene/util/",5),
        new Task("trace","SpanNearBuilder.getSpanQuery","queries/",2));
    static Map<Element,Decl> decls=new HashMap<>();
    static Map<Element,Set<Element>> up=new HashMap<>(),down=new HashMap<>();
    static void scan(Path root)throws Exception{
        var compiler=ToolProvider.getSystemJavaCompiler();
        try(var fm=compiler.getStandardFileManager(null,null,null);var stream=walk(root)){
            var paths=stream.filter(p->p.toString().endsWith(".java")).toList();
            var task=(JavacTask)compiler.getTask(null,fm,null,List.of("--release","21","-proc:none"),null,fm.getJavaFileObjectsFromPaths(paths));
            var units=task.parse(); task.analyze();
            var trees=Trees.instance(task);
            for(var u:units){
                String file=root.relativize(Path.of(u.getSourceFile().toUri())).toString();
                new TreePathScanner<Void,Element>(){
                    public Void visitClass(ClassTree c,Element caller){return super.visitClass(c,null);}
                    public Void visitMethod(MethodTree m,Element ignore){
                        var method=trees.getElement(getCurrentPath());
                        long pos=trees.getSourcePositions().getStartPosition(u,m);
                        if(trees.getSourcePositions().getEndPosition(u,m)<0)return null;
                        int line=(int)u.getLineMap().getLineNumber(pos);
                        // Source positions include annotations. Locate the signature token in this declaration.
                        String name=method.getSimpleName().toString();
                        String owner=method.getEnclosingElement().getSimpleName().toString();
                        try{
                            var content=u.getSourceFile().getCharContent(true);
                            var matcher=java.util.regex.Pattern.compile("\\b"+java.util.regex.Pattern.quote(name.equals("<init>")?owner:name)+"\\s*\\(").matcher(content);
                            if(matcher.find((int)pos))line=(int)u.getLineMap().getLineNumber(matcher.start());
                        }catch(Exception e){throw new IllegalStateException(e);}
                        decls.put(method,new Decl(file,owner,name,line));
                        scan(m.getBody(),method);return null;
                    }
                    void edge(Element a){
                        var b=trees.getElement(getCurrentPath());
                        if(a==null||b==null||trees.getSourcePositions().getEndPosition(u,getCurrentPath().getLeaf())<0)return;
                        up.computeIfAbsent(b,k->new HashSet<>()).add(a);
                        down.computeIfAbsent(a,k->new HashSet<>()).add(b);
                    }
                    public Void visitMethodInvocation(MethodInvocationTree t,Element a){edge(a);return super.visitMethodInvocation(t,a);}
                    public Void visitNewClass(NewClassTree t,Element a){edge(a);return super.visitNewClass(t,a);}
                }.scan(u,null);
            }
        }
    }
    static List<String> solve(Task task){
        var edges=task.direction.equals("impact")?up:down;
        var seeds=decls.keySet().stream().filter(e->(decls.get(e).owner+"."+decls.get(e).method).equals(task.root)).toList();
        Verify.check(seeds.size()==1,seeds);
        var visited=new HashSet<>(seeds);
        var layer=new HashSet<>(seeds);
        var answers=new TreeSet<String>();
        for(int depth=1;depth<=task.depth;depth++){
            var next=new HashSet<Element>();
            for(var e:layer)for(var n:edges.getOrDefault(e,Set.of())){
                if(!decls.containsKey(n)||!visited.add(n))continue;
                next.add(n);
                var d=decls.get(n);
                if(task.filter.startsWith("!")?!d.file.startsWith(task.filter.substring(1)):d.file.startsWith(task.filter)){
                    answers.add(Path.of(d.file).getFileName().toString().replace(".java","")+":"+d.line+":"+depth);
                    System.out.println(task.root+" "+d+" "+depth);
                }
            }
            layer=next;
        }
        return List.copyOf(answers);
    }
    public static void main(String[] args)throws Exception{
        scan(Path.of(args[0]).toAbsolutePath());
        var expected=new TreeMap<String,List<String>>();
        for(int i=0;i<tasks.size();i++)expected.put("ABCDE".substring(i,i+1),solve(tasks.get(i)));
        Lucene.out.toFile().mkdirs();
        Bench.JSON.writerWithDefaultPrettyPrinter().writeValue(Lucene.out.resolve("expected.json").toFile(),expected);
    }
}
