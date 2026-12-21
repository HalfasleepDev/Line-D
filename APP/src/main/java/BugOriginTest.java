import java.util.List;

public final class BugOriginTest {
    private static int failures;

    public static void main(String[] args) {
        List<List<String>> history = List.of(
                List.of("class Calc {", "    int adjust(int value) {", "        return value + 1;", "    }", "}"),
                List.of("class Calc {", "    int adjust(int value) {", "        return value - 1;", "    }", "}"),
                List.of("class Calc {", "    int adjust(int value) {", "        // Keep this calculation", "        return value - 1;", "    }", "}"),
                List.of("class Calc {", "    int adjust(int value) {", "        // Keep this calculation", "        return value + 1;", "    }", "}")
        );
        List<Version> versions = List.of(
                version(1, "baseline"),
                version(2, "bug-introducer"),
                version(3, "unrelated"),
                version(4, "fix-author")
        );

        BugOriginAnalyzer.Analysis analysis = BugOriginAnalyzer.analyze("Calc.java", history, versions, 4);
        BugOriginAnalyzer.Finding demo = analysis.findings().isEmpty() ? null : analysis.findings().get(0);
        check("bug line traced through an unrelated comment edit",
                analysis.findings().size() == 1 && demo != null && demo.fixedLine() == 4
                        && demo.introducedVersion() == 2 && demo.introducedLine() == 3
                        && demo.author().equals("bug-introducer"));
        if (demo != null) {
            System.out.println("DEMO  fixed v4 line 4 -> candidate v2 line 3 by "
                    + demo.author() + ": " + demo.text().strip());
        }

        BugOriginAnalyzer.Analysis baseline = BugOriginAnalyzer.analyze("Calc.java",
                List.of(history.get(1), history.get(3)),
                List.of(version(1, "baseline-bug"), version(2, "fix-author")), 2);
        check("bug already present in the first tracked version is not blamed on a later change",
                baseline.findings().size() == 1 && baseline.findings().get(0).baseline());

        BugOriginAnalyzer.Analysis commentOnly = BugOriginAnalyzer.analyze("Calc.java",
                List.of(history.get(0),
                        List.of("class Calc {", "    int adjust(int value) {", "        return value + 1; // clearer", "    }", "}")),
                List.of(versions.get(0), versions.get(1)), 2);
        check("comment-only fix creates no code-line attribution", commentOnly.findings().isEmpty());

        System.out.println(failures == 0 ? "All bug-origin checks passed." : failures + " bug-origin check(s) failed.");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static Version version(int number, String author) {
        return new Version(number, number, author, 0, 0, "", "LF", List.of(), "");
    }

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (!ok) failures++;
    }
}
