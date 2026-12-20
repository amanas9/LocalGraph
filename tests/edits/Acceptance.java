package org.springframework.samples.petclinic.customers.web;

import java.lang.reflect.*;
import java.util.*;
import jakarta.persistence.Column;
import org.springframework.samples.petclinic.customers.model.*;

/** Independent checks run in new processes with in-memory Spring Data doubles. */
public final class Acceptance implements InvocationHandler {
    final Owner owner=new Owner();
    final PetType cat=new PetType(),dog=new PetType();
    final Pet existing=new Pet();
    final Date old=new Date(1000L),next=new Date(2000L);
    int saves;
    Pet saved;
    final PetResource api;
    Acceptance(){
        cat.setId(7);cat.setName("cat");dog.setId(9);dog.setName("dog");
        existing.setId(44);existing.setType(cat);existing.setName("Kit");existing.setBirthDate(old);
        owner.setFirstName("Sonia");owner.setLastName("Smith");owner.addPet(existing);
        api=new PetResource(repo(PetRepository.class),repo(OwnerRepository.class));
    }
    <T>T repo(Class<T> type){return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},this));}
    public Object invoke(Object instance,Method method,Object[] args){
        return switch(method.getName()){
            case "findById" -> instance instanceof PetRepository?
                ((int)args[0]==44?Optional.of(existing):Optional.empty()):
                ((int)args[0]==13?Optional.of(owner):Optional.empty());
            case "findPetTypeById" -> switch((int)args[0]){
                case 7 -> Optional.of(cat);
                case 9 -> Optional.of(dog);
                default -> Optional.empty();
            };
            case "save" -> {saves++;saved=(Pet)args[0];if(saved.getId()==null)saved.setId(88);yield saved;}
            default -> throw new AssertionError("unexpected repo operation "+method.getName());
        };
    }
    static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static void expectMissing(Runnable action,String id){
        try{action.run();throw new AssertionError("Expected ResourceNotFoundException for "+id);}
        catch(ResourceNotFoundException e){require(e.getMessage().contains(id),"missing id "+id);}
    }
    void type(){
        var bad=new PetRequest(next,"changed",404);
        expectMissing(()->api.processCreationForm(bad,13),"404");
        require(saves==0&&owner.getPets().size()==1&&owner.getPets().getFirst()==existing,"changed owner on failure");
        expectMissing(()->api.processUpdateForm(bad,44),"404");
        require(saves==0&&existing.getType()==cat&&existing.getBirthDate().equals(old)&&existing.getName().equals("Kit"),"changed pet on failure");
        expectMissing(()->api.processCreationForm(bad,777),"777");
        expectMissing(()->api.processUpdateForm(bad,888),"888");
        var good=new PetRequest(next,"Buddy",9);
        api.processUpdateForm(good,44);
        require(saves==1&&saved==existing&&saved.getType()==dog&&saved.getBirthDate().equals(next)&&saved.getName().equals("Buddy"),"valid update");
        var added=api.processCreationForm(new PetRequest(old,"Rex",7),13);
        require(saves==2&&added==saved&&added.getOwner()==owner&&owner.getPets().size()==2&&added.getType()==cat&&added.getName().equals("Rex"),"valid creation");
    }
    PetRequest request(String chip)throws Exception{
        var components=PetRequest.class.getRecordComponents();
        var values=new HashMap<String,Object>();
        values.put("birthDate",next);values.put("name","Mo");values.put("typeId",9);values.put("microchip",chip);
        var args=Arrays.stream(components).map(c->values.get(c.getName())).toArray();
        var request=PetRequest.class.getDeclaredConstructor(Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new)).newInstance(args);
        require(Objects.equals(PetRequest.class.getDeclaredMethod("microchip").invoke(request),chip)
            ||Objects.equals(PetRequest.class.getDeclaredMethod("microchip").invoke(request),normalize(chip)),"request component");
        return request;
    }
    static String normalize(String value){return value==null||value.isBlank()?null:value.strip();}
    void chip()throws Exception{
        var field=Pet.class.getDeclaredField("microchip");
        require(field.getType()==String.class&&field.getAnnotation(Column.class).name().equals("microchip"),"column mapping");
        var get=Pet.class.getMethod("getMicrochip");
        var set=Pet.class.getMethod("setMicrochip",String.class);
        var detail=PetDetails.class.getDeclaredMethod("microchip");
        set.invoke(existing,"before");
        for(String raw:new String[]{"  AB-01  ","   ",null,"\u2003XY\u2003"}){
            String expected=normalize(raw);
            var made=api.processCreationForm(request(raw),13);
            require(Objects.equals(expected,get.invoke(made))&&Objects.equals(expected,detail.invoke(new PetDetails(made))),"create chip");
            set.invoke(existing,"before");
            api.processUpdateForm(request(raw),44);
            require(Objects.equals(expected,get.invoke(existing))&&Objects.equals(expected,detail.invoke(api.findPet(44))),"update chip");
            require(existing.getType()==dog&&existing.getName().equals("Mo"),"other fields");
        }
        var legacy=new PetRequest(old,"Kit",7);
        require(PetRequest.class.getDeclaredMethod("microchip").invoke(legacy)==null&&saves==8,"legacy constructor");
    }
    void name()throws Exception{
        var method=Owner.class.getMethod("getDisplayName");
        for(String[] row:new String[][]{{" Ana "," Li ","Ana Li"},{"  "," Li","Li"},{"Ana",null,"Ana"},{null,null,""},{"\u2003 I ","", "I"}}){
            owner.setFirstName(row[0]);owner.setLastName(row[1]);
            require(row[2].equals(method.invoke(owner)),"normalization");
            require(Objects.equals(owner.getFirstName(),row[0])&&Objects.equals(owner.getLastName(),row[1]),"changed stored names");
            display(row[2]);
        }
        existing.setOwner(null);
        display("");
    }
    void display(String expected){
        var details=api.findPet(44);
        require(expected.equals(details.owner())&&details.name().equals("Kit")&&details.id()==44&&details.type()==cat&&details.birthDate().equals(old),"PetDetails");
        String text=existing.toString();
        require(text.contains("owner = '"+expected+"'")&&!text.contains("ownerFirstname")&&!text.contains("ownerLastname")
            &&text.contains("Kit")&&text.contains("cat")&&text.contains("44")&&text.contains("birthDate"),"Pet.toString "+text);
    }
    public static void main(String[] args)throws Exception{
        var sample=new Acceptance();
        switch(args[0]){
            case "name" -> sample.name();
            case "type" -> sample.type();
            case "chip" -> sample.chip();
            default -> throw new IllegalArgumentException();
        }
        System.out.println("PASS "+args[0]);
    }
}
