package example;
final class Worker {
    static String retry(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Service.validate(id);
    }
}
