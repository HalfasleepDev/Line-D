// Version.java (One saved version of a tracked file: one line of versions.tsv)

import java.util.List;   // changed line list

public record Version(int number,                   // 1, 2, 3 ... shown as v1, v2, v3
                      long time,                    // When it was saved (epoch milliseconds)
                      String author,                // The name registered on the computer that recorded it
                      int added,                    // "+" count against the version before it
                      int removed,                  // "-" count against the version before it
                      String sha256,                // Fingerprint of the file's bytes
                      String lineEnding,            // "LF" or "CRLF"
                      List<Integer> changedLines,   // New line numbers that changed
                      String note) {                // e.g. "Started tracking", or ""

    public static final String NOTE_FIRST = "Started tracking";                   // Note on v1
    public static final String NOTE_CLOSED = "Changed while Line-d was closed";   // Note on catch-up versions

    // e.g. "v4"
    public String label() {
        return "v" + number;
    }
}
