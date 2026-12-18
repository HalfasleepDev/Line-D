import java.util.ArrayList;       // growable lists
import java.util.Arrays;          // array filling
import java.util.Collections;     // read-only wrappers
import java.util.HashMap;         // old line -> split lines
import java.util.LinkedHashMap;   // ordered stage counts
import java.util.List;            // list interface
import java.util.Map;             // map interface
import java.util.TreeMap;         // sorted type counts

/**
 * Line-mapping algorithm (Prototype 2's five steps, with Prototype 3's changes).
 *
 * Prototype 3 changes:
 *   - Step 1 uses Hirschberg's linear-space LCS (LcsDiff): memory O(n + m) instead of O(n x m).
 *   - Step 3 shortlists the K most similar new lines by SimHash before computing any
 *     Levenshtein distance, instead of comparing every leftover pair.
 *   - Step 2 falls back to the same shortlisted greedy matching when a gap is too large for
 *     its O(p x q) table, so no step needs quadratic memory any more.
 *   - Each mapping is flagged "cosmetic" when only comments changed (needs the language).
 *   - UI hooks: a ProgressListener (step names, cancel) and the time spent in each step.
 *
 * Step 1  Anchors: LCS over the SIGNIFICANT lines only (lines with a letter or digit).
 *         Braces, blank lines and lone symbols are left out, so they can no longer
 *         pull the diff towards the wrong "}". Every pair found is UNCHANGED.
 * Step 2  Gap-local matching: the lines between two neighbouring anchors form a "gap".
 *         Inside each gap the leftover significant lines are aligned IN ORDER with a
 *         small dynamic program (like sequence alignment). It may also join two or
 *         three lines to detect a line that was split (1 -> many) or merged (many -> 1).
 * Step 3  Global matching: lines still unmatched are compared across the whole file,
 *         with stricter thresholds. This is where moved lines are found.
 * Step 4  Low-information lines: each run of braces/blank lines is attached to the
 *         significant line just above it and matched to the run under that line's
 *         partner (indentation first, then text only). Leftovers are matched inside
 *         their gap. A brace inherits "moved" from the line that owns it.
 * Step 5  Classification: same text/different text x same gap/different gap.
 */
public final class LineMapper {
    // Tunable parameters (first guesses)
    public static final class Config {
        public double wContent = 0.6;             // Weight of text similarity
        public double wContext = 0.4;             // Weight of context similarity
        public double gapMinScore = 0.5;          // Step 2: minimum combined score
        public double gapMinContent = 0.4;        // Step 2: minimum text similarity
        public double globalMinScore = 0.6;       // Step 3: stricter combined score
        public double globalMinContent = 0.7;     // Step 3: stricter text similarity
        public double joinMargin = 0.05;          // A split/merge must beat 1:1 by this much
        public int maxJoin = 3;                   // Join at most this many lines
        public int contextLines = 4;              // Significant lines above/below for context
        public int shortlist = 12;                // SimHash candidates per line (0 = compare all, as in P2)
        public long gapTableMaxCells = 250_000;   // Larger gaps use shortlisted greedy matching
    }

    // Output of map()
    public static final class Result {
        public final SourceFile oldFile;                     // Old version
        public final SourceFile newFile;                     // New version
        public final List<Mapping> oldMappings;              // One entry per old line, in order
        public final List<Mapping> added;                    // New lines nothing maps to
        public final Map<Integer, Integer> continuationOf;   // New line -> old line it was split from
        public final Map<String, Integer> stageCounts;       // How many lines each step matched
        public final Map<String, Double> stepMillis;         // Time spent in each step
        public final long levenshteinCalls;                  // How many edit distances were computed

