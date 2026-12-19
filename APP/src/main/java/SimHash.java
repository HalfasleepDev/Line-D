// SimHash.java (64-bit SimHash fingerprints of lines, Charikar 2002)
// Similar lines differ in few bits, so Hamming distance shortlists candidates before Levenshtein

import java.util.ArrayList;   // growable lists
import java.util.List;        // list interface

// Static helpers only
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
        for (int s = 0; s <= last; s++) {
            int end = Math.min(text.length(), s + SHINGLE);        // Shingle end (shorter for tiny lines)
            long h = fnv1a(text, s, end);                          // 64-bit hash of the shingle
            for (int bit = 0; bit < 64; bit++) {                   // Each bit of the hash
                votes[bit] += ((h >>> bit) & 1L) == 1L ? 1 : -1;   // Vote for 1 or for 0
            }
        }
        long fp = 0L;
        for (int bit = 0; bit < 64; bit++) {
            if (votes[bit] > 0) fp |= 1L << bit;   // Majority 1 -> set the bit
        }
        return fp;
    }

    // Hamming distance, 0..64
    public static int distance(long a, long b) {
        return Long.bitCount(a ^ b);   // Count the differing bits
    }

    // Fingerprints of every line
    public static long[] ofAll(List<String> lines) {
        long[] out = new long[lines.size()];
        for (int i = 0; i < out.length; i++) out[i] = of(lines.get(i));
        return out;
    }

    // The k candidates closest to `target` (smallest Hamming distance), nearest first.
    // Ties are broken by list order. Cost: one XOR + bit count per candidate.
    public static List<Integer> nearest(long target, long[] fps,             // Fingerprint to match, all fingerprints
                                        List<Integer> candidates, int k) {   // Lines allowed, how many to keep
        int size = Math.min(k, candidates.size());                           // How many to return
        int[] bestIdx = new int[size];                                       // Kept candidates (sorted by distance)
        int[] bestDist = new int[size];
        int kept = 0;   // How many are kept so far
        for (int c : candidates) {
            int d = distance(target, fps[c]);
            if (kept == size && d >= bestDist[size - 1]) continue;   // Not better than the worst kept
            int pos = kept < size ? kept++ : size - 1;               // Slot to fill (grow, or replace the worst)
            while (pos > 0 && bestDist[pos - 1] > d) {               // Insertion sort: shift worse ones down
                bestIdx[pos] = bestIdx[pos - 1];
                bestDist[pos] = bestDist[pos - 1];
                pos--;
            }
            bestIdx[pos] = c;
            bestDist[pos] = d;
        }
        List<Integer> out = new ArrayList<>(kept);
        for (int t = 0; t < kept; t++) out.add(bestIdx[t]);
        return out;
    }

    // FNV-1a 64-bit hash of s[from..to)
    private static long fnv1a(String s, int from, int to) {
        long h = FNV_OFFSET;
        for (int i = from; i < to; i++) {
            h ^= s.charAt(i);
            h *= FNV_PRIME;
        }
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL;   // MurmurHash3 finaliser: FNV alone mixes
        h ^= h >>> 33; h *= 0xc4ceb9fe1a85ec53L;   // ... the low bits poorly on 3-char input,
        h ^= h >>> 33;                             // ... this makes every bit depend on every char
        return h;
    }
}
