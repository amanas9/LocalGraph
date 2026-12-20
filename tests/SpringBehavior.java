import java.util.*;
import org.springframework.beans.factory.*;
import org.springframework.beans.factory.support.*;
import org.springframework.beans.factory.config.DependencyDescriptor;

public class SpringBehavior {
    public static class Choice {}
    Choice field;
    static DefaultListableBeanFactory factory(boolean twoDefaults){
        var f=new DefaultListableBeanFactory();
        var ordinary=new RootBeanDefinition(Choice.class);
        ordinary.setDefaultCandidate(twoDefaults);
        f.registerBeanDefinition("optional",ordinary);
        f.registerBeanDefinition("standard",new RootBeanDefinition(Choice.class));
        return f;
    }
    public static void main(String[] args)throws Exception{
        var f=factory(false);
        var expected=f.getBean("standard");
        assert f.getBean(Choice.class)==expected;
        var d=new DependencyDescriptor(SpringBehavior.class.getDeclaredField("field"),true);
        assert f.resolveDependency(d,"target")==expected;
        var ambiguous=factory(true);
        try{ambiguous.getBean(Choice.class);throw new AssertionError("ambiguous");}
        catch(NoUniqueBeanDefinitionException ok){}
        ambiguous=factory(true);
        ambiguous.getBeanDefinition("optional").setPrimary(true);
        assert ambiguous.resolveDependency(d,"target")==ambiguous.getBean("optional");
        System.out.println("PASS Spring candidate selection, injection, ambiguity and primary override");
    }
}
