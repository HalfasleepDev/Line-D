import java.util.ArrayList;   // growable lists
import java.util.HashMap;     // string -> id
import java.util.List;        // list interface
import java.util.Map;         // map interface

/**
 * Longest common subsequence of two lists of keys (the core of Unix diff).
 *
 * Prototype 3: Hirschberg's algorithm. Prototype 2 filled an (n+1) x (m+1) table, so memory
 * grew with n x m (about 1.6 GB for two 20,000-line files). Hirschberg finds the same LCS
 * length using only two rows of that table at a time:
 *   1. split the old list in half at "mid";
 *   2. compute the LAST ROW of the LCS table for (first half of old) vs (all of new), going forward;
 *   3. compute the same row for (second half of old) vs (all of new), going backward;
 *   4. the best place k to cut the new list is where forward[k] + backward[k] is largest;
 *   5. solve (first half, new[..k]) and (second half, new[k..]) the same way, recursively.
 * Memory is O(n + m); time stays O(n x m). Small sub-problems (at most baseCells table cells)
 * are solved with the plain table, which is faster and gives exactly Prototype 2's answer.
 */
public final class LcsDiff {
    // No instances
    private LcsDiff() {}

    // Largest sub-problem solved with a full table: 1M cells = 4 MB of ints.
    public static final long DEFAULT_BASE_CELLS = 1L << 20;   // 1,048,576 cells

    // Returns matched pairs {indexInA, indexInB}, 0-based, in increasing order.
    // Default memory cap
    public static List<int[]> lcs(List<String> a, List<String> b) {
        return lcs(a, b, DEFAULT_BASE_CELLS);   // Use the 4 MB base case
    }

    // Explicit cap (tests)
    public static List<int[]> lcs(List<String> a, List<String> b, long baseCells) {
        Map<String, Integer> ids = new HashMap<>();                            // Give every distinct key an int id
        int[] x = toIds(a, ids);                                               // Ids for list a
        int[] y = toIds(b, ids);                                               // Ids for list b (same id space)
        int n = x.length, m = y.length;                                        // List sizes
        int prefix = 0;                                                        // Length of the common start
        while (prefix < n && prefix < m && x[prefix] == y[prefix]) prefix++;   // Match the shared prefix
        int suffix = 0;                                                        // Length of the common end
        while (suffix < n - prefix && suffix < m - prefix                      // Stay clear of the prefix
                && x[n - 1 - suffix] == y[m - 1 - suffix]) suffix++;   // Match the shared suffix
        List<int[]> pairs = new ArrayList<>();                                                     // Result pairs
        for (int i = 0; i < prefix; i++) pairs.add(new int[]{i, i});                               // Prefix pairs
        hirschberg(x, prefix, n - suffix, y, prefix, m - suffix, Math.max(4, baseCells), pairs);   // The middle
        for (int k = 0; k < suffix; k++) pairs.add(new int[]{n - suffix + k, m - suffix + k});     // Suffix pairs
        return pairs;                                                                              // All matched pairs, in order
    }

    // Solve x[a0..a1) vs y[b0..b1) and append the matched pairs to out, in order.
    // The two ranges
    private static void hirschberg(int[] x, int a0, int a1, int[] y, int b0, int b1,
                                   long baseCells, List<int[]> out) {   // Memory cap and output
        int n = a1 - a0, m = b1 - b0;   // Range sizes
        if (n == 0 || m == 0) return;   // Nothing can match

        // Small enough (or a single old line)
        if ((long) (n + 1) * (m + 1) <= baseCells || n == 1) {
            quadratic(x, a0, a1, y, b0, b1, out);   // Plain table, same tie-breaks as Prototype 2
            return;                                 // Done with this range
        }
        int mid = a0 + n / 2;                             // Split the old range in half
        int[] fwd = forwardRow(x, a0, mid, y, b0, b1);    // fwd[k] = LCS(x[a0..mid), y[b0..b0+k))
        int[] bwd = backwardRow(x, mid, a1, y, b0, b1);   // bwd[k] = LCS(x[mid..a1), y[b0+k..b1))
        int bestK = 0, best = -1;                         // Best cut of the new range

        // Try every cut position
        for (int k = 0; k <= m; k++) {
            int total = fwd[k] + bwd[k];                     // LCS length if we cut here
            if (total > best) { best = total; bestK = k; }   // Keep the first (earliest) best cut
        }
        hirschberg(x, a0, mid, y, b0, b0 + bestK, baseCells, out);   // Left half, recursively
        hirschberg(x, mid, a1, y, b0 + bestK, b1, baseCells, out);   // Right half, recursively
    }

