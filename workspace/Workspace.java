import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.nio.file.StandardOpenOption.*;

/** All artifacts stay outside the checkout. A per-worktree lock protects writers and readers. */
final class Workspace {
    record Config(String root,List<String> sources,List<String> jars){}
    record State(String version,Config config,Map<String,String> stamps,String classes,String graph){}
    record Result(String mode,int compiled,int files,Navigation graph){}
    final Path root,dir;
    Workspace(Path repo)throws Exception{
        root=repo.toRealPath();
        if(!isDirectory(root)||root.getParent()==null)throw new IllegalArgumentException("Choose a project directory");
        Path base=Path.of(System.getProperty("localgraph.state",System.getProperty("user.home")+"/.localgraph-workspaces")).toAbsolutePath();
        if(base.normalize().startsWith(root))throw new IllegalArgumentException("Cache must be outside the checkout");
        createDirectories(base);
        dir=base.toRealPath().resolve(LocalGraph.hash(root.toString()));
        if(dir.startsWith(root)||isSymbolicLink(dir))throw new IllegalArgumentException("Choose private cache storage outside the repository");
        createDirectories(dir);
        if(getFileStore(dir).supportsFileAttributeView("posix"))setPosixFilePermissions(dir,PosixFilePermissions.fromString("rwx------"));
    }
    static final Set<String> skip=Set.of(".git",".gradle",".idea","node_modules","target","build","out",".mvn");
    Map<String,String> scan(Config c)throws Exception{
        var stamps=new TreeMap<String,String>();
        for(String s:c.sources){
            Path path=root.resolve(s).normalize();
            if(!path.startsWith(root)||!path.toRealPath().equals(path)||!isDirectory(path))
                throw new IllegalArgumentException("Invalid or symlinked source root "+s);
            walkFileTree(path,new SimpleFileVisitor<>(){
                public FileVisitResult preVisitDirectory(Path p,BasicFileAttributes a){
                    return !p.equals(path)&&skip.contains(p.getFileName().toString())&&!("/"+root.relativize(p)).contains("/java/")?FileVisitResult.SKIP_SUBTREE:FileVisitResult.CONTINUE;
                }
                public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{
                    if(a.isRegularFile()&&p.toString().endsWith(".java")){
                        String file=root.relativize(p).toString();
                        if(file.chars().anyMatch(Character::isISOControl))throw new IOException("Unsupported source filename");
                        stamps.put(file,stamp(p,a));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        if(stamps.isEmpty())throw new IllegalArgumentException("No Java sources selected");
        for(String jar:c.jars){
            Path p=Path.of(jar);
            if(!p.isAbsolute()||!jar.endsWith(".jar")||!isRegularFile(p))throw new IOException("Expected a local JAR "+jar);
            stamps.put(jar,stamp(p,readAttributes(p,BasicFileAttributes.class)));
        }
        return stamps;
    }
    static String stamp(Path p,BasicFileAttributes a)throws IOException{
        String stamp=a.fileKey()+"/"+a.size()+"/"+a.lastModifiedTime();
        if(!Boolean.getBoolean("localgraph.strict"))return stamp;
        try{
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            try(var input=new java.security.DigestInputStream(newInputStream(p),digest)){
                input.transferTo(OutputStream.nullOutputStream());
            }
            return stamp+"/"+HexFormat.of().formatHex(digest.digest());
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static void discard(Path path)throws IOException{
        if(!exists(path))return;
        try(var paths=walk(path)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())deleteIfExists(p);}
    }
    synchronized Result sync(Config init,boolean force)throws Exception{
        try(var channel=FileChannel.open(dir.resolve("lock"),CREATE,WRITE);var lock=channel.lock()){
            var manifest=dir.resolve("state.json");
            State old=isRegularFile(manifest)?LocalGraph.json.readValue(manifest.toFile(),State.class):null;
            if(old!=null&&(!old.classes.matches("classes-[0-9]+")||!old.graph.matches("graph-[0-9]+[.]bin")))
                throw new IOException("Invalid cache generation");
            if(init==null&&old==null)throw new IllegalArgumentException("Run init first");
            Config c=init!=null?init:old.config;
            if(!c.root.equals(root.toString()))throw new IOException("Wrong checkout");
            var stamps=scan(c);
            var sources=stamps.keySet().stream().filter(s->s.endsWith(".java")).toList();
            String version="v3-"+Runtime.version();
            boolean full=force||old==null||!version.equals(old.version)||!c.equals(old.config)
                ||!old.stamps.keySet().equals(stamps.keySet())||!isDirectory(dir.resolve(old.classes))
                ||!isRegularFile(dir.resolve(old.graph))||c.jars.stream().anyMatch(j->!stamps.get(j).equals(old.stamps.get(j)));
            var changed=full?sources:sources.stream().filter(f->!stamps.get(f).equals(old.stamps.get(f))).toList();
            if(changed.isEmpty())return new Result("reuse",0,sources.size(),open(old.graph));
            Map<String,JavaIndex.Facts> facts=null;
            if(!full){
                var prior=new TreeMap<>(open(old.graph).facts);
                var delta=JavaIndex.compile(root,changed,c.jars,dir.resolve(old.classes),prior);
                if(delta==null)full=true;
                else{prior.putAll(delta);facts=prior;}
            }
            Path classes=full?createTempDirectory(dir,"classes-"):dir.resolve(old.classes);
            Path graph=createTempFile(dir,"graph-",".bin");
            boolean committed=false;
            try{
                if(full)facts=JavaIndex.compile(root,sources,c.jars,classes,null);
                var nav=new Navigation(facts);
                nav.save(graph);
                if(!stamps.equals(scan(c)))throw new IOException("Sources changed during indexing. Retry");
                var state=new State(version,c,stamps,classes.getFileName().toString(),graph.getFileName().toString());
                var tmp=createTempFile(dir,"state-",".tmp");
                LocalGraph.json.writeValue(tmp.toFile(),state);
                move(tmp,manifest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                committed=true;
                cached=nav;generation=state.graph;
                if(old!=null){
                    if(!old.classes.equals(state.classes)&&old.classes.matches("classes-[0-9]+"))discard(dir.resolve(old.classes));
                    if(old.graph.matches("graph-[0-9]+\\.bin"))deleteIfExists(dir.resolve(old.graph));
                }
                return new Result(full?"full":"delta",full?sources.size():changed.size(),sources.size(),nav);
            }finally{
                if(!committed){deleteIfExists(graph);if(full)discard(classes);}
            }
        }
    }
    Navigation cached;
    String generation;
    Navigation open(String name)throws Exception{
        if(!name.equals(generation)){cached=Navigation.load(dir.resolve(name));generation=name;}
        return cached;
    }
}
