import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Trace code lines changed by a bug fix back through earlier saved versions.
public final class BugOriginAnalyzer {
    public record Finding(int fixedLine, int introducedVersion, int introducedLine,
                          String author, String text, boolean baseline) { }

    public record Analysis(int buggyVersion, int fixVersion, List<Finding> findings) {
        public Analysis {
            findings = Collections.unmodifiableList(new ArrayList<>(findings));
        }
    }

    private BugOriginAnalyzer() { }

    // fixVersionNumber is 1-based; the preceding version is the buggy snapshot.
    public static Analysis analyze(String fileName, List<List<String>> history,
                                   List<Version> versions, int fixVersionNumber) {
        if (history == null || versions == null || history.size() != versions.size()) {
            throw new IllegalArgumentException("History text and version metadata must have the same size.");
        }
        if (fixVersionNumber < 2 || fixVersionNumber > history.size()) {
            throw new IllegalArgumentException("The selected fix version must have a preceding tracked version.");
        }
        for (int i = 0; i < versions.size(); i++) {
            if (versions.get(i).number() != i + 1) {
                throw new IllegalArgumentException("Version metadata must be ordered from v1 without gaps.");
            }
        }

        int buggyVersionNumber = fixVersionNumber - 1;
        SourceFile buggy = new SourceFile(fileName, history.get(buggyVersionNumber - 1));
        SourceFile fixed = new SourceFile(fileName, history.get(fixVersionNumber - 1));
        DiffSession fixDiff = DiffSession.compare(buggy, fixed, null, ProgressListener.NONE);
        List<Finding> findings = new ArrayList<>();

        for (Mapping changed : fixDiff.result.oldMappings) {
            if (changed.oldLine < 1 || changed.cosmetic
                    || changed.type == ChangeType.UNCHANGED || changed.type == ChangeType.MOVED
                    || !buggy.kinds.get(changed.oldLine - 1).hasCode()) {
                continue;
            }
            findings.add(trace(fileName, history, versions, buggyVersionNumber, changed.oldLine));
        }
        return new Analysis(buggyVersionNumber, fixVersionNumber, findings);
    }

    private static Finding trace(String fileName, List<List<String>> history, List<Version> versions,
                                 int buggyVersion, int fixedLine) {
        int line = fixedLine;
        for (int currentVersion = buggyVersion; currentVersion > 1; currentVersion--) {
            SourceFile previous = new SourceFile(fileName, history.get(currentVersion - 2));
            SourceFile current = new SourceFile(fileName, history.get(currentVersion - 1));
            DiffSession transition = DiffSession.compare(previous, current, null, ProgressListener.NONE);
            int previousLine = transition.partnerOfNew(line);
            if (previousLine < 1) {
                return finding(versions, history, currentVersion, line, fixedLine, false);
            }

            Mapping mapping = transition.result.oldMappings.get(previousLine - 1);
            if (!mapping.cosmetic && mapping.type != ChangeType.UNCHANGED && mapping.type != ChangeType.MOVED) {
                int introducedLine = mapping.newLine > 0 ? mapping.newLine : line;
                return finding(versions, history, currentVersion, introducedLine, fixedLine, false);
            }
            line = previousLine;
        }
        return finding(versions, history, 1, line, fixedLine, true);
    }

    private static Finding finding(List<Version> versions, List<List<String>> history,
                                  int introducedVersion, int introducedLine, int fixedLine, boolean baseline) {
        Version version = versions.get(introducedVersion - 1);
        String text = introducedLine > 0 && introducedLine <= history.get(introducedVersion - 1).size()
                ? history.get(introducedVersion - 1).get(introducedLine - 1) : "";
        return new Finding(fixedLine, introducedVersion, introducedLine, version.author(), text, baseline);
    }
}
