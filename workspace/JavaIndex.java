import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.lang.model.element.*;
import javax.tools.*;
import java.nio.file.*;
import java.util.*;
import org.scip_code.scip.Index;
import org.scip_code.scip_java.javac.ScipPlugin;

/** The installed SCIP plugin supplies identities, definitions and references.
 * javac syntax distinguishes invocations from other occurrences. */
final class JavaIndex {
    record Def(String id,String name,int line,String route,boolean test){}
    record Use(String from,String to,int line){}
    record Bean(String type,List<String> provides,List<String> needs){}
    record Facts(String shape,List<Def> defs,List<Use> uses,List<Bean> beans){}
    record MethodSite(long start,long end,String name,String route,boolean test){}
    record CallSite(MethodSite method,long start,long end){}
    record Symbol(String id,int line,long offset,boolean def){}
    static final class Unit {
        final List<MethodSite> methods=new ArrayList<>();
        final List<CallSite> calls=new ArrayList<>();
        final List<Bean> beans=new ArrayList<>();
        final String shape;
        final String source;
        final long[] lines;
        Unit(CompilationUnitTree u,SourcePositions pos)throws Exception{
            source=u.getSourceFile().getCharContent(true).toString();
            lines=new long[(int)u.getLineMap().getLineNumber(source.length())+1];
            for(int i=1;i<lines.length;i++)lines[i]=u.getLineMap().getStartPosition(i);
            var skeleton=new StringBuilder(source);
            var ranges=new ArrayList<int[]>();
            new TreeScanner<Void,Void>(){
                public Void visitMethod(MethodTree m,Void v){
                    if(m.getBody()!=null){
                        int a=(int)pos.getStartPosition(u,m.getBody()),b=(int)pos.getEndPosition(u,m.getBody());
                        if(a>=0&&b>a)ranges.add(new int[]{a,b});
                    }
                    return null;
                }
            }.scan(u,null);
            for(var r:ranges.reversed())skeleton.replace(r[0],r[1],"{}");
            shape=LocalGraph.hash(skeleton.toString());
        }
        void inspect(JavacTask task,Trees trees,CompilationUnitTree u,String file){
            var pos=trees.getSourcePositions();
            new TreePathScanner<Void,MethodSite>(){
                String type(Element e){return task.getTypes().erasure(e.asType()).toString();}
                public Void visitClass(ClassTree c,MethodSite owner){
                    if(trees.getElement(getCurrentPath()) instanceof TypeElement repository&&repository.getKind()==ElementKind.INTERFACE
                        &&repository.getInterfaces().stream().anyMatch(i->i.toString().startsWith("org.springframework.data."))){
                        beans.add(new Bean(type(repository)+" (Spring Data proxy)",List.of(type(repository)),List.of()));
                    }
                    if(trees.getElement(getCurrentPath()) instanceof TypeElement t&&spring(t,"Service","Repository","Controller","RestController","Component")){
                        var provides=new ArrayList<String>();
                        provides.add(type(t));
                        for(var i:t.getInterfaces())provides.add(task.getTypes().erasure(i).toString());
                        var needs=new ArrayList<String>();
                        long ctors=t.getEnclosedElements().stream().filter(x->x.getKind()==ElementKind.CONSTRUCTOR).count();
                        for(var el:t.getEnclosedElements()){
                            boolean injected=spring(el,"Autowired")||annotated(el,"jakarta.inject.Inject");
                            if(el.getKind()==ElementKind.FIELD&&injected)needs.add(type(el));
                            if(el instanceof ExecutableElement ex&&(injected||el.getKind()==ElementKind.CONSTRUCTOR&&ctors==1))
                                for(var p:ex.getParameters())needs.add(type(p));
                        }
                        beans.add(new Bean(type(t),provides,needs));
                    }
                    return super.visitClass(c,null);
                }
                public Void visitMethod(MethodTree m,MethodSite parent){
                    if(!(trees.getElement(getCurrentPath()) instanceof ExecutableElement el))return null;
                    var owner=el.getEnclosingElement();
                    long start=pos.getStartPosition(u,m);
                    long end=m.getBody()==null?pos.getEndPosition(u,m):pos.getStartPosition(u,m.getBody());
                    if(start<0||end<=start)return null;
                    boolean test=("/"+file).contains("/src/test/")||annotated(el,"org.junit.jupiter.api.Test")||annotated(el,"org.junit.Test");
                    var site=new MethodSite(start,end,owner.getSimpleName()+"."+m.getName(),route(owner,el),test);
                    methods.add(site);
                    scan(m.getBody(),site);
                    return null;
                }
                void call(Tree n,MethodSite method){
                    if(method!=null)calls.add(new CallSite(method,pos.getStartPosition(u,n),pos.getEndPosition(u,n)));
                }
                public Void visitMethodInvocation(MethodInvocationTree n,MethodSite m){
                    call(n.getMethodSelect(),m);return super.visitMethodInvocation(n,m);
                }
                public Void visitNewClass(NewClassTree n,MethodSite m){
                    call(n.getIdentifier(),m);return super.visitNewClass(n,m);
                }
            }.scan(u,null);
        }
        Facts join(Path shard,String file)throws Exception{
            var symbols=new ArrayList<Symbol>();
            var documents=Index.parseFrom(Files.readAllBytes(shard)).getDocumentsList();
            if(documents.size()!=1||!documents.getFirst().getRelativePath().equals(file))throw new IllegalStateException("Wrong SCIP document "+file);
            for(var o:documents.getFirst().getOccurrencesList()){
                String id=o.getSymbol();
                if(!o.hasSingleLineRange())continue;
                var r=o.getSingleLineRange();
                int line=r.getLine()+1;
                if(id.startsWith("local ")){
                    if((o.getSymbolRoles()&1)==0)continue;
                    String token=source.substring((int)lines[line]+r.getStartCharacter(),(int)lines[line]+r.getEndCharacter());
                    id=file+"::"+id+"#"+token+"().";
                }else if(!id.endsWith(")."))continue;
                symbols.add(new Symbol(id,line,lines[line]+r.getStartCharacter(),(o.getSymbolRoles()&1)!=0));
            }
            var defs=new ArrayList<Def>();
            var owners=new HashMap<MethodSite,String>();
            for(var m:methods){
                String name=m.name.substring(m.name.lastIndexOf('.')+1);
                String marker="#"+(name.equals("<init>")?"`<init>`":name)+"(";
                for(var s:symbols)if(s.def&&s.id.contains(marker)&&s.offset>=m.start&&s.offset<m.end
                        &&(m.name.startsWith(".")==s.id.contains("::local "))){
                    String label=m.name.startsWith(".")?Path.of(file).getFileName().toString().replace(".java","")+"$anonymous"+s.line+m.name:m.name;
                    defs.add(new Def(s.id,label,s.line,m.route,m.test));owners.put(m,s.id);break;
                }
            }
            var edges=new HashMap<Symbol,String>();
            for(var c:calls){
                Symbol last=null;
                for(var s:symbols)if(!s.def&&s.offset>=c.start&&s.offset<c.end&&(last==null||last.offset<s.offset))last=s;
                if(last!=null)edges.put(last,owners.get(c.method));
            }
            var uses=new ArrayList<Use>();
            for(var s:symbols)if(!s.def)uses.add(new Use(edges.get(s),s.id,s.line));
            return new Facts(shape,defs,uses,beans);
        }
    }
    static boolean annotated(Element e,String type){
        return e.getAnnotationMirrors().stream().anyMatch(a->a.getAnnotationType().toString().equals(type));
    }
    static boolean spring(Element e,String... names){
        for(var a:e.getAnnotationMirrors()){
            String type=a.getAnnotationType().toString();
            if(type.startsWith("org.springframework.")&&List.of(names).contains(type.substring(type.lastIndexOf('.')+1)))return true;
        }
        return false;
    }
    static String path(AnnotationMirror mapping){
        for(var pair:mapping.getElementValues().entrySet())if(Set.of("path","value").contains(pair.getKey().getSimpleName().toString())){
            if(pair.getValue().getValue() instanceof List<?> paths&&paths.size()==1)
                return ((AnnotationValue)paths.getFirst()).getValue().toString();
            return "?";
        }
        return "";
    }
    static String route(Element owner,Element method){
        String prefix="";
        for(var a:owner.getAnnotationMirrors())if(a.getAnnotationType().toString().equals("org.springframework.web.bind.annotation.RequestMapping"))prefix=path(a);
        for(var a:method.getAnnotationMirrors()){
            String type=a.getAnnotationType().toString();
            if(!type.startsWith("org.springframework.web.bind.annotation."))continue;
            String name=type.substring(type.lastIndexOf('.')+1);
            if(!name.matches("(Get|Post|Put|Delete|Patch|Request)Mapping"))continue;
            String verb=name.replace("Mapping","").toUpperCase(Locale.ROOT);
            if(verb.equals("REQUEST"))verb="ANY";
            return verb+" "+("/"+prefix+"/"+path(a)).replaceAll("/+","/");
        }
        return "";
    }
    static Map<String,Facts> compile(Path root,List<String> files,List<String> jars,Path classes,
                                      Map<String,Facts> previous)throws Exception{
        var compiler=ToolProvider.getSystemJavaCompiler();
        if(compiler==null)throw new IllegalStateException("Full JDK 21 required");
        var errors=new DiagnosticCollector<JavaFileObject>();
        Path output=previous==null?classes:Files.createTempDirectory(classes.getParent(),"delta-");
        try(var fm=compiler.getStandardFileManager(errors,Locale.ROOT,java.nio.charset.StandardCharsets.UTF_8)){
            var cp=new ArrayList<Path>();
            if(previous!=null)cp.add(classes);
            jars.stream().map(Path::of).forEach(cp::add);
            fm.setLocationFromPaths(StandardLocation.CLASS_PATH,cp);
            fm.setLocationFromPaths(StandardLocation.ANNOTATION_PROCESSOR_PATH,List.of());
            fm.setLocationFromPaths(StandardLocation.SOURCE_PATH,List.of());
            fm.setLocationFromPaths(StandardLocation.CLASS_OUTPUT,List.of(output));
            var task=(JavacTask)compiler.getTask(null,fm,errors,List.of("--release","21","-proc:none","-implicit:none","-g:lines"),
                    null,fm.getJavaFileObjectsFromPaths(files.stream().map(root::resolve).toList()));
            new ScipPlugin().init(task,"-targetroot:"+output,"-sourceroot:"+root);
            var trees=Trees.instance(task);
            var units=new LinkedHashMap<CompilationUnitTree,Unit>();
            var out=new TreeMap<String,Facts>();
            for(var u:task.parse()){
                String path=root.relativize(Path.of(u.getSourceFile().toUri())).toString();
                var info=new Unit(u,trees.getSourcePositions());
                if(previous!=null&&!info.shape.equals(previous.get(path).shape()))return null;
                units.put(u,info);
            }
            task.analyze();check(errors);
            var byPath=new TreeMap<String,Unit>();
            for(var entry:units.entrySet()){
                var u=entry.getKey();
                String path=root.relativize(Path.of(u.getSourceFile().toUri())).toString();
                entry.getValue().inspect(task,trees,u,path);
                byPath.put(path,entry.getValue());
            }
            task.generate();check(errors);
            for(var file:files){
                var info=byPath.get(file);
                Path shard=output.resolve("META-INF/scip").resolve(file+".scip");
                if(!Files.exists(shard)&&info.methods.isEmpty()&&info.beans.isEmpty())
                    out.put(file,new Facts(info.shape,List.of(),List.of(),List.of()));
                else out.put(file,info.join(shard,file));
            }
            return out;
        }finally{if(previous!=null)Workspace.discard(output);}
    }
    static void check(DiagnosticCollector<JavaFileObject> errors){
        for(var d:errors.getDiagnostics())if(d.getKind()==Diagnostic.Kind.ERROR)
            throw new IllegalStateException("Compilation failed at "+(d.getSource()==null?"?":d.getSource().getName())+
                ":"+d.getLineNumber()+" "+d.getMessage(Locale.ROOT));
    }
}
