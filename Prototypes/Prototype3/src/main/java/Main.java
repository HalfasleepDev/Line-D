import java.io.FileOutputStream;   // XML output file
import java.io.OutputStream;       // output stream
import java.nio.file.Files;        // file checks
import java.nio.file.Path;         // file locations
import java.nio.file.Paths;        // build paths from strings
import java.util.ArrayList;        // growable list
import java.util.List;             // list interface
import java.util.Locale;           // number formatting
import java.util.Map;              // step timings

/**
 * Entry point of Line-d prototype 3 (command line; no UI yet).
 *
 *   java ... -cp out Main                            run the test cases, then show a demo diff
 *   java ... -cp out Main old.java new.java          side-by-side view, then the XML
 *   java ... -cp out Main old.java new.java m.xml    side-by-side view, XML written to m.xml
 * Options (anywhere on the line):
 *   --no-color       no ANSI colours (also when NO_COLOR is set)
 *   --shortlist=N    SimHash candidates per line (default 12; 0 = compare every pair, like P2)
 *   --stats          print time per step and the number of Levenshtein computations
 *   --quiet          skip the side-by-side view (useful for large files and benchmarks)
 *
 * "mvn javafx:run" starts Main with no arguments; pass files with -Djavafx.args="old new out.xml".
 */
public final class Main {
    private static final String DEMO = "testdata/07_mixed";   // Case shown when no files are given

    // Entry point
    public static void main(String[] args) throws Exception {
        boolean color = System.getenv("NO_COLOR") == null;   // Colours on unless NO_COLOR is set
        boolean stats = false, quiet = false;                // Optional outputs
        LineMapper.Config cfg = new LineMapper.Config();     // Default settings
        List<String> files = new ArrayList<>();              // Non-option arguments

        // Read every argument
        for (String a : args) {
            if (a.equals("--no-color")) color = false;                                                  // Turn colours off
            else if (a.equals("--stats")) stats = true;                                                 // Print statistics
            else if (a.equals("--quiet")) quiet = true;                                                 // No side-by-side view
            else if (a.startsWith("--shortlist=")) cfg.shortlist = Integer.parseInt(a.substring(12));   // SimHash K
            else files.add(a);                                                                          // A file name
        }

        // No files: test suite + demo
        if (files.isEmpty()) {
            // Explain
            System.out.println("Line-d prototype 3: no files given, running the test cases in testdata/");
            // Hint
            System.out.println("(* = held-out case; run 'java -cp out SelfTest' for the Hirschberg/SimHash/language checks)\n");
            Evaluate.main(new String[]{"testdata"});   // Accuracy table
            // Demo files
            Path demoOld = Paths.get(DEMO, "old.java"), demoNew = Paths.get(DEMO, "new.java");

            // Only if the demo case is there
            if (Files.exists(demoOld) && Files.exists(demoNew)) {
                System.out.println("\nDemo: " + DEMO + "\n");                         // Heading
                DiffSession s = DiffSession.compare(demoOld, demoNew, cfg, null);     // Compare them
                new DiffView(System.out, color, DiffView.terminalWidth()).print(s);   // Side-by-side view
                printStats(s, true);                                                  // Short statistics
            }
            // Usage hint
            System.out.println("\nTo compare two files:  java -cp out Main <oldFile> <newFile> [output.xml] [--no-color] [--stats]");
            return;   // Done
        }

        // Wrong number of files
        if (files.size() == 1 || files.size() > 3) {
            System.err.println("Usage: Main [options] [<oldFile> <newFile> [output.xml]]");   // Usage
            System.exit(1);                                                                   // Fail
        }
        DiffSession s = DiffSession.compare(Paths.get(files.get(0)), Paths.get(files.get(1)), cfg, null);   // Compare
        if (!quiet) new DiffView(System.out, color, DiffView.terminalWidth()).print(s);                     // Side-by-side view
        printStats(s, stats);                                                                               // Timing (+ details with --stats)

        // An output file was given
        if (files.size() == 3) {
            // Open it
            try (OutputStream out = new FileOutputStream(files.get(2))) {
                s.writeXml(out);   // Write the XML
            }
            System.out.println("XML written to " + files.get(2));   // Confirm
        } else if (!quiet) {   // No output file
            System.out.println();     // Spacer
            s.writeXml(System.out);   // XML to the terminal
        }
    }

    // Timing line(s)
    private static void printStats(DiffSession s, boolean detailed) {
        System.out.printf(Locale.ROOT, "  %s; compared in %.1f ms (%d + %d lines)%n", s.languageLabel(),   // Language + time
                s.totalMillis, s.oldFile.size(), s.newFile.size());   // Sizes
        if (!detailed) return;                              // Short form only
        StringBuilder sb = new StringBuilder("  steps:");   // Per-step timings

        // Each step
        for (Map.Entry<String, Double> e : s.result.stepMillis.entrySet()) {
            sb.append(String.format(Locale.ROOT, "  %s %.1f ms", e.getKey(), e.getValue()));   // Name + ms
        }
        System.out.println(sb);                                                         // Print timings
        System.out.println("  Levenshtein computations: " + s.result.levenshteinCalls   // How much work
                + "; lines matched per step: " + s.result.stageCounts);   // Which step matched what
    }
}
