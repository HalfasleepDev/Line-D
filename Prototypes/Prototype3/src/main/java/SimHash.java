import java.util.ArrayList;   // growable lists
import java.util.List;        // list interface

/**
 * 64-bit SimHash fingerprints of lines (Charikar, 2002).
 *
 * Each line is cut into overlapping 3-character pieces ("shingles"). Every shingle is
 * hashed to 64 bits; for each bit position we add +1 if the shingle's bit is 1 and -1 if
 * it is 0. The fingerprint has a 1 wherever the total is positive. Similar lines share most
 * shingles, so their fingerprints differ in few bits: the Hamming distance (number of
 * differing bits, one Long.bitCount call) is a cheap stand-in for text similarity.
 * Line-d uses it to SHORTLIST the few most promising candidate lines before paying for
 * the expensive Levenshtein distance (O(length^2) per pair).
 */
public final class SimHash {
    // No instances
    private SimHash() {}

    private static final int SHINGLE = 3;                         // Characters per shingle
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;   // FNV-1a 64-bit start value
    private static final long FNV_PRIME = 0x100000001b3L;         // FNV-1a 64-bit multiplier

    // Fingerprint of one (normalised) line
    public static long of(String text) {
        if (text.isEmpty()) return 0L;                     // Empty line: all-zero fingerprint
        int[] votes = new int[64];                         // Running total per bit
        int last = Math.max(0, text.length() - SHINGLE);   // Start of the last shingle

        // Each shingle start
        for (int s = 0; s <= last; s++) {
            int end = Math.min(text.length(), s + SHINGLE);   // Shingle end (shorter for tiny lines)
            long h = fnv1a(text, s, end);                     // 64-bit hash of the shingle

            // Each bit of the hash
            for (int bit = 0; bit < 64; bit++) {
                votes[bit] += ((h >>> bit) & 1L) == 1L ? 1 : -1;   // Vote for 1 or for 0
            }
        }
        long fp = 0L;   // The fingerprint

        // Each bit position
        for (int bit = 0; bit < 64; bit++) {
            if (votes[bit] > 0) fp |= 1L << bit;   // Majority 1 -> set the bit
        }
        return fp;   // 64-bit fingerprint
    }

    // Hamming distance, 0..64
    public static int distance(long a, long b) {
        return Long.bitCount(a ^ b);   // Count the differing bits
    }

    // Fingerprints of every line
    public static long[] ofAll(List<String> lines) {
        long[] out = new long[lines.size()];                              // One per line
        for (int i = 0; i < out.length; i++) out[i] = of(lines.get(i));   // Compute each
        return out;                                                       // All fingerprints
    }

    // The k candidates closest to `target` (smallest Hamming distance), nearest first.
    // Ties are broken by list order. Cost: one XOR + bit count per candidate.
    // Fingerprint to match, all fingerprints
    public static List<Integer> nearest(long target, long[] fps,
                                        List<Integer> candidates, int k) {   // Lines allowed, how many to keep
        int size = Math.min(k, candidates.size());   // How many to return
        int[] bestIdx = new int[size];               // Kept candidates (sorted by distance)
        int[] bestDist = new int[size];              // Their distances
        int kept = 0;                                // How many are kept so far

        // Every candidate line
        for (int c : candidates) {
            int d = distance(target, fps[c]);                        // Its Hamming distance
            if (kept == size && d >= bestDist[size - 1]) continue;   // Not better than the worst kept
            int pos = kept < size ? kept++ : size - 1;               // Slot to fill (grow, or replace the worst)

            // Insertion sort: shift worse ones down
            while (pos > 0 && bestDist[pos - 1] > d) {
                bestIdx[pos] = bestIdx[pos - 1];     // Move index
                bestDist[pos] = bestDist[pos - 1];   // Move distance
                pos--;                               // Keep looking upwards
            }
            bestIdx[pos] = c;    // Place the candidate
            bestDist[pos] = d;   // And its distance
        }
        List<Integer> out = new ArrayList<>(kept);            // Result list
        for (int t = 0; t < kept; t++) out.add(bestIdx[t]);   // Nearest first
        return out;                                           // The shortlist
    }

    // FNV-1a 64-bit hash of s[from..to)
    private static long fnv1a(String s, int from, int to) {
        long h = FNV_OFFSET;   // Start value

        // Each character
        for (int i = from; i < to; i++) {
            h ^= s.charAt(i);   // Mix it in
            h *= FNV_PRIME;     // Spread the bits
        }
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL;   // MurmurHash3 finaliser: FNV alone mixes
        h ^= h >>> 33; h *= 0xc4ceb9fe1a85ec53L;   // ... the low bits poorly on 3-char input,
        h ^= h >>> 33;                             // ... this makes every bit depend on every char
        return h;                                  // The hash
    }
}
