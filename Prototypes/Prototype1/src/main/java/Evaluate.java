import java.io.File;          // folders and files
import java.util.ArrayList;   // growable lists
import java.util.Arrays;      // sorting
import java.util.List;        // list type
import java.util.Map;         // expected-mapping entries

/**
 * Runs the mapper on every test case under a folder and compares it with the
 * hand-written expected mapping.
 *
 *   java -cp out Evaluate testdata   (or just: java -cp out Main)
 *
 * Each test case is a sub-folder holding old.*, new.* and expected.xml.
 * Mapping accuracy = old lines whose new line number is exactly the expected one.
 * Errors are split into three kinds:
 *   wrong line   - both expected and actual are mapped, to different lines
 *   missed match - expected a line, got -1
 *   false match  - expected -1, got a line
 */
public final class Evaluate {
    // Entry point: scores every case folder under the given root
    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : "testdata");
        File[] cases = root.listFiles(File::isDirectory);
        if (cases == null || cases.length == 0) {
            System.err.println("No test cases found in " + root);
            System.exit(1);
        }
        Arrays.sort(cases);

        int totLines = 0, totCorrect = 0, totTyped = 0, totTypeCorrect = 0;
        int totWrong = 0, totMissed = 0, totFalse = 0;
        System.out.printf("%-22s %6s %8s %8s %7s %7s %7s%n",
                "case", "lines", "mapping", "type", "wrong", "missed", "false");

        List<String> details = new ArrayList<>();
        for (File dir : cases) {
            File oldF = find(dir, "old."), newF = find(dir, "new."), exp = new File(dir, "expected.xml");
            if (oldF == null || newF == null || !exp.exists()) continue;

            SourceFile o = SourceFile.load(oldF.toPath());
            SourceFile nw = SourceFile.load(newF.toPath());
            LineMapper.Result r = new LineMapper().map(o, nw);
            XmlIO.Expected e = XmlIO.readExpected(exp);

            int correct = 0, typed = 0, typeCorrect = 0, wrong = 0, missed = 0, falseM = 0;
            for (Map.Entry<Integer, java.util.Set<Integer>> en : e.newLine.entrySet()) {
                int oldLine = en.getKey();
                java.util.Set<Integer> ok = en.getValue();
                int want = ok.iterator().next();
                Mapping got = r.oldMappings.get(oldLine - 1);
                if (ok.contains(got.newLine)) {
                    correct++;
                } else {
                    if (want == -1) falseM++;
                    else if (got.newLine == -1) missed++;
                    else wrong++;
                    details.add(String.format("  %s old %d: expected %s, got %d (%s, score %.2f)  | %s",
                            dir.getName(), oldLine, ok, got.newLine, got.type.xmlName(), got.score,
                            o.raw.get(oldLine - 1).strip()));
                }
                ChangeType wantType = e.type.get(oldLine);
                if (wantType != null) {
                    typed++;
                    if (wantType == got.type) typeCorrect++;
                    else if (ok.contains(got.newLine)) {
                        details.add(String.format("  %s old %d: right line, type expected %s, got %s  | %s",
                                dir.getName(), oldLine, wantType.xmlName(), got.type.xmlName(),
                                o.raw.get(oldLine - 1).strip()));
                    }
                }
            }
            int lines = e.newLine.size();
            System.out.printf("%-22s %6d %7.1f%% %7.1f%% %7d %7d %7d%n", dir.getName(), lines,
                    pct(correct, lines), pct(typeCorrect, typed), wrong, missed, falseM);
            totLines += lines; totCorrect += correct; totTyped += typed; totTypeCorrect += typeCorrect;
            totWrong += wrong; totMissed += missed; totFalse += falseM;
        }
        System.out.printf("%-22s %6d %7.1f%% %7.1f%% %7d %7d %7d%n", "TOTAL", totLines,
                pct(totCorrect, totLines), pct(totTypeCorrect, totTyped), totWrong, totMissed, totFalse);

        if (!details.isEmpty()) {
            System.out.println("\nMismatches:");
            details.forEach(System.out::println);
        }
    }

    // Percentage, 100 when there is nothing to check
    private static double pct(int a, int b) {
        return b == 0 ? 100.0 : 100.0 * a / b;
    }

    // First file in a folder whose name starts with the prefix
    private static File find(File dir, String prefix) {
        File[] fs = dir.listFiles((d, name) -> name.startsWith(prefix));
        return fs == null || fs.length == 0 ? null : fs[0];
    }
}
