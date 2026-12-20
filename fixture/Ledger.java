package example;
final class Ledger {
    static String save(String id) {
        if (id == null) throw new IllegalArgumentException();
        return id;
    }
}
