// CommentScanner.java (Separates code from comments, line by line, for one language)
// Tracks block comments and multi-line strings across lines, so "http://x" in a string is not a comment

import java.util.ArrayList;   // growable lists
import java.util.List;        // list interface

// One scan of one file
public final class CommentScanner {
    public final List<String> code = new ArrayList<>();      // Each line without its comments
    public final List<LineKind> kinds = new ArrayList<>();   // Each line's kind

    private final Language lang;   // Language rules in use
    private boolean inBlock;       // Inside a block comment?
    private String openString;     // Delimiter of an open multi-line string, or null

    // Scan all lines now
    public CommentScanner(Language lang, List<String> lines) {
        this.lang = lang;
        for (String line : lines) scanLine(line);   // One line at a time, state carries over
    }

    // Fill code + kind for one line
    private void scanLine(String line) {
        StringBuilder out = new StringBuilder();   // Code part of this line
        boolean comment = false;                   // Saw comment text on this line?
        int i = 0, n = line.length();
        while (i < n) {
            if (inBlock) {                                  // Inside /* ... */
                comment = true;                             // This line has comment text
                int end = line.indexOf(lang.blockEnd, i);   // Look for the end marker
                if (end < 0) { i = n; break; }              // Comment continues on the next line
                i = end + lang.blockEnd.length();           // Skip past the end marker
                inBlock = false;
                out.append(' ');   // a comment separates tokens like a space
                continue;
            }
            if (openString != null) {                                 // Inside a multi-line string
                int end = closing(line, i, openString);               // Where it closes on this line
                int stop = end < 0 ? n : end + openString.length();   // Copy up to (and including) the close
                out.append(line, i, stop);
                i = stop;
                if (end >= 0) openString = null;   // The string is closed
                continue;
            }
            if (lang.lineComment != null && line.startsWith(lang.lineComment, i)) {   // e.g. "//" or "#"
                comment = true;                                                       // Rest of the line is a comment
                break;                                                                // Stop scanning this line
            }
            if (lang.blockStart != null && line.startsWith(lang.blockStart, i)) {   // e.g. "/*"
                inBlock = true;                                                     // Enter the block comment
                comment = true;                                                     // This line has comment text
                i += lang.blockStart.length();                                      // Skip the start marker
                continue;                                                           // The loop handles the inside
            }
            char c = line.charAt(i);
            if (lang.quotes.indexOf(c) >= 0) {    // a string or char literal starts
                String triple = "" + c + c + c;   // e.g. """ in Python
                if (lang == Language.PYTHON && line.startsWith(triple, i)) {
                    openString = triple;   // It may span lines
                    out.append(triple);    // Keep it as code
                    i += 3;                // Skip the opening quotes
                    continue;              // The open-string branch takes over
                }
                if (c == '`') {   // JS/TS/Go backtick string, may span lines
                    openString = "`";
                    out.append(c);   // Keep it as code
                    i++;             // Skip the opening backtick
                    continue;        // The open-string branch takes over
                }
                int end = closing(line, i + 1, String.valueOf(c));
                int stop = end < 0 ? n : end + 1;   // Unterminated: runs to end of line
                out.append(line, i, stop);          // Copy the whole literal
                i = stop;
                continue;
            }
            out.append(c);
            i++;
        }
        String codeText = SourceFile.normalise(out.toString());
        code.add(codeText);
        LineKind kind = codeText.isEmpty() ? (comment ? LineKind.COMMENT : LineKind.BLANK)
                                           : (comment ? LineKind.CODE_AND_COMMENT : LineKind.CODE);
        kinds.add(kind);
    }

    // Index of the closing delimiter, or -1
    private static int closing(String line, int from, String delim) {
        for (int i = from; i < line.length(); i++) {
            if (line.charAt(i) == '\\') { i++; continue; }   // Skip an escaped character
            if (line.startsWith(delim, i)) return i;
        }
        return -1;   // Not closed on this line
    }
}
