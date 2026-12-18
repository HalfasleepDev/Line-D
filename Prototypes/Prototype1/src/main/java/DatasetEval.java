import java.io.File;                        // folders and files
import java.io.PrintStream;                 // console output
import java.nio.charset.StandardCharsets;   // file encoding
import java.nio.file.Files;                 // file reading
import java.util.ArrayList;                 // growable lists
import java.util.Arrays;                    // sorting
import java.util.List;                      // list type
import java.util.Map;                       // expected-mapping entries
import java.util.Set;                       // accepted answers
import java.util.regex.Matcher;             // regex matches
import java.util.regex.Pattern;             // regex patterns

/**
 * Evaluates the line mapper on two datasets and prints the results in one common format.
 *
 *   java -cp out DatasetEval [originalDir] [newDir] [--mismatches]
 *
 * originalDir  hand-made cases: one sub-folder per case with old.*, new.*, expected.xml
 *              (default ../../Dataset/original)
 * newDir       Reiss/Eclipse benchmark: Name_1.java ... Name_N.java plus Name.xml
 *              (default ../../Dataset/new)
 *
 * Accuracy (%) = correctly identified mappings / ground-truth mappings evaluated x 100.
 * A mapping is correct when the tool maps the old line to the expected new line, or to -1 when the expected answer is -1 (line deleted).
 * In the new dataset every VERSION n >= 2 maps Name_1.java to Name_n.java.
 * VERSION 1 maps Name_1.java to itself; it is run as a sanity check and kept out of the totals.
 * This file is identical in all three prototypes so the numbers are comparable.
 */

// Dataset Evaluator
public final class DatasetEval {

    // Counts for one group of mappings.
    static final class Totals {
        // Counters
        int total, correct, wrong, missed, falseMatch;

        // Merge another group in
        void add(Totals o) {
            total += o.total; correct += o.correct;                             // Totals and correct
            wrong += o.wrong; missed += o.missed; falseMatch += o.falseMatch;   // Error kinds
        }

        // Everything not correct
        int incorrect() { return total - correct; }
        double accuracy() { return total == 0 ? 100.0 : 100.0 * correct / total; }   // Formula
    }

    private static final PrintStream OUT = System.out;                  // Short name for output
    private static final List<String> MISMATCHES = new ArrayList<>();   // Collected error lines

    // Entry point: runs both datasets, then prints the summary table
    public static void main(String[] args) throws Exception {
        // Split the arguments into folders and the --mismatches flag
        List<String> paths = new ArrayList<>();
        boolean verbose = false;
        for (String a : args) {
            if (a.equals("--mismatches")) verbose = true;
            else paths.add(a);
        }
        File original = new File(paths.size() > 0 ? paths.get(0) : "../../Dataset/original");
        File fresh = new File(paths.size() > 1 ? paths.get(1) : "../../Dataset/new");

        // Dataset 1: hand-made cases
        OUT.println("ORIGINAL DATASET (hand-made cases): " + original.getPath());
        Totals o = evalOriginal(original);
        List<String> origMis = new ArrayList<>(MISMATCHES);   // Keep its errors
        MISMATCHES.clear();                                   // Reset for dataset 2

        // Dataset 2: Reiss/Eclipse benchmark
        OUT.println();
        OUT.println("NEW DATASET (Reiss/Eclipse benchmark): " + fresh.getPath());
        Totals n = evalNew(fresh);

        // Both datasets together
        Totals c = new Totals();
        c.add(o);
        c.add(n);

        // Summary table
        OUT.println();
        OUT.println("SUMMARY");
        OUT.printf("%-20s %7s %8s %10s %9s%n", "Dataset", "Total", "Correct", "Incorrect", "Accuracy");
        summaryRow("Original dataset", o);
        summaryRow("New dataset", n);
        summaryRow("Combined dataset", c);
        OUT.println();
        OUT.println("Accuracy (%) = correct mappings / ground-truth mappings evaluated x 100");
        OUT.printf("Incorrect = wrong line %d + missed (said deleted, was not) %d + false match (was deleted) %d%n",
                c.wrong, c.missed, c.falseMatch);

        // Full error listing, only when asked for
        if (verbose) {
            OUT.println();
            OUT.println("MISMATCHES, original dataset:");
            origMis.forEach(OUT::println);
            OUT.println();
            OUT.println("MISMATCHES, new dataset:");
            MISMATCHES.forEach(OUT::println);
        }
    }

