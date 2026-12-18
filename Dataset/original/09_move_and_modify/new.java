public class Config {
    public static final String HOST = "example.com";
    public static final int PORT = 8443;
    public static final int TIMEOUT = 30;
    public static final int RETRIES = 5;

    public String url() {
        return "https://" + HOST + ":" + PORT;
    }
}
