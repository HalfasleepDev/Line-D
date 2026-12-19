// LinedApp.java (The Line-d window: setup page on first launch, then the diff screen)
// Run: mvn javafx:run

import java.io.IOException;                 // file errors
import java.nio.charset.StandardCharsets;   // .gitignore text
import java.nio.file.Files;                 // file helpers
import java.nio.file.Path;                  // folder paths
import java.nio.file.StandardOpenOption;    // append to .gitignore
import java.util.Set;                       // selected files
import javafx.application.Application;      // JavaFX entry point
import javafx.application.Platform;         // UI thread, exit
import javafx.scene.Scene;                  // window content
import javafx.scene.layout.Pane;            // placeholder root
import javafx.stage.Stage;                  // the window

// The application
public final class LinedApp extends Application {
    private Stage stage;             // Main window
    private Scene scene;             // Its content
    private Profile profile;         // This computer's name
    private FolderTracker tracker;   // Watcher for the open folder
    private MainView main;           // Diff screen, or null before setup

    // Command-line entry
    public static void main(String[] args) {
        launch(args);
    }

    // JavaFX is ready (Ignore errors, still works)
    @Override public void start(Stage stage) {
        this.stage = stage;
        profile = Profile.load();
        scene = new Scene(new Pane(), 1280, 820);
        Ui.init(scene);
        stage.setTitle("Line-d");
        stage.setMinWidth(960); stage.setMinHeight(600);
        stage.setScene(scene);
        Path last = profile.lastFolder.isBlank() ? null : Path.of(profile.lastFolder);
        if (profile.hasName() && last != null && VersionStore.exists(last)) openFolder(last);
        else showSetup(last, null);   // First launch, or folder gone
        stage.show();
        Snapshot.maybe(scene);   // Screenshot mode for docs/tests
    }

    // Show the setup page
    void showSetup(Path folder, String error) {
        SetupView setup = new SetupView(this, profile, folder, main != null);
        scene.setRoot(setup.root);
        if (error != null) setup.showError(error);   // Explain why we are here
    }

    // Cancel on the setup page
    void cancelSetup() {
        if (main != null) scene.setRoot(main.root);   // Back to the open folder
        else Platform.exit();
    }

    // "Start tracking": save the name, write the tracked list, open the diff screen.
    // Apply setup
    void finishSetup(String name, Path folder, Set<String> selected, boolean addToGitignore) throws IOException {
        profile.name = Profile.clean(name);   // One name for this computer
        profile.lastFolder = folder.toAbsolutePath().normalize().toString();
        profile.save();
        VersionStore s = VersionStore.open(folder);   // Create or open .line-d
        for (TrackedFile f : s.activeFiles()) if (!selected.contains(f.relPath())) s.untrack(f);
        for (String rel : selected) s.track(rel);   // Ticked: start (v1 is recorded on open)
        if (addToGitignore) addGitignore(folder);   // Keep the history out of git
        openFolder(folder);                         // Go to the diff screen
    }

    // Show the diff screen for a folder
    void openFolder(Path folder) {
        closeTracker();   // Stop watching the old folder
        try {
            VersionStore store = VersionStore.open(folder);
            main = new MainView(this, store, profile);
            tracker = new FolderTracker(store, profile.name, main.listener());   // watcher -> screen
            main.attach(tracker);                                                // The screen asks it about missing files
            scene.setRoot(main.root);
            tracker.start();                                 // Catch up, then watch
            stage.setTitle("Line-d | " + Ui.path(folder));   // Folder in the title
        } catch (IOException e) {
            main = null;
            showSetup(folder, "Could not open this folder: " + e.getMessage());   // Let the user pick again
        }
    }

    // Stop watching
    private void closeTracker() {
        if (tracker != null) tracker.close();
        tracker = null;
        if (main != null) main.dispose();   // Stop the diff worker
    }

    // a git repo that does not ignore .line-d yet?
    static boolean needsGitignore(Path folder) {
        if (!Files.isDirectory(folder.resolve(".git"))) return false;   // Not a git repository
        Path gi = folder.resolve(".gitignore");
        try {
            return !Files.exists(gi) || Files.readAllLines(gi, StandardCharsets.UTF_8).stream()
                    .map(String::trim).noneMatch(l -> l.equals(".line-d") || l.equals(".line-d/") || l.equals("/.line-d/"));
        } catch (IOException e) {
            return false;
        }
    }

    // Append ".line-d/"
    private static void addGitignore(Path folder) throws IOException {
        if (!needsGitignore(folder)) return;
        Path gi = folder.resolve(".gitignore");
        String prefix = "";   // Newline before our line if needed
        if (Files.exists(gi)) { String s = Files.readString(gi, StandardCharsets.UTF_8); if (!s.isEmpty() && !s.endsWith("\n")) prefix = "\n"; }   // File without final newline
        Files.writeString(gi, prefix + "# Line-d version history\n.line-d/\n", StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    // Window closed
    @Override public void stop() {
        closeTracker();
    }
}