        // Constructor
        Result(SourceFile oldFile, SourceFile newFile, List<Mapping> oldMappings,
               List<Mapping> added, Map<Integer, Integer> continuationOf, Map<String, Integer> stageCounts,
               Map<String, Double> stepMillis, long levenshteinCalls) {
            this.oldFile = oldFile;                                              // Store old file
            this.newFile = newFile;                                              // Store new file
            this.oldMappings = Collections.unmodifiableList(oldMappings);        // Freeze mappings
            this.added = Collections.unmodifiableList(added);                    // Freeze added lines
            this.continuationOf = Collections.unmodifiableMap(continuationOf);   // Freeze split info
            this.stageCounts = Collections.unmodifiableMap(stageCounts);         // Freeze stage counts
            this.stepMillis = Collections.unmodifiableMap(stepMillis);           // Freeze timings
            this.levenshteinCalls = levenshteinCalls;                            // Store the counter
        }

        // Number of lines per change type
        public Map<ChangeType, Integer> counts() {
            Map<ChangeType, Integer> c = new TreeMap<>();                     // Sorted by enum order
            for (ChangeType t : ChangeType.values()) c.put(t, 0);             // Start every type at 0
            for (Mapping m : oldMappings) c.merge(m.type, 1, Integer::sum);   // Count old lines
            c.put(ChangeType.ADDED, added.size());                            // Added lines come from the new side
            return c;                                                         // The counts
        }
    }

    private final Config cfg;   // Parameters in use

    // Working state for one call of map() (0-based indexes)
    private SourceFile oldF, newF;                               // The two files
    private int n, m;                                            // Their line counts
    private int[] oldToNew, newToOld;                            // Partner index or -1
    private boolean[] anchor;                                    // Old line matched in step 1
    private boolean[] moveFlag;                                  // Low-info line inherited a move
    private double[] content, context, score;                    // Scores of each old line's match
    private String[] stage;                                      // Which step matched each old line
    private Map<Integer, List<Integer>> splitInto;               // Old index -> extra new indexes
    private Map<Integer, Integer> continuation;                  // New index -> old index (split parts)
    private Map<String, Integer>[] oldCtx, newCtx;               // Context token bags, built only when needed
    private ProgressListener listener = ProgressListener.NONE;   // UI progress / cancel hook
    private Map<String, Double> stepMillis;                      // Time per step for this run
    private long levCalls;                                       // Levenshtein computations this run
    private long stepStart;                                      // Start time of the current step

    // Default parameters
    public LineMapper() { this(new Config()); }

    // Custom parameters
    public LineMapper(Config cfg) { this.cfg = cfg; }

    // Attach a progress/cancel hook (UI)
    public LineMapper withListener(ProgressListener l) {
        this.listener = l == null ? ProgressListener.NONE : l;   // Null means "no listener"
        return this;                                             // Allow chaining
    }

    // Run all five steps
    public Result map(SourceFile oldFile, SourceFile newFile) {
        stepMillis = new LinkedHashMap<>(); levCalls = 0;           // Fresh statistics
        begin(0, "prepare");                                        // Step 0: arrays and context bags
        init(oldFile, newFile);                                     // Reset working state
        prevAnchorNew = null; nextAnchorNew = null;                 // Bounds belong to the previous run
        begin(1, "1 anchors (Hirschberg LCS)");                     // Step 1
        List<int[]> anchors = step1Anchors();                       // Significant-line LCS
        computeAnchorBounds();                                      // Anchor bounds, used to spot moves
        List<int[]> gaps = gapsBetween(anchors);                    // Regions between anchors
        begin(2, "2 gap-local matching");                           // Step 2
        for (int[] g : gaps) { step2GapAlign(g); checkCancel(); }   // In-order matching inside each gap
        begin(3, "3 global matching (SimHash shortlist)");          // Step 3
        step3Global();                                              // Whole-file matching for moves
        begin(4, "4 braces and blank lines");                       // Step 4
        step4LowInfo(gaps);                                         // Braces and blank lines
        begin(5, "5 classify");                                     // Step 5
        Result r = step5Build();                                    // Classify and package the result
        begin(6, null);                                             // Close the last timer
        listener.finished();                                        // Tell the UI we are done
        return r;                                                   // The mapping
    }

