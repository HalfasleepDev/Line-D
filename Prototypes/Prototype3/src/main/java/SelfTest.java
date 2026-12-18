import java.io.File;                        // sample folder
import java.nio.charset.StandardCharsets;   // UTF-8
import java.nio.file.Files;                 // read samples
import java.util.ArrayList;                 // growable lists
import java.util.Arrays;                    // sorting, array -> list
import java.util.HashMap;                   // id table for the reference LCS
import java.util.List;                      // list interface
import java.util.Random;                    // random test inputs

/**
 * Checks the new Prototype 3 parts on their own.
 *
 *   java -cp out SelfTest            (run from the project folder)
 *
 * 1. Hirschberg LCS gives the same LCS length as Prototype 2's full table (random inputs,
 *    recursion forced with a tiny base case) and always returns a valid common subsequence.
 * 2. Memory: LCS of two 20,000-line lists, measuring heap use.
 * 3. CommentScanner on tricky lines ("//" inside strings, multi-line block comments, ...).
 * 4. Language detection on testdata_languages/: by extension and by content alone.
 */
public final class SelfTest {
    private static int failures = 0;   // Failed checks so far

    // Entry point
    public static void main(String[] args) throws Exception {
        hirschbergMatchesTable();   // Test 1
        hirschbergMemory();   // Test 2
        commentScanner();   // Test 3
        languageDetection(new File(args.length > 0 ? args[0] : "testdata_languages"));   // Test 4
        // Verdict
        System.out.println(failures == 0 ? "\nALL SELF-TESTS PASSED" : "\n" + failures + " CHECK(S) FAILED");
        if (failures > 0) System.exit(1);   // Non-zero exit for scripts
    }

    // Test 1
    private static void hirschbergMatchesTable() {
        Random rnd = new Random(42);        // Fixed seed: repeatable
        int trials = 3000, samePairs = 0;   // How many runs, how many identical answers

        // Each random trial
        for (int t = 0; t < trials; t++) {
            List<String> a = randomList(rnd, rnd.nextInt(80), 1 + rnd.nextInt(6));   // Old list
            List<String> b = randomList(rnd, rnd.nextInt(80), 1 + rnd.nextInt(6));   // New list
            List<int[]> h = LcsDiff.lcs(a, b, 16);                                   // Hirschberg with a tiny base case
            List<int[]> q = reference(a, b);                                         // Prototype 2's full table
            check(h.size() == q.size(), "LCS length differs on trial " + t);         // Same length?
            check(valid(a, b, h), "invalid subsequence on trial " + t);              // A real common subsequence?
            if (samePairsAs(h, q)) samePairs++;                                      // Exactly the same pairs?
        }
        // Report
        System.out.printf("1. Hirschberg vs full table: %d random cases, same LCS length in all, identical pairs in %.1f%%%n",
                trials, 100.0 * samePairs / trials);   // Share of identical answers
    }

    // Test 2
    private static void hirschbergMemory() {
        Random rnd = new Random(7);   // Fixed seed
        List<String> a = new ArrayList<>(), b = new ArrayList<>();   // Two 20,000-line lists
        for (int i = 0; i < 20_000; i++) a.add("line " + rnd.nextInt(5000));   // Old: random lines
        // New: ~5% deleted, ~5% edited
        for (String s : a) if (rnd.nextInt(20) != 0) b.add(rnd.nextInt(20) == 0 ? s + " x" : s);
        Runtime rt = Runtime.getRuntime();   // Heap statistics
        System.gc();   // Start from a clean heap
        long before = rt.totalMemory() - rt.freeMemory();   // Heap in use before
        long t0 = System.nanoTime();   // Start timer
        int len = LcsDiff.lcs(a, b).size();   // Run the LCS
        double secs = (System.nanoTime() - t0) / 1e9;   // Elapsed seconds
        long after = rt.totalMemory() - rt.freeMemory();   // Heap in use after (upper bound of peak)
        long table = (long) (a.size() + 1) * (b.size() + 1) * 4;   // What a full int table would need
        // Report
        System.out.printf("2. LCS of %,d x %,d lines: length %,d in %.2f s; heap grew ~%,d MB (a full table needs %,d MB)%n",
                a.size(), b.size(), len, secs, Math.max(0, after - before) >> 20, table >> 20);   // Numbers
        check(len > 0, "large LCS returned nothing");   // Sanity check
    }

