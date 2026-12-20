import java.util.*;

/** Prepare evidence from explicit commands without reading sources or prior conversations. */
class SpringContext {
    static String evidence(String repo,List<String> commands)throws Exception{
        if(commands.isEmpty()||commands.size()>10)throw new IllegalArgumentException("Provide 1 to 10 commands");
        var graph=new SpringSnapshot(SpringSources.scope(repo));
        var context=new StringBuilder("Local graph evidence for this revision, sorted source lines by command. Use directly if sufficient.\n");
        for(String q:commands){
            String command=SpringLocal.normalize(q);
            context.append(command).append(" => ").append(graph.query(command,false)).append("\n");
        }
        return context.toString();
    }
    public static void main(String[] args)throws Exception{
        System.out.println(SpringSources.scope(args[0]));
        System.out.print(evidence(args[0],List.of(args[1].split(";"))));
    }
}