    // Prepare arrays for this pair of files
    private void init(SourceFile o, SourceFile nw) {
        oldF = o; newF = nw;                                                       // Remember the files
        n = o.size(); m = nw.size();                                               // Line counts
        oldToNew = new int[n]; newToOld = new int[m];                              // Partner arrays
        Arrays.fill(oldToNew, -1); Arrays.fill(newToOld, -1);                      // Nothing matched yet
        anchor = new boolean[n];                                                   // No anchors yet
        moveFlag = new boolean[n];                                                 // No inherited moves yet
        content = new double[n]; context = new double[n]; score = new double[n];   // No scores yet
        stage = new String[n];                                                     // No stages yet
        splitInto = new HashMap<>();                                               // No splits yet
        continuation = new HashMap<>();                                            // No split parts yet
        oldCtx = newBagArray(n);                                                   // Empty cache: most lines never need a bag
        newCtx = newBagArray(m);                                                   // (Prototype 2 built all of them up front)
    }

    // Step 1 - anchors from the LCS of significant lines

    // Returns anchor pairs in order
    private List<int[]> step1Anchors() {
        List<Integer> so = significant(oldF);                          // Indexes of significant old lines
        List<Integer> sn = significant(newF);                          // Indexes of significant new lines
        List<String> ko = new ArrayList<>(), kn = new ArrayList<>();   // Their normalised texts
        for (int i : so) ko.add(oldF.norm.get(i));                     // Old keys
        for (int j : sn) kn.add(newF.norm.get(j));                     // New keys
        List<int[]> anchors = new ArrayList<>();                       // Result

        // Each LCS pair (positions in the lists)
        for (int[] p : LcsDiff.lcs(ko, kn)) {
            int i = so.get(p[0]), j = sn.get(p[1]);   // Turn them back into line indexes
            link(i, j, 1, 1, 1, "1-anchor");          // Record the match
            anchor[i] = true;                         // Mark it as an anchor
            anchors.add(new int[]{i, j});             // Keep the pair
        }
        return anchors;   // Anchors in increasing order
    }

    // {oldFrom, oldTo, newFrom, newTo} inclusive
    private List<int[]> gapsBetween(List<int[]> anchors) {
        List<int[]> gaps = new ArrayList<>();   // Result
        int prevO = -1, prevN = -1;             // Virtual anchor before line 1

        // One gap after each anchor (+ the first)
        for (int k = 0; k <= anchors.size(); k++) {
            int nextO = k < anchors.size() ? anchors.get(k)[0] : n;            // Next anchor, or virtual end
            int nextN = k < anchors.size() ? anchors.get(k)[1] : m;            // Same on the new side
            gaps.add(new int[]{prevO + 1, nextO - 1, prevN + 1, nextN - 1});   // Lines strictly between
            prevO = nextO; prevN = nextN;                                      // Move to the next anchor
        }
        return gaps;   // All gaps, some empty
    }

    // Step 2 - in-order alignment of significant lines inside one gap

