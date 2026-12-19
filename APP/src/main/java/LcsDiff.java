// LcsDiff.java (Longest common subsequence of two key lists, Hirschberg's linear-space version)
// Same LCS as the full table, but memory grows with n + m instead of n x m

import java.util.ArrayList;   // growable lists
import java.util.HashMap;     // string -> id
import java.util.List;        // list interface
import java.util.Map;         // map interface

// Static helpers only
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
        Map<String, Integer> ids = new HashMap<>();   // Give every distinct key an int id
        int[] x = toIds(a, ids);                      // Ids for list a
        int[] y = toIds(b, ids);                      // Ids for list b (same id space)
        int n = x.length, m = y.length;
        int prefix = 0;                                                        // Length of the common start
        while (prefix < n && prefix < m && x[prefix] == y[prefix]) prefix++;   // Match the shared prefix
        int suffix = 0;                                                        // Length of the common end
        while (suffix < n - prefix && suffix < m - prefix                      // Stay clear of the prefix
                && x[n - 1 - suffix] == y[m - 1 - suffix]) suffix++;           // Match the shared suffix
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < prefix; i++) pairs.add(new int[]{i, i});
        hirschberg(x, prefix, n - suffix, y, prefix, m - suffix, Math.max(4, baseCells), pairs);
        for (int k = 0; k < suffix; k++) pairs.add(new int[]{n - suffix + k, m - suffix + k});
        return pairs;   // All matched pairs, in order
    }

    // Solve x[a0..a1) vs y[b0..b1) and append the matched pairs to out, in order.
    private static void hirschberg(int[] x, int a0, int a1, int[] y, int b0, int b1,   // The two ranges
                                   long baseCells, List<int[]> out) {                  // Memory cap and output
        int n = a1 - a0, m = b1 - b0;
        if (n == 0 || m == 0) return;
        if ((long) (n + 1) * (m + 1) <= baseCells || n == 1) {   // Small enough (or a single old line)
            quadratic(x, a0, a1, y, b0, b1, out);                // Plain table, same tie-breaks as Prototype 2
            return;                                              // Done with this range
        }
        int mid = a0 + n / 2;                                // Split the old range in half
        int[] fwd = forwardRow(x, a0, mid, y, b0, b1);       // fwd[k] = LCS(x[a0..mid), y[b0..b0+k))
        int[] bwd = backwardRow(x, mid, a1, y, b0, b1);      // bwd[k] = LCS(x[mid..a1), y[b0+k..b1))
        int bestK = 0, best = -1;                            // Best cut of the new range
        for (int k = 0; k <= m; k++) {                       // Try every cut position
            int total = fwd[k] + bwd[k];                     // LCS length if we cut here
            if (total > best) { best = total; bestK = k; }   // Keep the first (earliest) best cut
        }
        hirschberg(x, a0, mid, y, b0, b0 + bestK, baseCells, out);
        hirschberg(x, mid, a1, y, b0 + bestK, b1, baseCells, out);
    }

    // Last DP row, forward
    private static int[] forwardRow(int[] x, int a0, int a1, int[] y, int b0, int b1) {
        int m = b1 - b0;                                     // Width of the row
        int[] prev = new int[m + 1], cur = new int[m + 1];   // Only two rows are ever kept
        for (int i = a0; i < a1; i++) {                      // Each old line in the range
            cur[0] = 0;
            for (int j = 1; j <= m; j++) {   // Each new prefix length
                cur[j] = x[i] == y[b0 + j - 1] ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
            }
            int[] t = prev; prev = cur; cur = t;   // The new row becomes the previous one
        }
        return prev;   // Row for the whole old range
    }

    // Last DP row, backward
    private static int[] backwardRow(int[] x, int a0, int a1, int[] y, int b0, int b1) {
        int m = b1 - b0;                                     // Width of the row
        int[] prev = new int[m + 1], cur = new int[m + 1];   // Two rows, indexed by cut position k
        for (int i = a1 - 1; i >= a0; i--) {                 // Old lines from the end
            cur[m] = 0;
            for (int k = m - 1; k >= 0; k--) {
                cur[k] = x[i] == y[b0 + k] ? prev[k + 1] + 1 : Math.max(prev[k], cur[k + 1]);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev;   // prev[k] = LCS(x[a0..a1), y[b0+k..b1))
    }

    // Prototype 2's full-table method on a sub-range; also used by the self-test as the reference.
    // Full table
    static void quadratic(int[] x, int a0, int a1, int[] y, int b0, int b1, List<int[]> out) {
        int n = a1 - a0, m = b1 - b0;
        int[][] dp = new int[n + 1][m + 1];      // dp[i][j] = LCS of the suffixes
        for (int i = n - 1; i >= 0; i--) {       // Fill from the bottom-right
            for (int j = m - 1; j >= 0; j--) {   // ... towards the top-left
                if (x[a0 + i] == y[b0 + j]) dp[i][j] = dp[i + 1][j + 1] + 1;
                else dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        int i = 0, j = 0;          // Walk the table from the top-left
        while (i < n && j < m) {   // Until one side runs out
            if (x[a0 + i] == y[b0 + j]) {
                out.add(new int[]{a0 + i, b0 + j});
                i++; j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {   // Skipping an old line keeps the LCS
                i++;
            } else {
                j++;   // Skip a new line
            }
        }
    }

    // keys -> int ids
    static int[] toIds(List<String> lines, Map<String, Integer> ids) {
        int[] out = new int[lines.size()];   // One id per key
        for (int i = 0; i < out.length; i++) {
            out[i] = ids.computeIfAbsent(lines.get(i), k -> ids.size());   // Reuse or create an id
        }
        return out;
    }
}