    // Last DP row, forward
    private static int[] forwardRow(int[] x, int a0, int a1, int[] y, int b0, int b1) {
        int m = b1 - b0;                                     // Width of the row
        int[] prev = new int[m + 1], cur = new int[m + 1];   // Only two rows are ever kept

        // Each old line in the range
        for (int i = a0; i < a1; i++) {
            cur[0] = 0;   // Empty new prefix

            // Each new prefix length
            for (int j = 1; j <= m; j++) {
                cur[j] = x[i] == y[b0 + j - 1] ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);   // LCS recurrence
            }
            int[] t = prev; prev = cur; cur = t;   // The new row becomes the previous one
        }
        return prev;   // Row for the whole old range
    }

    // Last DP row, backward
    private static int[] backwardRow(int[] x, int a0, int a1, int[] y, int b0, int b1) {
        int m = b1 - b0;                                     // Width of the row
        int[] prev = new int[m + 1], cur = new int[m + 1];   // Two rows, indexed by cut position k

        // Old lines from the end
        for (int i = a1 - 1; i >= a0; i--) {
            cur[m] = 0;   // Empty new suffix

            // New suffix y[b0+k..b1)
            for (int k = m - 1; k >= 0; k--) {
                cur[k] = x[i] == y[b0 + k] ? prev[k + 1] + 1 : Math.max(prev[k], cur[k + 1]);   // LCS recurrence
            }
            int[] t = prev; prev = cur; cur = t;   // Swap rows
        }
        return prev;   // prev[k] = LCS(x[a0..a1), y[b0+k..b1))
    }

    // Prototype 2's full-table method on a sub-range; also used by the self-test as the reference.
    // Full table
    static void quadratic(int[] x, int a0, int a1, int[] y, int b0, int b1, List<int[]> out) {
        int n = a1 - a0, m = b1 - b0;         // Range sizes
        int[][] dp = new int[n + 1][m + 1];   // dp[i][j] = LCS of the suffixes

        // Fill from the bottom-right
        for (int i = n - 1; i >= 0; i--) {
            // ... towards the top-left
            for (int j = m - 1; j >= 0; j--) {
                if (x[a0 + i] == y[b0 + j]) dp[i][j] = dp[i + 1][j + 1] + 1;   // Keys match
                else dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);          // Skip one side
            }
        }
        int i = 0, j = 0;   // Walk the table from the top-left

        // Until one side runs out
        while (i < n && j < m) {
            // A matching pair
            if (x[a0 + i] == y[b0 + j]) {
                out.add(new int[]{a0 + i, b0 + j});   // Record it
                i++; j++;                             // Move past both
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {   // Skipping an old line keeps the LCS
                i++;   // Skip it
            } else {   // Otherwise
                j++;   // Skip a new line
            }
        }
    }

    // Keys -> int ids
    static int[] toIds(List<String> lines, Map<String, Integer> ids) {
        int[] out = new int[lines.size()];   // One id per key

        // Each key
        for (int i = 0; i < out.length; i++) {
            out[i] = ids.computeIfAbsent(lines.get(i), k -> ids.size());   // Reuse or create an id
        }
        return out;   // The ids
    }
}