    // g = {oldFrom, oldTo, newFrom, newTo}
    private void step2GapAlign(int[] g) {
        List<Integer> o = new ArrayList<>(), nw = new ArrayList<>();                               // Unmatched significant lines
        for (int i = g[0]; i <= g[1]; i++) if (!oldF.isLowInfo(i) && oldToNew[i] < 0) o.add(i);    // Old side
        for (int j = g[2]; j <= g[3]; j++) if (!newF.isLowInfo(j) && newToOld[j] < 0) nw.add(j);   // New side
        int p = o.size(), q = nw.size();                                                           // Sizes
        if (p == 0 || q == 0) return;                                                              // Nothing to align

        // Table would be too big (e.g. a rewritten file)
        if ((long) (p + 1) * (q + 1) > cfg.gapTableMaxCells) {
            greedyMatch(o, nw, cfg.gapMinContent, cfg.gapMinScore, "2-gap-greedy");   // Linear-memory fallback
            return;                                                                   // No split/merge detection in this case
        }
        double[][] best = new double[p + 1][q + 1];     // best[a][b] = best total for o[a..], nw[b..]
        int[][] moveA = new int[p + 1][q + 1];          // Old lines used by the best move
        int[][] moveB = new int[p + 1][q + 1];          // New lines used by the best move
        double[][][] sc = new double[p + 1][q + 1][];   // Scores of the chosen move

        // Fill from the end
        for (int a = p; a >= 0; a--) {
            // ... backwards on both sides
            for (int b = q; b >= 0; b--) {
                if (a == p || b == q) continue;                                                 // An empty side scores 0 (default)
                double bestVal = best[a + 1][b]; int ba = 1, bb = 0;                            // Option: skip the old line
                if (best[a][b + 1] > bestVal) { bestVal = best[a][b + 1]; ba = 0; bb = 1; }     // Option: skip the new line
                double[] one = pair(o.get(a), nw.get(b), cfg.gapMinContent, cfg.gapMinScore);   // Option: 1:1 match
                double[] chosen = null;                                                         // Scores of the chosen match, if any

                // 1:1 is better
                if (one != null && one[2] + best[a + 1][b + 1] > bestVal) {
                    bestVal = one[2] + best[a + 1][b + 1]; ba = 1; bb = 1; chosen = one;   // Take it
                }

                // Option: split 1 -> k
                for (int k = 2; k <= cfg.maxJoin; k++) {
                    if (b + k > q || !consecutive(nw, b, k)) break;      // Needs k adjacent new lines
                    double[] s = join(o.get(a), nw, b, k, false, one);   // Score of the joined lines

                    // Better than the rest
                    if (s != null && s[2] + best[a + 1][b + k] > bestVal) {
                        bestVal = s[2] + best[a + 1][b + k]; ba = 1; bb = k; chosen = s;   // Take it
                    }
                }

                // Option: merge k -> 1
                for (int k = 2; k <= cfg.maxJoin; k++) {
                    if (a + k > p || !consecutive(o, a, k)) break;       // Needs k adjacent old lines
                    double[] s = join(nw.get(b), o, a, k, true, null);   // Score of the joined lines

                    // Better than the rest
                    if (s != null && s[2] + best[a + k][b + 1] > bestVal) {
                        bestVal = s[2] + best[a + k][b + 1]; ba = k; bb = 1; chosen = s;   // Take it
                    }
                }
                best[a][b] = bestVal; moveA[a][b] = ba; moveB[a][b] = bb; sc[a][b] = chosen;   // Store the decision
            }
        }
        int a = 0, b = 0;   // Replay the best decisions

        // Until one side is used up
        while (a < p && b < q) {
            int ka = moveA[a][b], kb = moveB[a][b];   // Lines used on each side
            double[] s = sc[a][b];                    // Scores, or null for a skip

            // Plain 1:1 match
            if (s != null && ka == 1 && kb == 1) {
                link(o.get(a), nw.get(b), s[0], s[1], s[2], "2-gap");   // Record it
            } else if (s != null && ka == 1) {   // Split: one old line -> kb new lines
                link(o.get(a), nw.get(b), s[0], s[1], s[2], "2-gap-split");   // First new line is the partner
                List<Integer> extra = new ArrayList<>();                      // The other new lines

                // Each extra new line
                for (int t = 1; t < kb; t++) {
                    int j = nw.get(b + t);           // Its index
                    newToOld[j] = o.get(a);          // It now belongs to the old line
                    continuation.put(j, o.get(a));   // Remember it is a split part
                    extra.add(j);                    // Collect it
                }
                splitInto.put(o.get(a), extra);   // Store the split
            } else if (s != null) {   // Merge: ka old lines -> one new line
                // Each old line of the merge
                for (int t = 0; t < ka; t++) {
                    int i = o.get(a + t);                                    // Its index
                    oldToNew[i] = nw.get(b);                                 // All point at the same new line
                    content[i] = s[0]; context[i] = s[1]; score[i] = s[2];   // Same scores
                    stage[i] = "2-gap-merge";                                // Remember the step
                }
                newToOld[nw.get(b)] = o.get(a);   // New line points at the first old line
            }
            a += ka; b += kb;   // Move past the lines used
        }
    }

