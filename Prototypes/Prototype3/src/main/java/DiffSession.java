import java.io.IOException;    // file errors
import java.io.OutputStream;   // XML export target
import java.nio.file.Path;     // file locations
import java.util.List;         // list interface
import java.util.Map;          // map interface

/**
 * Everything a front end needs for one comparison, behind one object.
 *
 * Prototype 2's Main did loading, timing, mapping and printing in one method. A UI needs
 * those as separate, reusable calls, so this facade is the API the JavaFX screen will use:
 *   DiffSession s = DiffSession.compare(oldPath, newPath, settings, listener);   // background thread
 *   s.rows()            -> rows for the two synchronised panes
 *   s.partnerOfOld(i)   -> line to highlight when the user clicks old line i
 *   s.rowOfNew(j)       -> row to scroll to
 *   s.writeXml(out)     -> "Export XML" menu item
 * A session is read-only after compare(), so the UI thread can read it safely once the
 * background Task has finished. LineMapper itself is NOT thread-safe: use one per run.
 */
public final class DiffSession {
    public final SourceFile oldFile;         // Old version (with language, kinds)
    public final SourceFile newFile;         // New version
    public final LineMapper.Result result;   // The mapping
    public final DiffRows layout;            // Side-by-side rows + indexes
    public final double totalMillis;         // Time for the whole comparison
    private final int[] newToOld;            // New line -> old line (1-based), 0 if none

    // Built by compare()
    private DiffSession(SourceFile o, SourceFile n, LineMapper.Result r, double ms) {
        this.oldFile = o;                        // Store old file
        this.newFile = n;                        // Store new file
        this.result = r;                         // Store mapping
        this.layout = DiffRows.build(r);         // Build the rows once
        this.totalMillis = ms;                   // Store timing
        this.newToOld = new int[n.size() + 1];   // Reverse index

        // Every mapped old line
        for (Mapping mp : r.oldMappings) {
            if (mp.newLine > 0 && newToOld[mp.newLine] == 0) newToOld[mp.newLine] = mp.oldLine;   // First old line wins
            for (int extra : mp.alsoNew) newToOld[extra] = mp.oldLine;                            // Split parts point back too
        }
    }

    // Load both files and map them
    public static DiffSession compare(Path oldPath, Path newPath,
                                      LineMapper.Config settings, ProgressListener listener) throws IOException {
        long t0 = System.nanoTime();                    // Start timer
        SourceFile o = SourceFile.load(oldPath);        // Read + analyse old file
        SourceFile n = SourceFile.load(newPath);        // Read + analyse new file
        return compare(o, n, settings, listener, t0);   // Continue with loaded files
    }

    // Map two already-loaded files
    public static DiffSession compare(SourceFile o, SourceFile n,
                                      LineMapper.Config settings, ProgressListener listener) {
        return compare(o, n, settings, listener, System.nanoTime());   // Timer starts now
    }

    // Shared body
    private static DiffSession compare(SourceFile o, SourceFile n, LineMapper.Config settings,
                                       ProgressListener listener, long t0) {   // Hook + start time
        LineMapper mapper = new LineMapper(settings == null ? new LineMapper.Config() : settings)   // Fresh mapper per run
                .withListener(listener);   // Progress + cancel hook
        LineMapper.Result r = mapper.map(o, n);                            // Run the five steps
        return new DiffSession(o, n, r, (System.nanoTime() - t0) / 1e6);   // Package it
    }

    // Rows for the view
    public List<DiffRow> rows() { return layout.rows; }

    // Row showing an old line
    public int rowOfOld(int oldLine) { return layout.rowOfOld(oldLine); }

    // Row showing a new line
    public int rowOfNew(int newLine) { return layout.rowOfNew(newLine); }

    // New line for an old line, or -1
    public int partnerOfOld(int oldLine) {
        return result.oldMappings.get(oldLine - 1).newLine;   // Straight from the mapping
    }

    // Old line for a new line, or -1
    public int partnerOfNew(int newLine) {
        int o = newToOld[newLine];   // Reverse index
        return o == 0 ? -1 : o;      // 0 means added
    }

    // For the status bar
    public Map<ChangeType, Integer> counts() { return result.counts(); }

    // e.g. "Java (extension)" for the toolbar
    public String languageLabel() {
        LanguageDetector.Detection a = oldFile.language, b = newFile.language;   // Both detections
        return a.language == b.language ? a.toString() : a + " -> " + b;         // One label, or both if they differ
    }

    // "Export XML"
    public void writeXml(OutputStream out) throws Exception {
        XmlIO.write(result, out);   // Reuse the writer
    }
}