    // One line of the summary table
    private static void summaryRow(String name, Totals t) {
        OUT.printf("%-20s %7d %8d %10d %8.2f%%%n", name, t.total, t.correct, t.incorrect(), t.accuracy());
    }

    // Header of the per-case tables
    private static void header() {
        OUT.printf("%-36s %7s %8s %10s %9s   %5s %6s %5s%n",
                "case", "Total", "Correct", "Incorrect", "Accuracy", "wrong", "missed", "false");
    }

    // One row of the per-case tables
    private static void row(String name, Totals t) {
        OUT.printf("%-36s %7d %8d %10d %8.2f%%   %5d %6d %5d%n",
                name, t.total, t.correct, t.incorrect(), t.accuracy(), t.wrong, t.missed, t.falseMatch);
    }

    // Scores one expected mapping and records an error line if it is wrong
    private static void score(Totals t, String caseName, SourceFile oldF, SourceFile newF,
                              LineMapper.Result r, int oldLine, Set<Integer> ok) {
        t.total++;

        // The tool's answer (-2 if the old line is outside the file)
        int got = oldLine >= 1 && oldLine <= r.oldMappings.size() ? r.oldMappings.get(oldLine - 1).newLine : -2;
        if (ok.contains(got)) { t.correct++; return; }

        // Wrong answer: count which kind of error it is
        int want = ok.iterator().next();
        if (want == -1) t.falseMatch++;         // Should have been deleted
        else if (got == -1) t.missed++;         // Should have been matched
        else t.wrong++;                         // Matched to the wrong line

        // Describe the error with the text of the lines involved
        String oldText = oldLine >= 1 && oldLine <= oldF.raw.size() ? oldF.raw.get(oldLine - 1).strip() : "?";
        String gotText = got >= 1 && got <= newF.raw.size() ? newF.raw.get(got - 1).strip() : "";
        String wantText = want >= 1 && want <= newF.raw.size() ? newF.raw.get(want - 1).strip() : "(deleted)";
        MISMATCHES.add(String.format("  %s old %d: expected %s, got %d%n      old : %s%n      want: %s%n      got : %s",
                caseName, oldLine, ok, got, clip(oldText), clip(wantText), clip(gotText)));
    }

    // Shortens long lines to 100 characters
    private static String clip(String s) {
        return s.length() > 100 ? s.substring(0, 97) + "..." : s;
    }

    // ---------------------------------------------------------------- original dataset

    // Hand-made cases: one sub-folder per case with old.*, new.* and expected.xml
    private static Totals evalOriginal(File root) throws Exception {
        File[] cases = root.listFiles(File::isDirectory);
        if (cases == null || cases.length == 0) throw new IllegalArgumentException("No cases in " + root.getAbsolutePath());
        Arrays.sort(cases);
        header();

        Totals all = new Totals();
        for (File dir : cases) {
            // Skip folders that don't have all three files
            File oldF = find(dir, "old."), newF = find(dir, "new."), exp = new File(dir, "expected.xml");
            if (oldF == null || newF == null || !exp.exists()) continue;

            // Run the mapper and read the expected answer
            SourceFile o = SourceFile.load(oldF.toPath());
            SourceFile nw = SourceFile.load(newF.toPath());
            LineMapper.Result r = new LineMapper().map(o, nw);
            XmlIO.Expected e = XmlIO.readExpected(exp);

            // Score every expected line
            Totals t = new Totals();
            for (Map.Entry<Integer, Set<Integer>> en : e.newLine.entrySet()) {
                score(t, dir.getName(), o, nw, r, en.getKey(), en.getValue());
            }
            row(dir.getName(), t);
            all.add(t);
        }
        row("TOTAL", all);
        return all;
    }

