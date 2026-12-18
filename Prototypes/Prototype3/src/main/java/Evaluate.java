import java.io.File;          // folders and files
import java.util.ArrayList;   // growable lists
import java.util.Arrays;      // sorting
import java.util.List;        // list interface
import java.util.Map;         // map interface
import java.util.Set;         // set interface

/**
 * Runs the mapper on every test case and compares it with expected.xml.
 *
 *   java -cp out Evaluate testdata        (or just: java -cp out Main)
 *
 * mapping accuracy = old lines given exactly an accepted new line (or -1)
 * wrong line       = expected a line, got a different line
 * missed match     = expected a line, got -1
 * false match      = expected -1, got a line
 */
public final class Evaluate {
    // Running totals for a group of cases
    private static final class Totals {
        int lines, correct, typed, typeCorrect, wrong, missed, falseMatch;   // The counters

        // Add another group's counts
        void add(Totals t) {
            lines += t.lines; correct += t.correct; typed += t.typed; typeCorrect += t.typeCorrect;   // Sizes
            wrong += t.wrong; missed += t.missed; falseMatch += t.falseMatch;                         // Errors
        }

        // One row of the table
        void print(String label) {
            System.out.printf("%-24s %6d %7.1f%% %7.1f%% %7d %7d %7d%n", label, lines,   // Name and size
                    pct(correct, lines), pct(typeCorrect, typed), wrong, missed, falseMatch);   // Results
        }
    }

    // Entry point
    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : "testdata");   // Test folder
        File[] cases = root.listFiles(File::isDirectory);               // One sub-folder per case

        // Nothing found
        if (cases == null || cases.length == 0) {
            System.err.println("No test cases found in " + root.getAbsolutePath());   // Explain
            System.exit(1);                                                           // Fail
        }
        Arrays.sort(cases);   // Run in name order
        // Header
        System.out.printf("%-24s %6s %8s %8s %7s %7s %7s%n", "case", "lines", "mapping", "type", "wrong", "missed", "false");
        Totals original = new Totals(), heldOut = new Totals();   // The two groups
        List<String> details = new ArrayList<>();   // Mismatch descriptions

        // Each test case
        for (File dir : cases) {
            File oldF = find(dir, "old."), newF = find(dir, "new."), exp = new File(dir, "expected.xml");   // Its files
            if (oldF == null || newF == null || !exp.exists()) continue;                                    // Incomplete folder
            SourceFile o = SourceFile.load(oldF.toPath());                                                  // Old version
            SourceFile nw = SourceFile.load(newF.toPath());                                                 // New version
            LineMapper.Result r = new LineMapper().map(o, nw);                                              // Run the algorithm
            XmlIO.Expected e = XmlIO.readExpected(exp);                                                     // Expected answer
            Totals t = new Totals();                                                                        // Counts for this case

            // Each expected old line
            for (Map.Entry<Integer, Set<Integer>> en : e.newLine.entrySet()) {
                int oldLine = en.getKey();                      // Old line number
                Set<Integer> ok = en.getValue();                // Accepted new lines
                int want = ok.iterator().next();                // First accepted answer
                Mapping got = r.oldMappings.get(oldLine - 1);   // What the tool said
                t.lines++;                                      // One more line checked

                // Right line
                if (ok.contains(got.newLine)) {
                    t.correct++;   // Count it
                } else {   // Wrong line
                    if (want == -1) t.falseMatch++;                                                // Should have been deleted
                    else if (got.newLine == -1) t.missed++;                                        // Should have been matched
                    else t.wrong++;                                                                // Matched to the wrong line
                    details.add(String.format("  %s old %d: expected %s, got %d (%s, %s)  | %s",   // Describe it
                            dir.getName(), oldLine, ok, got.newLine, got.type.xmlName(), got.stage,   // Numbers
                            o.raw.get(oldLine - 1).strip()));                                         // The line itself
                }
                ChangeType wantType = e.type.get(oldLine);   // Expected type, if given

                // Type was specified
                if (wantType != null) {
                    t.typed++;                                   // One more type checked
                    if (wantType == got.type) t.typeCorrect++;   // Right type

                    // Right line but wrong type
                    else if (ok.contains(got.newLine)) {
                        // Describe it
                        details.add(String.format("  %s old %d: right line, type expected %s, got %s  | %s",
                                dir.getName(), oldLine, wantType.xmlName(), got.type.xmlName(),   // Types
                                o.raw.get(oldLine - 1).strip()));                                 // The line
                    }
                }
            }
            t.print(dir.getName() + (e.heldOut ? " *" : ""));   // Print this case (* = held-out)
            (e.heldOut ? heldOut : original).add(t);            // Add to its group
        }
        Totals all = new Totals(); all.add(original); all.add(heldOut);   // Grand total
        System.out.println();                                             // Spacer
        original.print("original cases");                                 // Cases used while designing
        if (heldOut.lines > 0) heldOut.print("held-out cases *");         // Cases written before the code
        all.print("TOTAL");                                               // Everything

        // Any mismatches?
        if (!details.isEmpty()) {
            System.out.println("\nMismatches:");    // Heading
            details.forEach(System.out::println);   // One per line
        }
    }

    // Percentage, 100 when nothing to check
    private static double pct(int a, int b) {
        return b == 0 ? 100.0 : 100.0 * a / b;   // A out of b
    }

    // First file starting with prefix
    private static File find(File dir, String prefix) {
        File[] fs = dir.listFiles((d, name) -> name.startsWith(prefix));   // Matching files
        return fs == null || fs.length == 0 ? null : fs[0];                // First or null
    }
}
