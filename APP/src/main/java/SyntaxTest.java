// SyntaxTest.java (Checks SyntaxHighlighter on small samples, no UI)
// Usage: java -cp out SyntaxTest   (exits 1 on any failure)
// AI assistance with test data
import java.util.List;   // line lists

// Developer tool
public final class SyntaxTest {
    private static int failures = 0;   // Failed checks

    // Run every check
    public static void main(String[] args) {
        List<String> java = List.of(
                "@Override public String name() { // the name",               // 0: annotation, keywords, type, comment
                "    return \"a // not a comment\" + 42 + 3.5e-2f + 0xFF;",   // 1: string with //, numbers
                "    /* starts here",                                         // 2: block comment opens
                "       still comment int x */ int y = MAX_SIZE;",            // 3: closes mid-line; constant is not a type
                "    char c = '\\'';");                                       // 4: escaped quote in a char literal
        List<List<SyntaxHighlighter.Span>> j = SyntaxHighlighter.highlight(Language.JAVA, java);
        check("annotation", has(j, java, 0, "@Override", SyntaxHighlighter.Kind.ANNOTATION));
        check("keyword public", has(j, java, 0, "public", SyntaxHighlighter.Kind.KEYWORD));
        check("type String", has(j, java, 0, "String", SyntaxHighlighter.Kind.TYPE));
        check("line comment", has(j, java, 0, "// the name", SyntaxHighlighter.Kind.COMMENT));
        check("// inside a string stays a string", has(j, java, 1, "\"a // not a comment\"", SyntaxHighlighter.Kind.STRING)
                && none(j, 1, SyntaxHighlighter.Kind.COMMENT));   // No comment on that line
        check("numbers 42, 3.5e-2f, 0xFF", has(j, java, 1, "42", SyntaxHighlighter.Kind.NUMBER)
                && has(j, java, 1, "3.5e-2f", SyntaxHighlighter.Kind.NUMBER) && has(j, java, 1, "0xFF", SyntaxHighlighter.Kind.NUMBER));
        check("block comment over two lines", has(j, java, 2, "/* starts here", SyntaxHighlighter.Kind.COMMENT)
                && has(j, java, 3, "       still comment int x */", SyntaxHighlighter.Kind.COMMENT));   // Second line, up to */
        check("code after */ is highlighted", has(j, java, 3, "int", 2, SyntaxHighlighter.Kind.KEYWORD));   // The second "int"
        check("MAX_SIZE is not a type", none(j, java, 3, "MAX_SIZE"));
        check("escaped quote in char literal", has(j, java, 4, "'\\''", SyntaxHighlighter.Kind.STRING));   // '\''
        List<String> py = List.of("@dataclass", "def f(x):", "    s = \"\"\"multi", "    line\"\"\" # done", "    return None");
        List<List<SyntaxHighlighter.Span>> p = SyntaxHighlighter.highlight(Language.PYTHON, py);
        check("python decorator", has(p, py, 0, "@dataclass", SyntaxHighlighter.Kind.ANNOTATION));
        check("python triple string over two lines", has(p, py, 2, "\"\"\"multi", SyntaxHighlighter.Kind.STRING)
                && has(p, py, 3, "    line\"\"\"", SyntaxHighlighter.Kind.STRING) && has(p, py, 3, "# done", SyntaxHighlighter.Kind.COMMENT));
        List<String> xml = List.of("<!-- note -->", "<server port=\"8080\" name='x'>", "  <path>/a &amp; b</path>", "</server>");
        List<List<SyntaxHighlighter.Span>> x = SyntaxHighlighter.highlight(Language.XML, xml);
        check("xml comment", has(x, xml, 0, "<!-- note -->", SyntaxHighlighter.Kind.COMMENT));
        check("xml tag, attribute, value", has(x, xml, 1, "<server", SyntaxHighlighter.Kind.TAG)
                && has(x, xml, 1, "port", SyntaxHighlighter.Kind.ATTRIBUTE) && has(x, xml, 1, "\"8080\"", SyntaxHighlighter.Kind.STRING));
        check("xml text is plain", none(x, xml, 2, "/a"));
        List<String> json = List.of("{ \"port\": 8080, \"debug\": true, \"name\": \"x\" }");
        List<List<SyntaxHighlighter.Span>> js = SyntaxHighlighter.highlight(Language.JSON, json);
        check("json key vs value", has(js, json, 0, "\"port\"", SyntaxHighlighter.Kind.ATTRIBUTE)
                && has(js, json, 0, "\"x\"", SyntaxHighlighter.Kind.STRING) && has(js, json, 0, "true", SyntaxHighlighter.Kind.KEYWORD));
        List<String> sql = List.of("select name from users where id = 3; -- one");
        List<List<SyntaxHighlighter.Span>> s = SyntaxHighlighter.highlight(Language.SQL, sql);
        check("sql keywords ignore case", has(s, sql, 0, "select", SyntaxHighlighter.Kind.KEYWORD) && has(s, sql, 0, "-- one", SyntaxHighlighter.Kind.COMMENT));
        List<String> css = List.of(".a { color: #ff8800; margin: 12px; }");
        List<List<SyntaxHighlighter.Span>> c = SyntaxHighlighter.highlight(Language.CSS, css);
        check("css property, colour, size", has(c, css, 0, "color", SyntaxHighlighter.Kind.ATTRIBUTE)
                && has(c, css, 0, "#ff8800", SyntaxHighlighter.Kind.NUMBER) && has(c, css, 0, "12px", SyntaxHighlighter.Kind.NUMBER));
        List<String> plain = List.of("just \"text\" 42");
        check("plain text has no colours", SyntaxHighlighter.highlight(Language.PLAIN_TEXT, plain).get(0).isEmpty());
        System.out.println(failures == 0 ? "All syntax checks passed." : failures + " check(s) failed.");
        System.exit(failures == 0 ? 0 : 1);   // Exit code for scripts
    }

    // First match
    private static boolean has(List<List<SyntaxHighlighter.Span>> all, List<String> lines, int line, String text, SyntaxHighlighter.Kind kind) {
        return has(all, lines, line, text, 1, kind);
    }

    // Nth match
    private static boolean has(List<List<SyntaxHighlighter.Span>> all, List<String> lines, int line, String text, int nth, SyntaxHighlighter.Kind kind) {
        int at = -1;                                                                // Position of the text
        for (int k = 0; k < nth; k++) at = lines.get(line).indexOf(text, at + 1);   // Find the nth occurrence
        int start = at;
        return at >= 0 && all.get(line).stream().anyMatch(sp -> sp.start() == start && sp.end() == start + text.length() && sp.kind() == kind);
    }

    // No span of a kind
    private static boolean none(List<List<SyntaxHighlighter.Span>> all, int line, SyntaxHighlighter.Kind kind) {
        return all.get(line).stream().noneMatch(sp -> sp.kind() == kind);
    }

    // Text not coloured
    private static boolean none(List<List<SyntaxHighlighter.Span>> all, List<String> lines, int line, String text) {
        int at = lines.get(line).indexOf(text);
        return all.get(line).stream().noneMatch(sp -> sp.start() < at + text.length() && sp.end() > at);
    }

    // One check
    private static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (!ok) failures++;
    }
}