    // First file in a folder whose name starts with the prefix, or null
    private static File find(File dir, String prefix) {
        File[] fs = dir.listFiles((d, name) -> name.startsWith(prefix));
        return fs == null || fs.length == 0 ? null : fs[0];
    }

    // ---------------------------------------------------------------- new dataset

    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);   // XML comments
    private static final Pattern VERSION = Pattern.compile("<VERSION\\s+NUMBER=\"(\\d+)\"[^>]*>(.*?)</VERSION>", Pattern.DOTALL);   // One version block
    private static final Pattern LOCATION = Pattern.compile("<LOCATION\\b([^>]*)/?>");      // One expected mapping
    private static final Pattern ORIG = Pattern.compile("ORIG\\s*=\\s*\"(-?\\d+)\"");       // Old line attribute
    private static final Pattern NEW = Pattern.compile("NEW\\s*=\\s*\"(-?\\d+)\"");         // New line attribute

    // Reiss/Eclipse benchmark: Name_1.java ... Name_N.java plus one Name.xml ground-truth file per test
    private static Totals evalNew(File root) throws Exception {
        File[] xmls = root.listFiles((d, name) -> name.endsWith(".xml"));
        if (xmls == null || xmls.length == 0) throw new IllegalArgumentException("No .xml files in " + root.getAbsolutePath());
        Arrays.sort(xmls);
        header();

        Totals all = new Totals(), identity = new Totals();   // Dataset totals, VERSION 1 check
        long start = System.nanoTime();
        for (File xml : xmls) {
            // The original version of this test, e.g. GC2_1.java for GC2.xml
            String base = xml.getName().substring(0, xml.getName().length() - 4);
            File v1 = new File(root, base + "_1.java");
            if (!v1.exists()) continue;
            SourceFile o = SourceFile.load(v1.toPath());

            // Read the ground truth, ignoring commented-out entries
            String text = new String(Files.readAllBytes(xml.toPath()), StandardCharsets.ISO_8859_1);
            text = COMMENT.matcher(text).replaceAll("");

            // Each VERSION block is one comparison: Name_1.java -> Name_N.java
            Matcher vm = VERSION.matcher(text);
            while (vm.find()) {
                int v = Integer.parseInt(vm.group(1));
                File vn = new File(root, base + "_" + v + ".java");
                if (!vn.exists()) continue;
                SourceFile nw = SourceFile.load(vn.toPath());
                LineMapper.Result r = new LineMapper().map(o, nw);
                String name = base + " (1->" + v + ")";

                // Score every LOCATION entry
                Totals t = new Totals();
                Matcher lm = LOCATION.matcher(vm.group(2));
                while (lm.find()) {
                    Matcher om = ORIG.matcher(lm.group(1)), nm = NEW.matcher(lm.group(1));
                    if (!om.find() || !nm.find()) continue;   // Malformed entry
                    score(t, name, o, nw, r, Integer.parseInt(om.group(1)), Set.of(Integer.parseInt(nm.group(1))));
                }

                // VERSION 1 is the file mapped to itself: sanity check only
                if (v == 1) { identity.add(t); continue; }
                row(name, t);
                all.add(t);
            }
        }
        row("TOTAL", all);
        OUT.printf("(VERSION 1 sanity check, each file mapped to itself: %d/%d correct; not counted above)%n",
                identity.correct, identity.total);
        OUT.printf("(mapped in %.1f s)%n", (System.nanoTime() - start) / 1e9);
        return all;
    }
}
