import java.util.*;
class BatchTest {
    static final String lines=GsonIndex.expected.replace("\"E\":5","\"E\":[1108,1284,1287,1297,1304]");
    static void check(List<String> qs,String expected)throws Exception{
        var actual=BatchLines.run(GsonTrial.SCOPE,Graph.JSON.valueToTree(Map.of("queries",qs)));
        Verify.check(actual.equals(expected),actual);
        System.out.println(actual);
    }
    public static void main(String[] args)throws Exception{
        var qs=new ArrayList<String>();
        for(int i=0;i<5;i++)qs.add(GsonIndex.tools[i]+" "+GsonIndex.names[i]);
        var expected=Graph.JSON.createArrayNode();
        Graph.JSON.readTree(lines).forEach(expected::add);
        check(qs,expected.toString());
        check(List.of("callees JsonWriter.writeDeferredName","trace JsonWriter.writeDeferredName"),
            "[[615,662],[367,377,615,647,662]]");
        check(List.of("callers JsonWriter.value","impact Missing.example","callees JsonReader.isLenient"),"[\"ambiguous\",\"missing\",[]]");
        for(var invalid:List.of(List.<String>of(),Collections.nCopies(13,"callers A.b"),List.of("DELETE A.b"))){
            try{check(invalid,"");throw new AssertionError();}catch(IllegalArgumentException expectedError){}
        }
    }
}
