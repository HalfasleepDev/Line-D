// ChangeStyle.java (How each kind of change is shown: marker, ANSI colour, CSS class)
// One place for every front end, so the terminal and JavaFX views agree

// One style per ChangeType
public enum ChangeStyle {
    // Type                                  |  marker |    ansi     |   hex (text) | hex (background)  |   label
    UNCHANGED(ChangeType.UNCHANGED,             ' ',    "",           "#1F2937",    "#FFFFFF",        "unchanged"),   // No colour
    MODIFIED(ChangeType.MODIFIED,               '~',    "\u001B[33m", "#9A6700",    "#FFF8C5",        "modified"),   // Yellow
    MOVED(ChangeType.MOVED,                     '>',    "\u001B[36m", "#00838F",    "#DDF4F7",        "moved"),   // Cyan
    MOVED_MODIFIED(ChangeType.MOVED_MODIFIED,   '*',    "\u001B[35m", "#8E24AA",    "#F3E5F5",        "moved+modified"),   // Magenta
    DELETED(ChangeType.DELETED,                 '-',    "\u001B[31m", "#C62828",    "#FFEBE9",        "deleted"),   // Red
    ADDED(ChangeType.ADDED,                     '+',    "\u001B[32m", "#2E7D32",    "#E6FFEC",        "added");   // Green

    public static final String ANSI_RESET = "\u001B[0m";   // Back to normal colour
    public static final String ANSI_DIM = "\u001B[2m";     // Notes (split/merge)
    public static final String ANSI_BOLD = "\u001B[1m";    // Headers

    public final ChangeType type;        // The change this style is for
    public final char marker;            // One-character marker (works without colour)
    public final String ansi;            // Terminal colour code
    public final String textHex;         // UI text colour
    public final String backgroundHex;   // UI row background
    public final String label;           // Legend text

    // Constructor
    ChangeStyle(ChangeType type, char marker, String ansi, String textHex, String backgroundHex, String label) {
        this.type = type;
        this.marker = marker;
        this.ansi = ansi;
        this.textHex = textHex;
        this.backgroundHex = backgroundHex;
        this.label = label;
    }

    // Style for a change type
    public static ChangeStyle of(ChangeType t) {
        for (ChangeStyle s : values()) if (s.type == t) return s;
        return UNCHANGED;   // Never reached: every type has a style
    }

    // e.g. "change-moved-modified" for JavaFX CSS
    public String cssClass() {
        return "change-" + type.xmlName();   // Built from the XML name
    }
}
