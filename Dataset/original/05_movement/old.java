public class Greeter {

    public String hello(String name) {
        return "Hello, " + name;
    }

    public String goodbye(String name) {
        return "Goodbye, " + name;
    }

    public String shout(String text) {
        return text.toUpperCase() + "!";
    }
}
