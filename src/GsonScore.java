import java.nio.file.*;
import java.util.*;
import com.fasterxml.jackson.databind.*;
import static java.nio.file.Files.*;

class GsonScore {
    static boolean checkEdit(Path dir)throws Exception{
        Path original=GsonTrial.prepare();
        var classes=createTempDirectory(Path.of("target"),"smoke").toAbsolutePath();
        var cmd=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","javac").toString(),"--release","21","-proc:none","-d",classes.toString()));
        try(var tree=walk(original.resolve("com"))){
            for(var path:tree.filter(Files::isRegularFile).toList()){
                String f=original.relativize(path).toString();
                String expected=readString(path);
                if(f.equals(GsonTrial.reader))expected=expected.replace("skipQuotedValue","skipQuotedString");
                if(!exists(dir.resolve(f))||!readString(dir.resolve(f)).equals(expected))return false;
                cmd.add(f);
            }
        }
        if(!Bench.run(dir,"git","ls-files","--others","--exclude-standard").isBlank())return false;
        cmd.add(Bench.ROOT.resolve("tests/GsonSmoke.java").toString());
        Bench.run(dir,cmd.toArray(String[]::new));
        return Bench.run(dir,GsonTrial.javaBin(),"-ea","-cp",classes.toString(),"GsonSmoke").strip().equals("PASS");
    }
    static void score(Path dir,String key)throws Exception{
        var mapper=Bench.JSON;
        var counts=new TreeMap<String,Integer>();
        JsonNode usage=null,answer=null;
        var tools=new ArrayList<String>();
        for(String line:readAllLines(Path.of(dir+".jsonl"))){
            var event=mapper.readTree(line);
            if(event.path("type").asText().equals("turn.completed"))usage=event.get("usage");
            if(!event.path("type").asText().equals("item.completed"))continue;
            var item=event.path("item");
            String type=item.path("type").asText();
            counts.merge(type,1,Integer::sum);
            if(type.equals("mcp_tool_call"))tools.add(item.path("server").asText()+"."+item.path("tool").asText()+" "+item.at("/arguments/name").asText()+" "+item.path("status").asText());
            if(item.path("phase").asText().equals("final_answer"))answer=mapper.readTree(item.get("text").asText());
        }
        Verify.check(usage!=null&&answer!=null,key);
        var reference=mapper.readTree(GsonIndex.expected);
        boolean edit=checkEdit(dir);
        int passed=0;
        for(String task:List.of("A","B","C","D","E"))
            if(reference.get(task).equals(answer.get(task))&&(!task.equals("E")||edit))passed++;
        var result=Map.of("trial",key,"usage",usage,"answer",answer,"passed",passed,"exactEditAndSmoke",edit,"elapsedMs",Long.parseLong(readString(Path.of(dir+".ms"))),"events",counts,"mcp",tools);
        System.out.println(result);
        mapper.writerWithDefaultPrettyPrinter().writeValue(GsonTrial.out.resolve(key+".json").toFile(),result);
        Verify.check(key.startsWith("graph")==!tools.isEmpty(),"unexpected graph usage");
    }
    public static void main(String[] args)throws Exception{
        for(int i=1;i<args.length;i++)score(Path.of("target",args[i]).toAbsolutePath(),args[0]+i);
    }
}
