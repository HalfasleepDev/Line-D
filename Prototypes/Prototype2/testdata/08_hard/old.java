public class Parser {
    public int parse(String input) {
        String trimmed = input.trim(); int value = Integer.parseInt(trimmed);
        if (value < 0) {
            throw new IllegalArgumentException("negative");
        }
        log("parsed " + value);
        return value;
    }

    private void log(String msg) {
        System.out.println(msg);
    }
}
