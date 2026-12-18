import java.util.ArrayList;       // growable lists
import java.util.HashMap;         // token counts
import java.util.List;            // list type
import java.util.Map;             // map type
import java.util.regex.Matcher;   // regex matches
import java.util.regex.Pattern;   // token pattern

/** Text similarity measures used to match changed lines. All return values in 0..1. */
public final class Similarity {
    // No instances
    private Similarity() {}

    // Identifiers, numbers, and single punctuation characters each become one token.
    private static final Pattern TOKEN =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*|\\d+(?:\\.\\d+)?|[^\\sA-Za-z0-9_]");

    public static List<String> tokenize(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = TOKEN.matcher(s);
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }

    // 1 - (Levenshtein edit distance / length of the longer string).
    public static double levenshtein(String a, String b) {
        if (a.equals(b)) return 1.0;
        int n = a.length(), m = b.length();
        if (n == 0 || m == 0) return 0.0;
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return 1.0 - (double) prev[m] / Math.max(n, m);
    }

    // Token -> count
    public static Map<String, Integer> bag(List<String> tokens) {
        Map<String, Integer> bag = new HashMap<>();
        for (String t : tokens) bag.merge(t, 1, Integer::sum);
        return bag;
    }

    // Cosine similarity of two token-frequency vectors. Two empty bags count as identical.
    public static double cosine(Map<String, Integer> a, Map<String, Integer> b) {
        if (a.isEmpty() && b.isEmpty()) return 1.0;
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        double dot = 0, na = 0, nb = 0;
        for (Map.Entry<String, Integer> e : a.entrySet()) {
            int va = e.getValue();
            na += va * va;
            Integer vb = b.get(e.getKey());
            if (vb != null) dot += va * vb;
        }
        for (int vb : b.values()) nb += vb * vb;
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }
}
