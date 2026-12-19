// ChangeSummary.java (Numbers for one comparison: +/- counts, change blocks, changed lines)
// A modified line counts as one removed + one added; a moved line counts as neither
// With hideCosmetic, comment-only edits are drawn plain and comment-only added/deleted lines are left out

import java.util.ArrayList;     // growable lists
import java.util.Collections;   // read-only lists
import java.util.List;          // list interface

// Immutable result
public final class ChangeSummary {
    public final int added;                       // Lines shown as added
    public final int removed;                     // Lines shown as removed
    public final List<int[]> blocks;              // {firstRow, lastRow} of each change
    public final List<Integer> changedNewLines;   // New line numbers that changed
    public final int hiddenCosmetic;              // Comment-only changes not shown

    // How one side of a row is drawn
    public enum Side { UNCHANGED, ADDED, REMOVED, MOVED, EMPTY }

    // Constructor
    private ChangeSummary(int added, int removed, List<int[]> blocks, List<Integer> lines, int hidden) {
        this.added = added;
        this.removed = removed;
        this.blocks = Collections.unmodifiableList(blocks);
        this.changedNewLines = Collections.unmodifiableList(lines);
        this.hiddenCosmetic = hidden;
    }

    // Count every change (used for the history)
    public static ChangeSummary of(List<DiffRow> rows) {
        return of(rows, false, 0);
    }

    // Rows to draw
    public static List<DiffRow> visibleRows(List<DiffRow> rows, boolean hideCosmetic) {
        if (!hideCosmetic) return rows;
        List<DiffRow> out = new ArrayList<>();
        for (DiffRow r : rows) if (!(r.cosmetic && r.kind != DiffRow.Kind.PAIR)) out.add(r);   // Drop comment-only added/deleted lines
        return out;
    }

    // Comment-only changes in a comparison
    public static int countCosmetic(List<DiffRow> rows) {
        int n = 0;
        for (DiffRow r : rows) if (r.cosmetic && isChange(r, false)) n++;   // Changed rows flagged cosmetic
        return n;
    }

    // Count the rows being drawn
    public static ChangeSummary of(List<DiffRow> rows, boolean hideCosmetic, int hidden) {
        int plus = 0, minus = 0;
        List<int[]> blocks = new ArrayList<>();
        List<Integer> lines = new ArrayList<>();
        int blockStart = -1;   // Start of the open block, -1 if none
        for (int r = 0; r < rows.size(); r++) {
            DiffRow row = rows.get(r);
            Side oldSide = oldSide(row, hideCosmetic), newSide = newSide(row, hideCosmetic);   // How each side is drawn
            if (oldSide == Side.REMOVED) minus++;
            if (newSide == Side.ADDED) { plus++; lines.add(row.newLine); }
            else if (newSide == Side.MOVED) lines.add(row.newLine);   // Moved lines changed position
            boolean changed = isChange(row, hideCosmetic);            // Anything to look at here?
            if (changed && blockStart < 0) blockStart = r;
            if (!changed && blockStart >= 0) { blocks.add(new int[]{blockStart, r - 1}); blockStart = -1; }
        }
        if (blockStart >= 0) blocks.add(new int[]{blockStart, rows.size() - 1});   // Block running to the end
        return new ChangeSummary(plus, minus, blocks, lines, hidden);
    }

    // Row worth jumping to?
    public static boolean isChange(DiffRow row, boolean hideCosmetic) {
        if (hideCosmetic && row.cosmetic) return false;
        return row.kind != DiffRow.Kind.PAIR || row.type != ChangeType.UNCHANGED;   // Anything but an unchanged pair
    }

    // Left pane style
    public static Side oldSide(DiffRow row, boolean hideCosmetic) {
        if (row.oldLine <= 0) return Side.EMPTY;                                                    // Nothing on this side
        if (hideCosmetic && row.cosmetic && row.kind == DiffRow.Kind.PAIR) return Side.UNCHANGED;   // Comment-only edit: drawn plain
        if (row.kind == DiffRow.Kind.DELETED || row.kind == DiffRow.Kind.MERGED_EXTRA) return Side.REMOVED;
        return pairSide(row.type, Side.REMOVED);
    }

    // Right pane style
    public static Side newSide(DiffRow row, boolean hideCosmetic) {
        if (row.newLine <= 0) return Side.EMPTY;                                                    // Nothing on this side
        if (hideCosmetic && row.cosmetic && row.kind == DiffRow.Kind.PAIR) return Side.UNCHANGED;   // Comment-only edit: drawn plain
        if (row.kind == DiffRow.Kind.ADDED || row.kind == DiffRow.Kind.SPLIT_PART) return Side.ADDED;
        return pairSide(row.type, Side.ADDED);
    }

    // Style of a matched line
    private static Side pairSide(ChangeType type, Side changed) {
        switch (type) {
            case MODIFIED: case MOVED_MODIFIED: return changed;   // Text changed: red left, green right
            case MOVED: return Side.MOVED;                        // Same text, new place
            default: return Side.UNCHANGED;
        }
    }
}
