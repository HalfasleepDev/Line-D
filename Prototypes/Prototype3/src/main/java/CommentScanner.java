import java.util.ArrayList;   // growable lists
import java.util.List;        // list interface

/**
 * Separates code from comments, line by line, for one language.
 *
 * It walks the whole file once, remembering whether it is inside a block comment
 * (/* ... *\/, <!-- ... -->) or a multi-line string (Python """...""", JavaScript `...`), so
 * "http://x" inside a string is not mistaken for a comment. For every line it returns the
 * code with the comments removed, and a LineKind. Later uses:
 *   - bug-introducing-change analysis: an edit whose code part is unchanged is cosmetic;
 *   - syntax highlighting: the same scan tells the UI where comments and strings are.
 */
public final class CommentScanner {
    public final List<String> code = new ArrayList<>();      // Each line without its comments
    public final List<LineKind> kinds = new ArrayList<>();   // Each line's kind

    private final Language lang;   // Language rules in use
    private boolean inBlock;       // Inside a block comment?
    private String openString;     // Delimiter of an open multi-line string, or null

    // Scan all lines now
    public CommentScanner(Language lang, List<String> lines) {
        this.lang = lang;                           // Remember the rules
        for (String line : lines) scanLine(line);   // One line at a time, state carries over
    }

    // Fill code + kind for one line
    private void scanLine(String line) {
        StringBuilder out = new StringBuilder();   // Code part of this line
        boolean comment = false;                   // Saw comment text on this line?
        int i = 0, n = line.length();              // Position and length

        // Walk the characters
        while (i < n) {
            // Inside /* ... */
            if (inBlock) {
                comment = true;                             // This line has comment text
                int end = line.indexOf(lang.blockEnd, i);   // Look for the end marker
                if (end < 0) { i = n; break; }              // Comment continues on the next line
                i = end + lang.blockEnd.length();           // Skip past the end marker
                inBlock = false;                            // Back in code
                out.append(' ');                            // A comment separates tokens like a space
                continue;                                   // Keep scanning
            }

            // Inside a multi-line string
            if (openString != null) {
                int end = closing(line, i, openString);               // Where it closes on this line
                int stop = end < 0 ? n : end + openString.length();   // Copy up to (and including) the close
                out.append(line, i, stop);                            // Strings are code
                i = stop;                                             // Move on
                if (end >= 0) openString = null;                      // The string is closed
                continue;                                             // Keep scanning
            }

            // e.g. "//" or "#"
            if (lang.lineComment != null && line.startsWith(lang.lineComment, i)) {
                comment = true;   // Rest of the line is a comment
                break;            // Stop scanning this line
            }

            // e.g. "/*"
            if (lang.blockStart != null && line.startsWith(lang.blockStart, i)) {
                inBlock = true;                  // Enter the block comment
                comment = true;                  // This line has comment text
                i += lang.blockStart.length();   // Skip the start marker
                continue;                        // The loop handles the inside
            }
            char c = line.charAt(i);   // Current character

            // A string or char literal starts
            if (lang.quotes.indexOf(c) >= 0) {
                String triple = "" + c + c + c;   // e.g. """ in Python

                // Python triple-quoted string
                if (lang == Language.PYTHON && line.startsWith(triple, i)) {
                    openString = triple;   // It may span lines
                    out.append(triple);    // Keep it as code
                    i += 3;                // Skip the opening quotes
                    continue;              // The open-string branch takes over
                }

                // JS/TS/Go backtick string, may span lines
                if (c == '`') {
                    openString = "`";   // Remember the delimiter
                    out.append(c);      // Keep it as code
                    i++;                // Skip the opening backtick
                    continue;           // The open-string branch takes over
                }
                int end = closing(line, i + 1, String.valueOf(c));   // Ordinary one-line string
                int stop = end < 0 ? n : end + 1;                    // Unterminated: runs to end of line
                out.append(line, i, stop);                           // Copy the whole literal
                i = stop;                                            // Move past it
                continue;                                            // Keep scanning
            }
            out.append(c);   // Plain code character
            i++;             // Next character
        }
        String codeText = SourceFile.normalise(out.toString());                              // Whitespace-insensitive code part
        code.add(codeText);                                                                  // Store it
        LineKind kind = codeText.isEmpty() ? (comment ? LineKind.COMMENT : LineKind.BLANK)   // No code
                                           : (comment ? LineKind.CODE_AND_COMMENT : LineKind.CODE);   // Some code
        kinds.add(kind);   // Store the kind
    }

    // Index of the closing delimiter, or -1
    private static int closing(String line, int from, String delim) {
        // Scan forwards
        for (int i = from; i < line.length(); i++) {
            if (line.charAt(i) == '\\') { i++; continue; }   // Skip an escaped character
            if (line.startsWith(delim, i)) return i;         // Found the close
        }
        return -1;   // Not closed on this line
    }
}
