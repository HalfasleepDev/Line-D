// SetupView.java (The setup page from concept 3: your name, folder to track, files to track)
// A folder that already has a .line-d history starts with its tracked files ticked

import java.io.IOException;               // file errors
import java.nio.file.Files;               // file helpers
import java.nio.file.Path;                // folder paths
import java.util.HashSet;                 // tracked set
import java.util.LinkedHashMap;           // ordered boxes
import java.util.LinkedHashSet;           // selected set
import java.util.List;                    // scan results
import java.util.Map;                     // path -> box
import java.util.Set;                     // set interface
import javafx.concurrent.Task;            // background scan
import javafx.geometry.Pos;               // alignment
import javafx.scene.control.Button;       // buttons
import javafx.scene.control.CheckBox;     // file ticks
import javafx.scene.control.Label;        // text
import javafx.scene.control.ScrollPane;   // long file lists
import javafx.scene.control.TextField;    // inputs
import javafx.scene.layout.BorderPane;    // page layout
import javafx.scene.layout.HBox;          // rows
import javafx.scene.layout.Priority;      // grow rules
import javafx.scene.layout.StackPane;     // centring
import javafx.scene.layout.VBox;          // columns
import javafx.stage.DirectoryChooser;     // Browse…

// One setup page
final class SetupView {
    final BorderPane root = new BorderPane();                                           // The page
    private final LinedApp app;                                                         // For finish / cancel
    private final TextField nameField = new TextField();                                // Your name
    private final TextField folderField = new TextField();                              // Folder to track
    private final VBox fileList = new VBox();                                           // File rows
    private final Label countLabel = Ui.label("", "muted");                             // "3 files selected"
    private final Label errorLabel = Ui.label("", "error-text");                        // Problems
    private final Button startButton = new Button("Start tracking");                    // Primary action
    private final CheckBox gitignoreBox = new CheckBox("Add .line-d/ to .gitignore");   // Only for git repos
    private final Map<String, CheckBox> boxes = new LinkedHashMap<>();                  // relPath -> its tick box
    private Path folder;                                                                // Folder being set up, or null
    private int scanGeneration;                                                         // Ignore results of older scans

