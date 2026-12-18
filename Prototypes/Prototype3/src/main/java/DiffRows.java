import java.util.ArrayList;     // growable lists
import java.util.Arrays;        // array filling
import java.util.Collections;   // read-only list
import java.util.HashMap;       // lookup tables
import java.util.List;          // list interface
import java.util.Map;           // map interface
import java.util.TreeMap;       // sorted lookup table

/**
 * Turns a mapping into the ordered rows of a side-by-side view.
 *
 * This is the layout logic that used to sit inside Prototype 2's DiffView.print():
 *   - rows follow the NEW file from top to bottom;
 *   - a deleted old line goes right after the row of the old line above it;
 *   - the extra parts of a split line, and extra old lines of a merge, get their own rows.
 * It also builds the indexes a UI needs: which row shows a given old/new line (to scroll both
 * panes together and to jump to a line's partner when it is clicked).
 */
public final class DiffRows {
    public final List<DiffRow> rows;   // Rows in display order
    private final int[] rowOfOld;      // Old line (1-based) -> row index, -1 if none
    private final int[] rowOfNew;      // New line (1-based) -> row index, -1 if none

    // Build the indexes
    private DiffRows(List<DiffRow> rows, int oldCount, int newCount) {
        this.rows = Collections.unmodifiableList(rows);         // Freeze rows
        rowOfOld = new int[oldCount + 1];                       // Index 0 unused
        rowOfNew = new int[newCount + 1];                       // Index 0 unused
        Arrays.fill(rowOfOld, -1); Arrays.fill(rowOfNew, -1);   // Nothing placed yet

        // Every row
        for (int r = 0; r < rows.size(); r++) {
            DiffRow row = rows.get(r);                                                     // The row
            if (row.oldLine > 0 && rowOfOld[row.oldLine] < 0) rowOfOld[row.oldLine] = r;   // First row showing it
            if (row.newLine > 0 && rowOfNew[row.newLine] < 0) rowOfNew[row.newLine] = r;   // First row showing it
        }
    }

    // Row showing an old line
    public int rowOfOld(int oldLine) { return rowOfOld[oldLine]; }

    // Row showing a new line
    public int rowOfNew(int newLine) { return rowOfNew[newLine]; }

    // The layout algorithm
    public static DiffRows build(LineMapper.Result r) {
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
        Map<Integer, Mapping> addedByNew = new HashMap<>();       // New line -> its ADDED mapping
        for (Mapping a : r.added) addedByNew.put(a.newLine, a);   // Index added lines
        List<DiffRow> rows = new ArrayList<>();                   // Result
        addDeleted(rows, deletedAfter.get(0));                    // Deleted lines before new line 1

        // Every new line, in order
        for (int j = 1; j <= r.newFile.size(); j++) {
            Integer splitFrom = r.continuationOf.get(j);   // Is it a split part?
            List<Mapping> olds = byNew.get(j);             // Old lines mapped here

            // Second/third part of a split line
            if (splitFrom != null) {
                rows.add(new DiffRow(DiffRow.Kind.SPLIT_PART, 0, j, ChangeType.MODIFIED,   // New side only
                        "(split from old " + splitFrom + ")", false, null));   // With a note
            } else if (olds == null) {   // Nothing maps here
                Mapping a = addedByNew.get(j);   // Its ADDED entry
                // Added line
                rows.add(new DiffRow(DiffRow.Kind.ADDED, 0, j, ChangeType.ADDED, "", a != null && a.cosmetic, a));
            } else {   // One or more old lines map here
                // Usually exactly one
                for (int k = 0; k < olds.size(); k++) {
                    Mapping mp = olds.get(k);                                                     // The mapping
                    if (k == 0) rows.add(new DiffRow(DiffRow.Kind.PAIR, mp.oldLine, j, mp.type,   // Both sides
                            olds.size() > 1 ? "(merged)" : "", mp.cosmetic, mp));   // Note merges
                    else rows.add(new DiffRow(DiffRow.Kind.MERGED_EXTRA, mp.oldLine, 0, mp.type,   // Old side only
                            "(merged into new " + j + ")", mp.cosmetic, mp));   // With a note
                }
            }
            addDeleted(rows, deletedAfter.get(j));   // Deleted lines that belong after this row
        }
        return new DiffRows(rows, r.oldFile.size(), r.newFile.size());   // Rows + indexes
    }

    // Rows for deleted old lines
    private static void addDeleted(List<DiffRow> rows, List<Mapping> list) {
        if (list == null) return;   // None here

        // Each deleted line
        for (Mapping mp : list) {
            // Old side only
            rows.add(new DiffRow(DiffRow.Kind.DELETED, mp.oldLine, 0, ChangeType.DELETED, "", mp.cosmetic, mp));
        }
    }
}
