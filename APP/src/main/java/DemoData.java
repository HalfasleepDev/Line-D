// DemoData.java (Builds a demo folder with the history shown in UI concept 3)
// Usage: java -cp out DemoData ~/line-d-demo   (names are the concept's placeholders, not real users)
// AI assistance with test data
import java.nio.charset.StandardCharsets;   // UTF-8
import java.nio.file.Files;                 // file helpers
import java.nio.file.Path;                  // folder paths
import java.util.List;                      // line lists

// Developer tool
public final class DemoData {
    // Build the folder
    public static void main(String[] args) throws Exception {
        if (args.length != 1) { System.out.println("usage: java -cp out DemoData <empty folder>"); return; }
        Path root = Path.of(args[0].replaceFirst("^~", System.getProperty("user.home")));
        if (Files.exists(root.resolve(VersionStore.DIR))) { System.out.println(root + " already has a .line-d history."); return; }
        Files.createDirectories(root);
        VersionStore store = VersionStore.open(root);
        long day = 24L * 3600 * 1000, now = System.currentTimeMillis();
        String v1 = String.join("\n", "package com.lined.demo;", "", "public class HelloWorld {", "", "    public static void main(String[] args) {",
                "        System.out.println(\"Hello, world!\");", "    }", "}", "");
        String v2 = v1.replace("public class HelloWorld {\n", "public class HelloWorld {\n\n    private static final String GREETING = \"Hi\";\n");
        String v3 = String.join("\n", "package com.lined.demo;", "", "import java.util.List;", "", "public class HelloWorld {", "",
                "    private static final String GREETING = \"Hi\";", "", "    public static void main(String[] args) {",
                "        List<String> names = List.of(\"Ada\");", "        for (String name : names) {",
                "            System.out.println(GREETING + \", \" + name + \"!\");", "        }", "    }", "}", "");
        String v4 = v3.replace("\"Hi\"", "\"Hello\"").replace("List.of(\"Ada\")", "List.of(\"Ada\", \"Linus\")");
        String v5 = v4.replace("HelloWorld", "ByeWorld").replace("\"Hello\"", "\"Bye\"").replace("List.of(\"Ada\", \"Linus\")", "List.of(\"Ada\", \"Linus\", \"Grace\")")
                .replace("        }\n    }\n}", "        }\n        System.exit(0);\n    }\n}");   // Concept's latest version
        Path hello = root.resolve("HelloWorld.java");                                              // The main demo file
        TrackedFile f = store.track("HelloWorld.java");
        add(store, f, hello, v1, now - 3 * day, "jordan.k", Version.NOTE_FIRST);
        add(store, f, hello, v2, now - 3 * day + 7 * 3600_000, "maya.s", "");
        add(store, f, hello, v3, now - 2 * day, "alex.r", "");
        add(store, f, hello, v4, now - day, "jordan.k", "");
        add(store, f, hello, v5, now - 3600_000, "alex.r", "");
        String u1 = "public final class Utils {\n    private Utils() { }\n\n    static int twice(int x) {\n        return x * 2;\n    }\n}\n";
        String u2 = u1.replace("return x * 2;", "return x + x;   // same result");
        TrackedFile u = store.track("Utils.java");
        add(store, u, root.resolve("Utils.java"), u1, now - 2 * day, "maya.s", Version.NOTE_FIRST);
        add(store, u, root.resolve("Utils.java"), u2, now - 5 * 3600_000, "jordan.k", "");
        String u3 = "public final class Utils {\n    private Utils() { }\n\n    /** Half of x, rounded down. */\n    static int half(int x) {\n        return x / 2;\n    }\n\n"
                + "    // Doubles x.\n    static int twice(int x) {\n        return x + x;   // doubles x\n    }\n}\n";   // Utils v3: a new method plus comment-only edits
        add(store, u, root.resolve("Utils.java"), u3, now - 2 * 3600_000, "maya.s", "");   // v3 (try "Hide comment-only changes")
        TrackedFile c = store.track("config.yml");
        add(store, c, root.resolve("config.yml"), "greeting: Hello\nlanguage: en\n", now - 2 * day, "alex.r", Version.NOTE_FIRST);
        Files.writeString(root.resolve("README.md"), "# Demo\n\nNot tracked yet: tick it in the Files tab.\n", StandardCharsets.UTF_8);
        System.out.println("Demo folder ready: " + root);
    }

    // One version
    private static void add(VersionStore store, TrackedFile f, Path file, String text, long time, String author, String note) throws Exception {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Version latest = store.latest(f);
        List<String> before = latest == null ? List.of() : TextFiles.lines(store.content(f, latest.number()));
        ChangeSummary s = ChangeSummary.of(DiffSession.compare(new SourceFile(f.relPath(), before),
                new SourceFile(f.relPath(), TextFiles.lines(bytes)), null, ProgressListener.NONE).rows());
        store.add(f, bytes, time, author, s, note);
        Files.write(file, bytes);   // The file on disk matches the latest
        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(time));
    }
}
