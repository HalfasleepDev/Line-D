// SyntaxHighlighter.java (Coloured spans for each line of a file, for the diff panes)
// Same comment/string rules as CommentScanner, plus keywords, types, numbers, annotations and markup

import java.util.ArrayList;     // growable lists
import java.util.Collections;   // read-only lists
import java.util.EnumSet;       // language groups
import java.util.List;          // list interface
import java.util.Locale;        // SQL upper-casing
import java.util.Set;           // set interface

// One scan of one file
public final class SyntaxHighlighter {
    // Token colours
    public enum Kind { KEYWORD, TYPE, STRING, NUMBER, COMMENT, ANNOTATION, TAG, ATTRIBUTE }

    // Characters [start, end) of one line
    public record Span(int start, int end, Kind kind) { }

    private static final Set<Language> TYPED = EnumSet.of(Language.JAVA, Language.CSHARP, Language.CPP, Language.KOTLIN,   // Capitalised = type
            Language.TYPESCRIPT, Language.RUST, Language.JAVASCRIPT, Language.PHP, Language.PYTHON, Language.RUBY);   // (class names)
    private static final Set<Language> ANNOTATED = EnumSet.of(Language.JAVA, Language.KOTLIN, Language.PYTHON,   // @Something
            Language.TYPESCRIPT, Language.JAVASCRIPT);   // Decorators too
    private static final Set<Language> MARKUP = EnumSet.of(Language.HTML, Language.XML);   // <tag attr="v">

    private final Language lang;   // Rules in use
    private boolean inBlock;       // Inside a block comment?
    private String openString;     // Delimiter of an open multi-line string, or null
    private boolean inTag;         // Markup: inside <tag ...> across lines?
    private int braceDepth;        // CSS: inside { } (property names)?
    private List<Span> spans;      // Spans of the line being scanned

    // Use highlight()
    private SyntaxHighlighter(Language lang) {
        this.lang = lang;
    }

    // Spans for every line
    public static List<List<Span>> highlight(Language lang, List<String> lines) {
        SyntaxHighlighter h = new SyntaxHighlighter(lang);
        List<List<Span>> out = new ArrayList<>(lines.size());   // One list per line
        if (lang == Language.PLAIN_TEXT) { for (int k = 0; k < lines.size(); k++) out.add(List.of()); return Collections.unmodifiableList(out); }   // Plain text: no colours
        for (String line : lines) out.add(Collections.unmodifiableList(h.scanLine(line)));
        return Collections.unmodifiableList(out);
    }

