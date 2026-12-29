import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

class Report {
    static Path out=Path.of("results/returns");
    static List<String[]> trials,roles;
    static String[] arms={"solo","team","memory"},labels={"One Codex agent","Team · no history","Team · Neo4j memory"};
    static String[] steps={"impact","testplan","implement","verify","review"};
    static StringBuilder html=new StringBuilder();
    static String esc(String v){return v.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    static void add(String str,Object... args){html.append(args.length==0?str:String.format(Locale.US,str,args));}
    static double[] values(int i,int col){
        return trials.stream().filter(t->t[0].endsWith(arms[i])).mapToDouble(t->Double.parseDouble(t[col])).sorted().toArray();
    }
    static void chart(String title,int col,String format){
        add("<section><h2>"+title+"</h2><p>Median &nbsp; · &nbsp; full range below</p>");
        double max=trials.stream().mapToDouble(r->Double.parseDouble(r[col])).max().orElseThrow();
        for(int i=0;i<3;i++){
            var v=values(i,col);
            add("<div class='pair'><b>%s</b><strong>"+format+"</strong></div>",labels[i],v[1]);
            add("<div class='track'><i class='a%d' style='width:%.3f%%'></i></div>",i,100*v[1]/max);
            add("<small>"+format+" – "+format+"</small>",v[0],v[2]);
        }
        add("</section>");
    }
    static List<String[]> rows(String file)throws Exception{
        return readAllLines(out.resolve(file)).stream().skip(1).map(s->s.split(",",-1)).toList();
    }
    public static void main(String[] args)throws Exception{
        boolean single=args.length>0&&args[0].equals("single");
        if(single){
            out=Path.of("results/returns-single");
            arms=new String[]{"plain","graph","recall"};
            labels=new String[]{"Source files","Source + code graph","Source + graph + memory"};
        }
        trials=rows("trials.csv");roles=rows("roles.csv");
        if(trials.size()!=9)throw new AssertionError("Incomplete run");
        add("""
        <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Spoke returns · Codex benchmark</title>
        <style>
        *{box-sizing:border-box}body{margin:0;background:#f3f5f2;color:#182e2c;font:15px/1.5 system-ui,sans-serif;font-variant-numeric:tabular-nums}
        main,article{width:min(1050px,92%);margin:auto}header{background:#123832;color:white;padding:43px 0}h1{font-size:clamp(30px,5vw,52px);letter-spacing:-.045em;line-height:1.1;margin:13px 0}h2{letter-spacing:-.03em;font-size:22px;margin:0}
        header p{color:#d5e7df}header b{letter-spacing:.15em;color:#cdf08a;font-size:12px}p{margin:6px 0 12px;color:#49645c}
        .grid{display:grid;grid-template-columns:1fr 1fr;gap:18px}section{background:white;border:1px solid #dae2dc;border-radius:15px;margin:20px 0 0;padding:24px;min-width:0}
        .pair{display:flex;justify-content:space-between;align-items:baseline;margin-top:16px}strong{font-size:19px}.track{background:#eef1ef;height:13px;margin:6px 0 2px;border-radius:4px}
        i{display:block;height:100%;border-radius:4px}.a0{background:#0d7963}.a1{background:#426db3}.a2{background:#925688}
        small{color:#647471}.scroll{overflow:auto}table{border-collapse:collapse;width:100%;white-space:nowrap;font-size:14px}td,th{border-bottom:1px solid #dfe7e2;padding:11px;text-align:right}th{color:#526961;font-size:12px}td:first-child,th:first-child{text-align:left}
        details{border-top:1px solid #dfe7e2;padding:12px 0}summary{cursor:pointer;font-weight:600;color:#135b50}
        pre{background:#132d2d;color:#ebf5ee;overflow:auto;padding:16px;border-radius:8px;font:13px/1.6 monospace}footer{padding:25px 0 45px;color:#5b7068}
        @media(max-width:760px){.grid{display:block}section{padding:16px}}@media print{section{break-inside:avoid}header{color:#163834;background:white}header b,header p{color:#163834}}
        </style>
        <header><article><b>LOCALGRAPH &nbsp; / &nbsp; SPOKE &nbsp; / &nbsp; JAVA 21</b>
        <h1>Customer returns benchmark</h1>
        <p>Three approaches, three rounds each. Every trial started with the same failing sale-linked returns test.</p></article></header><main>
        <div class="grid">
        """);
        chart("Tokens per task",6,"%,.0f");
        chart("Wall time",7,"%.2f s");
        add("</div><section><h2>Code quality</h2><p>Each patch faced 53 visible checks, nine withheld checks and the same 10,000 generated cases. The starting update method spanned 39 lines with a maximum control nesting of four.</p>");
        add("<div class='scroll'><table><tr><th>Approach</th><th>Passed all</th><th>Generated mismatches</th><th>Method lines</th><th>Max nesting</th></tr>");
        for(int i=0;i<3;i++){
            int good=0;
            for(var t:trials)if(t[0].endsWith(arms[i])&&t[1].equals("true")&&t[10].equals("53")&&t[11].equals("9")&&t[12].equals("0"))good++;
            var v=values(i,17);
            add("<tr><td>%s</td><td>%d / 3</td><td>%.0f</td><td>%.0f–%.0f</td><td>%.0f</td></tr>",labels[i],good,Arrays.stream(values(i,12)).sum(),v[0],v[2],values(i,19)[2]);
        }
        add("</table></div><p>Method size and nesting describe maintainability trade-offs. Passing these cases does not prove that all behaviours are equivalent.</p></section>");
        if(single){
            add("<section><h2>Single-agent context cost</h2><p>Median counts per trial. Cached tokens are part of input. The last column includes initial setup and coordinator-run tests.</p><div class='scroll'><table><tr><th>Context</th><th>Input</th><th>Output</th><th>Extra total vs source</th><th>With setup</th></tr>");
            for(int i=0;i<3;i++)add("<tr><td>%s</td><td>%,.0f</td><td>%,.0f</td><td>%+,.0f</td><td>%.2f s</td></tr>",labels[i],values(i,3)[1],values(i,5)[1],values(i,6)[1]-values(0,6)[1],values(i,9)[1]);
        }else{
        add("<section><h2>Where the tokens went</h2><p>Mean tokens per role, rounded. These costs add across roles even when planning runs in parallel.</p><div class='scroll'><table><tr><th>Approach</th><th>Impact</th><th>Test plan</th><th>Implement</th><th>Verify</th><th>Review</th></tr>");
        for(int i=0;i<3;i++){
            add("<tr><td>%s</td>",labels[i]);
            for(String step:steps){
                int n=0;
                for(var r:roles)if(r[0].endsWith(arms[i])&&r[1].equals(step))n+=Integer.parseInt(r[5]);
                if(n==0)add("<td>—</td>");else add("<td>%,.0f</td>",n/3.0);
            }
            add("</tr>");
        }
        }
        add("</table></div><p>%.0f memory sessions received earlier stock decisions. %.0f explicitly cited them. The other two approaches had no prior ticket history.</p></section>",Arrays.stream(values(2,13)).sum(),Arrays.stream(values(2,14)).sum());
        add("<section><h2>Trials in execution order</h2><p>Tokens include cached input once. Setup covers indexing and board initialization, separately from wall time.</p><div class='scroll'><table><tr><th>Trial</th><th>Calls</th><th>Input</th><th>Cached</th><th>Output</th><th>Total</th><th>Wall (s)</th><th>Setup (s)</th></tr>");
        for(var t:trials){
            add("<tr><td>%s</td>",t[0]);
            for(int c=2;c<=6;c++)add("<td>%,d</td>",Integer.parseInt(t[c]));
            add("<td>%s</td><td>%s</td></tr>",t[7],t[8]);
        }
        add("</table></div></section><section><h2>Review the actual patches</h2><p>Expand a trial to inspect the changes to StoreApp.java.</p>");
        for(var t:trials)add("<details><summary>%s · +%s / −%s lines</summary><pre>%s</pre></details>",t[0],t[15],t[16],esc(readString(out.resolve("patches/"+t[0]+".diff"))));
        add("""
        </section><footer>Codex gpt-6.3-astra · low effort · single backend task. Solo used one implementation role with coordinator-run tests. Both teams shared current work through Neo4j. Only the memory team could retrieve the earlier stock ticket. Browser work, fixture copying and independent scoring are excluded. Three rounds do not establish a general speed advantage.</footer></main></html>
        """);
        String page=html.toString();
        if(single)page=page.replace("Customer returns benchmark","One Codex agent, three context options")
            .replace("Three approaches, three rounds each.","Three rounds per configuration.")
            .replace("Both teams shared current work through Neo4j. Only the memory team could retrieve the earlier stock ticket.","Both graph configurations used the same impact lookup. Only the memory configuration had access to the earlier inventory ticket. All runs received the same source files.");
        writeString(out.resolve("benchmark.html"),page);
    }
}
