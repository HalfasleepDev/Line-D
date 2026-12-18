public class Parser {
    public int parse(String input) {
        String trimmed = input.trim();
        int value = Integer.parseInt(trimmed);
        if (value < 0) {
            throw new IllegalArgumentException("Value must not be negative: " + value);
        }
        metrics.increment("parse.count");
        return value;
    }

    private void log(String msg) {
        System.err.println("[Parser] " + msg);
    }
}
