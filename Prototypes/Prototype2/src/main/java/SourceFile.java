import java.io.IOException;                 // file reading can fail
import java.nio.charset.StandardCharsets;   // read files as UTF-8
import java.nio.file.Files;                 // file reading helper
import java.nio.file.Path;                  // file location
import java.util.ArrayList;                 // growable lists
import java.util.Collections;               // read-only list wrappers
import java.util.List;                      // list interface
import java.util.regex.Pattern;             // regular expressions

/**
 * A file loaded as lines, plus the derived forms used for comparison.
 */
public final class SourceFile {
    // A "low-information" line has no letters or digits and at most 3 symbols:
    // Blank lines, "{", "}", "};", "})", ")", "*/" ... These lines appear many
    // Times in every Java file, so their text alone cannot say which one is which.
    private static final Pattern LOW_INFO = Pattern.compile("[^A-Za-z0-9]{0,3}");   // Whole-line pattern

    public final String name;                 // Path as given on the command line
    public final List<String> raw;            // Lines exactly as in the file
    public final List<String> norm;           // Trimmed, inner whitespace collapsed
    public final List<String> indentKey;      // Indent width + normalised text
    public final List<List<String>> tokens;   // Tokens of each normalised line
    private final boolean[] lowInfo;          // Cached low-information flag per line

    // Build from a list of lines
    public SourceFile(String name, List<String> lines) {
        this.name = name;                                                  // Remember the name
        this.raw = Collections.unmodifiableList(new ArrayList<>(lines));   // Keep the original text
        List<String> n = new ArrayList<>(lines.size());                    // Normalised lines
        List<String> k = new ArrayList<>(lines.size());                    // Indentation-aware keys
        List<List<String>> t = new ArrayList<>(lines.size());              // Token lists
        this.lowInfo = new boolean[lines.size()];                          // One flag per line

        // Go through every line
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);                            // Current raw line
            String normalised = normalise(line);                   // Whitespace-insensitive text
            n.add(normalised);                                     // Store normalised text
            k.add(indentWidth(line) + "|" + normalised);           // e.g. "4|}" for an indented brace
            t.add(Similarity.tokenize(normalised));                // Store its tokens
            lowInfo[i] = LOW_INFO.matcher(normalised).matches();   // Blank / brace / lone symbol?
        }
        this.norm = Collections.unmodifiableList(n);        // Freeze normalised lines
        this.indentKey = Collections.unmodifiableList(k);   // Freeze indentation keys
        this.tokens = Collections.unmodifiableList(t);      // Freeze token lists
    }

    // Read a file from disk
    public static SourceFile load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);   // All lines, UTF-8
        return new SourceFile(path.toString(), lines);                           // Wrap them
    }

    // Number of lines
    public int size() {
        return raw.size();   // Same as the raw list size
    }

    // 0-based index
    public boolean isLowInfo(int index) {
        return lowInfo[index];   // Cached answer
    }

    // Whitespace-insensitive form
    static String normalise(String line) {
        return line.strip().replaceAll("\\s+", " ");   // Trim, collapse runs of spaces/tabs
    }

    // Leading whitespace width
    static int indentWidth(String line) {
        int width = 0;   // Running width

        // Scan from the left
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);          // Current character
            if (c == ' ') width += 1;         // A space is one column
            else if (c == '\t') width += 4;   // A tab counts as four columns
            else break;                       // First non-blank char ends the indent
        }
        return width;   // Total indent in columns
    }
}
