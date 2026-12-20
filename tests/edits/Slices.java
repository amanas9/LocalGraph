import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
/** Experimental MCP adapter. Only explicitly indexed Java sources are eligible. */
final class Slices {
    static String read(Workspace w,String q)throws Exception{
        var graph=w.sync(null,false).graph();
        if(q.isBlank()||q.length()>2000)throw new IllegalArgumentException();
        var paths=new LinkedHashSet<String>();
        var neighbors=new TreeSet<String>();
        var words=Pattern.compile("\\b[A-Z][a-zA-Z0-9_$]*\\b").matcher(q);
        while(words.find()){
            String name=words.group();
            for(var file:graph.facts.keySet())if(file.endsWith("/"+name+".java")||file.equals(name+".java"))paths.add(file);
        }
        for(var path:paths)for(var d:graph.facts.get(path).defs())
            for(var edges:List.of(graph.up,graph.down))
                for(String id:edges.getOrDefault(d.id(),Set.of()))neighbors.add(graph.nodes.get(id).file());
        paths.addAll(neighbors);
        var text=new StringBuilder();
        for(String path:paths){
            var file=w.root.resolve(path);
            if(!file.toRealPath().equals(file))throw new IllegalArgumentException();
            var lines=Files.readAllLines(file);
            StringBuilder block=new StringBuilder(path+"\n");
            boolean comment=false;
            for(String line:lines){
                String t=line.strip();
                if(t.startsWith("/*"))comment=true;
                if(comment){if(t.contains("*/"))comment=false;continue;}
                if(t.isBlank()||t.startsWith("package ")||t.startsWith("import ")||t.startsWith("//"))continue;
                block.append(line.stripTrailing()).append('\n');
            }
            if(text.length()+block.length()>9500){text.append("More files omitted. Narrow the query.");break;}
            text.append(block);
        }
        if(paths.isEmpty())return graph.ask(q);
        return text.toString();
    }
}
