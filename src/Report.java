import java.nio.file.*;
import java.util.*;

class Report {
    static final Path dir=Path.of("results");
    record Run(int[] tokens,int calls,int ms,int passed){}
    static Run read(String arm,int trial)throws Exception{
        var tasks=Bench.JSON.readTree(dir.resolve(arm+trial+".json").toFile());
        int[] totals=new int[Bench.tasks.size()];
        int calls=0,ms=0,passed=0,i=0;
        for(var task:tasks){
            var key=Bench.tasks.get(i);
            Verify.check(task.path("task").equals(Bench.JSON.valueToTree(key)),key);
            for(var call:task.path("calls")){
                int count=Bench.ENC.countTokensOrdinary(call.get("response").asText());
                Verify.check(count==call.path("tokens").asInt(),call);
                totals[i]+=count;
                calls++;
            }
            Verify.check(totals[i]==task.get("tokens").asInt(),i);
            if(task.get("pass").asBoolean()&&task.get("answer").equals(Bench.JSON.valueToTree(key.expected().split(" "))))passed++;
            ms+=task.get("ms").asInt();
            i++;
        }
        Verify.check(i==totals.length,arm);
        return new Run(totals,calls,ms,passed);
    }
    static String percent(int a,int b){
        return String.format(Locale.ROOT,"%+.1f%%",100.0*(a-b)/a);
    }
    static void row(StringBuilder s,String title,int a,int b){
        s.append("| "+title+" | "+a+" | "+b+" | "+percent(a,b)+" |\n");
    }
    public static void main(String[] args)throws Exception{
        int discovery=Files.readAllLines(dir.resolve("setup.jsonl")).stream().mapToInt(Bench.ENC::countTokensOrdinary).sum();
        var summary=new StringBuilder("# LocalGraph benchmark\n\nFixture `"+Bench.REV+"` with jtokkit 1.1.0 CL100K_BASE. Positive savings mean fewer graph tokens.\n\n");
        var timing=new StringBuilder("\n| Arm | Passed | Calls per suite | First suite ms | Warm median ms | Warm range ms |\n|---|---|---|---|---|---|\n");
        List<Run> arms=new ArrayList<>();
        for(String arm:List.of("baseline","graph")){
            var first=read(arm,0);
            arms.add(first);
            int passed=first.passed;
            int[] times=new int[3];
            for(int i=1;i<=3;i++){
                var r=read(arm,i);
                passed+=r.passed;
                Verify.check(Arrays.equals(r.tokens,first.tokens)&&r.calls==first.calls,"nonrepeatable "+arm);
                times[i-1]=r.ms;
            }
            Arrays.sort(times);
            timing.append("| "+arm+" | "+passed+"/20 | "+first.calls+" | "+first.ms+" | "+times[1]+" | "+times[0]+"–"+times[2]+" |\n");
        }
        var a=arms.getFirst().tokens;
        var b=arms.getLast().tokens;
        summary.append("| Tool outputs | Git | SCIP + Neo4j MCP | Savings |\n|---|---:|---:|---:|\n");
        for(int i=0;i<a.length;i++)row(summary,Bench.tasks.get(i).prompt(),a[i],b[i]);
        int x=Arrays.stream(a).sum(),y=Arrays.stream(b).sum();
        row(summary,"One suite after discovery",x,y);
        row(summary,"First suite including discovery",x,y+discovery);
        row(summary,"Four suites sharing discovery",4*x,4*y+discovery);
        summary.append(timing).append("\nAll four suites produced identical token counts within each arm. MCP initialization and tool listing added "+discovery+" tokens and two calls once. ");
        if(x>y)summary.append("The first cumulative reduction occurs at suite "+(discovery/(x-y)+1)+" if discovery is shared. ");
        summary.append("Times sum task durations including edits and tests. First means first measured in process, with no cache flush. Setup, indexing and discovery are separate. See [method and limitations](../README.md).\n");
        Files.writeString(dir.resolve("REPORT.md"),summary);
        System.out.print(summary);
    }
}
