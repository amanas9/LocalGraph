package example;
public class Acceptance {
    public static void main(String[] args) {
        for(String value:new String[]{"  ok ", "ok"}) {
            if(!value.equals(Api.submit(value))||!value.equals(Worker.retry(value)))throw new AssertionError("changed valid id");
        }
        for(String id:new String[]{null,""," ","\t","\u2003"}) {
            try { Api.submit(id); throw new AssertionError("submit accepted invalid ID"); } catch(IllegalArgumentException expected){}
            try { Worker.retry(id); throw new AssertionError("retry accepted invalid ID"); } catch(IllegalArgumentException expected){}
        }
        System.out.println("PASS submit and retry");
    }
}
