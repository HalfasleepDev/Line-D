// TrackerTest.java (Checks profile, history and folder watching without the UI)
// Usage: java -cp out TrackerTest   (uses temporary folders, exits 1 on any failure)
// AI assistance with test data
import java.nio.charset.StandardCharsets;           // UTF-8 writes
import java.nio.file.Files;                         // file helpers
import java.nio.file.Path;                          // file locations
import java.nio.file.StandardCopyOption;            // atomic rename save
import java.util.List;                              // list interface
import java.util.concurrent.CopyOnWriteArrayList;   // shared event log

// Developer tool
public final class TrackerTest {
    private static int failures = 0;   // Failed checks

    // Run every check
    public static void main(String[] args) throws Exception {
        Path home = Files.createTempDirectory("lined-home");
        System.setProperty("lined.home", home.toString());
        Path root = Files.createTempDirectory("lined-folder");
        Files.writeString(root.resolve("Hello.java"), "class Hello {\n  int a = 1;\n}\n", StandardCharsets.UTF_8);
        Files.createDirectories(root.resolve("src"));
        Files.writeString(root.resolve("src/Util.java"), "class Util {\n}\n", StandardCharsets.UTF_8);   // Tracked file in it
        Files.write(root.resolve("logo.png"), new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 1});
        Files.createDirectories(root.resolve("target"));
        Files.writeString(root.resolve("target/Gen.java"), "x\n", StandardCharsets.UTF_8);
        // Profile
        Profile p = new Profile(); p.name = "alex.r"; p.lastFolder = root.toString(); p.save();
        Profile p2 = Profile.load();
        check("profile round trip", p2.name.equals("alex.r") && p2.lastFolder.equals(root.toString()));
        check("initials alex.r -> AR", p2.initials().equals("AR"));
        check("initials Gregory -> GR", Profile.initialsOf("Gregory").equals("GR"));
        // Scanner
        List<FolderScanner.Candidate> cands = FolderScanner.scan(root);
        List<String> names = cands.stream().map(FolderScanner.Candidate::relPath).toList();
        check("scanner lists text files only: " + names, names.equals(List.of("Hello.java", "src/Util.java")));   // No png, no target
        // First run
        VersionStore store = VersionStore.open(root);
        store.track("Hello.java"); store.track("src/Util.java");
        List<String> log = new CopyOnWriteArrayList<>();
        FolderTracker t = new FolderTracker(store, p2.name, listener(log));
        t.start();
        waitFor(() -> store.versions(store.find("Hello.java")).size() == 1 && store.versions(store.find("src/Util.java")).size() == 1, 5000);
        Version v1 = store.latest(store.find("Hello.java"));
        check("v1 recorded with note and author", v1 != null && v1.number() == 1 && v1.note().equals(Version.NOTE_FIRST) && v1.author().equals("alex.r"));
        check("v1 counts +3 -0", v1 != null && v1.added() == 3 && v1.removed() == 0);
        Thread.sleep(300);   // Let the watcher register
        Files.writeString(root.resolve("Hello.java"), "class Hello {\n  int a = 2;\n  int b = 3;\n}\n", StandardCharsets.UTF_8);
        waitFor(() -> store.versions(store.find("Hello.java")).size() == 2, 8000);
        Version v2 = store.latest(store.find("Hello.java"));
        check("save recorded as v2 (+2 -1): " + v2, v2 != null && v2.number() == 2 && v2.added() == 2 && v2.removed() == 1 && v2.note().isEmpty());
        check("changed lines 2,3: " + (v2 == null ? null : v2.changedLines()), v2 != null && v2.changedLines().equals(List.of(2, 3)));
        Files.writeString(root.resolve("Hello.java"), "class Hello {\n  int a = 2;\n  int b = 3;\n}\n", StandardCharsets.UTF_8);
        Thread.sleep(1500);   // Wait past the debounce
        check("unchanged save adds no version", store.versions(store.find("Hello.java")).size() == 2);
        Path tmp = root.resolve("Hello.java.tmp");   // Editor-style save: temp file + rename
        Files.writeString(tmp, "class Hello {\n  int a = 2;\n  int b = 4;\n}\n", StandardCharsets.UTF_8);
        Files.move(tmp, root.resolve("Hello.java"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        waitFor(() -> store.versions(store.find("Hello.java")).size() == 3, 8000);
        check("rename-style save recorded as v3", store.versions(store.find("Hello.java")).size() == 3);
        for (int i = 0; i < 5; i++) { Files.writeString(root.resolve("src/Util.java"), "class Util {\n  // " + i + "\n}\n", StandardCharsets.UTF_8); Thread.sleep(50); }
        waitFor(() -> store.versions(store.find("src/Util.java")).size() >= 2, 8000);
        Thread.sleep(1000);   // Any extra versions would show up now
        check("burst of 5 saves -> 1 version", store.versions(store.find("src/Util.java")).size() == 2);
        Files.delete(root.resolve("src/Util.java"));   // Delete a tracked file
        waitFor(() -> t.isMissing(store.find("src/Util.java")), 8000);
        check("deleted file reported missing", t.isMissing(store.find("src/Util.java")) && log.contains("missing src/Util.java"));
        t.close();
        // Changes while closed
        Files.writeString(root.resolve("Hello.java"), "class Hello {\n  int a = 9;\n}\n", StandardCharsets.UTF_8);
        long savedAt = store.latest(store.find("Hello.java")).time() + 1000;   // Saved 1 s after v3, while closed
        Files.setLastModifiedTime(root.resolve("Hello.java"), java.nio.file.attribute.FileTime.fromMillis(savedAt));   // As the editor left it
        Thread.sleep(2500);
        VersionStore store2 = VersionStore.open(root);
        check("history reloads from disk", store2.versions(store2.find("Hello.java")).size() == 3);
        FolderTracker t2 = new FolderTracker(store2, Profile.load().name, listener(log));
        t2.start();
        waitFor(() -> store2.versions(store2.find("Hello.java")).size() == 4, 5000);
        Version v4 = store2.latest(store2.find("Hello.java"));
        check("closed change recorded under registered name", v4 != null && v4.note().equals(Version.NOTE_CLOSED) && v4.author().equals("alex.r"));
        check("closed change uses file time", v4 != null && Math.abs(v4.time() - savedAt) < 1000 && System.currentTimeMillis() - v4.time() > 1000);   // Modification time, not now
        check("stored copy matches file", v4 != null && new String(store2.content(store2.find("Hello.java"), 4), StandardCharsets.UTF_8).contains("a = 9"));
        // Untrack / retrack
        store2.untrack(store2.find("Hello.java"));
        check("untrack keeps history", !store2.find("Hello.java").active() && store2.versions(store2.find("Hello.java")).size() == 4);
        store2.track("Hello.java");
        check("retrack reuses id", store2.find("Hello.java").active() && store2.find("Hello.java").id().equals("f1"));
        t2.close();
        check("CRLF detected", TextFiles.lineEnding("a\r\nb\r\n".getBytes()).equals("CRLF"));
        check("lines() like readAllLines", TextFiles.lines("a\nb\n".getBytes()).equals(List.of("a", "b")) && TextFiles.lines("a\r\n\r\nb".getBytes()).equals(List.of("a", "", "b")));
        System.out.println(failures == 0 ? "All tracker checks passed." : failures + " check(s) failed.");
        System.exit(failures == 0 ? 0 : 1);   // Exit code for scripts
    }

    // Records events as text
    private static FolderTracker.Listener listener(List<String> log) {
        return new FolderTracker.Listener() {
            // New version
            public void versionAdded(TrackedFile f, Version v) { log.add("version " + f.relPath() + " " + v.label()); }

            // Missing / back
            public void fileStatus(TrackedFile f, boolean m) { log.add((m ? "missing " : "back ") + f.relPath()); }

            // Problems
            public void problem(String msg) { log.add("problem " + msg); System.out.println("  problem: " + msg); }
        };
    }

    // Poll until true
    private static void waitFor(java.util.function.BooleanSupplier ok, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (!ok.getAsBoolean() && System.currentTimeMillis() < end) Thread.sleep(50);
    }

    // One check
    private static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (!ok) failures++;
    }
}
