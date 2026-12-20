package example;
final class Service {
    static String validate(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Store.save(id);
    }
}
