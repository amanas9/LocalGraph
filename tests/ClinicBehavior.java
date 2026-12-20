package org.springframework.samples.petclinic.visits.web;
import java.util.*;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.samples.petclinic.api.application.*;
import org.springframework.samples.petclinic.visits.model.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;

public class ClinicBehavior {
    public static void main(String[] args)throws Exception{
        var seen=new AtomicReference<String>();
        var builder=WebClient.builder().exchangeFunction(request->{
            seen.set(request.method()+" "+request.url());
            return Mono.empty();
        });
        var client=new VisitsServiceClient(builder);
        var ids=List.of(7,11,42);
        try{client.getVisitsForPets(ids).block();}
        catch(IllegalStateException e){if(!e.getMessage().contains("without emitting"))throw e;}
        assert "GET http://visits-service/pets/visits?petId=7%2C11%2C42".equals(seen.get()):seen;
        var get=VisitResource.class.getDeclaredMethod("read",List.class);
        assert Arrays.asList(get.getAnnotation(GetMapping.class).value()).contains("pets/visits");
        assert get.getParameters()[0].getAnnotation(RequestParam.class).value().equals("petId");
        var visit=new Visit();visit.setPetId(7);
        var repo=(VisitRepository)Proxy.newProxyInstance(VisitRepository.class.getClassLoader(),new Class<?>[]{VisitRepository.class},(p,m,a)->{
            assert m.getName().equals("findByPetIdIn")&&ids.equals(a[0]);
            return List.of(visit);
        });
        assert new VisitResource(repo).read(ids).items().equals(List.of(visit));
        System.out.println("PASS WebClient GET, query string, controller mapping and repository arguments");
    }
}
