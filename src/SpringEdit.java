import java.nio.file.*;
import java.util.*;
import static java.nio.file.Files.*;

class SpringEdit {
    static final Map<String,String> expected=Map.of(
        "spring","{\"A\":[562,1522,1537,1633,2020],\"B\":[1607,1633,1771,1828,1843,1870,2320,2478,2492,2513,2553,2597,2617],\"C\":[1574,2051,2225]}",
        "clinic","{\"A\":[42,55,73],\"B\":[35,55],\"C\":[45,50]}");
    static void test(String repo)throws Exception{
        boolean spring=repo.equals("spring");
        String file=spring?"DefaultListableBeanFactory.java":"VisitsServiceClient.java";
        String old=spring?"determineDefaultCandidate(":"joinIds(";
        String replacement=spring?"chooseUniqueDefault(":"formatPetIds(";
        var sample=SpringSources.selected(repo);
        var path=sample.stream().filter(x->x.endsWith("/"+file)).findFirst().orElseThrow();
        var temp=createTempDirectory(Path.of("target"),"edit").toAbsolutePath();
        var source=SpringSources.base(repo).resolve(path);
        var lines=readAllLines(source);
        var key=Bench.JSON.readTree(expected.get(repo)).get("C");
        for(var n:key){
            int i=n.asInt()-1;
            Verify.check(lines.get(i).contains(old),i);
            lines.set(i,lines.get(i).replace(old,replacement));
        }
        var edit=temp.resolve(file);
        write(edit,lines);
        Verify.check(readString(source).replace(old,replacement).equals(readString(edit)),edit);
        var cp=temp+":"+Bench.ROOT.resolve("target/spring-deps/*");
        var cmd=new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","javac").toString(),"--release","21","-proc:none","-sourcepath",createDirectory(temp.resolve("empty")).toString(),"-cp",cp,"-d",temp.toString(),edit.toString()));
        if(!spring)for(String f:sample)if(!f.equals(path))cmd.add(SpringSources.base(repo).resolve(f).toString());
        cmd.add(Bench.ROOT.resolve("tests/"+(spring?"Spring":"Clinic")+"Behavior.java").toString());
        Bench.run(temp,cmd.toArray(String[]::new));
        String output=Bench.run(temp,GsonTrial.javaBin(),"-ea","-cp",cp,spring?"SpringBehavior":"org.springframework.samples.petclinic.visits.web.ClinicBehavior");
        Verify.check(output.contains("PASS"),output);
        System.out.println(output.lines().filter(x->x.startsWith("PASS")).findFirst().orElseThrow());
    }
    public static void main(String[] args)throws Exception{
        for(var repo:SpringSources.sites)test(repo);
    }
}