    // Spans for one line
    private List<Span> scanLine(String line) {
        spans = new ArrayList<>();
        int i = 0, n = line.length();
        if (lang == Language.MARKDOWN && line.stripLeading().startsWith("#")) { add(0, n, Kind.KEYWORD); return spans; }
        while (i < n) {
            if (inBlock) {                                               // Inside /* ... */ or <!-- ... -->
                int end = line.indexOf(lang.blockEnd, i);                // Look for the end marker
                int stop = end < 0 ? n : end + lang.blockEnd.length();   // Comment runs to here
                add(i, stop, Kind.COMMENT);
                i = stop;
                if (end >= 0) inBlock = false;
                continue;
            }
            if (openString != null) {   // Inside a multi-line string
                int end = closing(line, i, openString);
                int stop = end < 0 ? n : end + openString.length();   // String runs to here
                add(i, stop, Kind.STRING);
                i = stop;
                if (end >= 0) openString = null;
                continue;
            }
            if (lang.blockStart != null && line.startsWith(lang.blockStart, i)) {
                inBlock = true;
                int end = line.indexOf(lang.blockEnd, i + lang.blockStart.length());   // Closes on the same line?
                int stop = end < 0 ? n : end + lang.blockEnd.length();                 // Comment runs to here
                add(i, stop, Kind.COMMENT);
                i = stop;
                if (end >= 0) inBlock = false;
                continue;
            }
            if (MARKUP.contains(lang)) { i = markup(line, i); continue; }             // HTML / XML rules
            if (lang.lineComment != null && line.startsWith(lang.lineComment, i)) {   // e.g. "//", "#", "--"
                add(i, n, Kind.COMMENT);                                              // Rest of the line
                break;                                                                // Done with this line
            }
            char c = line.charAt(i);
            if (lang == Language.MARKDOWN) { i = markdown(line, i); continue; }
            if (lang.quotes.indexOf(c) >= 0) { i = string(line, i); continue; }   // String or char literal
            if (c == '@' && ANNOTATED.contains(lang) && i + 1 < n && Character.isLetter(line.charAt(i + 1))) {
                int end = identEnd(line, i + 1);
                while (end < n && line.charAt(end) == '.' && end + 1 < n && Character.isLetter(line.charAt(end + 1))) end = identEnd(line, end + 1);
                add(i, end, Kind.ANNOTATION);
                i = end;
                continue;
            }
            if (lang == Language.CSS && c == '#' && braceDepth > 0) {
                int end = identEnd(line, i + 1);
                add(i, end, Kind.NUMBER);
                i = end;
                continue;
            }
            if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(line.charAt(i + 1)) && (i == 0 || !isIdent(line.charAt(i - 1))))) {
                int end = numberEnd(line, i);
                add(i, end, Kind.NUMBER);
                i = end;
                continue;
            }
            if (isIdentStart(c)) { i = word(line, i); continue; }   // Keyword, type or plain name
            if (lang == Language.CSS && c == '{') braceDepth++;
            if (lang == Language.CSS && c == '}') braceDepth = Math.max(0, braceDepth - 1);
            i++;   // Anything else is plain
        }
        return spans;   // This line's spans
    }

    // a string literal at i
    private int string(String line, int i) {
        char c = line.charAt(i);
        String triple = "" + c + c + c;   // Python """ / '''
        if (lang == Language.PYTHON && line.startsWith(triple, i)) {
            int end = closing(line, i + 3, triple);         // Closes on this line?
            int stop = end < 0 ? line.length() : end + 3;   // String runs to here
            add(i, stop, Kind.STRING);
            if (end < 0) openString = triple;   // Continues on the next line
            return stop;
        }
        if (c == '`') {                                     // JS/TS/Go backtick string, may span lines
            int end = closing(line, i + 1, "`");            // Closes on this line?
            int stop = end < 0 ? line.length() : end + 1;   // String runs to here
            add(i, stop, Kind.STRING);
            if (end < 0) openString = "`";   // Continues on the next line
            return stop;
        }
        int end = closing(line, i + 1, String.valueOf(c));
        int stop = end < 0 ? line.length() : end + 1;   // Unterminated: to end of line
        boolean key = false;
        if (lang == Language.JSON) { int k = stop; while (k < line.length() && line.charAt(k) == ' ') k++; key = k < line.length() && line.charAt(k) == ':'; }   // "key":
        add(i, stop, key ? Kind.ATTRIBUTE : Kind.STRING);
        return stop;
    }

    // Identifier at i
    private int word(String line, int i) {
        int end = identEnd(line, i);
        String w = line.substring(i, end);
        boolean keyword = lang == Language.SQL ? lang.keywords.contains(w.toUpperCase(Locale.ROOT)) : lang.keywords.contains(w);
        if (keyword) add(i, end, Kind.KEYWORD);
        else if (lang == Language.CSS && braceDepth > 0 && nextNonSpace(line, end) == ':') add(i, end, Kind.ATTRIBUTE);
        else if (TYPED.contains(lang) && Character.isUpperCase(w.charAt(0)) && hasLower(w)) add(i, end, Kind.TYPE);
        return end;
    }

    // One step of HTML / XML
    private int markup(String line, int i) {
        int n = line.length();
        char c = line.charAt(i);
        if (!inTag) {
            if (c == '<' && i + 1 < n && (Character.isLetter(line.charAt(i + 1)) || "/!?".indexOf(line.charAt(i + 1)) >= 0)) {
                int end = i + 1;                                   // After "<"
                if ("/!?".indexOf(line.charAt(end)) >= 0) end++;   // "</", "<!", "<?"
                while (end < n && (isIdent(line.charAt(end)) || line.charAt(end) == ':' || line.charAt(end) == '-' || line.charAt(end) == '.')) end++;
                add(i, end, Kind.TAG);
                inTag = true;
                return end;
            }
            if (c == '&') { int semi = line.indexOf(';', i); if (semi > i && semi - i < 10) { add(i, semi + 1, Kind.NUMBER); return semi + 1; } }
            return i + 1;
        }
        if (c == '>' || (c == '/' && i + 1 < n && line.charAt(i + 1) == '>') || (c == '?' && i + 1 < n && line.charAt(i + 1) == '>')) {
            int end = c == '>' ? i + 1 : i + 2;   // ">" or "/>" or "?>"
            add(i, end, Kind.TAG);
            inTag = false;
            return end;
        }
        if (lang.quotes.indexOf(c) >= 0) {
            int end = closing(line, i + 1, String.valueOf(c));
            int stop = end < 0 ? n : end + 1;   // Value runs to here
            add(i, stop, Kind.STRING);
            return stop;
        }
        if (isIdentStart(c)) {
            int end = i;
            while (end < n && (isIdent(line.charAt(end)) || line.charAt(end) == ':' || line.charAt(end) == '-' || line.charAt(end) == '.')) end++;
            add(i, end, Kind.ATTRIBUTE);
            return end;
        }
        return i + 1;   // Spaces, "="
    }

    // `inline code` in Markdown
    private int markdown(String line, int i) {
        if (line.charAt(i) != '`') return i + 1;
        int end = line.indexOf('`', i + 1);
        int stop = end < 0 ? line.length() : end + 1;   // Code runs to here
        add(i, stop, Kind.STRING);
        return stop;
    }

    // Record a span
    private void add(int start, int end, Kind kind) {
        if (end > start) spans.add(new Span(start, end, kind));
    }

    // Can a name start here?
    private boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_' || (c == '$' && lang != Language.SQL);   // $ for JS, PHP, shell
    }

    // Can a name continue here?
    private static boolean isIdent(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';   // Letters, digits, _ and $
    }

    private int identEnd(String line, int i) {
        int end = i;
        while (end < line.length() && (isIdent(line.charAt(end)) || (lang == Language.CSS && line.charAt(end) == '-'))) end++;   // CSS names have dashes
        return end;
    }

    private static int numberEnd(String line, int i) {
        int n = line.length(), end = i;
        if (line.startsWith("0x", i) || line.startsWith("0X", i) || line.startsWith("0b", i) || line.startsWith("0B", i)) end += 2;   // Hex / binary prefix
        while (end < n) {   // Digits, dots, exponents, suffixes
            char c = line.charAt(end);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '%') { end++; continue; }   // 1_000, 10L, 1e5, 0xFF, 12px, 50%
            if (c == '.' && end + 1 < n && Character.isDigit(line.charAt(end + 1))) { end++; continue; }
            if ((c == '+' || c == '-') && (line.charAt(end - 1) == 'e' || line.charAt(end - 1) == 'E') && !line.startsWith("0x", i)) { end++; continue; }
            break;
        }
        return end;
    }

    // "String" yes, "MAX_SIZE" no
    private static boolean hasLower(String w) {
        for (int k = 1; k < w.length(); k++) if (Character.isLowerCase(w.charAt(k))) return true;
        return false;   // All capitals: a constant
    }

    // Next character that is not a space
    private static char nextNonSpace(String line, int i) {
        while (i < line.length() && Character.isWhitespace(line.charAt(i))) i++;
        return i < line.length() ? line.charAt(i) : '\0';   // The character, or none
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
