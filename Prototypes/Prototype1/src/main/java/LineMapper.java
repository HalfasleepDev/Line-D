import java.util.ArrayList;     // growable lists
import java.util.Collections;   // read-only wrappers
import java.util.List;          // list type
import java.util.Map;           // map type
import java.util.TreeMap;       // sorted type counts

/**
 * Maps the lines of an old file version to the lines of a new version.
 *
 * Pass 1  LCS diff on normalised lines: every pair in the LCS is UNCHANGED.
 * Pass 2  Every old line left over is scored against every new line left over:
 *           score = W_CONTENT * contentSim + W_CONTEXT * contextSim
 *         contentSim = normalised Levenshtein similarity of the two lines,
 *         contextSim = cosine similarity of the tokens in the CONTEXT_LINES
 *                      non-blank lines above and below each line.
 *         Pairs are accepted greedily, best score first, if they clear the thresholds.
 * Pass 3  Each pass-2 match is classified: same text -> MOVED or UNCHANGED,
 *         different text -> MODIFIED or MOVED_MODIFIED, depending on whether the new
 *         line still sits between the same pass-1 anchors. Unmatched old lines are
 *         DELETED (-1); new lines nothing maps to are ADDED.
 */
public final class LineMapper {
    // Tunable parameters. Defaults are a first guess, see REPORT.md.
    public static final class Config {
        public double wContent = 0.6;   // Weight of text similarity
        public double wContext = 0.4;   // Weight of context similarity

        // Minimum combined score for a pass-2 match.
        public double minScore = 0.5;

        // Minimum text similarity: stops a line matching only because its neighbours match.
        public double minContent = 0.4;

        // Blank lines and "{" / "}" must have at least this much context similarity.
        public double minContextLowInfo = 0.6;

        // Non-blank lines taken above and below a line for its context.
        public int contextLines = 4;
    }

    // Output of map()
    public static final class Result {
        public final SourceFile oldFile;   // Old version
        public final SourceFile newFile;   // New version

        // One entry per old line, in old-line order.
        public final List<Mapping> oldMappings;

        // New lines that no old line maps to.
        public final List<Mapping> added;

        // Stores the result; the lists become read-only
        Result(SourceFile oldFile, SourceFile newFile, List<Mapping> oldMappings, List<Mapping> added) {
            this.oldFile = oldFile;
            this.newFile = newFile;
            this.oldMappings = Collections.unmodifiableList(oldMappings);
            this.added = Collections.unmodifiableList(added);
        }

        // 1-based new line for a 1-based old line, or -1.
        public int newLineFor(int oldLine) {
            return oldMappings.get(oldLine - 1).newLine;
        }

        // Number of lines per change type
        public Map<ChangeType, Integer> counts() {
            Map<ChangeType, Integer> c = new TreeMap<>();
            for (ChangeType t : ChangeType.values()) c.put(t, 0);
            for (Mapping m : oldMappings) c.merge(m.type, 1, Integer::sum);
            c.put(ChangeType.ADDED, added.size());
            return c;
        }
    }

    private final Config cfg;   // Parameters in use

    // Default parameters
    public LineMapper() { this(new Config()); }

    // Custom parameters
    public LineMapper(Config cfg) { this.cfg = cfg; }

