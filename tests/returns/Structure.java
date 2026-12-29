import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.ToolProvider;
import java.nio.file.*;
import java.util.*;

/** Static edit-footprint metrics only. No weighted quality score. */
public class Structure {
    static final Path file=Path.of("src/main/java/shop/StoreApp.java");
    static final class Decisions extends TreeScanner<Void,Integer>{
        int branches,depth;
        @Override public Void scan(Tree tree,Integer nesting) {
            if(tree==null)return null;
            switch(tree.getKind()){
                case IF,FOR_LOOP,ENHANCED_FOR_LOOP,DO_WHILE_LOOP,WHILE_LOOP,SWITCH,SWITCH_EXPRESSION,CONDITIONAL_EXPRESSION,CATCH -> {
                    branches++;nesting++;depth=Math.max(depth,nesting);
                }
                default -> {}
            }
            return super.scan(tree,nesting);
        }
    }
    static void measure(Path source)throws Exception{
        var compiler=ToolProvider.getSystemJavaCompiler();
        try(var fm=compiler.getStandardFileManager(null,Locale.ROOT,null)){
            JavacTask job=(JavacTask)compiler.getTask(null,fm,null,List.of("-proc:none"),null,fm.getJavaFileObjects(source.toFile()));
            var unit=job.parse().iterator().next();
            var pos=Trees.instance(job).getSourcePositions();
            var cls=(ClassTree)unit.getTypeDecls().getFirst();
            var map=unit.getLineMap();
            for(var member:cls.getMembers())if(member instanceof MethodTree m){
                int lines=(int)(map.getLineNumber(pos.getEndPosition(unit,m)-1)-map.getLineNumber(pos.getStartPosition(unit,m))+1);
                var scan=new Decisions();
                scan.scan(m.getBody(),0);
                System.out.printf("%s,%d,%d,%d%n",m.getName(),lines,scan.branches,scan.depth);
            }
        }
    }
    public static void main(String[] args)throws Exception{measure(Path.of(args[0]).resolve(file));}
}