    // Are idx[from..from+k-1] adjacent lines?
    private boolean consecutive(List<Integer> idx, int from, int k) {
        // Each following element
        for (int t = 1; t < k; t++) {
            if (from + t >= idx.size() || idx.get(from + t) != idx.get(from) + t) return false;   // Gap in line numbers
        }
        return true;   // They are adjacent
    }

    // Score a join: one line against k adjacent lines from the other file glued together.
    // mergeMode=false: single = old line, many = new lines (a split).
    // mergeMode=true : single = new line, many = old lines (a merge).
    // One line vs k glued lines
    private double[] join(int single, List<Integer> many, int from, int k,
                          boolean mergeMode, double[] oneToOne) {   // Direction + best 1:1 rival score
        StringBuilder sb = new StringBuilder();   // Glued text

        // Each line to glue
        for (int t = 0; t < k; t++) {
            if (t > 0) sb.append(' ');                                        // Separate with a space
            int idx = many.get(from + t);                                     // Line index
            sb.append(mergeMode ? oldF.norm.get(idx) : newF.norm.get(idx));   // Its normalised text
        }
        String singleText = mergeMode ? newF.norm.get(single) : oldF.norm.get(single);   // The other side
        levCalls++;                                                                      // Count the expensive call
        double c = Similarity.levenshtein(singleText, sb.toString());                    // Text similarity
        if (c < cfg.gapMinContent) return null;                                          // Too different
        int first = many.get(from), last = many.get(from + k - 1);                       // Ends of the glued block
        double x;                                                                        // Context: average over both ends of the block

        // Glued lines are old lines
        if (mergeMode) {
            x = (Similarity.cosine(ctxOld(first), ctxNew(single))   // First old line vs the new line
               + Similarity.cosine(ctxOld(last), ctxNew(single))) / 2;   // Last old line vs the new line
        } else {   // Glued lines are new lines
            x = (Similarity.cosine(ctxOld(single), ctxNew(first))   // The old line vs first new line
               + Similarity.cosine(ctxOld(single), ctxNew(last))) / 2;   // The old line vs last new line
        }
        double s = cfg.wContent * c + cfg.wContext * x;      // Combined score
        if (s < cfg.gapMinScore) return null;                // Below threshold
        double rival = oneToOne == null ? 0 : oneToOne[2];   // Best plain 1:1 alternative

        // Also compare with 1:1 to each glued line
        for (int t = 0; t < k; t++) {
            int idx = many.get(from + t);   // Line index
            // 1:1 score
            double[] alt = mergeMode ? pair(idx, single, cfg.gapMinContent, 0) : pair(single, idx, cfg.gapMinContent, 0);
            if (alt != null) rival = Math.max(rival, alt[2]);   // Keep the best
        }
        if (s < rival + cfg.joinMargin) return null;   // A join must clearly beat 1:1
        return new double[]{c, x, s};                  // Scores of the join
    }

    // Step 3 - whole-file matching of what is left (moves)

    // All leftover significant lines
    private void step3Global() {
        List<Integer> o = new ArrayList<>(), nw = new ArrayList<>();                        // Unmatched significant lines
        for (int i = 0; i < n; i++) if (!oldF.isLowInfo(i) && oldToNew[i] < 0) o.add(i);    // Old side
        for (int j = 0; j < m; j++) if (!newF.isLowInfo(j) && newToOld[j] < 0) nw.add(j);   // New side
        greedyMatch(o, nw, cfg.globalMinContent, cfg.globalMinScore, "3-global");           // Stricter thresholds
    }

