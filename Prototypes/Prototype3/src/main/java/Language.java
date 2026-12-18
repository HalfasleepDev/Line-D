import java.util.Arrays;          // array -> list
import java.util.Collections;     // read-only wrappers
import java.util.LinkedHashSet;   // ordered keyword sets
import java.util.List;            // list interface
import java.util.Set;             // set interface

/**
 * Languages Line-d can recognise, with what later features need from each:
 *   - comment syntax and string quotes: to tell code from comments (CommentScanner), so a
 *     comment-only edit can be ignored when looking for bug-introducing changes (SZZ-style);
 *   - keywords: for syntax highlighting in the JavaFX UI.
 */
public enum Language {
    // Name          line   block   block  quotes  extensions                         keywords (abridged)
    JAVA("Java", "//", "/*", "*/", "\"'", "java",   // Java
            // Keywords
            "abstract boolean break byte case catch char class continue default do double else enum extends final finally float for if implements import instanceof int interface long new null package private protected public return short static super switch this throw throws try void while var record"),
    C("C", "//", "/*", "*/", "\"'", "c",   // C (.h decided by content)
            // Keywords
            "auto break case char const continue default do double else enum extern float for goto if int long register return short signed sizeof static struct switch typedef union unsigned void volatile while NULL"),
    CPP("C++", "//", "/*", "*/", "\"'", "cpp cc cxx hpp hh hxx",   // C++
            // Keywords
            "auto bool break case catch char class const constexpr continue default delete do double else enum explicit false float for friend if inline int long namespace new nullptr operator private protected public return short static struct switch template this throw true try typedef typename using virtual void while"),
    CSHARP("C#", "//", "/*", "*/", "\"'", "cs",   // C#
            // Keywords
            "abstract bool break case catch class const continue decimal default do double else enum false finally float for foreach if int interface internal namespace new null object override private protected public return static string struct switch this throw true try using var virtual void while"),
    JAVASCRIPT("JavaScript", "//", "/*", "*/", "\"'`", "js mjs cjs jsx",   // JavaScript
            // Keywords
            "async await break case catch class const continue default delete do else export extends false finally for function if import in instanceof let new null return super switch this throw true try typeof undefined var void while yield"),
    TYPESCRIPT("TypeScript", "//", "/*", "*/", "\"'`", "ts tsx",   // TypeScript
            // Keywords
            "abstract any as async await boolean break case catch class const continue default else enum export extends false for from function if implements import interface let new null number private protected public readonly return string super switch this throw true try type typeof undefined var void while"),
    PYTHON("Python", "#", null, null, "\"'", "py pyw",   // Python
            // Keywords
            "and as assert async await break class continue def del elif else except False finally for from global if import in is lambda None nonlocal not or pass raise return self True try while with yield"),
    GO("Go", "//", "/*", "*/", "\"'`", "go",   // Go
            // Keywords
            "break case chan const continue default defer else fallthrough for func go goto if import interface map nil package range return select struct switch type var"),
    RUST("Rust", "//", "/*", "*/", "\"", "rs",   // Rust ('a is a lifetime, not a string)
            // Keywords
            "as break const continue crate else enum extern false fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait true type unsafe use where while"),
    KOTLIN("Kotlin", "//", "/*", "*/", "\"'", "kt kts",   // Kotlin
            // Keywords
            "as break class continue do else false for fun if import in interface is null object package return super this throw true try typealias val var when while"),
    RUBY("Ruby", "#", null, null, "\"'", "rb",   // Ruby
            // Keywords
            "alias and begin break case class def defined do else elsif end ensure false for if in module next nil not or redo rescue retry return self super then true undef unless until when while yield"),
    PHP("PHP", "//", "/*", "*/", "\"'", "php",   // PHP
            // Keywords
            "abstract array as break case catch class const continue default do echo else elseif extends false final for foreach function if implements interface namespace new null private protected public return static switch throw true try use while"),
    SHELL("Shell", "#", null, null, "\"'", "sh bash zsh",   // Shell scripts
            // Keywords
            "case do done elif else esac export fi for function if in local read return then until while echo"),
    SQL("SQL", "--", "/*", "*/", "'", "sql",   // SQL
            // Keywords
            "SELECT FROM WHERE INSERT INTO VALUES UPDATE SET DELETE CREATE TABLE DROP ALTER JOIN LEFT RIGHT INNER OUTER ON GROUP BY ORDER HAVING AS AND OR NOT NULL PRIMARY KEY"),
    HTML("HTML", null, "<!--", "-->", "\"'", "html htm",   // HTML
            ""),   // No keywords needed
    XML("XML", null, "<!--", "-->", "\"'", "xml xsd fxml",   // XML (incl. JavaFX .fxml)
            ""),   // No keywords needed
    CSS("CSS", null, "/*", "*/", "\"'", "css",   // CSS (also JavaFX styles)
            ""),   // No keywords needed
    JSON("JSON", null, null, null, "\"", "json",   // JSON has no comments
            "true false null"),   // Keywords
    MARKDOWN("Markdown", null, "<!--", "-->", "", "md markdown",   // Markdown
            ""),   // No keywords needed
    PLAIN_TEXT("Plain text", null, null, null, "", "txt",   // Fallback
            "");   // No keywords needed

    public final String displayName;        // e.g. "C++"
    public final String lineComment;        // e.g. "//", or null
    public final String blockStart;         // e.g. "/*", or null
    public final String blockEnd;           // e.g. "*/", or null
    public final String quotes;             // Characters that open a string
    public final List<String> extensions;   // File extensions, lower case
    public final Set<String> keywords;      // Reserved words for highlighting

    // Constructor
    Language(String displayName, String lineComment, String blockStart, String blockEnd,
             String quotes, String extensions, String keywords) {
        this.displayName = displayName;                                                         // Store name
        this.lineComment = lineComment;                                                         // Store line comment marker
        this.blockStart = blockStart;                                                           // Store block comment start
        this.blockEnd = blockEnd;                                                               // Store block comment end
        this.quotes = quotes;                                                                   // Store string quote characters
        this.extensions = Collections.unmodifiableList(Arrays.asList(extensions.split(" ")));   // Split extensions
        this.keywords = keywords.isEmpty() ? Collections.emptySet()                             // No keywords
                : Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(keywords.split(" "))));   // Split keywords
    }

    // Can this language contain comments?
    public boolean hasComments() {
        return lineComment != null || blockStart != null;   // Either kind of comment
    }

    // Short name for XML, e.g. "cpp"
    public String id() {
        return name().toLowerCase().replace('_', '-');   // CPP -> cpp, PLAIN_TEXT -> plain-text
    }
}
