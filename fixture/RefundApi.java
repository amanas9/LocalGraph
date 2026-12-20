package example;
final class RefundApi {
    static String submit(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Refund.validate(id);
    }
}
