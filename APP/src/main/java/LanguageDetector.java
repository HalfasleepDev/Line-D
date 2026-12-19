// LanguageDetector.java (Decides which language a file is written in)
// Extension first, then content: shebang, markup signatures, then a score of language patterns

import java.util.ArrayList;       // growable lists
import java.util.EnumMap;         // per-language scores
import java.util.HashMap;         // extension lookup
import java.util.List;            // list interface
import java.util.Locale;          // lower-casing
import java.util.Map;             // map interface
import java.util.regex.Matcher;   // regex matching
import java.util.regex.Pattern;   // compiled regex

// Static helpers only
public final class LanguageDetector {
    // No instances
    private LanguageDetector() {}

    // The answer
    public static final class Detection {
        public final Language language;   // Detected language
        public final String method;       // "extension", "content", "shebang", ...
        public final double confidence;   // 0..1, how sure

        // Constructor
        Detection(Language language, String method, double confidence) {
            this.language = language;
            this.method = method;
            this.confidence = confidence;
        }

        // e.g. "Java (extension)"
        @Override public String toString() {
            return language.displayName + " (" + method + (method.equals("extension") ? "" : String.format(Locale.ROOT, ", %.0f%%", 100 * confidence)) + ")";
        }
    }

    private static final Map<String, Language> BY_EXT = new HashMap<>();   // extension -> language
    static {                                                               // Fill the table once
        for (Language l : Language.values()) {
            for (String e : l.extensions) BY_EXT.put(e, l);   // Each of its extensions
        }
    }

    // Content patterns: {language, regex, weight}. A pattern counts once per line it matches.
    private static final List<Object[]> PATTERNS = new ArrayList<>();   // The pattern table