    // Greedy best-first matching between two sets of lines. With cfg.shortlist > 0, each old
    // Line is only scored against its K nearest new lines by SimHash (Hamming distance), so
    // The costly Levenshtein runs K times per line instead of once per new line.
    // The two sets of lines to pair up
    private void greedyMatch(List<Integer> o, List<Integer> nw,
                             double minContent, double minScore, String stageName) {   // Thresholds + step name
        List<double[]> cand = new ArrayList<>();   // {i, j, content, context, score, distance}

        // Every old line
        for (int i : o) {
            List<Integer> pool = cfg.shortlist > 0   // Which new lines to score
                    ? SimHash.nearest(oldF.fingerprint[i], newF.fingerprint, nw, cfg.shortlist)   // The K nearest
                    : nw;                                                                         // Or all of them (Prototype 2 behaviour)

            // Each candidate new line
            for (int j : pool) {
                double[] s = pair(i, j, minContent, minScore);                                       // Full scoring
                if (s == null) continue;                                                             // Not similar enough
                double dist = Math.abs((double) i / Math.max(1, n) - (double) j / Math.max(1, m));   // Relative distance
                cand.add(new double[]{i, j, s[0], s[1], s[2], dist});                                // Keep the candidate
            }
            if ((cand.size() & 1023) == 0) checkCancel();   // Let the UI cancel long runs
        }
        cand.sort((x, y) -> x[4] != y[4] ? Double.compare(y[4], x[4]) : Double.compare(x[5], y[5]));   // Best first, then nearest

        // Take candidates in that order
        for (double[] c : cand) {
            int i = (int) c[0], j = (int) c[1];                   // The pair
            if (oldToNew[i] >= 0 || newToOld[j] >= 0) continue;   // One side already used
            link(i, j, c[2], c[3], c[4], stageName);              // Record the match
        }
    }

    // Step 4 - braces, blank lines and lone symbols

    // Runs attached to owners, then gaps
    private void step4LowInfo(List<int[]> gaps) {
        matchRuns(-1, -1, false);   // Lines before the first significant line

        // Every old line
        for (int i = 0; i < n; i++) {
            if (oldF.isLowInfo(i) || oldToNew[i] < 0) continue;                       // Owners are matched significant lines
            if (i + 1 < n && oldToNew[i + 1] == oldToNew[i]) continue;                // Inside a merge: use its last line
            int j = oldToNew[i];                                                      // Partner of the owner
            List<Integer> extra = splitInto.get(i);                                   // Split parts, if any
            if (extra != null && !extra.isEmpty()) j = extra.get(extra.size() - 1);   // Run starts after the last part
            boolean moved = !anchor[i] && !inSameGap(i, oldToNew[i]);                 // Did the owner move?
            matchRuns(i, j, moved);                                                   // Match the runs under owner and partner
        }

        // Leftovers, region by region
        for (int[] g : gaps) {
            List<Integer> o = new ArrayList<>(), nw = new ArrayList<>();                              // Unmatched low-info lines
            for (int i = g[0]; i <= g[1]; i++) if (oldF.isLowInfo(i) && oldToNew[i] < 0) o.add(i);    // Old side
            for (int j = g[2]; j <= g[3]; j++) if (newF.isLowInfo(j) && newToOld[j] < 0) nw.add(j);   // New side
            matchLists(o, nw, false, "4-gap");                                                        // Indentation first, then text only
        }
    }

    // Runs right below two owners
    private void matchRuns(int ownerOld, int ownerNew, boolean moved) {
        List<Integer> o = new ArrayList<>(), nw = new ArrayList<>();                                  // The two runs
        for (int i = ownerOld + 1; i < n && oldF.isLowInfo(i); i++) if (oldToNew[i] < 0) o.add(i);    // Old run
        for (int j = ownerNew + 1; j < m && newF.isLowInfo(j); j++) if (newToOld[j] < 0) nw.add(j);   // New run
        matchLists(o, nw, moved, "4-owner");                                                          // Pair them up
    }

