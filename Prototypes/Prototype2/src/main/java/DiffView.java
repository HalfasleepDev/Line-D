import java.io.PrintStream;   // where the view is printed
import java.util.ArrayList;   // growable lists
import java.util.HashMap;     // lookup tables
import java.util.List;        // list interface
import java.util.Map;         // map interface
import java.util.TreeMap;     // sorted lookup table

/**
 * Prints the old and the new file side by side in the terminal.
 *
 * Rows follow the NEW file from top to bottom. A deleted old line is shown just after
 * the row of the old line above it. Markers (also shown without colour):
 *   ' ' unchanged   '~' modified   '>' moved   '*' moved and modified   '-' deleted   '+' added
 */
public final class DiffView {
    private static final String RESET = "\u001B[0m";      // ANSI: back to normal
    private static final String RED = "\u001B[31m";       // ANSI: deleted
    private static final String GREEN = "\u001B[32m";     // ANSI: added
    private static final String YELLOW = "\u001B[33m";    // ANSI: modified
    private static final String CYAN = "\u001B[36m";      // ANSI: moved
    private static final String MAGENTA = "\u001B[35m";   // ANSI: moved and modified
    private static final String DIM = "\u001B[2m";        // ANSI: split/merge notes
    private static final String BOLD = "\u001B[1m";       // ANSI: header

    private final PrintStream out;   // Output stream
    private final boolean color;     // Use ANSI colours?
    private final int textWidth;     // Characters of code shown per side

    // Set up the renderer
    public DiffView(PrintStream out, boolean color, int totalWidth) {
        this.out = out;                                                       // Remember the stream
        this.color = color;                                                   // Remember the colour choice
        this.textWidth = Math.max(20, (Math.max(80, totalWidth) - 19) / 2);   // Two columns + numbers + markers
    }

    // Best guess of the terminal width
    public static int terminalWidth() {
        // COLUMNS may be missing or not a number
        try {
            String cols = System.getenv("COLUMNS");                   // Set by most shells when exported
            if (cols != null) return Integer.parseInt(cols.trim());   // Use it
        } catch (NumberFormatException ignored) {   // Not a number
            // Fall through to the default
        }
        return 160;   // Wide default for side-by-side
    }

    // Print the whole view
    public void print(LineMapper.Result r) {
        SourceFile o = r.oldFile, nw = r.newFile;              // The two files
        Map<Integer, List<Mapping>> byNew = new HashMap<>();   // New line -> old lines mapped to it

        // Every old line
        for (Mapping mp : r.oldMappings) {
            if (mp.newLine > 0) byNew.computeIfAbsent(mp.newLine, k -> new ArrayList<>()).add(mp);   // Group by new line
        }
        Map<Integer, List<Mapping>> deletedAfter = new TreeMap<>();   // New line -> deleted old lines after it
        int lastNew = 0;                                              // New line of the last matched old line

        // Old lines in order
        for (Mapping mp : r.oldMappings) {
            if (mp.newLine > 0) lastNew = mp.newLine;                                     // Remember where we are
            else deletedAfter.computeIfAbsent(lastNew, k -> new ArrayList<>()).add(mp);   // Place the deleted line
        }
        header(o.name, nw.name);                // File names and legend
        printDeleted(deletedAfter.get(0), o);   // Deleted lines before new line 1

        // Every new line, in order
        for (int j = 1; j <= nw.size(); j++) {
            String newText = nw.raw.get(j - 1);            // Its text
            Integer splitFrom = r.continuationOf.get(j);   // Is it a split part?
            List<Mapping> olds = byNew.get(j);             // Old lines mapped here

            // Second/third part of a split line
            if (splitFrom != null) {
                // Note it
                row("", ' ', "", String.valueOf(j), '~', newText, YELLOW, "(split from old " + splitFrom + ")");
            } else if (olds == null) {   // Nothing maps here
                row("", ' ', "", String.valueOf(j), '+', newText, GREEN, "");   // Added line
            } else {   // One or more old lines map here
                // Usually exactly one
                for (int k = 0; k < olds.size(); k++) {
                    Mapping mp = olds.get(k);                                                      // The mapping
                    char mark = marker(mp.type);                                                   // Its marker
                    String note = olds.size() > 1 ? "(merged)" : "";                               // Merges get a note
                    if (k == 0) row(String.valueOf(mp.oldLine), mark, o.raw.get(mp.oldLine - 1),   // First: both sides
                            String.valueOf(j), mark, newText, colour(mp.type), note);   // ... with the new text
                    else row(String.valueOf(mp.oldLine), mark, o.raw.get(mp.oldLine - 1),   // Others: old side only
                            "", ' ', "", colour(mp.type), "(merged into new " + j + ")");   // ... with a note
                }
            }
            printDeleted(deletedAfter.get(j), o);   // Deleted lines that belong after this row
        }
        out.println(rule());                                                                                  // Closing rule
        Map<ChangeType, Integer> c = r.counts();                                                              // Totals per type
        out.printf("  %s unchanged   %s modified   %s moved   %s moved+modified   %s deleted   %s added%n",   // One line
                paint(String.valueOf(c.get(ChangeType.UNCHANGED)), ""),             // Unchanged count
                paint(String.valueOf(c.get(ChangeType.MODIFIED)), YELLOW),          // Modified count
                paint(String.valueOf(c.get(ChangeType.MOVED)), CYAN),               // Moved count
                paint(String.valueOf(c.get(ChangeType.MOVED_MODIFIED)), MAGENTA),   // Moved+modified count
                paint(String.valueOf(c.get(ChangeType.DELETED)), RED),              // Deleted count
                paint(String.valueOf(c.get(ChangeType.ADDED)), GREEN));             // Added count
    }