    // Add one pattern
    private static void p(Language l, String regex, int weight) {
        PATTERNS.add(new Object[]{l, Pattern.compile(regex), weight});
    }
    static {   // The pattern table (Assistance with AI)
        p(Language.JAVA, "^\\s*package\\s+[\\w.]+;", 4);
        p(Language.JAVA, "^\\s*import\\s+java[x]?\\.", 5);
        p(Language.JAVA, "\\bSystem\\.(out|err)\\.print", 4);
        p(Language.JAVA, "\\bpublic\\s+(static\\s+)?(final\\s+)?(class|interface|enum|record)\\s", 3);
        p(Language.JAVA, "@Override\\b", 3);
        p(Language.JAVA, "\\bString\\[\\]\\s+args", 4);
        p(Language.CSHARP, "^\\s*using\\s+System[\\w.]*;", 5);
        p(Language.CSHARP, "\\bConsole\\.Write(Line)?\\(", 5);
        p(Language.CSHARP, "^\\s*namespace\\s+[\\w.]+\\s*\\{?\\s*$", 2);
        p(Language.CSHARP, "\\bpublic\\s+static\\s+void\\s+Main\\(", 5);
        p(Language.C, "^\\s*#include\\s*<(stdio|stdlib|string|math|unistd)\\.h>", 4);
        p(Language.C, "\\bprintf\\s*\\(", 2);
        p(Language.C, "\\bmalloc\\s*\\(|\\bfree\\s*\\(", 3);
        p(Language.C, "^\\s*typedef\\s+struct\\b", 3);
        p(Language.CPP, "^\\s*#include\\s*<(iostream|vector|string|map|memory|algorithm)>", 5);
        p(Language.CPP, "\\bstd::", 4);
        p(Language.CPP, "^\\s*template\\s*<", 4);
        p(Language.CPP, "\\b(cout|cin|cerr)\\s*(<<|>>)", 4);
        p(Language.CPP, "^\\s*(class|namespace)\\s+\\w+", 2);
        p(Language.CPP, "^\\s*using\\s+namespace\\s+\\w+;", 4);
        p(Language.PYTHON, "^\\s*def\\s+\\w+\\s*\\(.*\\)\\s*(->\\s*[\\w\\[\\], .]+)?:\\s*$", 5);
        p(Language.PYTHON, "^\\s*(from\\s+[\\w.]+\\s+)?import\\s+[\\w., ]+$", 2);        // Import x (no ;)
        p(Language.PYTHON, "^\\s*(elif\\s.*|else|try|except.*|finally)\\s*:\\s*$", 4);   // Block keywords with :
        p(Language.PYTHON, "\\bself\\.\\w+", 2);
        p(Language.PYTHON, "^\\s*print\\(", 1);
        p(Language.PYTHON, "^\\s*if\\s+__name__\\s*==", 5);
        p(Language.JAVASCRIPT, "\\bconsole\\.(log|error|warn)\\(", 4);
        p(Language.JAVASCRIPT, "\\bfunction\\s*\\w*\\s*\\(", 3);
        p(Language.JAVASCRIPT, "^\\s*(const|let)\\s+\\w+\\s*=", 2);
        p(Language.JAVASCRIPT, "=>", 1);
        p(Language.JAVASCRIPT, "\\brequire\\(['\"]|\\bmodule\\.exports\\b|\\bdocument\\.", 4);
        p(Language.TYPESCRIPT, ":\\s*(string|number|boolean|void|any)\\b", 3);
        p(Language.TYPESCRIPT, "^\\s*(export\\s+)?(interface|type)\\s+\\w+", 3);
        p(Language.GO, "^\\s*package\\s+\\w+\\s*$", 3);                           // Package main (no ;)
        p(Language.GO, "^\\s*func\\s+(\\(\\w+\\s+\\*?\\w+\\)\\s*)?\\w+\\(", 5);   // Func f( / func (r T) f(
        p(Language.GO, "\\w+\\s*:=", 2);
        p(Language.GO, "\\bfmt\\.\\w+\\(", 4);
        p(Language.RUST, "^\\s*(pub\\s+)?fn\\s+\\w+", 5);
        p(Language.RUST, "\\blet\\s+mut\\b", 4);
        p(Language.RUST, "\\b(println|vec|format)!", 4);
        p(Language.RUST, "^\\s*(impl|use)\\s+[\\w:<>]+", 2);   // Impl / use a::b
        p(Language.KOTLIN, "^\\s*(private\\s+|public\\s+)?fun\\s+\\w+", 5);
        p(Language.KOTLIN, "^\\s*(val|var)\\s+\\w+(\\s*:\\s*\\w+)?\\s*=", 2);
        p(Language.RUBY, "^\\s*def\\s+\\w+[!?]?(\\(.*\\))?\\s*$", 3);   // Def name (no colon)
        p(Language.RUBY, "^\\s*end\\s*$", 2);
        p(Language.RUBY, "^\\s*(puts|require)\\s", 3);
        p(Language.PHP, "<\\?php", 10);
        p(Language.PHP, "\\$\\w+\\s*=", 2);
        p(Language.SHELL, "^\\s*(fi|done|esac)\\s*$", 4);
        p(Language.SHELL, "^\\s*(if|while)\\s+\\[", 4);   // If [ ... ]
        p(Language.SHELL, "^\\s*echo\\s", 2);
        p(Language.SQL, "(?i)^\\s*(SELECT|INSERT\\s+INTO|UPDATE|DELETE\\s+FROM|CREATE\\s+TABLE)\\b", 5);
        p(Language.CSS, "^\\s*[.#]?[\\w-]+(\\s*[,>]\\s*[.#]?[\\w-]+)*\\s*\\{\\s*$", 1);
        p(Language.CSS, "^\\s*-?[a-z-]+\\s*:\\s*[^;]+;\\s*$", 2);
        p(Language.MARKDOWN, "^#{1,6}\\s+\\S", 3);
        p(Language.MARKDOWN, "^\\s*([-*]|\\d+\\.)\\s+\\S", 1);
        p(Language.MARKDOWN, "\\[[^\\]]+\\]\\([^)]+\\)", 2);
    }

    // Main entry point
    public static Detection detect(String fileName, List<String> lines) {
        String ext = extension(fileName);   // e.g. "java", or ""
        if (ext.equals("h")) {              // .h is shared by C and C++
            Detection d = byContent(lines);
            Language l = d.language == Language.CPP ? Language.CPP : Language.C;   // Only C or C++ make sense
            return new Detection(l, "extension .h + content", d.language == Language.CPP ? d.confidence : 0.6);
        }
        Language byExt = BY_EXT.get(ext);   // Look up the extension
        if (byExt != null) return new Detection(byExt, "extension", 1.0);
        return byContent(lines);   // No usable extension: look inside
    }

