package example;
final class Audit {
    static String log(String id) {
        if (id == null) throw new IllegalArgumentException();
        return id;
    }
}
