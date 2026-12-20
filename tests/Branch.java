package branch;
interface Channel { String send(String value); }
final class Branch {
    final Channel channel;
    Branch(Channel channel) { this.channel=channel; }
    String send(int value) { return send(Integer.toString(value)); }
    String send(String value) { return channel.send(value); }
    static String route(Channel channel, boolean mode) {
        Branch branch=new Branch(channel);
        return mode ? branch.send(1) : branch.send("two");
    }
    public static void main(String[] args) {
        assert route(x -> "!"+x,true).equals("!1");
        assert route(x -> "!"+x,false).equals("!two");
    }
}