    // Rows for deleted old lines
    private void printDeleted(List<Mapping> list, SourceFile o) {
        if (list == null) return;   // None here

        // Each deleted line
        for (Mapping mp : list) {
            row(String.valueOf(mp.oldLine), '-', o.raw.get(mp.oldLine - 1), "", ' ', "", RED, "");   // Old side only
        }
    }

    // Top of the view
    private void header(String oldName, String newName) {
        out.println(rule());   // Top rule
        String l = fit("OLD  " + oldName, textWidth + 7);   // Left title
        String rt = fit("NEW  " + newName, textWidth + 7);   // Right title
        out.println(paint(l, BOLD) + " | " + paint(rt, BOLD));   // Titles
        // Legend part 1
        out.println("  legend: ' ' unchanged  " + paint("~ modified", YELLOW) + "  " + paint("> moved", CYAN)
                // Legend part 2
                + "  " + paint("* moved+modified", MAGENTA) + "  " + paint("- deleted", RED) + "  " + paint("+ added", GREEN));
        out.println(rule());   // Rule under the header
    }

    // Left column
    private void row(String oldNo, char oldMark, String oldText,
                     String newNo, char newMark, String newText,
                     String col, String note) {   // Colour and trailing note
        String left = String.format("%5s %c %s", oldNo, oldMark, fit(display(oldText), textWidth));      // Number, marker, text
        String right = String.format("%5s %c %s", newNo, newMark, fit(display(newText), textWidth));     // Same for the new side
        boolean plain = oldMark == ' ' && newMark == ' ';                                                // Unchanged rows stay uncoloured
        String line = (plain ? left : paint(left, col)) + " | " + (plain ? right : paint(right, col));   // Join the columns
        if (!note.isEmpty()) line += " " + paint(note, DIM);                                             // Optional note
        out.println(line);                                                                               // Print the row
    }

    // One-character marker per type
    private static char marker(ChangeType t) {
        // Pick by type
        switch (t) {
            case MODIFIED: return '~';         // Modified
            case MOVED: return '>';            // Moved
            case MOVED_MODIFIED: return '*';   // Moved and modified
            case DELETED: return '-';          // Deleted
            case ADDED: return '+';            // Added
            default: return ' ';               // Unchanged
        }
    }

    // ANSI colour per type
    private static String colour(ChangeType t) {
        // Pick by type
        switch (t) {
            case MODIFIED: return YELLOW;          // Modified
            case MOVED: return CYAN;               // Moved
            case MOVED_MODIFIED: return MAGENTA;   // Moved and modified
            case DELETED: return RED;              // Deleted
            case ADDED: return GREEN;              // Added
            default: return "";                    // Unchanged: no colour
        }
    }

    // Wrap text in a colour
    private String paint(String s, String col) {
        return color && !col.isEmpty() ? col + s + RESET : s;   // Only when colour is on
    }

    // Horizontal line across both columns
    private String rule() {
        return "-".repeat(2 * textWidth + 17);   // Same width as a row
    }

    // Make a line safe to print
    private static String display(String s) {
        return s.replace("\t", "    ");   // Tabs become 4 spaces so columns line up
    }

    // Pad or cut to an exact width
    private static String fit(String s, int width) {
        if (s.length() > width) return s.substring(0, width - 3) + "...";   // Too long: cut with ...
        return s + " ".repeat(width - s.length());                          // Too short: pad with spaces
    }
}
