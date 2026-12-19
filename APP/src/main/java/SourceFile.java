// SourceFile.java (A file loaded as lines, plus the derived forms used for comparison)
// Language, code without comments, LineKind and a SimHash fingerprint per line

import java.io.IOException;                 // file reading can fail
import java.nio.charset.StandardCharsets;   // read files as UTF-8
import java.nio.file.Files;                 // file reading helper
import java.nio.file.Path;                  // file location
import java.util.ArrayList;                 // growable lists
import java.util.Collections;               // read-only list wrappers
import java.util.List;                      // list interface
import java.util.regex.Pattern;             // regular expressions

// One version of a file
public final class SourceFile {
    // A "low-information" line has no letters or digits and at most 3 symbols:
    // Blank lines, "{", "}", "};", "})", ")", "*/" ... These lines appear many
    // Times in every Java file, so their text alone cannot say which one is which.
    private static final Pattern LOW_INFO = Pattern.compile("[^A-Za-z0-9]{0,3}");   // Whole-line pattern

    public final String name;                           // Path as given on the command line
    public final List<String> raw;                      // Lines exactly as in the file
    public final List<String> norm;                     // Trimmed, inner whitespace collapsed
    public final List<String> indentKey;                // Indent width + normalised text
    public final List<List<String>> tokens;             // Tokens of each normalised line
    private final boolean[] lowInfo;                    // Cached low-information flag per line
    public final LanguageDetector.Detection language;   // Detected language and how
    public final List<String> codeOnly;                 // Each line with comments removed, normalised
    public final List<LineKind> kinds;                  // Blank / comment / code / code+comment
    public final long[] fingerprint;                    // SimHash of each normalised line

    // Build from a list of lines
    public SourceFile(String name, List<String> lines) {
        this.name = name;
        this.raw = Collections.unmodifiableList(new ArrayList<>(lines));   // Keep the original text
        List<String> n = new ArrayList<>(lines.size());
        List<String> k = new ArrayList<>(lines.size());
        List<List<String>> t = new ArrayList<>(lines.size());
        this.lowInfo = new boolean[lines.size()];   // One flag per line
        for (int i = 0; i < lines.size(); i++) {    // Go through every line
            String line = lines.get(i);
            String normalised = normalise(line);
            n.add(normalised);
            k.add(indentWidth(line) + "|" + normalised);   // e.g. "4|}" for an indented brace
            t.add(Similarity.tokenize(normalised));
            lowInfo[i] = LOW_INFO.matcher(normalised).matches();   // Blank / brace / lone symbol?
        }
        this.norm = Collections.unmodifiableList(n);
        this.indentKey = Collections.unmodifiableList(k);
        this.tokens = Collections.unmodifiableList(t);
        this.language = LanguageDetector.detect(name, lines);                 // Extension first, then content
        CommentScanner scan = new CommentScanner(language.language, lines);   // Split code from comments
        this.codeOnly = Collections.unmodifiableList(scan.code);
        this.kinds = Collections.unmodifiableList(scan.kinds);
        this.fingerprint = SimHash.ofAll(n);   // One fingerprint per normalised line
    }

    // Read a file from disk
    public static SourceFile load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        return new SourceFile(path.toString(), lines);
    }

    // Number of lines
    public int size() {
        return raw.size();   // Same as the raw list size
    }

    // 0-based index
    public boolean isLowInfo(int index) {
        return lowInfo[index];
    }

    // Whitespace-insensitive form
    static String normalise(String line) {
        return line.strip().replaceAll("\\s+", " ");   // Trim, collapse runs of spaces/tabs
    }

    // Leading whitespace width
    static int indentWidth(String line) {
        int width = 0;
        for (int i = 0; i < line.length(); i++) {   // Scan from the left
            char c = line.charAt(i);
            if (c == ' ') width += 1;         // a space is one column
            else if (c == '\t') width += 4;   // a tab counts as four columns
            else break;                       // First non-blank char ends the indent
        }
        return width;   // Total indent in columns
    }
}