    // Build the page
    SetupView(LinedApp app, Profile profile, Path preset, boolean canGoBack) {
        this.app = app;
        root.setTop(topBar());
        VBox card = new VBox(24);
        card.getStyleClass().add("setup-card");
        card.setMaxWidth(560); card.setMinWidth(560); card.setPrefWidth(560);
        Label pill = Ui.pill(canGoBack ? "Change folder" : "First-time setup", false);
        Label title = Ui.label("Set up Line-d", "setup-title");
        Label desc = Ui.label("Choose a folder and the files to track. Each time a tracked file is saved, "
                + "Line-d records who saved it and which lines changed.", "setup-desc");
        desc.setWrapText(true);   // Wrap inside the card
        VBox head = new VBox(8, pill, title, desc);
        nameField.setText(profile.name);   // The registered name, if any
        nameField.setPromptText("e.g. alex.r");
        nameField.textProperty().addListener((o, a, b) -> updateFooter());
        VBox nameBlock = field("Your name", "Shown next to every version this computer records", nameField);
        folderField.getStyleClass().add("mono");
        folderField.setPromptText("Choose a folder…");
        folderField.setOnAction(e -> loadTyped());                                              // Enter: load the typed path
        folderField.focusedProperty().addListener((o, was, is) -> { if (!is) loadTyped(); });   // Leaving the field: same
        HBox.setHgrow(folderField, Priority.ALWAYS);                                            // Field takes the width
        Button browse = new Button("Browse…");
        browse.getStyleClass().add("tall");   // 40 px high, like the field
        browse.setOnAction(e -> browse());
        HBox folderRow = new HBox(8, folderField, browse);
        VBox folderBlock = field("Folder to track", null, folderRow);
        Button all = new Button("Select all"); all.getStyleClass().add("link");
        all.setOnAction(e -> setAll(true));
        Button none = new Button("Select none"); none.getStyleClass().add("link");
        none.setOnAction(e -> setAll(false));
        fileList.getStyleClass().add("file-list");
        ScrollPane scroll = new ScrollPane(fileList);
        scroll.setFitToWidth(true);   // Rows fill the width
        scroll.setMaxHeight(282);     // About 7 rows, then it scrolls
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox filesBlock = field("Files to track", "A new version is saved each time one of these files changes", scroll);
        HBox links = new HBox(12, all, none);
        links.setAlignment(Pos.CENTER_LEFT);
        filesBlock.getChildren().add(links);
        gitignoreBox.setSelected(true);
        gitignoreBox.getStyleClass().add("small");
        gitignoreBox.setVisible(false); gitignoreBox.setManaged(false);   // Hidden unless it is a git repo
        filesBlock.getChildren().add(gitignoreBox);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().addAll("ghost", "tall");
        cancel.setOnAction(e -> app.cancelSetup());
        startButton.getStyleClass().addAll("primary", "tall");   // The one strong button
        startButton.setGraphic(Ui.icon(Ui.RIGHT, 16, "icon-dark"));
        startButton.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);   // Arrow after the text
        startButton.setGraphicTextGap(8);
        startButton.setDefaultButton(true);
        startButton.setOnAction(e -> start());
        HBox footer = new HBox(8, countLabel, Ui.spacer(), cancel, startButton);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("card-footer");
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false); errorLabel.setManaged(false);
        card.getChildren().addAll(head, nameBlock, folderBlock, filesBlock, errorLabel, footer);
        card.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);   // Never squash the fields
        card.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);   // Nor stretch the card
        StackPane centre = new StackPane(card);
        centre.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);   // Short windows scroll instead
        centre.setAlignment(Pos.CENTER);                                 // Middle of the page
        centre.setStyle("-fx-padding: 32;");
        ScrollPane page = new ScrollPane(centre);   // Small windows can scroll
        page.setFitToWidth(true); page.setFitToHeight(true);
        root.setCenter(page);
        showEmpty("Choose a folder to see its files.");
        if (preset != null && Files.isDirectory(preset)) load(preset);   // Reopen the last folder
        updateFooter();
    }

    // Show a problem under the files
    void showError(String message) {
        errorLabel.setText(message);
        boolean show = message != null && !message.isBlank();
        errorLabel.setVisible(show); errorLabel.setManaged(show);
    }

    // Logo + name, as in the concept
    private HBox topBar() {
        StackPane logo = new StackPane(Ui.label("L", "logo-text", "mono"));
        logo.getStyleClass().add("logo");
        logo.setMinSize(24, 24); logo.setMaxSize(24, 24);
        HBox bar = new HBox(12, logo, Ui.label("Line-d", "brand"));
        bar.getStyleClass().add("top-bar");   // Surface + bottom border
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(48); bar.setPrefHeight(48);
        return bar;
    }

    // Label, help, input
    private static VBox field(String label, String help, javafx.scene.Node input) {
        VBox labels = new VBox(4, Ui.label(label, "field-label"));
        if (help != null) labels.getChildren().add(Ui.label(help, "field-help"));
        return new VBox(8, labels, input);
    }

    // Browse… pressed
    private void browse() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Folder to track");
        Path start = folder != null ? folder : Path.of(System.getProperty("user.home"));
        if (Files.isDirectory(start)) chooser.setInitialDirectory(start.toFile());   // Only if it exists
        java.io.File picked = chooser.showDialog(root.getScene().getWindow());
        if (picked != null) load(picked.toPath());
    }

    // Folder typed into the field
    private void loadTyped() {
        String text = folderField.getText().trim();
        if (text.isEmpty()) return;
        if (text.startsWith("~")) text = System.getProperty("user.home") + text.substring(1);
        Path p = Path.of(text).toAbsolutePath().normalize();
        if (p.equals(folder)) return;
        if (!Files.isDirectory(p)) { showError("That folder does not exist."); return; }
        load(p);
    }

    // Scan a folder in the background
    private void load(Path dir) {
        folder = dir.toAbsolutePath().normalize();
        folderField.setText(Ui.path(folder));
        showError(null);
        showEmpty("Looking for files…");
        boolean git = LinedApp.needsGitignore(folder);   // Git repo without a .line-d entry?
        gitignoreBox.setVisible(git); gitignoreBox.setManaged(git);
        int gen = ++scanGeneration;   // This scan's number
        Path target = folder;
        Task<Object[]> scan = new Task<>() {   // Runs off the UI thread

            // The scan
            @Override protected Object[] call() throws IOException {
                List<FolderScanner.Candidate> files = FolderScanner.scan(target);
                Set<String> tracked = new HashSet<>();
                if (VersionStore.exists(target)) for (TrackedFile f : VersionStore.open(target).activeFiles()) tracked.add(f.relPath());
                return new Object[]{files, tracked};
            }
        };
        scan.setOnSucceeded(e -> { if (gen == scanGeneration) showFiles(scan.getValue()); });
        scan.setOnFailed(e -> { if (gen == scanGeneration) { showEmpty("Could not read this folder."); showError(String.valueOf(scan.getException().getMessage())); } });
        Thread t = new Thread(scan, "line-d-scan");
        t.setDaemon(true);   // Does not block exit
        t.start();
    }

    @SuppressWarnings("unchecked")   // The task returns two typed values

    // Fill the list
    private void showFiles(Object[] result) {
        List<FolderScanner.Candidate> files = (List<FolderScanner.Candidate>) result[0];
        Set<String> tracked = (Set<String>) result[1];
        boxes.clear(); fileList.getChildren().clear();
        if (files.isEmpty()) { showEmpty("No text files found in this folder."); updateFooter(); return; }
        boolean tickAll = tracked.isEmpty() && files.size() <= 10;   // Small new folder: tick everything
        for (int i = 0; i < files.size(); i++) {
            FolderScanner.Candidate c = files.get(i);
            CheckBox box = new CheckBox();
            box.setSelected(tickAll || tracked.contains(c.relPath()));
            box.selectedProperty().addListener((o, a, b) -> updateFooter());
            Label name = Ui.label(c.relPath(), "mono");
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            HBox row = new HBox(12, box, Ui.icon(Ui.FILE, 16), name, Ui.label(Ui.size(c.size()), "muted", "small"));
            row.getStyleClass().add("file-row");   // 40 px, bottom border
            row.setAlignment(Pos.CENTER_LEFT);
            row.setOnMouseClicked(e -> { if (e.getTarget() != box) box.setSelected(!box.isSelected()); });   // Click row = tick
            if (i == files.size() - 1) row.setStyle("-fx-border-width: 0;");   // No line under the last row
            fileList.getChildren().add(row);
            boxes.put(c.relPath(), box);
        }
        if (files.size() >= FolderScanner.MAX_FILES) showError("Only the first " + FolderScanner.MAX_FILES + " files are listed.");
        updateFooter();
    }

    // Message instead of rows
    private void showEmpty(String text) {
        fileList.getChildren().setAll(Ui.label(text, "muted"));
        fileList.getChildren().get(0).setStyle("-fx-padding: 12;");
    }

    // Select all / none
    private void setAll(boolean on) {
        for (CheckBox b : boxes.values()) b.setSelected(on);
    }

    // Ticked paths
    private Set<String> selected() {
        Set<String> out = new LinkedHashSet<>();
        boxes.forEach((rel, box) -> { if (box.isSelected()) out.add(rel); });
        return out;
    }

    // Count and button state
    private void updateFooter() {
        int n = selected().size();
        countLabel.setText(n == 1 ? "1 file selected" : n + " files selected");
        startButton.setDisable(Profile.clean(nameField.getText()).isEmpty() || folder == null || n == 0);
    }

    // Start tracking
    private void start() {
        if (startButton.isDisabled()) return;   // Not ready (Enter key)
        try {
            app.finishSetup(nameField.getText(), folder, selected(), gitignoreBox.isVisible() && gitignoreBox.isSelected());
        } catch (IOException e) {
            showError("Could not start tracking: " + e.getMessage());
        }
    }
}
