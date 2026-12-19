// DiffSession.java (Everything the UI needs for one comparison, behind one object)
// compare() on a background thread, then rows(), partnerOfOld/New(), rowOfOld/New(), writeXml()

import java.io.IOException;    // file errors
import java.io.OutputStream;   // XML export target
import java.nio.file.Path;     // file locations
import java.util.List;         // list interface
import java.util.Map;          // map interface

// One finished comparison
public final class DiffSession {
    public final SourceFile oldFile;         // Old version (with language, kinds)
    public final SourceFile newFile;         // New version
    public final LineMapper.Result result;   // The mapping
    public final DiffRows layout;            // Side-by-side rows + indexes
    public final double totalMillis;         // Time for the whole comparison
    private final int[] newToOld;            // New line -> old line (1-based), 0 if none

    // Built by compare()
    private DiffSession(SourceFile o, SourceFile n, LineMapper.Result r, double ms) {
        this.oldFile = o;
        this.newFile = n;
        this.result = r;
        this.layout = DiffRows.build(r);   // Build the rows once
        this.totalMillis = ms;
        this.newToOld = new int[n.size() + 1];
        for (Mapping mp : r.oldMappings) {                                                        // Every mapped old line
            if (mp.newLine > 0 && newToOld[mp.newLine] == 0) newToOld[mp.newLine] = mp.oldLine;   // First old line wins
            for (int extra : mp.alsoNew) newToOld[extra] = mp.oldLine;                            // Split parts point back too
        }
    }

    public static DiffSession compare(Path oldPath, Path newPath,   // Load both files and map them
                                      LineMapper.Config settings, ProgressListener listener) throws IOException {   // Settings + hook
        long t0 = System.nanoTime();
        SourceFile o = SourceFile.load(oldPath);        // Read + analyse old file
        SourceFile n = SourceFile.load(newPath);        // Read + analyse new file
        return compare(o, n, settings, listener, t0);   // Continue with loaded files
    }

    public static DiffSession compare(SourceFile o, SourceFile n,                                // Map two already-loaded files
                                      LineMapper.Config settings, ProgressListener listener) {   // Settings + hook
        return compare(o, n, settings, listener, System.nanoTime());
    }

    private static DiffSession compare(SourceFile o, SourceFile n, LineMapper.Config settings,      // Shared body
                                       ProgressListener listener, long t0) {                        // Hook + start time
        LineMapper mapper = new LineMapper(settings == null ? new LineMapper.Config() : settings)   // Fresh mapper per run
                .withListener(listener);                                                            // Progress + cancel hook
        LineMapper.Result r = mapper.map(o, n);                                                     // Run the five steps
        return new DiffSession(o, n, r, (System.nanoTime() - t0) / 1e6);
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
        int o = newToOld[newLine];
        return o == 0 ? -1 : o;
    }

    // For the status bar
    public Map<ChangeType, Integer> counts() { return result.counts(); }

    // e.g. "Java (extension)" for the toolbar
    public String languageLabel() {
        LanguageDetector.Detection a = oldFile.language, b = newFile.language;
        return a.language == b.language ? a.toString() : a + " -> " + b;   // One label, or both if they differ
    }

    // "Export XML"
    public void writeXml(OutputStream out) throws Exception {
        XmlIO.write(result, out);
    }
}
