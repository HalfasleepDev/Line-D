import java.io.FileOutputStream;   // XML output file
import java.io.OutputStream;       // output stream
import java.nio.file.Files;        // file checks
import java.nio.file.Path;         // file locations
import java.nio.file.Paths;        // build paths from strings
import java.util.ArrayList;        // growable list
import java.util.List;             // list interface

/**
 * Entry point of Line-d prototype 2.
 *
 *   java ... -cp out Main                            run the test cases, then show a demo diff
 *   java ... -cp out Main old.java new.java          side-by-side view, then the XML
 *   java ... -cp out Main old.java new.java m.xml    side-by-side view, XML written to m.xml
 *   add --no-color to print without ANSI colours (also when NO_COLOR is set)
 *
 * "mvn javafx:run" starts Main with no arguments; pass files with -Djavafx.args="old new out.xml".
 */
public final class Main {
    private static final String DEMO = "testdata/07_mixed";   // Case shown when no files are given

    // Entry point
    public static void main(String[] args) throws Exception {
        boolean color = System.getenv("NO_COLOR") == null;   // Colours on unless NO_COLOR is set
        List<String> files = new ArrayList<>();              // Non-flag arguments

        // Read every argument
        for (String a : args) {
            if (a.equals("--no-color")) color = false;   // Turn colours off
            else files.add(a);                           // A file name
        }

        // No files: test suite + demo
        if (files.isEmpty()) {
            System.out.println("Line-d prototype 2: no files given, running the test cases in testdata/");   // Explain
            System.out.println("(* = held-out case, written before prototype 2's code)\n");                  // Explain the star
            Evaluate.main(new String[]{"testdata"});                                                         // Accuracy table
            Path demoOld = Paths.get(DEMO, "old.java"), demoNew = Paths.get(DEMO, "new.java");               // Demo files

            // Only if the demo case is there
            if (Files.exists(demoOld) && Files.exists(demoNew)) {
                System.out.println("\nDemo: " + DEMO + "\n");   // Heading
                show(demoOld, demoNew, color);                  // Side-by-side view
            }
            // Usage hint
            System.out.println("\nTo compare two files:  java -cp out Main <oldFile> <newFile> [output.xml] [--no-color]");
            return;   // Done
        }

        // Wrong number of files
        if (files.size() == 1 || files.size() > 3) {
            System.err.println("Usage: Main [--no-color] [<oldFile> <newFile> [output.xml]]");   // Usage
            System.exit(1);                                                                      // Fail
        }
        LineMapper.Result r = show(Paths.get(files.get(0)), Paths.get(files.get(1)), color);   // View first

        // An output file was given
        if (files.size() == 3) {
            // Open it
            try (OutputStream out = new FileOutputStream(files.get(2))) {
                XmlIO.write(r, out);   // Write the XML
            }
            System.out.println("\nXML written to " + files.get(2));   // Confirm
        } else {   // No output file
            System.out.println();         // Spacer
            XmlIO.write(r, System.out);   // XML to the terminal
        }
    }

    // Map + view
    private static LineMapper.Result show(Path oldPath, Path newPath, boolean color) throws Exception {
        SourceFile o = SourceFile.load(oldPath);                                                     // Read the old version
        SourceFile nw = SourceFile.load(newPath);                                                    // Read the new version
        long start = System.nanoTime();                                                              // Start the timer
        LineMapper.Result r = new LineMapper().map(o, nw);                                           // Run the algorithm
        double ms = (System.nanoTime() - start) / 1e6;                                               // Elapsed milliseconds
        new DiffView(System.out, color, DiffView.terminalWidth()).print(r);                          // Side-by-side view
        System.out.printf("  mapped in %.1f ms; lines matched per step: %s%n", ms, r.stageCounts);   // Timing and steps
        return r;                                                                                    // Hand back the result
    }
}
