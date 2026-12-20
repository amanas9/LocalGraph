import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import java.io.StringReader;

public class GsonSmoke {
    record Entry(String id,int count){}
    public static void main(String[] args)throws Exception{
        Gson gson=new Gson();
        var item=new Entry("abc",42);
        assert item.equals(gson.fromJson(gson.toJson(item),Entry.class));
        for(String json:new String[]{"[\"a\\\"b\",7]","['abc',7]","[{\"a\":[\"b\"]},7]"}){
            try(var in=new JsonReader(new StringReader(json))){
                in.setLenient(true);
                in.beginArray();
                in.skipValue();
                assert in.nextInt()==7;
                in.endArray();
            }
        }
        System.out.println("PASS");
    }
}