    // Two-tier LCS
    private void matchLists(List<Integer> o, List<Integer> nw, boolean moved, String stageName) {
        if (o.isEmpty() || nw.isEmpty()) return;   // Nothing to pair

        // Tier 0: indent + text, tier 1: text only
        for (int tier = 0; tier < 2; tier++) {
            List<Integer> lo = new ArrayList<>(), ln = new ArrayList<>();                    // Still-unmatched lines
            for (int i : o) if (oldToNew[i] < 0) lo.add(i);                                  // Old side
            for (int j : nw) if (newToOld[j] < 0) ln.add(j);                                 // New side
            List<String> ko = new ArrayList<>(), kn = new ArrayList<>();                     // Keys for this tier
            for (int i : lo) ko.add(tier == 0 ? oldF.indentKey.get(i) : oldF.norm.get(i));   // Old keys
            for (int j : ln) kn.add(tier == 0 ? newF.indentKey.get(j) : newF.norm.get(j));   // New keys

            // LCS of the keys
            for (int[] p : LcsDiff.lcs(ko, kn)) {
                int i = lo.get(p[0]), j = ln.get(p[1]);   // Back to line indexes
                link(i, j, 1, 1, 1, stageName);           // Identical text: full scores
                moveFlag[i] = moved;                      // Inherit the owner's move
            }
        }
    }

    // Step 5 - classification and result

    private int[] prevAnchorNew, nextAnchorNew;   // Anchor bounds for each old line

    // Is new line j between old line i's anchors?
    private boolean inSameGap(int i, int j) {
        return prevAnchorNew[i] < j && j < nextAnchorNew[i];   // Strictly inside the bounds
    }

    // Nearest anchor above/below every old line
    private void computeAnchorBounds() {
        prevAnchorNew = new int[n]; nextAnchorNew = new int[n];                                            // One bound pair per old line
        int last = -1;                                                                                     // Nothing above line 1
        for (int i = 0; i < n; i++) { prevAnchorNew[i] = last; if (anchor[i]) last = oldToNew[i]; }        // Scan down
        last = m;                                                                                          // Nothing below the last line
        for (int i = n - 1; i >= 0; i--) { nextAnchorNew[i] = last; if (anchor[i]) last = oldToNew[i]; }   // Scan up
    }

    // Classify every old line
    private Result step5Build() {
        List<Mapping> out = new ArrayList<>(n);                // One mapping per old line
        Map<String, Integer> stages = new LinkedHashMap<>();   // Matched lines per step

        // Every old line
        for (int i = 0; i < n; i++) {
            int j = oldToNew[i];   // Its partner

            // No partner
            if (j < 0) {
                out.add(new Mapping(i + 1, -1, ChangeType.DELETED, 0, 0, 0, "deleted",   // Deleted
                        Collections.emptyList(), !oldF.kinds.get(i).hasCode()));   // Cosmetic if no code was lost
                continue;   // Next line
            }
            boolean sameText = oldF.norm.get(i).equals(newF.norm.get(j));                         // Identical after normalising?
            boolean moved = oldF.isLowInfo(i) ? moveFlag[i] : (!anchor[i] && !inSameGap(i, j));   // Braces inherit
            ChangeType t = sameText ? (moved ? ChangeType.MOVED : ChangeType.UNCHANGED)           // Same text
                                    : (moved ? ChangeType.MOVED_MODIFIED : ChangeType.MODIFIED);   // Different text
            List<Integer> extra = new ArrayList<>();   // Split parts as 1-based numbers
            // Convert
            for (int e : splitInto.getOrDefault(i, Collections.emptyList())) extra.add(e + 1);
            // Only comments differ
            boolean cosmetic = !sameText && oldF.codeOnly.get(i).equals(newF.codeOnly.get(j));
            // Store
            out.add(new Mapping(i + 1, j + 1, t, content[i], context[i], score[i], stage[i], extra, cosmetic));
            stages.merge(stage[i], 1, Integer::sum);   // Count the step
        }
        List<Mapping> added = new ArrayList<>();   // Unmatched new lines

        // Every new line
        for (int j = 0; j < m; j++) {
            if (newToOld[j] < 0) added.add(new Mapping(-1, j + 1, ChangeType.ADDED, 0, 0, 0, "added",   // Added
                    Collections.emptyList(), !newF.kinds.get(j).hasCode()));   // Cosmetic if it adds no code
        }
        Map<Integer, Integer> cont = new HashMap<>();   // Split parts as 1-based numbers
        // Convert
        for (Map.Entry<Integer, Integer> e : continuation.entrySet()) cont.put(e.getKey() + 1, e.getValue() + 1);
        return new Result(oldF, newF, out, added, cont, stages, stepMillis, levCalls);   // Package everything
    }

