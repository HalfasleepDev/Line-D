import java.util.ArrayList;   // growable lists
import java.util.HashMap;     // line text -> id
import java.util.List;        // list type
import java.util.Map;         // map type

/**
 * Pass 1: longest common subsequence of two line lists (the core idea behind Unix diff).
 * Lines in the LCS are treated as unchanged and become fixed "anchors" for later passes.
 *
 * Common leading and trailing lines are matched first, then the classic O(n*m)
 * dynamic-programming table is run only on the differing middle part.
 */
public final class LcsDiff {
    // No instances
    private LcsDiff() {}

    // Returns matched pairs {oldIndex, newIndex}, 0-based, in increasing order.
    public static List<int[]> lcs(List<String> a, List<String> b) {
        // Turn strings into int ids so the inner loop compares ints, not strings.
        Map<String, Integer> ids = new HashMap<>();
        int[] x = toIds(a, ids);
        int[] y = toIds(b, ids);

        int n = x.length, m = y.length;
        int prefix = 0;
        while (prefix < n && prefix < m && x[prefix] == y[prefix]) prefix++;
        int suffix = 0;
        while (suffix < n - prefix && suffix < m - prefix
                && x[n - 1 - suffix] == y[m - 1 - suffix]) suffix++;

        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < prefix; i++) pairs.add(new int[]{i, i});

        int n2 = n - prefix - suffix, m2 = m - prefix - suffix;
        int[][] dp = new int[n2 + 1][m2 + 1];
        for (int i = n2 - 1; i >= 0; i--) {
            for (int j = m2 - 1; j >= 0; j--) {
                if (x[prefix + i] == y[prefix + j]) dp[i][j] = dp[i + 1][j + 1] + 1;
                else dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
            }
        }
        int i = 0, j = 0;
        while (i < n2 && j < m2) {
            if (x[prefix + i] == y[prefix + j]) {
                pairs.add(new int[]{prefix + i, prefix + j});
                i++; j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }

        for (int k = 0; k < suffix; k++) pairs.add(new int[]{n - suffix + k, m - suffix + k});
        return pairs;
    }

    // Replaces each line by an int id; equal lines get equal ids
    private static int[] toIds(List<String> lines, Map<String, Integer> ids) {
        int[] out = new int[lines.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = ids.computeIfAbsent(lines.get(i), k -> ids.size());
        }
        return out;
    }
}
