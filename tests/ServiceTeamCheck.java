import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Map.of;

class ServiceTeamCheck {
    static Workspace ws;
    static int count;
    static void check(boolean ok,Object reason){
        if(!ok)throw new AssertionError(reason);
        count++;
    }
    static JsonNode task(String action,Map<String,String> args)throws Exception{
        // Reopen the workspace between requests to exercise durable handoffs.
        return LocalGraph.json.valueToTree(Team.run(new Workspace(ws.root),action,LocalGraph.json.valueToTree(args),true));
    }
    static void reject(String action,Map<String,String> args,String expected)throws Exception{
        try{task(action,args);throw new AssertionError(action);}
        catch(IllegalArgumentException e){check(e.getMessage().contains(expected),e);}
    }
    static Map<String,String> claim(String step,String actor){return of("id","T1","actor",actor,"step",step);}
    static Map<String,String> result(String step,String actor){return of("id","T1","actor",actor,"step",step,"text","Evidence for "+step);}
    static void finish(String step,String actor)throws Exception{
        task("claim",claim(step,actor));task("finish",result(step,actor));
    }
    static JsonNode rpc(boolean team,String method,Map<String,Object> params)throws Exception{
        return LocalGraph.json.valueToTree(LocalGraph.rpc(ws,LocalGraph.json.valueToTree(of("method",method,"params",params)),team));
    }
    static Map<String,String> claimAfter(String id,String step)throws Exception{
        task("claim",of("id",id,"step",step,"actor","planner"));
        return of("id",id,"step",step,"actor","planner","text","done");
    }
    static void run(Path temp)throws Exception{
        System.setProperty("localgraph.state",temp.resolve("cache").toString());
        Path root=createDirectory(temp.resolve("demo"));
        for(var f:List.of("Service","Store","Api","Worker","Audit")){
            copy(Path.of("fixture",f+".java"),root.resolve(f+".java"));
        }
        ws=new Workspace(root);
        ws.sync(new Workspace.Config(ws.root.toString(),List.of("."),List.of()),true);
        check(rpc(false,"tools/list",of()).get("tools").size()==1,"navigation changed");
        var schemas=rpc(true,"tools/list",of()).get("tools");
        check(schemas.size()==1+Team.tools.size()&&!schemas.toString().contains("task_approve"),schemas);
        var human=of("id","T1","text","Sign off");
        check(rpc(true,"tools/call",of("name","task_approve","arguments",human)).path("isError").asBoolean(),"exposed approval");
        var create=of("goal","Validate IDs","acceptance","Reject blank IDs","symbol","Service.validate");
        check(rpc(true,"tools/call",of("name","task_create","arguments",create)).toString().contains("testplan"),"plan");
        var context=of("id","T1","step","impact");
        check(task("context",context).get("graph").asText().contains("Api.submit"),"missing graph");
        reject("claim",claim("implement","dev"),"dependencies");
        task("claim",claim("impact","analyst"));
        task("claim",claim("testplan","qa"));
        reject("claim",claim("impact","other"),"claimed");
        reject("finish",result("impact","other"),"Claim");
        task("note",result("impact","analyst"));
        task("finish",result("impact","analyst"));
        task("release",result("testplan","qa"));
        task("claim",claim("testplan","qa"));
        task("recover",of("id","T1","step","testplan","text","Lost session"));
        finish("testplan","qa");
        task("create",create);
        check(task("context",of("id","T2","step","impact")).get("relatedHistory").size()>=2,"cross-ticket memory");
        check(task("recall",of("query","EVIDENCE FOR IMPACT")).size()==2,"recall");
        finish("implement","dev");
        task("claim",claim("verify","qa"));
        task("rework",result("verify","qa"));
        finish("implement","dev");finish("verify","qa");
        reject("claim",claim("review","dev"),"Reviewer");
        finish("review","peer");
        writeString(root.resolve("Service.java"),"\n",StandardOpenOption.APPEND);
        reject("approve",human,"Index changed");
        task("reopen",human);
        reject("approve",human,"Review required");
        finish("implement","dev");finish("verify","qa");finish("review","peer");
        check(task("approve",human).get("state").asText().equals("approved"),"signoff");
        reject("reopen",human,"Already approved");
        check(task("resume",of("id","T1")).get("results").size()==5,"lost results");
        var first=task("history",of("id","T1","offset","0"));
        check(first.path("nextOffset").asText().equals("10"),first);
        check(task("history",of("id","T1","offset","10")).get("events").size()>0,"missing page");
        reject("history",of("id","T1","offset","-1"),"Invalid offset");
        reject("list",of("extra","field"),"Expected fields");
        var other=new Workspace(createDirectory(temp.resolve("separate")));
        check(Team.run(other,"list",LocalGraph.json.createObjectNode(),true).equals(List.of()),"workspace leak");
        // Two independent CLI processes compete for the same work.
        var processes=new ArrayList<Process>();
        for(String actor:List.of("first","second")){
            processes.add(new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                "-Dlocalgraph.state="+temp.resolve("cache"),"-jar","target/localgraph/localgraph.jar","task",root.toString(),
                "claim",LocalGraph.json.writeValueAsString(of("id","T2","step","impact","actor",actor)))
                .redirectErrorStream(true).start());
        }
        int wins=0;
        for(var process:processes){
            String output=new String(process.getInputStream().readAllBytes());
            if(process.waitFor()==0)wins++;else check(output.contains("claimed"),output);
        }
        check(wins==1,"claim race");
        var owner=task("resume",of("id","T2")).at("/ticket/claimed/impact").asText();
        task("finish",of("id","T2","step","impact","actor",owner,"text","done"));
        task("finish",claimAfter("T2","testplan"));
        task("claim",of("id","T2","step","implement","actor","dev"));
        task("create",create);
        task("finish",claimAfter("T3","impact"));
        task("finish",claimAfter("T3","testplan"));
        reject("claim",of("id","T3","step","implement","actor","other"),"busy");
        System.out.println("Team checks passed: "+count);
    }
    public static void main(String[] args)throws Exception{
        var temp=createTempDirectory(Path.of("target").toAbsolutePath(),"team-test-");
        try{run(temp);}finally{Workspace.discard(temp);}
    }
}
