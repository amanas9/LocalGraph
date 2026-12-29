package example;

// Compiled separately with a recording stand-in for the persistence boundary.
class Store {
    static int saves;
    static String save(String id){saves++;return id;}
}
class StoreOrderCheck {
    public static void main(String[] args){
        Acceptance.main(args);
        if(Store.saves!=4)throw new AssertionError("Expected exactly four valid saves, saw "+Store.saves);
        System.out.println("PASS invalid IDs never reached persistence");
    }
}
