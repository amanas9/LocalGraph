package org.springframework.samples.petclinic.customers.web;
import org.springframework.samples.petclinic.customers.model.*;
public class Smoke {
    public static void main(String[] args) {
        Owner owner=new Owner();
        owner.setFirstName("Ada");
        owner.setLastName("Lee");
        Pet pet=new Pet();
        pet.setId(3);
        pet.setName("Mo");
        owner.addPet(pet);
        assert owner.getPets().contains(pet);
        assert new PetDetails(pet).owner().equals("Ada Lee");
        System.out.println("PASS smoke");
    }
}
