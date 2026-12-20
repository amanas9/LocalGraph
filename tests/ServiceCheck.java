import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

class ServiceCheck {
    static void check(boolean ok,Object detail){if(!ok)throw new AssertionError(detail);}
    static void contains(String data,String term){check(data.contains(term),data+" lacks "+term);}
    static Path source(Path root,String name,String text)throws Exception{
        var file=root.resolve(name);createDirectories(file.getParent());return writeString(file,text);
    }
    static void same(Workspace ws,Navigation graph)throws Exception{
        var clean=ws.sync(null,true).graph();
        check(clean.nodes.equals(graph.nodes)&&clean.up.equals(graph.up)&&clean.refs.equals(graph.refs),"incremental divergence");
    }
    public static void main(String[] args)throws Exception{
        Path temp=createTempDirectory(Path.of("target").toAbsolutePath(),"service checks ");
        Path root=createDirectory(temp.resolve("demo service"));
        System.setProperty("localgraph.state",temp.resolve("cache").toString());
        var ws=new Workspace(root);
        String base="core/src/main/java/p/target/";
        source(root,base+"Port.java","""
            package p.target;
            interface Port { void send(); }
            """);
        var impl=source(root,base+"Impl.java","""
            package p.target;
            import org.springframework.stereotype.Service;
            @Service class Impl implements Port {
                public void send() {}
                static void log(int n) {}
                static void log(String text) {}
            }
            """);
        String controller="""
            package p.target;
            import org.springframework.web.bind.annotation.*;
            @RestController @RequestMapping("/v1") class Api {
                private final Port port;
                Api(Port port){this.port=port;}
                @GetMapping("/send") void submit(){ port.send(); Impl.log(1); }
            }
            """;
        Path api=source(root,"web/src/main/java/p/target/Api.java",controller);
        Path test=source(root,"web/src/test/java/p/target/ApiTest.java","""
            package p.target;
            class ApiTest { void sendTest(){ new Api(new Impl()).submit(); } }
            """);
        Path external=source(temp,"Other.java","not java");
        createSymbolicLink(root.resolve(base+"Other.java"),external);
        var cp=new ArrayList<String>();
        try(var jars=list(Path.of("target/spring-deps").toRealPath())){jars.sorted().forEach(p->cp.add(p.toString()));}
        var cfg=new Workspace.Config(root.toString(),List.of("core/src/main/java","web/src/main/java","web/src/test/java"),cp);
        var full=ws.sync(cfg,false);
        check(full.compiled()==4,full.files());
        var nav=full.graph();
        contains(nav.ask("Which tests are affected by Port.send?"),"ApiTest.sendTest");
        contains(nav.ask("Which endpoints call Port.send?"),"GET /v1/send");
        contains(nav.ask("beans Api"),"candidates=[p.target.Impl]");
        contains(nav.ask("Who calls Impl.log?"),"Multiple matches");
        contains(nav.ask("Who calls Impl.log@5?"),"Api.submit");
        contains(nav.ask("Who calls Impl.log@6?"),"No indexed");
        contains(nav.ask("trace Api.submit 1"),"Port.send");
        contains(nav.ask("references Port.send"),"Api.java:6");
        contains(nav.ask("impact Impl.send 2"),"No indexed");
        check(ws.sync(null,false).compiled()==0,"expected cache hit");
        check(new Workspace(root).sync(null,false).graph().ask("trace Api.submit").equals(nav.ask("trace Api.submit")),"restart");
        writeString(api,controller.replace("port.send(); Impl.log(1);","Impl.log(\"new\");"));
        var delta=ws.sync(null,false);
        check(delta.compiled()==1&&delta.mode().equals("delta"),delta.mode());
        contains(delta.graph().ask("callers Impl.log@6"),"Api.submit");
        contains(delta.graph().ask("callers Impl.log@5"),"No indexed");
        contains(delta.graph().ask("tests Port.send"),"No indexed");
        same(ws,delta.graph());
        var before=readString(ws.dir.resolve("state.json"));
        writeString(api,controller.replace("port.send();","unknown();"));
        try{ws.sync(null,false);throw new AssertionError("broken source accepted");}catch(IllegalStateException expected){}
        check(before.equals(readString(ws.dir.resolve("state.json"))),"failed write changed snapshot");
        writeString(api,controller);
        contains(ws.sync(null,false).graph().ask("tests Port.send"),"sendTest");
        writeString(impl,readString(impl).replace("void log(int","void log(long"));
        check(ws.sync(null,false).compiled()==4,"signature requires full recheck");
        delete(test);
        var deleted=ws.sync(null,false);
        check(deleted.mode().equals("full"),"deletion");
        contains(deleted.graph().ask("tests Port.send"),"No indexed");
        source(root,base+"Another.java","package p.target; class Another { void use(){ Impl.log(2); }}");
        var added=ws.sync(null,false);
        check(added.compiled()==4,"addition");
        contains(added.graph().ask("impact Impl.log@5 2"),"Another.use");
        System.setProperty("localgraph.strict","true");
        ws.sync(null,false);
        var timestamp=getLastModifiedTime(api);
        writeString(api,controller.replace("Impl.log(1)","Impl.log(2)"));
        setLastModifiedTime(api,timestamp);
        check(ws.sync(null,false).compiled()==1,"strict missed a same-size edit");
        System.clearProperty("localgraph.strict");
        ws.sync(null,false);
        writeString(api,controller.replace("port.send();",""));
        var readers=new ArrayList<Process>();
        for(int i=0;i<3;i++)readers.add(new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
            "-Dlocalgraph.state="+temp.resolve("cache"),"-jar","target/localgraph/localgraph.jar","ask",root.toString(),"callers Port.send")
            .redirectErrorStream(true).start());
        for(var p:readers){
            String output=new String(p.getInputStream().readAllBytes());
            check(p.waitFor()==0&&output.strip().equals("No indexed matches"),output);
        }
        System.out.println("PASS preserved timestamp edit and three concurrent agent processes");
        try{ws.sync(new Workspace.Config(root.toString(),List.of(".."),cp),false);throw new AssertionError("source escape");}catch(IllegalArgumentException expected){}
        var other=new Workspace(createDirectory(temp.resolve("other")));
        try{other.sync(null,false);throw new AssertionError("wrong service");}catch(IllegalArgumentException expected){}
        System.out.println("PASS source isolation, Spring routes, injection candidates, impact, overloads, restart, body edit, rebuild equality, compiler failure, signatures, deletion and addition");
        Workspace.discard(temp);
    }
}
