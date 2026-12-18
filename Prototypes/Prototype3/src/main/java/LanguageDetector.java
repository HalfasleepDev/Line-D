import java.util.ArrayList;       // growable lists
import java.util.EnumMap;         // per-language scores
import java.util.HashMap;         // extension lookup
import java.util.List;            // list interface
import java.util.Locale;          // lower-casing
import java.util.Map;             // map interface
import java.util.regex.Matcher;   // regex matching
import java.util.regex.Pattern;   // compiled regex

/**
 * Decides which language a file is written in.
 *
 * 1. File extension, when it names exactly one language (".java" -> Java).
 * 2. Ambiguous extension (".h" can be C or C++): decided by the content.
 * 3. No or unknown extension: shebang line ("#!/usr/bin/env python"), then markup
 *    signatures (<?xml, <!DOCTYPE html, JSON shape), then a score of language-specific
 *    patterns ("System.out.", "def name(...):", "std::", ":=", ...). Highest score wins.
 * The result says how it was decided, so the UI can show "Java (from extension)".
 */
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
            this.language = language;       // Store language
            this.method = method;           // Store method
            this.confidence = confidence;   // Store confidence
        }

        // e.g. "Java (extension)"
        @Override public String toString() {
            // Text form
            return language.displayName + " (" + method + (method.equals("extension") ? "" : String.format(Locale.ROOT, ", %.0f%%", 100 * confidence)) + ")";
        }
    }

    private static final Map<String, Language> BY_EXT = new HashMap<>();   // Extension -> language
    static {                                                               // Fill the table once
        // Every language
        for (Language l : Language.values()) {
            for (String e : l.extensions) BY_EXT.put(e, l);   // Each of its extensions
        }
    }

    // Content patterns: {language, regex, weight}. A pattern counts once per line it matches.
    private static final List<Object[]> PATTERNS = new ArrayList<>();   // The pattern table

    // Add one pattern
    private static void p(Language l, String regex, int weight) {
        PATTERNS.add(new Object[]{l, Pattern.compile(regex), weight});   // Compile and store
    }
    static {   // The pattern table
        p(Language.JAVA, "^\\s*package\\s+[\\w.]+;", 4);                                                   // Package a.b;
        p(Language.JAVA, "^\\s*import\\s+java[x]?\\.", 5);                                                 // Import java.util...
        p(Language.JAVA, "\\bSystem\\.(out|err)\\.print", 4);                                              // System.out.println
        p(Language.JAVA, "\\bpublic\\s+(static\\s+)?(final\\s+)?(class|interface|enum|record)\\s", 3);     // Public class
        p(Language.JAVA, "@Override\\b", 3);                                                               // Annotations
        p(Language.JAVA, "\\bString\\[\\]\\s+args", 4);                                                    // Main signature
        p(Language.CSHARP, "^\\s*using\\s+System[\\w.]*;", 5);                                             // Using System;
        p(Language.CSHARP, "\\bConsole\\.Write(Line)?\\(", 5);                                             // Console.WriteLine
        p(Language.CSHARP, "^\\s*namespace\\s+[\\w.]+\\s*\\{?\\s*$", 2);                                   // Namespace X {
        p(Language.CSHARP, "\\bpublic\\s+static\\s+void\\s+Main\\(", 5);                                   // C# entry point
        p(Language.C, "^\\s*#include\\s*<(stdio|stdlib|string|math|unistd)\\.h>", 4);                      // C headers
        p(Language.C, "\\bprintf\\s*\\(", 2);                                                              // Printf
        p(Language.C, "\\bmalloc\\s*\\(|\\bfree\\s*\\(", 3);                                               // Manual memory
        p(Language.C, "^\\s*typedef\\s+struct\\b", 3);                                                     // Typedef struct
        p(Language.CPP, "^\\s*#include\\s*<(iostream|vector|string|map|memory|algorithm)>", 5);            // C++ headers
        p(Language.CPP, "\\bstd::", 4);                                                                    // Std:: namespace
        p(Language.CPP, "^\\s*template\\s*<", 4);                                                          // Templates
        p(Language.CPP, "\\b(cout|cin|cerr)\\s*(<<|>>)", 4);                                               // Stream I/O
        p(Language.CPP, "^\\s*(class|namespace)\\s+\\w+", 2);                                              // Class / namespace
        p(Language.CPP, "^\\s*using\\s+namespace\\s+\\w+;", 4);                                            // Using namespace std;
        p(Language.PYTHON, "^\\s*def\\s+\\w+\\s*\\(.*\\)\\s*(->\\s*[\\w\\[\\], .]+)?:\\s*$", 5);           // Def f(x):
        p(Language.PYTHON, "^\\s*(from\\s+[\\w.]+\\s+)?import\\s+[\\w., ]+$", 2);                          // Import x (no ;)
        p(Language.PYTHON, "^\\s*(elif\\s.*|else|try|except.*|finally)\\s*:\\s*$", 4);                     // Block keywords with :
        p(Language.PYTHON, "\\bself\\.\\w+", 2);                                                           // self.x
        p(Language.PYTHON, "^\\s*print\\(", 1);                                                            // print(...)
        p(Language.PYTHON, "^\\s*if\\s+__name__\\s*==", 5);                                                // Main guard
        p(Language.JAVASCRIPT, "\\bconsole\\.(log|error|warn)\\(", 4);                                     // console.log
        p(Language.JAVASCRIPT, "\\bfunction\\s*\\w*\\s*\\(", 3);                                           // Function f(
        p(Language.JAVASCRIPT, "^\\s*(const|let)\\s+\\w+\\s*=", 2);                                        // Const x =
        p(Language.JAVASCRIPT, "=>", 1);                                                                   // Arrow functions
        p(Language.JAVASCRIPT, "\\brequire\\(['\"]|\\bmodule\\.exports\\b|\\bdocument\\.", 4);             // Node / browser
        p(Language.TYPESCRIPT, ":\\s*(string|number|boolean|void|any)\\b", 3);                             // Type annotations
        p(Language.TYPESCRIPT, "^\\s*(export\\s+)?(interface|type)\\s+\\w+", 3);                           // Interface / type
        p(Language.GO, "^\\s*package\\s+\\w+\\s*$", 3);                                                    // Package main (no ;)
        p(Language.GO, "^\\s*func\\s+(\\(\\w+\\s+\\*?\\w+\\)\\s*)?\\w+\\(", 5);                            // Func f( / func (r T) f(
        p(Language.GO, "\\w+\\s*:=", 2);                                                                   // Short declaration
        p(Language.GO, "\\bfmt\\.\\w+\\(", 4);                                                             // fmt.Println
        p(Language.RUST, "^\\s*(pub\\s+)?fn\\s+\\w+", 5);                                                  // Fn name
        p(Language.RUST, "\\blet\\s+mut\\b", 4);                                                           // Let mut
        p(Language.RUST, "\\b(println|vec|format)!", 4);                                                   // Macros
        p(Language.RUST, "^\\s*(impl|use)\\s+[\\w:<>]+", 2);                                               // Impl / use a::b
        p(Language.KOTLIN, "^\\s*(private\\s+|public\\s+)?fun\\s+\\w+", 5);                                // Fun name
        p(Language.KOTLIN, "^\\s*(val|var)\\s+\\w+(\\s*:\\s*\\w+)?\\s*=", 2);                              // Val x =
        p(Language.RUBY, "^\\s*def\\s+\\w+[!?]?(\\(.*\\))?\\s*$", 3);                                      // Def name (no colon)
        p(Language.RUBY, "^\\s*end\\s*$", 2);                                                              // End
        p(Language.RUBY, "^\\s*(puts|require)\\s", 3);                                                     // Puts / require
        p(Language.PHP, "<\\?php", 10);                                                                    // <?php
        p(Language.PHP, "\\$\\w+\\s*=", 2);                                                                // $x =
        p(Language.SHELL, "^\\s*(fi|done|esac)\\s*$", 4);                                                  // Block ends
        p(Language.SHELL, "^\\s*(if|while)\\s+\\[", 4);                                                    // If [ ... ]
        p(Language.SHELL, "^\\s*echo\\s", 2);                                                              // Echo
        p(Language.SQL, "(?i)^\\s*(SELECT|INSERT\\s+INTO|UPDATE|DELETE\\s+FROM|CREATE\\s+TABLE)\\b", 5);   // Statements
        p(Language.CSS, "^\\s*[.#]?[\\w-]+(\\s*[,>]\\s*[.#]?[\\w-]+)*\\s*\\{\\s*$", 1);                    // Selector {
        p(Language.CSS, "^\\s*-?[a-z-]+\\s*:\\s*[^;]+;\\s*$", 2);                                          // Property: value;
        p(Language.MARKDOWN, "^#{1,6}\\s+\\S", 3);                                                         // # Heading
        p(Language.MARKDOWN, "^\\s*([-*]|\\d+\\.)\\s+\\S", 1);                                             // List items
        p(Language.MARKDOWN, "\\[[^\\]]+\\]\\([^)]+\\)", 2);                                               // [link](url)
    }

    // Main entry point
    public static Detection detect(String fileName, List<String> lines) {
        String ext = extension(fileName);   // e.g. "java", or ""

        // .h is shared by C and C++
        if (ext.equals("h")) {
            Detection d = byContent(lines);   // Look inside
            Language l = d.language == Language.CPP ? Language.CPP : Language.C;   // Only C or C++ make sense
            // Say why
            return new Detection(l, "extension .h + content", d.language == Language.CPP ? d.confidence : 0.6);
        }
        Language byExt = BY_EXT.get(ext);                                   // Look up the extension
        if (byExt != null) return new Detection(byExt, "extension", 1.0);   // Unambiguous extension
        return byContent(lines);                                            // No usable extension: look inside
    }

    // Content-only detection
    public static Detection byContent(List<String> lines) {
        String first = lines.isEmpty() ? "" : lines.get(0).trim();   // First line

        // Shebang line
        if (first.startsWith("#!")) {
            // Python
            if (first.contains("python")) return new Detection(Language.PYTHON, "shebang", 0.95);
            // Sh/bash/zsh
            if (first.matches(".*\\b(ba|z|k)?sh\\b.*")) return new Detection(Language.SHELL, "shebang", 0.95);
            // Node
            if (first.contains("node")) return new Detection(Language.JAVASCRIPT, "shebang", 0.95);
            // Ruby
            if (first.contains("ruby")) return new Detection(Language.RUBY, "shebang", 0.95);
            // Php
            if (first.contains("php")) return new Detection(Language.PHP, "shebang", 0.95);
        }
        String head = firstNonBlank(lines).toLowerCase(Locale.ROOT);   // First real line, lower case
        // XML declaration
        if (head.startsWith("<?xml")) return new Detection(Language.XML, "markup signature", 0.95);
        // HTML
        if (head.startsWith("<!doctype html") || head.startsWith("<html")) return new Detection(Language.HTML, "markup signature", 0.95);
        // PHP
        if (head.startsWith("<?php")) return new Detection(Language.PHP, "markup signature", 0.95);
        // JSON
        if (looksLikeJson(lines)) return new Detection(Language.JSON, "JSON shape", 0.9);
        Map<Language, Integer> score = new EnumMap<>(Language.class);   // Points per language

        // Every line
        for (String line : lines) {
            // Every pattern
            for (Object[] pat : PATTERNS) {
                Matcher m = ((Pattern) pat[1]).matcher(line);                                   // Try it on this line
                if (m.find()) score.merge((Language) pat[0], (Integer) pat[2], Integer::sum);   // Add its weight
            }
        }

        // TypeScript is JavaScript plus types
        if (score.getOrDefault(Language.TYPESCRIPT, 0) > 0) {
            score.merge(Language.TYPESCRIPT, score.getOrDefault(Language.JAVASCRIPT, 0), Integer::sum);   // So it inherits JS points
        }

        // C++ code usually looks like C too
        if (score.getOrDefault(Language.CPP, 0) > 0) {
            score.merge(Language.CPP, score.getOrDefault(Language.C, 0), Integer::sum);   // So it inherits C points
        }
        Language best = Language.PLAIN_TEXT;        // Fallback answer
        int bestScore = 0, total = 0, second = 0;   // Best, sum and runner-up

        // Each scored language
        for (Map.Entry<Language, Integer> e : score.entrySet()) {
            total += e.getValue();   // Sum of all points
            // New leader
            if (e.getValue() > bestScore) { second = bestScore; bestScore = e.getValue(); best = e.getKey(); }
            else if (e.getValue() > second) second = e.getValue();   // New runner-up
        }
        if (bestScore < 3) return new Detection(Language.PLAIN_TEXT, "content (no clear signal)", 0.3);     // Too little evidence
        double conf = Math.min(0.95, 0.5 + 0.5 * (bestScore - second) / (double) Math.max(1, bestScore));   // Margin over runner-up
        return new Detection(best, "content", conf);                                                        // The winner
    }

    // Starts with { or [ and has "key": pairs
    private static boolean looksLikeJson(List<String> lines) {
        String all = String.join("\n", lines).trim();                                     // Whole file
        if (all.isEmpty()) return false;                                                  // Empty file
        char a = all.charAt(0), z = all.charAt(all.length() - 1);                         // First and last characters
        boolean wrapped = (a == '{' && z == '}') || (a == '[' && z == ']');               // Object or array
        return wrapped && all.matches("(?s).*\"[^\"]+\"\\s*:.*") && !all.contains(";");   // "key": ... and no ;
    }

    // First line with text
    private static String firstNonBlank(List<String> lines) {
        for (String l : lines) if (!l.isBlank()) return l.trim();   // Found one
        return "";                                                  // File is blank
    }

    // "dir/Main.JAVA" -> "java"
    static String extension(String fileName) {
        String base = fileName.replace('\\', '/');                                 // Normalise Windows separators
        base = base.substring(base.lastIndexOf('/') + 1);                          // Keep the file name only
        if (base.equalsIgnoreCase("pom.xml")) return "xml";                        // Special name
        int dot = base.lastIndexOf('.');                                           // Last dot
        return dot <= 0 ? "" : base.substring(dot + 1).toLowerCase(Locale.ROOT);   // Text after it
    }
}
