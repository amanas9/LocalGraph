import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import com.fasterxml.jackson.core.type.TypeReference;

final class Navigation {
    record Node(String file,JavaIndex.Def def){
        String label(){return def.name()+" "+file+":"+def.line();}
    }
    final Map<String,JavaIndex.Facts> facts;
    final Map<String,Node> nodes=new TreeMap<>();
    final Map<String,Set<String>> up=new HashMap<>(),down=new HashMap<>(),refs=new HashMap<>();
    final List<JavaIndex.Bean> beans=new ArrayList<>();
    final Map<String,Set<String>> names=new HashMap<>();
    static void add(Map<String,Set<String>> index,String key,String value){
        index.computeIfAbsent(key,k->new TreeSet<>()).add(value);
    }
    Navigation(Map<String,JavaIndex.Facts> facts){
        this.facts=facts;
        facts.forEach((file,f)->{
            beans.addAll(f.beans());
            for(var d:f.defs()){
                if(nodes.put(d.id(),new Node(file,d))!=null)throw new IllegalArgumentException("Duplicate SCIP method in "+file);
                add(refs,d.id(),file+":"+d.line());
                String name=d.name();
                add(names,"4"+name+"@"+d.line(),d.id());
                add(names,"3"+name,d.id());
                add(names,"2"+name.substring(name.lastIndexOf(".")+1),d.id());
                add(names,"1"+name.substring(0,name.lastIndexOf(".")),d.id());
            }
        });
        facts.forEach((file,f)->{
            for(var u:f.uses())if(nodes.containsKey(u.to())){
                add(refs,u.to(),file+":"+u.line());
                if(u.from()!=null&&nodes.containsKey(u.from())){
                    add(up,u.to(),u.from());add(down,u.from(),u.to());
                }
            }
        });
    }
    void save(Path path)throws Exception{LocalGraph.json.writeValue(path.toFile(),facts);}
    static Navigation load(Path path)throws Exception{
        return new Navigation(LocalGraph.json.readValue(path.toFile(),new TypeReference<TreeMap<String,JavaIndex.Facts>>(){}));
    }
    static final Pattern token=Pattern.compile("[\\p{javaJavaIdentifierStart}][\\p{javaJavaIdentifierPart}$]*(?:\\.(?:[\\p{javaJavaIdentifierPart}$]+|<init>))*(?:@[0-9]+)?");
    static final Pattern depth=Pattern.compile("(?:depth[ =]+|within |through |up to )([0-9]+)|([0-9]+)[ -](?:hop|level|call)|^\\w+ [^ ]+ ([0-9]+)$");
    static String bounded(Collection<String> lines){
        if(lines.isEmpty())return "No indexed matches";
        var result=new StringBuilder();int n=0;
        for(String line:lines){
            if(++n>30||result.length()+line.length()>3800){result.append("… truncated, narrow the query");break;}
            result.append(line.replaceAll("[\\p{Cntrl}]"," ")).append('\n');
        }
        return result.toString().strip();
    }
    String dependencies(String q){
        var lines=new TreeSet<String>();
        for(var b:beans)for(String type:b.needs()){
            String owner=b.type().substring(b.type().lastIndexOf('.')+1),name=type.substring(type.lastIndexOf('.')+1);
            if(!q.contains(owner)&&!q.contains(name)&&!q.equals("beans"))continue;
            var candidates=beans.stream().filter(x->x.provides().contains(type)).map(JavaIndex.Bean::type).sorted().toList();
            lines.add("inferred "+b.type()+" needs "+type+" candidates="+(candidates.isEmpty()?"unresolved":candidates));
        }
        return bounded(lines);
    }
    String ask(String question){
        if(question.isBlank()||question.length()>2000)throw new IllegalArgumentException("Provide a question up to 2000 characters");
        String[] parts=question.split(";");
        if(parts.length>5)throw new IllegalArgumentException("At most five queries");
        var answer=new ArrayList<String>();
        for(String q:parts)answer.add(one(q.strip()));
        var text=String.join("\n---\n",answer);
        return text.length()>6000?text.substring(0,5950)+"\n… truncated":text;
    }
    String one(String q){
        String s=q.toLowerCase(Locale.ROOT);
        if(s.matches(".*\\b(inject\\w*|autowir\\w*|beans?|wiring)\\b.*"))return dependencies(q);
        boolean routes=s.matches(".*\\b(routes?|endpoints?|http|controllers?)\\b.*")||q.contains("/");
        String path=Arrays.stream(q.split("\\s+")).filter(x->x.startsWith("/")).findFirst().orElse("").replaceAll("[?.,]$","");
        if(routes&&(!path.isBlank()||(!q.contains(".")&&!s.matches(".*\\b(calls?|uses?|impact|affected|invokes?)\\b.*")))){
            var lines=new TreeSet<String>();
            for(var n:nodes.values()){
                String route=n.def.route();
                if(route.isBlank()||!route.contains(path))continue;
                if(q.matches(".*\\b(GET|POST|PUT|DELETE|PATCH)\\b.*")&&!q.contains(route.split(" ")[0]))continue;
                if(q.matches(".*\\b[A-Z]\\w*(Controller|Resource)\\b.*")&&!q.contains(n.def.name().split("\\.")[0]))continue;
                lines.add("mapping "+route+" "+n.label());
            }
            return bounded(lines);
        }
        var terms=new HashSet<String>();var matcher=token.matcher(q);
        while(matcher.find())terms.add(matcher.group());
        var roots=new ArrayList<String>();
        int best=0;
        for(int rank=4;rank>=1;rank--){
            for(String term:terms)roots.addAll(names.getOrDefault(rank+term,Set.of()));
            if(!roots.isEmpty()){best=rank;Collections.sort(roots);break;}
        }
        if(roots.isEmpty())return "No indexed method. Supply Class.method or a REST path.";
        if(roots.size()>1||best==1||s.startsWith("search ")||s.startsWith("definition ")){
            return (roots.size()>1?"Multiple matches. Select Class.method@line or split queries with ;\n":"")+
                bounded(roots.stream().map(id->nodes.get(id).label()).toList());
        }
        String root=roots.getFirst();
        if(s.matches(".*\\b(refs|references?|usages?|rename|renaming)\\b.*"))return bounded(refs.get(root));
        boolean tests=s.matches(".*\\btests?\\b.*");
        boolean forward=s.matches(".*\\b(trace|downstream|callees?|dependencies)\\b.*")||s.matches(".*\\bdoes\\b.*\\bcall\\b.*");
        boolean backward=tests||routes||s.matches(".*\\b(impact|upstream|callers?|calls?|uses?|invokes?|breaks?|affected|depends|called)\\b.*");
        if(!forward&&!backward)return nodes.get(root).label();
        int limit=tests||routes?6:s.contains("impact")||s.contains("trace")||s.contains("upstream")?3:1;
        var m=depth.matcher(s);
        if(m.find())for(int i=1;i<=m.groupCount();i++)if(m.group(i)!=null)limit=Integer.parseInt(m.group(i));
        if(limit<1||limit>8)throw new IllegalArgumentException("Depth must be 1 to 8");
        var seen=new HashSet<String>();seen.add(root);
        var queue=new ArrayDeque<String>();queue.add(root);
        var lines=new ArrayList<String>();
        for(int i=0;i<=limit&&!queue.isEmpty();i++){
            for(int count=queue.size();count>0;count--){
                var id=queue.remove();var n=nodes.get(id);
                if((i>0||routes)&&(!tests||n.def.test())&&(!routes||!n.def.route().isEmpty()))
                    lines.add(i+" "+(routes?n.def.route()+" ":"")+n.label());
                if(lines.size()>30)return bounded(lines);
                if(i<limit)for(var next:(forward?down:up).getOrDefault(id,Set.of()))if(seen.add(next))queue.add(next);
            }
        }
        return bounded(lines);
    }
}
