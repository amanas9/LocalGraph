package example;
final class Refund {
    static String validate(String id) {
        if (id == null) throw new IllegalArgumentException();
        return Ledger.save(id);
    }
}
