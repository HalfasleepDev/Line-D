// FolderTracker.java (Watches the tracked folder and records a version each time a file changes)
// On start: files changed while Line-d was closed are recorded under this computer's name
// On save: waits 500 ms after the last event, records only if the bytes changed

import java.io.Closeable;                               // close() on exit
import java.io.IOException;                             // file errors
import java.nio.file.ClosedWatchServiceException;       // watcher closed while waiting
import java.nio.file.Files;                             // file helpers
import java.nio.file.Path;                              // file locations
import java.nio.file.StandardWatchEventKinds;           // create / modify / delete
import java.nio.file.WatchEvent;                        // one event
import java.nio.file.WatchKey;                          // one watched folder
import java.nio.file.WatchService;                      // the OS watcher
import java.util.HashMap;                               // lookup tables
import java.util.HashSet;                               // missing files
import java.util.Map;                                   // map interface
import java.util.Set;                                   // set interface
import java.util.concurrent.ConcurrentHashMap;          // shared between threads
import java.util.concurrent.Executors;                  // thread pools
import java.util.concurrent.ScheduledExecutorService;   // delayed checks
import java.util.concurrent.ScheduledFuture;            // a pending check
import java.util.concurrent.TimeUnit;                   // delay units

// One per open folder
public final class FolderTracker implements Closeable {
    // What the UI hears about
    public interface Listener {
        void versionAdded(TrackedFile file, Version version);   // a new version was recorded
        void fileStatus(TrackedFile file, boolean missing);     // a file disappeared or came back
        void problem(String message);                           // Something could not be read or written
    }

    public static final long DEBOUNCE_MS = 500;                                          // Wait after the last event
    private final VersionStore store;                                                    // The history
    private final String author;                                                         // Name registered on this computer
    private final Listener listener;                                                     // The UI
    private final ScheduledExecutorService worker;                                       // The one checking thread
    private final Map<String, ScheduledFuture<?>> pending = new ConcurrentHashMap<>();   // relPath -> waiting check
    private final Set<String> missing = ConcurrentHashMap.newKeySet();                   // Tracked files not on disk
    private final Map<WatchKey, Path> keys = new HashMap<>();                            // Watched folder per key
    private WatchService watcher;                                                        // The OS watcher
    private Thread watchThread;                                                          // Waits for events
    private volatile boolean closed;                                                     // Set by close()

