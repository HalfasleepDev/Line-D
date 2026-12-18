import java.io.IOException;                 // file errors
import java.nio.charset.StandardCharsets;   // file encoding
import java.nio.file.Files;                 // file reading
import java.nio.file.Path;                  // file path
import java.util.ArrayList;                 // growable lists
import java.util.Collections;               // read-only wrappers
import java.util.List;                      // list type

/**
 * A file loaded as lines, with a normalised copy of each line used for comparison.
 * Normalisation: trim both ends and collapse every run of whitespace to one space,
 * so re-indentation and trailing spaces do not count as changes.
 */
public final class SourceFile {
    public final String name;                 // Path as given on the command line
    public final List<String> raw;            // Lines exactly as in the file
    public final List<String> norm;           // Trimmed, whitespace collapsed
    public final List<List<String>> tokens;   // Tokens of each normalised line

    // Builds the normalised and tokenised copies
    public SourceFile(String name, List<String> lines) {
        this.name = name;
        this.raw = Collections.unmodifiableList(new ArrayList<>(lines));
        List<String> n = new ArrayList<>(lines.size());
        List<List<String>> t = new ArrayList<>(lines.size());
        for (String line : lines) {
            String normalised = normalise(line);
            n.add(normalised);
            t.add(Similarity.tokenize(normalised));
        }
        this.norm = Collections.unmodifiableList(n);
        this.tokens = Collections.unmodifiableList(t);
    }

    // Reads a file from disk (UTF-8)
    public static SourceFile load(Path path) throws IOException {
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        return new SourceFile(path.toString(), lines);
    }

    // Number of lines
    public int size() {
        return raw.size();
    }

    // True for blank lines and lines such as "}" or "{" that carry little information.
    public boolean isLowInformation(int index) {
        return tokens.get(index).size() <= 1;
    }

    // Trims and collapses whitespace
    static String normalise(String line) {
        return line.strip().replaceAll("\\s+", " ");
    }
}