    // Helpers

    // Record a 1:1 match
    private void link(int i, int j, double c, double x, double s, String st) {
        oldToNew[i] = j; newToOld[j] = i;               // Both directions
        content[i] = c; context[i] = x; score[i] = s;   // Its scores
        stage[i] = st;                                  // The step that made it
    }

    // {content, context, score} or null
    private double[] pair(int i, int j, double minContent, double minScore) {
        levCalls++;                                                              // Count the expensive call
        double c = Similarity.levenshtein(oldF.norm.get(i), newF.norm.get(j));   // Text similarity
        if (c < minContent) return null;                                         // Too different
        double x = Similarity.cosine(ctxOld(i), ctxNew(j));                      // Context similarity
        double s = cfg.wContent * c + cfg.wContext * x;                          // Combined score
        return s < minScore ? null : new double[]{c, x, s};                      // Apply the score threshold
    }

    // Indexes of lines with a letter or digit
    private static List<Integer> significant(SourceFile f) {
        List<Integer> out = new ArrayList<>();                                // Result
        for (int i = 0; i < f.size(); i++) if (!f.isLowInfo(i)) out.add(i);   // Keep significant ones
        return out;                                                           // In file order
    }

    // Generic array creation is safe here
    // cache of context bags, all empty
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<String, Integer>[] newBagArray(int size) {
        return (Map<String, Integer>[]) new Map[size];   // Null = not built yet
    }

    // Context bag of old line i (cached)
    private Map<String, Integer> ctxOld(int i) {
        if (oldCtx[i] == null) oldCtx[i] = contextOf(oldF, i);   // Build it the first time
        return oldCtx[i];                                        // Cached bag
    }

    // Context bag of new line j (cached)
    private Map<String, Integer> ctxNew(int j) {
        if (newCtx[j] == null) newCtx[j] = contextOf(newF, j);   // Build it the first time
        return newCtx[j];                                        // Cached bag
    }

    // Token bag of nearby significant lines
    private Map<String, Integer> contextOf(SourceFile f, int i) {
        List<String> toks = new ArrayList<>();   // Tokens collected for this line
        int taken = 0;                           // Lines used above

        // Walk upwards
        for (int k = i - 1; k >= 0 && taken < cfg.contextLines; k--) {
            if (f.isLowInfo(k)) continue;            // Braces/blank lines carry no context
            toks.addAll(f.tokens.get(k)); taken++;   // Use this line
        }
        taken = 0;   // Lines used below

        // Walk downwards
        for (int k = i + 1; k < f.size() && taken < cfg.contextLines; k++) {
            if (f.isLowInfo(k)) continue;            // Skip low-info lines
            toks.addAll(f.tokens.get(k)); taken++;   // Use this line
        }
        return Similarity.bag(toks);   // The bag
    }

    private String currentName;   // Its name

    // Close the previous step's timer, start the next
    private void begin(int step, String name) {
        long now = System.nanoTime();                                                    // Current time
        if (currentName != null) stepMillis.put(currentName, (now - stepStart) / 1e6);   // Store elapsed ms
        checkCancel();                                                                   // Stop between steps if asked
        currentName = name; stepStart = now;                                             // Start the next timer
        if (name != null) listener.step(step, 5, name);                                  // Tell the UI which step is running
    }

    // Throw if the UI asked us to stop
    private void checkCancel() {
        // Unwind
        if (listener.isCancelled()) throw new java.util.concurrent.CancellationException("mapping cancelled");
    }
}