    // Runs passes 1-3 and returns the mapping
    public Result map(SourceFile oldF, SourceFile newF) {
        int n = oldF.size(), m = newF.size();
        int[] oldToNew = new int[n];   // 0-based, -1 = unmatched
        int[] newToOld = new int[m];
        java.util.Arrays.fill(oldToNew, -1);
        java.util.Arrays.fill(newToOld, -1);
        boolean[] anchor = new boolean[n];   // Matched in pass 1
        Mapping[] result = new Mapping[n];

        // ---- Pass 1: LCS ----
        for (int[] p : LcsDiff.lcs(oldF.norm, newF.norm)) {
            oldToNew[p[0]] = p[1];
            newToOld[p[1]] = p[0];
            anchor[p[0]] = true;
            result[p[0]] = new Mapping(p[0] + 1, p[1] + 1, ChangeType.UNCHANGED, 1, 1, 1);
        }

        // ---- Pass 2: similarity matching of the left-over lines ----
        List<Integer> oldLeft = new ArrayList<>();
        List<Integer> newLeft = new ArrayList<>();
        for (int i = 0; i < n; i++) if (oldToNew[i] < 0) oldLeft.add(i);
        for (int j = 0; j < m; j++) if (newToOld[j] < 0) newLeft.add(j);

        List<Map<String, Integer>> oldCtx = contexts(oldF);
        List<Map<String, Integer>> newCtx = contexts(newF);

        List<double[]> candidates = new ArrayList<>();   // {i, j, content, context, score, posDiff}
        for (int i : oldLeft) {
            for (int j : newLeft) {
                double content = Similarity.levenshtein(oldF.norm.get(i), newF.norm.get(j));
                if (content < cfg.minContent) continue;
                double context = Similarity.cosine(oldCtx.get(i), newCtx.get(j));
                boolean lowInfo = oldF.isLowInformation(i) || newF.isLowInformation(j);
                if (lowInfo && context < cfg.minContextLowInfo) continue;
                double score = cfg.wContent * content + cfg.wContext * context;
                if (score < cfg.minScore) continue;
                double posDiff = Math.abs((double) i / Math.max(1, n) - (double) j / Math.max(1, m));
                candidates.add(new double[]{i, j, content, context, score, posDiff});
            }
        }

        // Best score first; on a tie prefer the candidate at the closer relative position.
        candidates.sort((a, b) -> a[4] != b[4] ? Double.compare(b[4], a[4]) : Double.compare(a[5], b[5]));

        List<double[]> accepted = new ArrayList<>();
        for (double[] c : candidates) {
            int i = (int) c[0], j = (int) c[1];
            if (oldToNew[i] >= 0 || newToOld[j] >= 0) continue;
            oldToNew[i] = j;
            newToOld[j] = i;
            accepted.add(c);
        }

        // ---- Pass 3: classification ----
        int[] prevAnchorNew = new int[n];   // New index of the nearest anchor above, -1 if none
        int[] nextAnchorNew = new int[n];   // New index of the nearest anchor below, m if none
        int last = -1;
        for (int i = 0; i < n; i++) {
            prevAnchorNew[i] = last;
            if (anchor[i]) last = oldToNew[i];
        }
        last = m;
        for (int i = n - 1; i >= 0; i--) {
            nextAnchorNew[i] = last;
            if (anchor[i]) last = oldToNew[i];
        }

        for (double[] c : accepted) {
            int i = (int) c[0], j = (int) c[1];
            boolean sameText = oldF.norm.get(i).equals(newF.norm.get(j));
            boolean inPlace = prevAnchorNew[i] < j && j < nextAnchorNew[i];
            ChangeType type;
            if (sameText) type = inPlace ? ChangeType.UNCHANGED : ChangeType.MOVED;
            else type = inPlace ? ChangeType.MODIFIED : ChangeType.MOVED_MODIFIED;
            result[i] = new Mapping(i + 1, j + 1, type, c[2], c[3], c[4]);
        }

        List<Mapping> oldMappings = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            oldMappings.add(result[i] != null ? result[i]
                    : new Mapping(i + 1, -1, ChangeType.DELETED, 0, 0, 0));
        }
        List<Mapping> added = new ArrayList<>();
        for (int j = 0; j < m; j++) {
            if (newToOld[j] < 0) added.add(new Mapping(-1, j + 1, ChangeType.ADDED, 0, 0, 0));
        }
        return new Result(oldF, newF, oldMappings, added);
    }

    // Token bag of the nearest contextLines non-blank lines above and below each line.
    private List<Map<String, Integer>> contexts(SourceFile f) {
        List<Map<String, Integer>> out = new ArrayList<>(f.size());
        for (int i = 0; i < f.size(); i++) {
            List<String> toks = new ArrayList<>();
            int taken = 0;
            for (int k = i - 1; k >= 0 && taken < cfg.contextLines; k--) {
                if (f.norm.get(k).isEmpty()) continue;
                toks.addAll(f.tokens.get(k));
                taken++;
            }
            taken = 0;
            for (int k = i + 1; k < f.size() && taken < cfg.contextLines; k++) {
                if (f.norm.get(k).isEmpty()) continue;
                toks.addAll(f.tokens.get(k));
                taken++;
            }
            out.add(Similarity.bag(toks));
        }
        return out;
    }
}
