import java.nio.file.*;
import java.util.*;
import java.security.MessageDigest;
import static java.nio.file.Files.*;

class SpringQuick {
    static Path cache(String scope,String q)throws Exception{
        String id=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("v2\n"+scope+"\n"+q).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return Path.of(System.getProperty("graph.cacheHome",System.getProperty("graph.home",".")),"target","answers",scope,id);
    }
    static String lookup(String scope,List<String> queries)throws Exception{
        if(queries.isEmpty()||queries.size()>10)throw new IllegalArgumentException();
        var values=new LinkedHashMap<String,String>();
        var missing=new LinkedHashSet<String>();
        for(String q:queries){
            Path file=cache(scope,q);
            if(isRegularFile(file))values.put(q,readString(file));else missing.add(q);
        }
        if(!missing.isEmpty()){
            var results=Graph.JSON.readTree(SpringTools.fetch(scope,List.copyOf(missing),true));
            int i=0;
            for(String q:missing){
                var v=results.get(i++);values.put(q,v.toString());
                if(!v.isArray())continue;
                Path file=cache(scope,q);
                var tmp=createTempFile(createDirectories(file.getParent()),"writing",".json");
                writeString(tmp,v.toString());move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return "["+String.join(",",queries.stream().map(values::get).toList())+"]";
    }
    public static void main(String[] args)throws Exception{
        System.out.println(lookup(SpringSources.scope(args[0]),List.of(args).subList(1,args.length)));
    }
}
