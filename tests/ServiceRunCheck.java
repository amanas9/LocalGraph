import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Map.of;

/** Exercise the real queue, file writer, compiler and ledger without model usage. */
class ServiceRunCheck {
    static final String file="Value.java";
    static final String original="class Value { int get(){return 1;} }";
    static final String updated=original.replace("1","2");
    static class Trial extends Orchestrator {
        int tests,edits,reviews;
        String scenario;
        Trial(Workspace ws,String scenario,int retries){
            super(ws,"T1",new Plan(List.of(),List.of(file),List.of("unused"),retries));
            this.scenario=scenario;
        }
        String test(Path dir){
            tests++;
            return tests==1?"exit=1 regression failed":"exit=0 passed";
        }
        CodexAgent.Answer ask(Path dir,String role,String prompt)throws Exception{
            if(role.equals("implement")){
                edits++;
                var edit=switch(scenario){
                    case "invalid" -> new CodexAgent.Edit(file,"return 1","invalid java");
                    case "conflict" -> {
                        writeString(ws.root.resolve(file),original+" // concurrent edit");
                        yield new CodexAgent.Edit(file,"return 1","return 2");
                    }
                    default -> new CodexAgent.Edit(file,"return 1","return 2");
                };
                if(edits>1)ServiceCheck.contains(prompt,"exit=1");
                return new CodexAgent.Answer("pass","change",edits==1?List.of(edit):List.of());
            }
            if(role.equals("review"))reviews++;
            return new CodexAgent.Answer("pass","ok",List.of());
        }
    }
    static void check(boolean condition){ServiceCheck.check(condition,"orchestration check");}
    static void scenario(Path temp,String name,int retries)throws Exception{
        Path root=createDirectory(temp.resolve(name));
        var source=writeString(root.resolve(file),original);
        var ws=new Workspace(root);
        ws.sync(new Workspace.Config(ws.root.toString(),List.of("."),List.of()),true);
        Team.run(ws,"create",LocalGraph.json.valueToTree(of("goal","Change","symbol","Value.get","acceptance","Return 2")),true);
        var trial=new Trial(ws,name,retries);
        Exception failure=null;
        try{trial.run();}catch(Exception e){failure=e;}
        var status=trial.status();
        check(status.get("claimed").isEmpty());
        switch(name){
            case "retry" -> {
                if(failure!=null)throw failure;
                check(status.get("state").asText().equals("pending_approval"));
                check(trial.edits==2&&trial.tests==2&&trial.reviews==1);
                trial.run();
                check(trial.reviews==1&&readString(source).equals(updated));
            }
            case "budget" -> {
                check(failure!=null&&failure.getMessage().contains("budget"));
                check(trial.reviews==0&&trial.edits==1&&status.at("/ready/0").asText().equals("implement"));
            }
            case "invalid" -> check(failure!=null&&readString(source).equals(original)&&trial.tests==0&&trial.edits==1);
            case "conflict" -> check(failure!=null&&readString(source).endsWith("concurrent edit")&&trial.tests==0);
        }
        for(var edit:List.of(new CodexAgent.Edit("Other.java","x","y"),new CodexAgent.Edit(file,"a","b"),
                new CodexAgent.Edit(file,"absent","y"))){
            try{Orchestrator.proposed(trial.plan,of(file,"aa"),List.of(edit));throw new AssertionError("invalid edit");}
            catch(IllegalArgumentException expected){}
        }
    }
    public static void main(String[] args)throws Exception{
        Path temp=createTempDirectory(Path.of("target").toAbsolutePath(),"run-test-");
        System.setProperty("localgraph.state",temp.resolve("cache").toString());
        try{
            for(String name:List.of("retry","budget","invalid","conflict"))scenario(temp,name,name.equals("retry")?1:0);
            System.out.println("PASS retries, test gate, budget, restart, rollback, conflict, edit scope and exact matches");
        }finally{Workspace.discard(temp);}
    }
}
