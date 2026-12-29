import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;
import static java.util.Locale.ROOT;

/** Collate measured logs; do not infer token counts from text lengths. */
class Collect {
    static Path root=Path.of("target/returns"),out=Path.of("results/returns");
    static void require(boolean ok){if(!ok)throw new AssertionError();}
    static String csv(Object... fields){
        return String.join(",",Arrays.stream(fields).map(Object::toString).toList());
    }
    static String fmt(double value){return String.format(ROOT,"%.3f",value);}
    public static void main(String[] args)throws Exception{
        var trials=new ArrayList<String>();
        var roles=new ArrayList<String>();
        trials.add("trial,completed,turns,input,cached_input,output,total,seconds,setup_s,including_setup_s,visible_checks,held_out_checks,generated_mismatches,prior_packets,citations,lines_added,lines_removed,update_lines,update_decisions,update_max_nesting");
        roles.add("trial,role,input,cached_input,output,total,prior_results,citation");
        out=Path.of(args[0]);
        for(String trial:Arrays.copyOfRange(args,1,args.length)){
            Path dir=root.resolve(trial);
            if(!exists(dir.resolve("result.json")))continue;
            var data=LocalGraph.json.readTree(dir.resolve("result.json").toFile());
            var scores=readAllLines(dir.resolve("score.log"));
            int visible=0,held=0,wrong=-1;
            for(String s:scores){
                if(s.startsWith("PASS ")){
                    int n=Integer.parseInt(s.split(" ")[1]);
                    if(s.contains("additional return"))held+=n;else visible+=n;
                }
                if(s.startsWith("valid="))wrong=Integer.parseInt(s.substring(s.lastIndexOf('=')+1));
            }
            var patch=readAllLines(out.resolve("patches/"+trial+".diff")).stream().skip(2).toList();
            var metrics=readAllLines(dir.resolve("metrics.csv")).stream().filter(s->s.startsWith("update,")).findFirst().orElseThrow().split(",");
            long total=0;
            try(var logs=list(root.resolve(data.get("run").asText()))){
                for(var d:logs.filter(Files::isDirectory).sorted().toList()){
                    var role=d.getFileName().toString().split("-")[0];
                    var packet=LocalGraph.json.readTree(readAllLines(d.resolve("prompt.txt")).getLast());
                    var history=packet.at("/assignment/relatedHistory");
                    if(trial.endsWith("plain"))require(packet.at("/assignment/graph").isMissingNode());
                    if(trial.endsWith("graph")||trial.endsWith("recall"))
                        require(packet.at("/assignment/graph").asText().contains("StoreApp.ledger"));
                    require(history.size()==(trial.endsWith("memory")||trial.endsWith("recall")?5:0));
                    for(var h:history)require(h.path("source").asText().equals("neo4j")&&h.at("/path/1").asText().equals("Inventory.adjust"));
                    var answer=LocalGraph.json.readTree(d.resolve("answer.json").toFile());
                    var cited=new ArrayList<String>();
                    for(var h:history)if(answer.get("summary").asText().contains(h.get("citation").asText()))cited.add(h.get("citation").asText());
                    for(String line:readAllLines(d.resolve("events.log"))){
                        if(!line.startsWith("{"))continue;
                        var ev=LocalGraph.json.readTree(line);
                        if(!"turn.completed".equals(ev.path("type").asText()))continue;
                        var u=ev.get("usage");
                        int in=u.get("input_tokens").asInt(),cached=u.get("cached_input_tokens").asInt(),tokens=u.get("output_tokens").asInt();
                        total+=in+tokens;
                        roles.add(csv(trial,role,in,cached,tokens,in+tokens,history.size(),String.join(" ",cited)));
                    }
                }
            }
            require(total==data.get("total").asLong());
            double seconds=data.get("seconds").asDouble(),setup=data.get("setupSeconds").asDouble();
            trials.add(csv(trial,data.get("finished"),data.get("turns"),data.get("input"),data.get("cached"),data.get("output"),total,
                fmt(seconds),fmt(setup),fmt(seconds+setup),visible,held,wrong,data.get("priorPackets"),data.get("citedPackets"),
                patch.stream().filter(x->x.startsWith("+")).count(),patch.stream().filter(x->x.startsWith("-")).count(),
                metrics[1],metrics[2],metrics[3]));
        }
        write(out.resolve("trials.csv"),trials);write(out.resolve("roles.csv"),roles);
        trials.forEach(System.out::println);
    }
}