    // Test 3
    private static void commentScanner() {
        String[][] cases = {   // {language, line(s) joined by \n, expected kinds, expected code of line 1}
            // // inside a string
            {"JAVA", "String url = \"http://x\"; // home", "CODE_AND_COMMENT", "String url = \"http://x\";"},
            // Block comment over 3 lines
            {"JAVA", "/* start\nstill comment\nend */ int x = 1;", "COMMENT COMMENT CODE_AND_COMMENT", ""},
            {"JAVA", "char c = '/'; int y = 2;", "CODE", "char c = '/'; int y = 2;"},   // Slash in a char literal
            // # inside a string
            {"PYTHON", "s = \"#not a comment\"  # real", "CODE_AND_COMMENT", "s = \"#not a comment\""},
            // Triple-quoted string
            {"PYTHON", "doc = \"\"\"line one\n# still in the string\n\"\"\"", "CODE CODE CODE", "doc = \"\"\"line one"},
            {"SQL", "SELECT 1; -- note", "CODE_AND_COMMENT", "SELECT 1;"},   // SQL comment
            {"JAVA", "   ", "BLANK", ""},   // Blank line
        };
        int ok = 0;   // Passed cases

        // Each case
        for (String[] c : cases) {
            // Scan it
            CommentScanner s = new CommentScanner(Language.valueOf(c[0]), Arrays.asList(c[1].split("\n", -1)));
            StringBuilder kinds = new StringBuilder();   // Kinds as text
            // Join them
            for (LineKind k : s.kinds) kinds.append(kinds.length() == 0 ? "" : " ").append(k);
            // Compare
            boolean pass = kinds.toString().equals(c[2]) && (c[3].isEmpty() || s.code.get(0).equals(c[3]));
            // Report failures
            check(pass, "comment scan: " + c[1].replace("\n", "\\n") + " -> " + kinds + " / " + s.code.get(0));
            if (pass) ok++;   // Count passes
        }
        System.out.printf("3. Comment scanner: %d/%d tricky cases correct%n", ok, cases.length);   // Report
    }

    // Test 4
    private static void languageDetection(File dir) throws Exception {
        File[] files = dir.listFiles(File::isFile);   // The labelled samples
        // Nothing to do
        if (files == null || files.length == 0) { System.out.println("4. (no samples in " + dir + ")"); return; }
        Arrays.sort(files);   // Stable order
        int byExt = 0, byContent = 0;   // Correct answers per method
        List<String> misses = new ArrayList<>();   // Content-only mistakes

        // Each sample
        for (File f : files) {
            String expected = f.getName().substring(0, f.getName().indexOf("__"));              // Label before "__"
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);        // Its lines
            LanguageDetector.Detection withExt = LanguageDetector.detect(f.getName(), lines);   // Name + content
            LanguageDetector.Detection noExt = LanguageDetector.byContent(lines);               // Content only
            if (withExt.language.id().equals(expected)) byExt++;                                // Right with the extension
            else misses.add("  with extension: " + f.getName() + " -> " + withExt);             // Note the miss
            if (noExt.language.id().equals(expected)) byContent++;                              // Right from content alone
            else misses.add("  content only:   " + f.getName() + " -> " + noExt);               // Note the miss
        }
        // Report
        System.out.printf("4. Language detection on %d samples: %d correct using the file name, %d correct from content alone%n",
                files.length, byExt, byContent);   // Numbers
        misses.forEach(System.out::println);                                           // List mistakes
        check(byExt == files.length, "detection with extensions should be perfect");   // Extensions are authoritative
    }

    // Full-table LCS (Prototype 2)
    private static List<int[]> reference(List<String> a, List<String> b) {
        HashMap<String, Integer> ids = new HashMap<>();               // Shared id table
        int[] x = LcsDiff.toIds(a, ids), y = LcsDiff.toIds(b, ids);   // Lists as ids
        List<int[]> out = new ArrayList<>();                          // Pairs
        LcsDiff.quadratic(x, 0, x.length, y, 0, y.length, out);       // The reference answer
        return out;                                                   // Pairs in order
    }

    // Strictly increasing, equal keys
    private static boolean valid(List<String> a, List<String> b, List<int[]> pairs) {
        int pi = -1, pj = -1;   // Previous pair

        // Each pair
        for (int[] p : pairs) {
            if (p[0] <= pi || p[1] <= pj) return false;           // Not increasing
            if (!a.get(p[0]).equals(b.get(p[1]))) return false;   // Keys differ
            pi = p[0]; pj = p[1];                                 // Remember it
        }
        return true;   // All good
    }

    // Identical pair lists?
    private static boolean samePairsAs(List<int[]> x, List<int[]> y) {
        if (x.size() != y.size()) return false;                                                    // Different lengths
        for (int k = 0; k < x.size(); k++) if (!Arrays.equals(x.get(k), y.get(k))) return false;   // Compare each pair
        return true;                                                                               // Identical
    }

    // Random keys like "k3"
    private static List<String> randomList(Random rnd, int size, int alphabet) {
        List<String> out = new ArrayList<>(size);                              // Result
        for (int i = 0; i < size; i++) out.add("k" + rnd.nextInt(alphabet));   // Small alphabet = many ties
        return out;                                                            // The list
    }

    // Record a failure
    private static void check(boolean ok, String message) {
        if (!ok) { failures++; System.out.println("   FAIL: " + message); }   // Print it
    }
}
