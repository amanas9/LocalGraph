package example;
final class Store {
    static String save(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Audit.log(id);
    }
}
