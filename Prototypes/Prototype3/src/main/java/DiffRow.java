/**
 * One row of the side-by-side view, independent of how it is drawn.
 *
 * The terminal view prints these rows; a JavaFX view would show the same list in a
 * TableView/ListView (one cell factory per side). Line numbers are 1-based, 0 = empty side.
 */
public final class DiffRow {
    // Why the row exists
    public enum Kind {
        PAIR,          // An old line and its new partner
        DELETED,       // Old line only
        ADDED,         // New line only
        SPLIT_PART,    // Extra new line of a split old line
        MERGED_EXTRA   // Extra old line merged into a new line
    }

    public final Kind kind;          // Row kind
    public final int oldLine;        // Old line number, or 0
    public final int newLine;        // New line number, or 0
    public final ChangeType type;    // Change type used for colouring
    public final String note;        // e.g. "(split from old 3)", or ""
    public final boolean cosmetic;   // Only comments/blank lines changed
    public final Mapping mapping;    // Full mapping details, or null for ADDED

    // Constructor
    DiffRow(Kind kind, int oldLine, int newLine, ChangeType type, String note, boolean cosmetic, Mapping mapping) {
        this.kind = kind;           // Store kind
        this.oldLine = oldLine;     // Store old line number
        this.newLine = newLine;     // Store new line number
        this.type = type;           // Store change type
        this.note = note;           // Store note
        this.cosmetic = cosmetic;   // Store cosmetic flag
        this.mapping = mapping;     // Store mapping
    }

    // Colours and marker for this row
    public ChangeStyle style() {
        return ChangeStyle.of(type);   // Look them up
    }
}
