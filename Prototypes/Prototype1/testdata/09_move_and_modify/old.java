public class Config {
    public static final int TIMEOUT = 30;
    public static final int RETRIES = 3;
    public static final String HOST = "localhost";
    public static final int PORT = 8080;

    public String url() {
        return "http://" + HOST + ":" + PORT;
    }
}
