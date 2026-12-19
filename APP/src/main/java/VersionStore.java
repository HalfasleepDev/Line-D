// VersionStore.java (The history kept inside the tracked folder, in .line-d/)
// tracked.tsv lists the files; files/<id>/versions.tsv + v<n>.txt hold each full version

import java.io.IOException;                 // file errors
import java.nio.charset.StandardCharsets;   // UTF-8 text files
import java.nio.file.Files;                 // file helpers
import java.nio.file.Path;                  // file locations
import java.nio.file.StandardCopyOption;    // atomic replace
import java.nio.file.StandardOpenOption;    // append mode
import java.util.ArrayList;                 // growable lists
import java.util.Collections;               // read-only lists
import java.util.HashMap;                   // id -> versions
import java.util.List;                      // list interface
import java.util.Map;                       // map interface

// One tracked folder's history
public final class VersionStore {
    public static final String DIR = ".line-d";                            // Hidden folder name
    public final Path root;                                                // The tracked folder
    private final Path dir;                                                // root/.line-d
    private final List<TrackedFile> files = new ArrayList<>();             // tracked.tsv, in order
    private final Map<String, List<Version>> versions = new HashMap<>();   // Loaded histories

    // Use open()
    private VersionStore(Path root) {
        this.root = root.toAbsolutePath().normalize();
        this.dir = this.root.resolve(DIR);
    }

    // Already tracked before?
    public static boolean exists(Path root) {
        return Files.isRegularFile(root.resolve(DIR).resolve("tracked.tsv"));
    }

    // Open, creating it if needed
    public static VersionStore open(Path root) throws IOException {
        VersionStore s = new VersionStore(root);
        Files.createDirectories(s.dir.resolve("files"));
        Path readme = s.dir.resolve("README.txt");   // Explanation for curious users
        if (!Files.exists(readme)) Files.writeString(readme,
                "This folder holds the version history recorded by Line-d.\n"
                + "Deleting it deletes the history. Add .line-d/ to .gitignore if this folder is a git repository.\n",
                StandardCharsets.UTF_8);
        Path tracked = s.dir.resolve("tracked.tsv");
        if (Files.exists(tracked)) {
            for (String line : Files.readAllLines(tracked, StandardCharsets.UTF_8)) {
                String[] f = line.split("\t", 3);
                if (f.length == 3) s.files.add(new TrackedFile(f[0], f[2], f[1].equals("1")));
            }
        } else {
            s.saveTracked();   // Write an empty list
        }
        return s;
    }

    // Every file ever tracked
    public synchronized List<TrackedFile> files() {
        return Collections.unmodifiableList(new ArrayList<>(files));
    }

    // Files tracked right now
    public synchronized List<TrackedFile> activeFiles() {
        List<TrackedFile> out = new ArrayList<>();
        for (TrackedFile f : files) if (f.active()) out.add(f);
        return out;
    }

    // Entry for a path, or null
    public synchronized TrackedFile find(String relPath) {
        for (TrackedFile f : files) if (f.relPath().equals(relPath)) return f;
        return null;
    }

    // Entry for an id, or null
    public synchronized TrackedFile byId(String id) {
        for (TrackedFile f : files) if (f.id().equals(id)) return f;
        return null;
    }

    // Start (or restart) tracking
    public synchronized TrackedFile track(String relPath) throws IOException {
        TrackedFile old = find(relPath);
        if (old != null && old.active()) return old;
        TrackedFile f = old != null ? new TrackedFile(old.id(), relPath, true)
                                    : new TrackedFile(nextId(), relPath, true);
        if (old != null) files.set(files.indexOf(old), f); else files.add(f);
        Files.createDirectories(fileDir(f));
        saveTracked();
        return f;
    }

    // Stop tracking, keep history
    public synchronized void untrack(TrackedFile f) throws IOException {
        TrackedFile cur = byId(f.id());
        if (cur == null || !cur.active()) return;
        files.set(files.indexOf(cur), new TrackedFile(cur.id(), cur.relPath(), false));
        saveTracked();
    }

