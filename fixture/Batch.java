package example;
final class Batch {
    static String run(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Worker.retry(id);
    }
}
