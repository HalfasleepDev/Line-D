import java.util.ArrayList;   // growable lists
import java.util.HashMap;     // string -> id
import java.util.List;        // list interface
import java.util.Map;         // map interface

/**
 * Longest common subsequence of two lists of keys (the core of Unix diff).
 */
public final class LcsDiff {
    // No instances
    private LcsDiff() {}

    // Returns matched pairs {indexInA, indexInB}, 0-based, in increasing order.
    // Ties are broken towards the earliest match, so a run of "}" lines pairs
    // Up from the top of the region downwards.
    // Keys to compare
    public static List<int[]> lcs(List<String> a, List<String> b) {
        Map<String, Integer> ids = new HashMap<>();                            // Give every distinct key an int id
        int[] x = toIds(a, ids);                                               // Ids for list a
        int[] y = toIds(b, ids);                                               // Ids for list b (same id space)
        int n = x.length, m = y.length;                                        // List sizes
        int prefix = 0;                                                        // Length of the common start
        while (prefix < n && prefix < m && x[prefix] == y[prefix]) prefix++;   // Match the shared prefix
        int suffix = 0;                                                        // Length of the common end
        while (suffix < n - prefix && suffix < m - prefix                      // Stay clear of the prefix
                && x[n - 1 - suffix] == y[m - 1 - suffix]) suffix++;   // Match the shared suffix
        List<int[]> pairs = new ArrayList<>();                         // Result pairs
        for (int i = 0; i < prefix; i++) pairs.add(new int[]{i, i});   // Prefix pairs
        int n2 = n - prefix - suffix, m2 = m - prefix - suffix;        // Size of the differing middle
        int[][] dp = new int[n2 + 1][m2 + 1];                          // dp[i][j] = LCS length of the suffixes

        // Fill from the bottom-right
        for (int i = n2 - 1; i >= 0; i--) {
            // ... towards the top-left
            for (int j = m2 - 1; j >= 0; j--) {
                if (x[prefix + i] == y[prefix + j]) dp[i][j] = dp[i + 1][j + 1] + 1;   // Keys match
                else dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);                  // Skip one side
            }
        }
        int i = 0, j = 0;   // Walk the table from the top-left

        // Until one side runs out
        while (i < n2 && j < m2) {
            // A matching pair
            if (x[prefix + i] == y[prefix + j]) {
                pairs.add(new int[]{prefix + i, prefix + j});   // Record it
                i++; j++;                                       // Move past both
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {   // Skipping an a-line keeps the LCS
                i++;   // Skip it
            } else {   // Otherwise
                j++;   // Skip a b-line
            }
        }
        for (int k = 0; k < suffix; k++) pairs.add(new int[]{n - suffix + k, m - suffix + k});   // Suffix pairs
        return pairs;                                                                            // All matched pairs
    }

    // Keys -> int ids
    private static int[] toIds(List<String> lines, Map<String, Integer> ids) {
        int[] out = new int[lines.size()];   // One id per key

        // Each key
        for (int i = 0; i < out.length; i++) {
            out[i] = ids.computeIfAbsent(lines.get(i), k -> ids.size());   // Reuse or create an id
        }
        return out;   // The ids
    }
}
