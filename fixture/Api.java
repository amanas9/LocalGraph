package example;
final class Api {
    static String submit(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Service.validate(id);
    }
}