    // Constructor
    public FolderTracker(VersionStore store, String author, Listener listener) {
        this.store = store;
        this.author = author;
        this.listener = listener;
        this.worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "line-d-tracker");
            t.setDaemon(true);   // Does not keep the app alive
            return t;
        });
    }

    // Catch up, then watch
    public void start() throws IOException {
        watcher = store.root.getFileSystem().newWatchService();
        worker.execute(() -> { checkAll(true); registerFolders(); });   // Catch-up first, then register
        watchThread = new Thread(this::watchLoop, "line-d-watch");
        watchThread.setDaemon(true);   // Does not keep the app alive
        watchThread.start();
    }

    // Tracking list changed
    public void refresh() {
        worker.execute(() -> { checkAll(false); registerFolders(); });   // v1 for new files, watch their folders
    }

    // For the UI
    public boolean isMissing(TrackedFile f) {
        return missing.contains(f.relPath());   // In the missing set?
    }

    // For the top bar
    public int missingCount() {
        int n = 0;
        for (TrackedFile f : store.activeFiles()) if (missing.contains(f.relPath())) n++;
        return n;
    }

    // Stop everything
    @Override public void close() {
        closed = true;
        worker.shutdownNow();
        try { if (watcher != null) watcher.close(); } catch (IOException e) { }   // Wakes the watch thread
    }

    // Check every tracked file now
    private void checkAll(boolean startup) {
        for (TrackedFile f : store.activeFiles()) check(f.relPath(), startup);
    }

    // Watch each folder holding a tracked file
    private void registerFolders() {
        Set<Path> folders = new HashSet<>();
        for (TrackedFile f : store.activeFiles()) {
            Path parent = store.root.resolve(f.relPath()).getParent();
            if (parent != null) folders.add(parent);
        }
        for (Path folder : folders) {
            boolean known;
            synchronized (keys) { known = keys.containsValue(folder); }
            if (known || !Files.isDirectory(folder)) continue;   // Done already, or gone
            try {
                WatchKey k = folder.register(watcher, StandardWatchEventKinds.ENTRY_CREATE,   // New or renamed-in files
                        StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
                synchronized (keys) { keys.put(k, folder); }
            } catch (IOException | ClosedWatchServiceException e) {
                if (!closed) listener.problem("Cannot watch " + folder + ": " + e.getMessage());
            }
        }
    }

    // Runs on the watch thread
    private void watchLoop() {
        while (!closed) {
            WatchKey key;
            try { key = watcher.take(); }
            catch (InterruptedException | ClosedWatchServiceException e) { return; }
            Path folder;
            synchronized (keys) { folder = keys.get(key); }
            for (WatchEvent<?> ev : key.pollEvents()) {
                if (ev.kind() == StandardWatchEventKinds.OVERFLOW) {
                    for (TrackedFile f : store.activeFiles()) schedule(f.relPath());
                } else if (folder != null) {
                    Path changed = folder.resolve((Path) ev.context());
                    String rel = FolderScanner.relative(store.root, changed);
                    TrackedFile f = store.find(rel);
                    if (f != null && f.active()) schedule(rel);
                }
            }
            if (!key.reset()) { synchronized (keys) { keys.remove(key); } }
        }
    }

    // Check after the file settles
    private void schedule(String relPath) {
        if (closed) return;
        ScheduledFuture<?> old = pending.remove(relPath);
        if (old != null) old.cancel(false);
        try {
            pending.put(relPath, worker.schedule(() -> { pending.remove(relPath); check(relPath, false); },
                    DEBOUNCE_MS, TimeUnit.MILLISECONDS));
        } catch (java.util.concurrent.RejectedExecutionException e) { }
    }

    // Record a version if the file changed
    private void check(String relPath, boolean startup) {
        TrackedFile f = store.find(relPath);
        if (f == null || !f.active() || closed) return;
        Path file = store.root.resolve(relPath);
        try {
            if (!Files.isRegularFile(file)) {   // Deleted, or renamed away
                if (missing.add(relPath)) listener.fileStatus(f, true);
                return;
            }
            if (missing.remove(relPath)) listener.fileStatus(f, false);
            if (Files.size(file) > TextFiles.MAX_BYTES) {   // Too big to keep copies of
                listener.problem(relPath + " is larger than 5 MB and was not recorded.");
                return;
            }
            byte[] bytes = Files.readAllBytes(file);
            Version latest = store.latest(f);
            if (latest != null && latest.sha256().equals(TextFiles.sha256(bytes))) return;
            long now = System.currentTimeMillis();   // Time of this save
            long time = now;
            String note = "";
            if (latest == null) note = Version.NOTE_FIRST;
            else if (startup) {   // Changed while Line-d was closed
                note = Version.NOTE_CLOSED;
                long modified = Files.getLastModifiedTime(file).toMillis();         // When it was really saved
                if (modified > latest.time() && modified <= now) time = modified;   // Use it when it makes sense
            }
            ChangeSummary summary = compare(f, latest, bytes);   // +/- against the latest version
            Version v = store.add(f, bytes, time, author, summary, note);
            listener.versionAdded(f, v);
        } catch (IOException e) {   // Read or write failed
            listener.problem("Could not record " + relPath + ": " + e.getMessage());
        } catch (RuntimeException e) {                                     // a bug in the comparison
            listener.problem("Could not compare " + relPath + ": " + e);   // Tell the UI instead of dying
        }
    }

    // Diff with the latest
    private ChangeSummary compare(TrackedFile f, Version latest, byte[] bytes) throws IOException {
        SourceFile now = new SourceFile(f.relPath(), TextFiles.lines(bytes));
        SourceFile before = new SourceFile(f.relPath(), latest == null ? java.util.List.of()   // v1 compares with an empty file
                : TextFiles.lines(store.content(f, latest.number())));                         // Otherwise the latest copy
        return ChangeSummary.of(DiffSession.compare(before, now, null, ProgressListener.NONE).rows());
    }
}
