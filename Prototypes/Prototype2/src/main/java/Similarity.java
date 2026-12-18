import java.util.ArrayList;       // growable lists
import java.util.HashMap;         // token counts
import java.util.List;            // list interface
import java.util.Map;             // map interface
import java.util.regex.Matcher;   // regex matching
import java.util.regex.Pattern;   // compiled regex

/**
 * Text similarity measures. Every method returns a value from 0 to 1.
 */
public final class Similarity {
    // No instances
    private Similarity() {}

    // Identifiers, numbers and single punctuation characters each become one token.
    private static final Pattern TOKEN =   // Token pattern
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*|\\d+(?:\\.\\d+)?|[^\\sA-Za-z0-9_]");   // Word | number | symbol

    // Split a line into tokens
    public static List<String> tokenize(String s) {
        List<String> out = new ArrayList<>();   // Result list
        Matcher m = TOKEN.matcher(s);           // Scan the line

        // For every token found
        while (m.find()) {
            out.add(m.group());   // Keep its text
        }
        return out;   // Tokens in order
    }

    // 1 - edit distance / longer length
    public static double levenshtein(String a, String b) {
        if (a.equals(b)) return 1.0;                // Identical strings
        int n = a.length(), m = b.length();         // String lengths
        if (n == 0 || m == 0) return 0.0;           // One side empty
        int[] prev = new int[m + 1];                // Previous DP row
        int[] cur = new int[m + 1];                 // Current DP row
        for (int j = 0; j <= m; j++) prev[j] = j;   // Distance from empty prefix

        // Each character of a
        for (int i = 1; i <= n; i++) {
            cur[0] = i;                  // Distance to empty prefix of b
            char ca = a.charAt(i - 1);   // Current char of a

            // Each character of b
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;                                       // Substitution cost
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);   // Insert/delete/substitute
            }
            int[] tmp = prev; prev = cur; cur = tmp;   // Swap rows
        }
        return 1.0 - (double) prev[m] / Math.max(n, m);   // Turn distance into similarity
    }

    // Token -> count
    public static Map<String, Integer> bag(List<String> tokens) {
        Map<String, Integer> bag = new HashMap<>();              // Result map
        for (String t : tokens) bag.merge(t, 1, Integer::sum);   // Count each token
        return bag;                                              // The counts
    }

    // Cosine of two count vectors
    public static double cosine(Map<String, Integer> a, Map<String, Integer> b) {
        if (a.isEmpty() && b.isEmpty()) return 1.0;   // Two empty contexts are identical
        if (a.isEmpty() || b.isEmpty()) return 0.0;   // Nothing to compare
        double dot = 0, na = 0, nb = 0;               // Dot product and squared norms

        // Each token in a
        for (Map.Entry<String, Integer> e : a.entrySet()) {
            int va = e.getValue();            // Its count in a
            na += va * va;                    // Add to |a|^2
            Integer vb = b.get(e.getKey());   // Its count in b
            if (vb != null) dot += va * vb;   // Add to the dot product
        }
        for (int vb : b.values()) nb += vb * vb;        // |b|^2
        return dot / (Math.sqrt(na) * Math.sqrt(nb));   // Cosine similarity
    }
}
