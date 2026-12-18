import java.io.PrintStream;   // where the view is printed
import java.util.Map;         // counts per type

/**
 * Terminal renderer for a DiffSession (old file | new file, side by side).
 *
 * Prototype 3: this class only DRAWS. Which line goes in which row comes from DiffRows,
 * and colours/markers come from ChangeStyle, so a JavaFX view can reuse both unchanged.
 * Markers (also shown without colour):
 *   ' ' unchanged   '~' modified   '>' moved   '*' moved and modified   '-' deleted   '+' added
 *   'c' after the marker = comment-only change (no code changed)
 */
public final class DiffView {
    private final PrintStream out;   // Output stream
    private final boolean color;     // Use ANSI colours?
    private final int textWidth;     // Characters of code shown per side

    // Set up the renderer
    public DiffView(PrintStream out, boolean color, int totalWidth) {
        this.out = out;                                                       // Remember the stream
        this.color = color;                                                   // Remember the colour choice
        this.textWidth = Math.max(20, (Math.max(80, totalWidth) - 21) / 2);   // Two columns + numbers + markers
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
    public void print(DiffSession s) {
        header(s);                                       // File names, language, legend
        for (DiffRow row : s.rows()) printRow(s, row);   // One printed line per row
        out.println(rule());                             // Closing rule
        Map<ChangeType, Integer> c = s.counts();         // Totals per type
        StringBuilder sb = new StringBuilder(" ");       // Summary line

        // Every change kind
        for (ChangeStyle st : ChangeStyle.values()) {
            // "3 modified"
            sb.append(' ').append(paint(String.valueOf(c.get(st.type)), st.ansi)).append(' ').append(st.label).append("  ");
        }
        out.println(sb);   // Print the summary
    }

    // Draw one row
    private void printRow(DiffSession s, DiffRow row) {
        ChangeStyle st = row.style();                                                             // Colours and marker
        boolean leftSide = row.oldLine > 0, rightSide = row.newLine > 0;                          // Which sides have text
        char mark = st.marker;                                                                    // Marker for both sides
        char cos = row.cosmetic ? 'c' : ' ';                                                      // Comment-only flag
        String left = String.format("%5s %c%c %s", leftSide ? String.valueOf(row.oldLine) : "",   // Old number
                leftSide ? mark : ' ', leftSide ? cos : ' ',                                    // Marker + flag
                fit(leftSide ? display(s.oldFile.raw.get(row.oldLine - 1)) : "", textWidth));   // Old text
        String right = String.format("%5s %c%c %s", rightSide ? String.valueOf(row.newLine) : "",   // New number
                rightSide ? mark : ' ', rightSide ? cos : ' ',                                   // Marker + flag
                fit(rightSide ? display(s.newFile.raw.get(row.newLine - 1)) : "", textWidth));   // New text
        boolean plain = row.type == ChangeType.UNCHANGED;   // Unchanged rows stay uncoloured
        // Join columns
        String line = (plain ? left : paint(left, st.ansi)) + " | " + (plain ? right : paint(right, st.ansi));
        if (!row.note.isEmpty()) line += " " + paint(row.note, ChangeStyle.ANSI_DIM);   // Optional note
        out.println(line);   // Print the row
    }

    // Top of the view
    private void header(DiffSession s) {
        out.println(rule());                                                                           // Top rule
        String l = fit("OLD  " + s.oldFile.name, textWidth + 9);                                       // Left title
        String r = fit("NEW  " + s.newFile.name, textWidth + 9);                                       // Right title
        out.println(paint(l, ChangeStyle.ANSI_BOLD) + " | " + paint(r, ChangeStyle.ANSI_BOLD));        // Titles
        StringBuilder legend = new StringBuilder("  language: " + s.languageLabel() + "   legend:");   // Language + legend

        // Every style
        for (ChangeStyle st : ChangeStyle.values()) {
            if (st == ChangeStyle.UNCHANGED) continue;                                // Nothing to explain
            legend.append("  ").append(paint(st.marker + " " + st.label, st.ansi));   // e.g. "~ modified"
        }
        legend.append("  c comment-only");   // The cosmetic flag
        out.println(legend);                 // Print the legend
        out.println(rule());                 // Rule under the header
    }

    // Wrap text in a colour
    private String paint(String s, String ansi) {
        return color && ansi != null && !ansi.isEmpty() ? ansi + s + ChangeStyle.ANSI_RESET : s;   // Only when colour is on
    }

    // Horizontal line across both columns
    private String rule() {
        return "-".repeat(2 * textWidth + 21);   // Same width as a row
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