    // History, oldest first
    public synchronized List<Version> versions(TrackedFile f) {
        return Collections.unmodifiableList(new ArrayList<>(load(f)));
    }

    // Newest version, or null
    public synchronized Version latest(TrackedFile f) {
        List<Version> list = load(f);
        return list.isEmpty() ? null : list.get(list.size() - 1);
    }

    // Bytes of one version
    public byte[] content(TrackedFile f, int number) throws IOException {
        return Files.readAllBytes(fileDir(f).resolve("v" + number + ".txt"));
    }

    // Record a new version. The caller (the tracker thread) has already compared it with the
    // Latest version, so this only writes: first the copy, then its line in versions.tsv.
    public synchronized Version add(TrackedFile f, byte[] bytes, long time, String author,
                                    ChangeSummary summary, String note) throws IOException {   // Write one version
        List<Version> list = load(f);
        int number = list.size() + 1;
        Version v = new Version(number, time, Profile.clean(author), summary.added, summary.removed,
                TextFiles.sha256(bytes), TextFiles.lineEnding(bytes), summary.changedNewLines, Profile.clean(note));
        Files.createDirectories(fileDir(f));   // Make sure the folder exists
        Files.write(fileDir(f).resolve("v" + number + ".txt"), bytes);
        Files.writeString(fileDir(f).resolve("versions.tsv"), format(v) + "\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        list.add(v);
        return v;
    }

    // Cached history (caller holds the lock)
    private List<Version> load(TrackedFile f) {
        return versions.computeIfAbsent(f.id(), id -> readVersions(f));
    }

    // Parse versions.tsv
    private List<Version> readVersions(TrackedFile f) {
        List<Version> out = new ArrayList<>();
        Path p = fileDir(f).resolve("versions.tsv");
        if (!Files.exists(p)) return out;
        try {
            for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                String[] c = line.split("\t", -1);
                if (c.length < 9) continue;
                List<Integer> changed = new ArrayList<>();
                for (String n : c[7].split(",")) if (!n.isBlank()) changed.add(Integer.parseInt(n.trim()));
                out.add(new Version(Integer.parseInt(c[0]), Long.parseLong(c[1]), c[2],
                        Integer.parseInt(c[3]), Integer.parseInt(c[4]), c[5], c[6], changed, c[8]));
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("Line-d: could not read " + p + ": " + e.getMessage());   // Report, keep what was read
        }
        return out;
    }

    // One versions.tsv line
    private static String format(Version v) {
        StringBuilder lines = new StringBuilder();   // "5,7,10"
        for (int n : v.changedLines()) { if (lines.length() > 0) lines.append(','); lines.append(n); }
        return v.number() + "\t" + v.time() + "\t" + v.author() + "\t" + v.added() + "\t" + v.removed()
                + "\t" + v.sha256() + "\t" + v.lineEnding() + "\t" + lines + "\t" + v.note();
    }

    // .line-d/files/<id>
    private Path fileDir(TrackedFile f) {
        return dir.resolve("files").resolve(f.id());
    }

    // "f1", "f2", ... never reused
    private String nextId() {
        int max = 0;   // Highest number so far
        for (TrackedFile f : files) {
            try { max = Math.max(max, Integer.parseInt(f.id().substring(1))); } catch (NumberFormatException e) { }
        }
        return "f" + (max + 1);
    }

    // Rewrite tracked.tsv safely
    private void saveTracked() throws IOException {
        StringBuilder sb = new StringBuilder();
        for (TrackedFile f : files) sb.append(f.id()).append('\t').append(f.active() ? "1" : "0").append('\t').append(f.relPath()).append('\n');
        Path tmp = dir.resolve("tracked.tsv.tmp");
        Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, dir.resolve("tracked.tsv"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, dir.resolve("tracked.tsv"), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