    // Content-only detection
    public static Detection byContent(List<String> lines) {
        String first = lines.isEmpty() ? "" : lines.get(0).trim();
        if (first.startsWith("#!")) {
            if (first.contains("python")) return new Detection(Language.PYTHON, "shebang", 0.95);
            if (first.matches(".*\\b(ba|z|k)?sh\\b.*")) return new Detection(Language.SHELL, "shebang", 0.95);
            if (first.contains("node")) return new Detection(Language.JAVASCRIPT, "shebang", 0.95);
            if (first.contains("ruby")) return new Detection(Language.RUBY, "shebang", 0.95);
            if (first.contains("php")) return new Detection(Language.PHP, "shebang", 0.95);
        }
        String head = firstNonBlank(lines).toLowerCase(Locale.ROOT);   // First real line, lower case
        if (head.startsWith("<?xml")) return new Detection(Language.XML, "markup signature", 0.95);
        if (head.startsWith("<!doctype html") || head.startsWith("<html")) return new Detection(Language.HTML, "markup signature", 0.95);
        if (head.startsWith("<?php")) return new Detection(Language.PHP, "markup signature", 0.95);
        if (looksLikeJson(lines)) return new Detection(Language.JSON, "JSON shape", 0.9);
        Map<Language, Integer> score = new EnumMap<>(Language.class);
        for (String line : lines) {
            for (Object[] pat : PATTERNS) {
                Matcher m = ((Pattern) pat[1]).matcher(line);   // Try it on this line
                if (m.find()) score.merge((Language) pat[0], (Integer) pat[2], Integer::sum);
            }
        }
        if (score.getOrDefault(Language.TYPESCRIPT, 0) > 0) {   // TypeScript is JavaScript plus types
            score.merge(Language.TYPESCRIPT, score.getOrDefault(Language.JAVASCRIPT, 0), Integer::sum);   // So it inherits JS points
        }
        if (score.getOrDefault(Language.CPP, 0) > 0) {                                    // C++ code usually looks like C too
            score.merge(Language.CPP, score.getOrDefault(Language.C, 0), Integer::sum);   // So it inherits C points
        }
        Language best = Language.PLAIN_TEXT;
        int bestScore = 0, total = 0, second = 0;   // Best, sum and runner-up
        for (Map.Entry<Language, Integer> e : score.entrySet()) {
            total += e.getValue();   // Sum of all points
            if (e.getValue() > bestScore) { second = bestScore; bestScore = e.getValue(); best = e.getKey(); }
            else if (e.getValue() > second) second = e.getValue();
        }
        if (bestScore < 3) return new Detection(Language.PLAIN_TEXT, "content (no clear signal)", 0.3);
        double conf = Math.min(0.95, 0.5 + 0.5 * (bestScore - second) / (double) Math.max(1, bestScore));
        return new Detection(best, "content", conf);
    }

    // Starts with { or [ and has "key": pairs
    private static boolean looksLikeJson(List<String> lines) {
        String all = String.join("\n", lines).trim();
        if (all.isEmpty()) return false;
        char a = all.charAt(0), z = all.charAt(all.length() - 1);   // First and last characters
        boolean wrapped = (a == '{' && z == '}') || (a == '[' && z == ']');
        return wrapped && all.matches("(?s).*\"[^\"]+\"\\s*:.*") && !all.contains(";");   // "key": ... and no ;
    }

    // First line with text
    private static String firstNonBlank(List<String> lines) {
        for (String l : lines) if (!l.isBlank()) return l.trim();
        return "";
    }

    // "dir/Main.JAVA" -> "java"
    static String extension(String fileName) {
        String base = fileName.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);   // Keep the file name only
        if (base.equalsIgnoreCase("pom.xml")) return "xml";
        int dot = base.lastIndexOf('.');
        return dot <= 0 ? "" : base.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
