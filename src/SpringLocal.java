import java.io.*;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

/** Fast local lookup for immutable, explicitly selected revisions. Never reads a conversation. */
class SpringLocal {
    static String normalize(String command){
        var parts=command.strip().replaceFirst(" depth(=| )([1-6])([ ]|$)"," $2$3").split("\\s+");
        if(parts.length<2||parts.length>4||!Set.of("impact","trace","references").contains(parts[0])
            ||!parts[1].matches("[a-zA-Z0-9_.$<>]+")||parts.length>=3&&!parts[2].matches("[1-6]")
            ||parts.length==4&&!parts[3].equals("sameFile"))
            throw new IllegalArgumentException("Expected impact|trace|references Class.method [1-6] [sameFile]");
        return String.join(" ",parts);
    }
    static String ask(String repo,String request)throws Exception{
        String scope=SpringSources.scope(repo);
        var file=Path.of(System.getProperty("graph.cacheHome",System.getProperty("graph.home",".")),"target","last-lookup",scope);
        if(request.equals("resume")){
            if(!isRegularFile(file))throw new IllegalArgumentException("No prior lookup on "+scope);
            request=readString(file);
        }
        var commands=Arrays.stream(request.split(";")).map(SpringLocal::normalize).toList();
        String response;
        if(!Boolean.getBoolean("graph.live")&&isRegularFile(SpringSnapshot.location(scope))){
            var snapshot=new SpringSnapshot(scope);
            boolean details=Boolean.getBoolean("graph.details");
            var answers=commands.stream().map(q->snapshot.query(q,details)).toList();
            response=details?String.join("\n\n",answers):"["+String.join(",",answers)+"]";
        }else response=SpringQuick.lookup(scope,commands);
        createDirectories(file.getParent());
        var tmp=createTempFile(file.getParent(),"last",".txt");
        writeString(tmp,String.join(";",commands));
        move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        return scope+"\n"+String.join(" | ",commands)+"\n"+response;
    }
    public static void main(String[] args)throws Exception{
        if(args.length<1)throw new IllegalArgumentException("Choose spring or clinic");
        if(args.length>1){System.out.println(ask(args[0],String.join(" ",Arrays.copyOfRange(args,1,args.length))));return;}
        var reader=new BufferedReader(new InputStreamReader(System.in));
        for(String line;(line=reader.readLine())!=null;){
            if(line.equals("quit"))break;
            try{System.out.println(ask(args[0],line));}
            catch(Exception e){System.err.println("Lookup failed: "+e.getMessage());}
        }
    }
}
