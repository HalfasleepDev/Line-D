// MainView.java (The diff screen from concept 3: top bar, History/Files sidebar, tabs, panes, status bar)
// Click a line to highlight its partner; Export XML saves the mapping; comment-only changes can be hidden
// AI assisted
import java.io.IOException;                     // file errors
import java.util.ArrayList;                     // growable lists
import java.util.Collections;                   // reversing
import java.util.HashMap;                       // per-file choices
import java.util.HashSet;                       // unseen files
import java.util.List;                          // list interface
import java.util.Map;                           // map interface
import java.util.Set;                           // set interface
import java.util.concurrent.ExecutorService;    // diff worker
import java.util.concurrent.Executors;          // thread pools
import javafx.animation.PauseTransition;        // hide messages later
import javafx.application.Platform;             // UI thread
import javafx.collections.FXCollections;        // observable lists
import javafx.geometry.Orientation;             // scroll bar direction
import javafx.geometry.Pos;                     // alignment
import javafx.scene.Node;                       // any node
import javafx.scene.control.Alert;              // analysis results
import javafx.scene.control.Button;             // buttons
import javafx.scene.control.CheckBox;           // Files tab ticks
import javafx.scene.control.ComboBox;           // version picker
import javafx.scene.control.Label;              // text
import javafx.scene.control.ListCell;           // list rows
import javafx.scene.control.ListView;           // lists
import javafx.scene.control.ScrollBar;          // aligning the header
import javafx.scene.control.ScrollPane;         // Files tab
import javafx.scene.control.ToggleButton;       // History / Files
import javafx.scene.control.ToggleGroup;        // one segment at a time
import javafx.scene.control.Tooltip;            // full paths
import javafx.scene.control.skin.VirtualFlow;   // which rows are on screen
import javafx.scene.input.KeyCode;              // Esc
import javafx.scene.input.KeyEvent;             // key presses
import javafx.scene.input.MouseButton;          // left clicks
import javafx.stage.FileChooser;                // Export XML…
import javafx.scene.layout.BorderPane;          // page layout
import javafx.scene.layout.HBox;                // rows
import javafx.scene.layout.Priority;            // grow rules
import javafx.scene.layout.Region;              // dividers
import javafx.scene.layout.StackPane;           // layering
import javafx.scene.layout.VBox;                // columns
import javafx.scene.shape.Circle;               // unseen dot
import javafx.util.Duration;                    // delays

// One open folder
final class MainView {
    final BorderPane root = new BorderPane();   // The screen
    private final LinedApp app;                 // For Change folder
    private final VersionStore store;           // The history
    private final Profile profile;              // This computer's name
    private FolderTracker tracker;              // Watcher (set by attach)

    // Top bar
    private final Label statusValue = Ui.label("Starting…", "medium", "small");   // "Watching 3 files"
    private final Label noticeLabel = Ui.label("", "small");                      // Last problem or confirmation, briefly

    // Sidebar
    private final ToggleButton historyButton = new ToggleButton("History");   // Segment 1
    private final ToggleButton filesButton = new ToggleButton("Files");       // Segment 2
    private final StackPane sideContent = new StackPane();                    // History or Files
    private final Label historyTitle = Ui.label("", "side-title");            // File name
    private final Label historyCount = Ui.label("", "muted", "small");        // "5 versions"
    private final ListView<Version> versionList = new ListView<>();           // The versions
    private final VBox filesPane = new VBox(12);                              // Files tab content
    private final VBox filesRows = new VBox();                                // Its rows

    // Editor
    private final HBox tabs = new HBox();                                                       // Open files
    private final Label plusLabel = Ui.label("", "added-text", "mono", "small", "medium");      // "+4"
    private final Label minusLabel = Ui.label("", "removed-text", "mono", "small", "medium");   // "-3"
    private final Label changesLabel = Ui.label("", "muted", "small");                          // "4 changes"
    private final Label positionLabel = Ui.label("", "muted", "small");                         // "1 of 4"
    private final HBox summaryBox = new HBox(8);                                                // The three above
    private final Button previousButton = new Button("Previous");                               // Previous change
    private final Button nextButton = new Button("Next");                                       // Next change
    private final ComboBox<Version> picker = new ComboBox<>();                                  // Older version
    private final HBox latestBox = new HBox(12);                                                // Latest version + pill
    private final HBox compareHeader = new HBox();                                              // The header row
    private final ListView<DiffRow> diffList = new ListView<>();                                // Both panes
    private final StackPane editorBody = new StackPane();                                       // Panes or a message
    private final Label emptyMessage = Ui.label("", "empty-state");                             // Shown instead of panes
    private final Button exportButton = new Button("Export XML…");                              // Save the line mapping
    private final Button bugOriginButton = new Button("Bug analyser");                          // Trace possible bug-fix sources
    private final CheckBox hideCosmeticBox = new CheckBox("Hide comment-only changes");         // View option

    // Status bar
    private final HBox lastSavedBox = new HBox(8);   // Left side
    private final HBox fileInfoBox = new HBox(8);    // Right side

    // State
    private final List<TrackedFile> openTabs = new ArrayList<>();                              // Tabs in order
    private final Set<String> unseen = new HashSet<>();                                        // File ids with new versions not seen
    private final Map<String, Integer> chosenOlder = new HashMap<>();                          // File id -> chosen version (absent = the one before latest)
    private TrackedFile active;                                                                // File shown in the panes
    private DiffSession session;                                                               // Current comparison
    private ChangeSummary summary;                                                             // Its numbers
    private List<List<SyntaxHighlighter.Span>> oldSyntax = List.of(), newSyntax = List.of();   // Colours per line of each side
    private int currentBlock = -1;                                                             // Change shown by Previous/Next
    private List<DiffRow> allRows = List.of();                                                 // Every row of the comparison (before hiding)
    private Version shownOlder, shownLatest;                                                   // Versions in the panes (older may be null)
    private final Set<Integer> pickedOld = new HashSet<>();                                    // Highlighted old lines (clicked line + partners)
    private final Set<Integer> pickedNew = new HashSet<>();                                    // Highlighted new lines
    private boolean pickedFromOld;                                                             // Which pane was clicked
    private int pickedLine;                                                                    // Which line was clicked, 0 = none
    private Mapping pickedMapping;                                                             // Its mapping, or null for an added line
    private int generation;                                                                    // Newest comparison request
    private boolean updating;                                                                  // True while lists are refilled by code
    private final ExecutorService diffWorker = Executors.newSingleThreadExecutor(r -> {        // One comparison at a time
        Thread t = new Thread(r, "line-d-diff"); t.setDaemon(true); return t; });

    // Build the screen
    MainView(LinedApp app, VersionStore store, Profile profile) {
        this.app = app;
        this.store = store;
        this.profile = profile;
        root.setTop(topBar());
        HBox body = new HBox(sidebar(), editor());
        HBox.setHgrow(body.getChildren().get(1), Priority.ALWAYS);   // Editor takes the rest
        root.setCenter(body);
        root.setBottom(statusBar());
        openTabs.addAll(store.activeFiles());   // Every tracked file gets a tab
        if (!openTabs.isEmpty()) active = openTabs.get(0);   // First one is shown
        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> { if (e.getCode() == KeyCode.ESCAPE && pickedLine > 0) { clearPick(); e.consume(); } });   // Esc clears a pick
        refreshAll();
    }

    // The watcher for this folder
    void attach(FolderTracker tracker) {
        this.tracker = tracker;
    }

    // Folder closed
    void dispose() {
        diffWorker.shutdownNow();
    }

    // Tracker events, moved to the UI thread
    FolderTracker.Listener listener() {
        return new FolderTracker.Listener() {
            // New version
            public void versionAdded(TrackedFile f, Version v) { Platform.runLater(() -> onVersion(f, v)); }

            // Missing / back
            public void fileStatus(TrackedFile f, boolean missing) { Platform.runLater(() -> onStatus(f)); }

            // Problem
            public void problem(String message) { Platform.runLater(() -> onProblem(message)); }
        };
    }

    // Building the screen

    // Logo, folder, status, avatar
    private HBox topBar() {
        StackPane logo = new StackPane(Ui.label("L", "logo-text", "mono"));
        logo.getStyleClass().add("logo");
        logo.setMinSize(24, 24); logo.setMaxSize(24, 24);
        HBox folder = new HBox(8, Ui.icon(Ui.FOLDER, 16), Ui.label(Ui.path(store.root), "mono", "small", "muted"));
        folder.setAlignment(Pos.CENTER_LEFT);
        folder.getStyleClass().add("folder-link");
        folder.setOnMouseClicked(e -> app.showSetup(store.root, null));                 // Change folder or files
        Tooltip.install(folder, new Tooltip("Change folder or files…"));                // Say what a click does
        HBox status = new HBox(8, Ui.label("Status", "muted", "small"), statusValue);   // "Status  Watching 3 files"
        status.setAlignment(Pos.CENTER_LEFT);
        StackPane me = Ui.avatar(profile.name, 24);                         // This computer's initials
        Tooltip.install(me, new Tooltip("Recording as " + profile.name));   // Whose name is used
        HBox bar = new HBox(12, logo, Ui.label("Line-d", "brand"), Ui.divider(16), folder, Ui.spacer(), noticeLabel, status, me);
        bar.getStyleClass().add("top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(48); bar.setPrefHeight(48);
        HBox.setMargin(me, new javafx.geometry.Insets(0, 0, 0, 4));   // 16 px from the status text
        return bar;
    }

    // History / Files
    private VBox sidebar() {
        ToggleGroup group = new ToggleGroup();   // One at a time
        for (ToggleButton b : List.of(historyButton, filesButton)) {
            b.setToggleGroup(group); b.getStyleClass().setAll("segment");
            b.setMaxWidth(Double.MAX_VALUE); HBox.setHgrow(b, Priority.ALWAYS);
        }
        historyButton.setSelected(true);
        group.selectedToggleProperty().addListener((o, was, is) -> {
            if (is == null) { was.setSelected(true); return; }
            showSidePane();
        });
        HBox segmented = new HBox(4, historyButton, filesButton);
        segmented.getStyleClass().add("segmented");
        HBox titleRow = new HBox(8, historyTitle, Ui.spacer(), historyCount);   // "HelloWorld.java   5 versions"
        titleRow.setAlignment(Pos.BASELINE_LEFT);                               // Text baselines line up
        historyTitle.setMinWidth(0);                                            // Long names may shrink
        VBox historyHead = new VBox(4, titleRow, Ui.label("Select a version to compare with the latest", "muted", "small"));
        versionList.getStyleClass().add("version-list");
        versionList.setCellFactory(v -> new VersionCell());
        versionList.setFocusTraversable(false);
        VBox.setVgrow(versionList, Priority.ALWAYS);   // List fills the height
        VBox historyPane = new VBox(16, historyHead, versionList);
        Button change = new Button("Change folder…");   // To the setup page
        change.setMaxWidth(Double.MAX_VALUE);
        change.setOnAction(e -> app.showSetup(store.root, null));
        filesRows.getStyleClass().addAll("file-list", "side-files");
        ScrollPane scroll = new ScrollPane(filesRows);
        scroll.setFitToWidth(true);   // Rows fill the width
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        filesPane.getChildren().addAll(new VBox(4, Ui.label("Tracked files", "side-title"),
                Ui.label("Tick a file to track it; untick to stop (its history is kept)", "muted", "small")), scroll, change);
        ((Label) ((VBox) filesPane.getChildren().get(0)).getChildren().get(1)).setWrapText(true);   // Wrap the help text
        sideContent.getChildren().addAll(historyPane, filesPane);
        VBox.setVgrow(sideContent, Priority.ALWAYS);
        VBox side = new VBox(16, segmented, sideContent);
        side.getStyleClass().add("sidebar");
        side.setMinWidth(288); side.setPrefWidth(288); side.setMaxWidth(288);
        showSidePane();
        return side;
    }

    // Tabs, header, panes
    private VBox editor() {
        previousButton.setGraphic(Ui.icon(Ui.UP, 16, "icon-text"));   // Arrow before the text
        nextButton.setGraphic(Ui.icon(Ui.DOWN, 16, "icon-text"));     // Arrow after the text
        nextButton.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
        previousButton.setGraphicTextGap(6); nextButton.setGraphicTextGap(6);
        previousButton.setOnAction(e -> move(-1));
        nextButton.setOnAction(e -> move(1));
        summaryBox.setAlignment(Pos.CENTER_LEFT);
        HBox tools = new HBox(16, summaryBox, new HBox(8, previousButton, nextButton));   // Right side of the tab bar
        tools.setAlignment(Pos.CENTER_RIGHT);
        tools.setStyle("-fx-padding: 0 16 0 16;");
        tools.setMinWidth(Region.USE_PREF_SIZE);
        ScrollPane tabScroll = new ScrollPane(tabs);   // Many tabs scroll sideways
        tabScroll.setFitToHeight(true);                // Tabs fill the height
        tabScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        tabScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);   // Scroll with the wheel only
        tabScroll.setOnScroll(e -> tabScroll.setHvalue(tabScroll.getHvalue() - e.getDeltaY() / 400));
        HBox.setHgrow(tabScroll, Priority.ALWAYS);   // Tabs take the free space
        HBox tabBar = new HBox(tabScroll, tools);
        tabBar.getStyleClass().add("tab-bar");
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setMinHeight(40); tabBar.setPrefHeight(40); tabBar.setMaxHeight(40);
        picker.getStyleClass().setAll("picker");
        picker.setCellFactory(v -> new PickerCell(false));   // Rows in the popup
        picker.setButtonCell(new PickerCell(true));
        picker.valueProperty().addListener((o, a, b) -> { if (!updating && b != null) choose(b.number()); });
        HBox left = new HBox(12, picker);
        left.getStyleClass().addAll("compare-cell", "left");
        exportButton.setGraphic(Ui.icon(Ui.DOWNLOAD, 16, "icon-text"));
        exportButton.setGraphicTextGap(6);
        exportButton.setMinWidth(Region.USE_PREF_SIZE);
        exportButton.setOnAction(e -> exportXml());
        exportButton.setDisable(true);   // Until a comparison is shown
        Tooltip.install(exportButton, new Tooltip("Save the line mapping of these two versions as XML"));
        bugOriginButton.setOnAction(e -> analyzeBugOrigin());
        bugOriginButton.setDisable(true);
        Tooltip.install(bugOriginButton, new Tooltip("Compare these versions as a bug fix and trace changed lines through earlier versions"));
        HBox right = new HBox(8, latestBox, Ui.spacer(), bugOriginButton, exportButton);   // Latest side and tools
        right.getStyleClass().add("compare-cell");
        for (HBox cell : List.of(left, right)) {
            cell.setAlignment(Pos.CENTER_LEFT);
            cell.setMinWidth(0); cell.setPrefWidth(0); HBox.setHgrow(cell, Priority.ALWAYS);   // Exactly equal halves, like the pane rows
        }
        latestBox.setAlignment(Pos.CENTER_LEFT);
        compareHeader.getChildren().addAll(left, right);
        compareHeader.getStyleClass().add("compare-header");
        diffList.getStyleClass().add("diff-list");
        diffList.setFixedCellSize(24);
        diffList.setCellFactory(v -> new DiffCell());   // Two sides per row
        diffList.setFocusTraversable(false);
        diffList.skinProperty().addListener((o, a, b) -> Platform.runLater(this::alignHeader));   // Once the skin exists
        editorBody.getChildren().addAll(diffList, emptyMessage);                                  // Panes or a message
        StackPane.setAlignment(emptyMessage, Pos.CENTER);                                         // Message in the middle
        VBox.setVgrow(editorBody, Priority.ALWAYS);
        VBox editor = new VBox(tabBar, compareHeader, editorBody);
        editor.setMinWidth(0);
        return editor;
    }

    // Bottom bar
    private HBox statusBar() {
        lastSavedBox.setAlignment(Pos.CENTER_LEFT);
        fileInfoBox.setAlignment(Pos.CENTER_RIGHT);
        hideCosmeticBox.getStyleClass().addAll("tiny", "status-check");   // Small, like the status text
        hideCosmeticBox.setSelected(profile.hideCosmetic);
        hideCosmeticBox.setFocusTraversable(false);   // No focus ring in the bar
        Tooltip.install(hideCosmeticBox, new Tooltip("Show edits that only touch comments or blank lines as unchanged"));
        hideCosmeticBox.selectedProperty().addListener((o, a, on) -> {
            profile.hideCosmetic = on;
            try { profile.save(); } catch (IOException e) { notice("Could not save the setting: " + e.getMessage(), true); }
            applyView();   // Redraw without comparing again
        });
        HBox right = new HBox(16, hideCosmeticBox, fileInfoBox);   // Option + file info
        right.setAlignment(Pos.CENTER_RIGHT);
        right.setMinWidth(Region.USE_PREF_SIZE);
        lastSavedBox.setMinWidth(0);   // The left side gives way first
        HBox bar = new HBox(lastSavedBox, Ui.spacer(), right);
        bar.getStyleClass().add("status-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMinHeight(24); bar.setPrefHeight(24); bar.setMaxHeight(24);
        return bar;
    }

    // Keep the header divider over the pane divider
    private void alignHeader() {
        for (Node n : diffList.lookupAll(".scroll-bar")) {   // The list's scroll bars
            if (n instanceof ScrollBar sb && sb.getOrientation() == Orientation.VERTICAL) {
                Runnable pad = () -> compareHeader.setStyle("-fx-padding: 0 " + (sb.isVisible() ? sb.getWidth() : 0) + " 0 0;");   // Same width on the right
                sb.visibleProperty().addListener((o, a, b) -> pad.run());
                sb.widthProperty().addListener((o, a, b) -> pad.run());
                pad.run();
            }
        }
    }

    // Updating the screen

    // Redraw everything
    private void refreshAll() {
        refreshTabs();
        refreshHistory();
        refreshTopStatus();                             // "Watching N files"
        if (filesButton.isSelected()) refreshFiles();   // Files tab, if shown
        compare();
    }

    // Top-right status text
    private void refreshTopStatus() {
        int n = store.activeFiles().size();
        int missing = tracker == null ? 0 : tracker.missingCount();
        String text = "Watching " + n + (n == 1 ? " file" : " files");
        if (missing > 0) text += " | " + missing + " missing";
        statusValue.setText(text);
    }

    // Rebuild the tab bar
    private void refreshTabs() {
        tabs.getChildren().clear();
        for (TrackedFile f : openTabs) tabs.getChildren().add(tab(f));
    }

    // One file tab
    private HBox tab(TrackedFile f) {
        Label name = Ui.label(f.fileName(), "tab-name");
        Circle dot = new Circle(3);
        dot.getStyleClass().add("unseen-dot");
        dot.setVisible(unseen.contains(f.id())); dot.setManaged(dot.isVisible());
        Button close = new Button();
        close.setGraphic(Ui.icon(Ui.CLOSE, 14));
        close.getStyleClass().setAll("tab-close");
        close.setOnAction(e -> closeTab(f));
        HBox tab = new HBox(8, Ui.icon(Ui.FILE, 16), name, dot, close);
        tab.getStyleClass().add("file-tab");
        if (f.equals(active)) tab.getStyleClass().add("active");
        if (tracker != null && tracker.isMissing(f)) tab.getStyleClass().add("missing");
        tab.setAlignment(Pos.CENTER_LEFT);
        tab.setOnMouseClicked(e -> { if (!(e.getTarget() instanceof Button)) select(f); });
        Tooltip.install(tab, new Tooltip(f.relPath()));
        return tab;
    }

    // Show a file
    private void select(TrackedFile f) {
        if (!openTabs.contains(f)) openTabs.add(f);
        active = f;
        unseen.remove(f.id());
        refreshTabs(); refreshHistory(); compare();
    }

    // x on a tab
    private void closeTab(TrackedFile f) {
        int i = openTabs.indexOf(f);
        openTabs.remove(f);
        if (f.equals(active)) active = openTabs.isEmpty() ? null : openTabs.get(Math.min(i, openTabs.size() - 1));
        refreshTabs(); refreshHistory(); compare();
    }

    // Sidebar History list
    private void refreshHistory() {
        updating = true;   // Ignore our own selection changes
        if (active == null) {
            historyTitle.setText("No file open"); historyCount.setText("");
            versionList.getItems().clear();
        } else {   // a file is open
            List<Version> vs = new ArrayList<>(store.versions(active));
            historyTitle.setText(active.fileName());
            historyCount.setText(vs.size() == 1 ? "1 version" : vs.size() + " versions");
            Collections.reverse(vs);
            versionList.setItems(FXCollections.observableArrayList(vs));
            versionList.refresh();   // Restyle the selected row
        }
        updating = false;
    }

    // History or Files
    private void showSidePane() {
        boolean files = filesButton.isSelected();
        sideContent.getChildren().get(0).setVisible(!files);
        filesPane.setVisible(files);
        if (files) refreshFiles();
    }

    // Files tab: scan the folder
    private void refreshFiles() {
        filesRows.getChildren().setAll(Ui.label("Looking for files…", "muted"));
        filesRows.getChildren().get(0).setStyle("-fx-padding: 8;");
        Thread t = new Thread(() -> {   // Scan off the UI thread
            List<FolderScanner.Candidate> found;
            try { found = FolderScanner.scan(store.root); } catch (IOException e) { found = List.of(); }
            List<FolderScanner.Candidate> list = found;
            Platform.runLater(() -> fillFiles(list));
        }, "line-d-scan");
        t.setDaemon(true); t.start();
    }

    // Build the Files rows
    private void fillFiles(List<FolderScanner.Candidate> found) {
        filesRows.getChildren().clear();
        List<String> paths = new ArrayList<>();   // Every path to show
        for (FolderScanner.Candidate c : found) paths.add(c.relPath());
        for (TrackedFile f : store.activeFiles()) if (!paths.contains(f.relPath())) paths.add(f.relPath());
        for (String rel : paths) {
            TrackedFile tf = store.find(rel);   // Tracked entry, or null
            boolean tracked = tf != null && tf.active();
            CheckBox box = new CheckBox();
            box.setSelected(tracked);
            box.selectedProperty().addListener((o, a, on) -> setTracked(rel, on));
            Label name = Ui.label(rel, "mono", "small");
            name.setMinWidth(0); name.setMaxWidth(Double.MAX_VALUE); HBox.setHgrow(name, Priority.ALWAYS);
            if (tracked) { name.getStyleClass().add("file-link"); name.setOnMouseClicked(e -> select(store.find(rel))); }
            else name.getStyleClass().add("muted");
            Tooltip.install(name, new Tooltip(tracked ? "Open " + rel : rel));   // What a click does
            HBox row = new HBox(8, box, name);
            if (tf != null && tracker != null && tracker.isMissing(tf)) row.getChildren().add(Ui.label("missing", "removed-text", "tiny"));
            else if (tracked) row.getChildren().add(Ui.label(store.versions(tf).size() + "v", "muted", "tiny"));
            row.getStyleClass().add("file-row");
            row.setAlignment(Pos.CENTER_LEFT);
            filesRows.getChildren().add(row);
        }
        if (paths.isEmpty()) filesRows.getChildren().add(Ui.label("No text files in this folder.", "muted"));
    }

    // Tick / untick in the Files tab
    private void setTracked(String rel, boolean on) {
        try {
            if (on) {
                TrackedFile f = store.track(rel);
                if (!openTabs.contains(f)) openTabs.add(f);   // Give it a tab
                if (active == null) active = f;               // Show it if nothing is shown
            } else {
                TrackedFile f = store.find(rel);
                store.untrack(f);
                openTabs.removeIf(t -> t.id().equals(f.id()));
                if (active != null && active.id().equals(f.id())) active = openTabs.isEmpty() ? null : openTabs.get(0);
            }
            for (int i = 0; i < openTabs.size(); i++) openTabs.set(i, store.byId(openTabs.get(i).id()));
            if (active != null) active = store.byId(active.id());
            if (tracker != null) tracker.refresh();   // v1 for new files, watch their folders
            refreshTabs(); refreshHistory(); refreshTopStatus(); compare();
        } catch (IOException e) {
            onProblem("Could not change tracking: " + e.getMessage());
        }
    }

    // Older version chosen (picker or History)
    private void choose(int number) {
        if (active == null) return;
        Version latest = store.latest(active);
        if (latest == null) return;
        if (number >= latest.number()) return;                                // The latest itself is not a choice
        if (number == latest.number() - 1) chosenOlder.remove(active.id());   // The default: follow new saves
        else chosenOlder.put(active.id(), number);                            // a fixed older version
        versionList.refresh();
        compare();
    }

    // Which version the left pane shows (0 = empty)
    private int olderNumber(TrackedFile f, Version latest) {
        Integer n = chosenOlder.get(f.id());
        if (n != null && n < latest.number()) return n;
        return latest.number() - 1;   // The one before the latest
    }

    // Start a comparison for the active file
    private void compare() {
        int gen = ++generation;   // This request's number
        bugOriginButton.setDisable(true);
        TrackedFile f = active;
        Version latest = f == null ? null : store.latest(f);
        if (f == null) { showMessage(openTabs.isEmpty() && store.activeFiles().isEmpty()
                ? "No files are tracked. Tick files in the Files tab." : "Open a file from the Files tab."); return; }
        if (latest == null) { showMessage("Recording the first version of " + f.fileName() + "…"); return; }
        List<Version> vs = store.versions(f);
        int olderNo = olderNumber(f, latest);
        Version older = olderNo >= 1 ? vs.get(olderNo - 1) : null;
        fillHeader(vs, older, latest);              // Header shows the choice at once
        shownOlder = older; shownLatest = latest;   // For the export file name
        diffWorker.execute(() -> {                  // Compare off the UI thread
            try {
                List<String> a = older == null ? List.of() : TextFiles.lines(store.content(f, older.number()));
                List<String> b = TextFiles.lines(store.content(f, latest.number()));
                DiffSession s = DiffSession.compare(new SourceFile(f.relPath(), a), new SourceFile(f.relPath(), b), null, ProgressListener.NONE);
                List<List<SyntaxHighlighter.Span>> oldSyn = SyntaxHighlighter.highlight(s.oldFile.language.language, s.oldFile.raw);
                List<List<SyntaxHighlighter.Span>> newSyn = SyntaxHighlighter.highlight(s.newFile.language.language, s.newFile.raw);
                Platform.runLater(() -> { if (gen == generation) { oldSyntax = oldSyn; newSyntax = newSyn; show(s, latest); } });
            } catch (IOException | RuntimeException e) {   // Missing copy or a bug
                Platform.runLater(() -> { if (gen == generation) showMessage("Could not compare: " + e.getMessage()); });
            }
        });
    }

    // Picker + latest label
    private void fillHeader(List<Version> vs, Version older, Version latest) {
        updating = true;                                                         // Ignore our own picker changes
        List<Version> choices = new ArrayList<>(vs.subList(0, vs.size() - 1));   // Every version but the latest
        Collections.reverse(choices);
        picker.setItems(FXCollections.observableArrayList(choices));
        picker.setValue(older);                 // Current choice (null = none)
        picker.setDisable(choices.isEmpty());   // Nothing to pick yet
        updating = false;
        latestBox.getChildren().setAll(Ui.meta(null, Ui.label(latest.label(), "mono", "small", "medium"),   // "v5 | alex.r | Today 11:48"
                Ui.label(latest.author(), "small"), Ui.label(Ui.when(latest.time()), "small")), Ui.pill("Latest", true));
    }

    // a comparison finished
    private void show(DiffSession s, Version latest) {
        session = s; allRows = s.rows();
        clearPickState();   // a new comparison: nothing picked
        bugOriginButton.setDisable(shownOlder == null || shownLatest == null
                || shownLatest.number() != shownOlder.number() + 1);
        if (allRows.isEmpty()) { showMessage(latest.number() == 1 ? "This file is empty." : "Both versions are empty."); return; }
        emptyMessage.setVisible(false); diffList.setVisible(true);
        exportButton.setDisable(false);
        applyView();   // Rows, counts, first change
    }

    // Draw the comparison with the current view option
    private void applyView() {
        if (session == null) return;
        boolean hide = hideCosmeticBox.isSelected();
        List<DiffRow> rows = ChangeSummary.visibleRows(allRows, hide);
        summary = ChangeSummary.of(rows, hide, hide ? ChangeSummary.countCosmetic(allRows) : 0);   // Counts for what is shown
        currentBlock = summary.blocks.isEmpty() ? -1 : 0;
        diffList.setItems(FXCollections.observableArrayList(rows));
        updateTools();
        if (pickedLine > 0 && indexOf(pickedFromOld, pickedLine) >= 0) ensureVisible(indexOf(pickedFromOld, pickedLine));   // Keep a pick in view
        else { clearPickState(); scrollToBlock(); }   // Otherwise the first change
        updateStatusBar(store.latest(active));
    }

    // Message instead of panes
    private void showMessage(String text) {
        session = null; summary = null; currentBlock = -1;
        bugOriginButton.setDisable(true);
        allRows = List.of(); clearPickState();   // No rows, nothing picked
        exportButton.setDisable(true);
        diffList.getItems().clear();
        diffList.setVisible(false);
        emptyMessage.setText(text); emptyMessage.setVisible(true);
        if (active == null || store.latest(active) == null) { picker.setItems(FXCollections.observableArrayList()); picker.setDisable(true); latestBox.getChildren().clear(); }
        updateTools();
        updateStatusBar(active == null ? null : store.latest(active));
    }

    // "+4 -3 | 4 changes | 1 of 4"
    private void updateTools() {
        summaryBox.getChildren().clear();
        int blocks = summary == null ? 0 : summary.blocks.size();
        if (summary != null) {                                  // a comparison is shown
            HBox counts = new HBox(8, plusLabel, minusLabel);   // "+4 -3"
            counts.setAlignment(Pos.CENTER_LEFT);               // Same line as the text beside it
            plusLabel.setText("+" + summary.added); minusLabel.setText("\u2212" + summary.removed);
            changesLabel.setText(blocks == 0 ? "No changes" : blocks == 1 ? "1 change" : blocks + " changes");
            if (blocks > 0) { positionLabel.setText((currentBlock + 1) + " of " + blocks); summaryBox.getChildren().add(Ui.meta(null, counts, changesLabel, positionLabel)); }
            else summaryBox.getChildren().add(Ui.meta(null, counts, changesLabel));
            if (summary.hiddenCosmetic > 0) {   // Some changes are hidden
                Label hidden = Ui.label(summary.hiddenCosmetic + " comment-only hidden", "muted", "small");
                summaryBox.getChildren().addAll(Ui.divider(12), hidden);
            }
        }
        previousButton.setDisable(blocks == 0 || currentBlock <= 0);        // At the first change
        nextButton.setDisable(blocks == 0 || currentBlock >= blocks - 1);   // At the last change
    }

    // Previous / Next
    private void move(int step) {
        if (summary == null || summary.blocks.isEmpty()) return;   // Nothing to move to
        currentBlock = Math.max(0, Math.min(summary.blocks.size() - 1, currentBlock + step));
        updateTools(); scrollToBlock();
    }

    // Bring the current change into view
    private void scrollToBlock() {
        diffList.refresh();
        if (currentBlock < 0) { diffList.scrollTo(0); return; }
        diffList.scrollTo(Math.max(0, summary.blocks.get(currentBlock)[0] - 4));   // a few rows above it
    }

    // Bottom bar
    private void updateStatusBar(Version latest) {
        lastSavedBox.getChildren().clear(); fileInfoBox.getChildren().clear();
        if (active != null && tracker != null && tracker.isMissing(active)) {
            lastSavedBox.getChildren().add(Ui.label(active.relPath() + " is missing from the folder. Its history is kept.", "removed-text", "tiny"));
            return;
        }
        if (latest == null) return;
        if (session != null && pickedLine > 0) lastSavedBox.getChildren().add(pickDetails());   // a clicked line: explain its match
        else {                                                                                  // Otherwise: the last save
        List<Node> parts = new ArrayList<>();
        parts.add(Ui.label("Last saved by " + latest.author(), "muted", "tiny"));
        parts.add(Ui.label(Ui.whenSeconds(latest.time()), "muted", "tiny"));
        if (latest.number() > 1) parts.add(Ui.label(Ui.lineList(latest.changedLines()), "muted", "tiny"));
        if (!latest.note().isEmpty()) parts.add(Ui.label(latest.note(), "muted", "tiny"));   // e.g. "Changed while Line-d was closed"
        lastSavedBox.getChildren().add(Ui.meta(null, parts.toArray(new Node[0])));
        }
        String language = session == null ? "" : session.newFile.language.language.displayName;
        fileInfoBox.getChildren().add(Ui.meta(null, Ui.label(language, "muted", "tiny"), Ui.label("UTF-8", "muted", "tiny"),   // "Java | UTF-8 | LF"
                Ui.label(latest.lineEnding(), "muted", "tiny")));
    }

    // Tracker events (already on the UI thread)

    // a version was recorded
    private void onVersion(TrackedFile f, Version v) {
        TrackedFile cur = store.byId(f.id());
        if (cur == null || !cur.active()) return;
        if (!openTabs.contains(cur)) openTabs.add(cur);            // Make sure it has a tab
        if (active == null) active = cur;                          // Show it if nothing is shown
        if (cur.equals(active)) { refreshHistory(); compare(); }   // The open file: redraw
        else if (v.number() > 1) unseen.add(cur.id());             // Another file: grey dot
        refreshTabs(); refreshTopStatus();
        if (filesButton.isSelected()) refreshFiles();
    }

    // a file went missing or came back
    private void onStatus(TrackedFile f) {
        refreshTabs(); refreshTopStatus();   // Tab colour + status text
        if (f.equals(active)) updateStatusBar(store.latest(f));
        if (filesButton.isSelected()) refreshFiles();
    }

    // a problem from the tracker
    private void onProblem(String message) {
        notice(message, true);   // Show it in red
    }

    // Show a message in the top bar for 10 s
    private void notice(String message, boolean error) {
        noticeLabel.setText(message);
        noticeLabel.getStyleClass().removeAll("removed-text", "muted");
        noticeLabel.getStyleClass().add(error ? "removed-text" : "muted");   // Red for problems, grey otherwise
        Tooltip.install(noticeLabel, new Tooltip(message));                  // Full text on hover
        noticeLabel.setMaxWidth(420);                                        // Keep the bar tidy
        PauseTransition hide = new PauseTransition(Duration.seconds(10));
        hide.setOnFinished(e -> { if (noticeLabel.getText().equals(message)) noticeLabel.setText(""); });
        hide.play();
    }

    // Click-to-jump between partner lines

    // a line was clicked
    void pick(boolean fromOld, int line) {
        if (session == null || line <= 0) return;
        if (pickedLine == line && pickedFromOld == fromOld) { clearPick(); return; }
        clearPickState();   // Forget the old pick
        pickedFromOld = fromOld; pickedLine = line;
        List<Mapping> olds = session.result.oldMappings;                                               // Old line -> mapping
        if (fromOld) pickedMapping = olds.get(line - 1);                                               // The clicked old line's mapping
        else { int o = session.partnerOfNew(line); pickedMapping = o > 0 ? olds.get(o - 1) : null; }   // Via its old partner
        if (pickedMapping != null && pickedMapping.newLine > 0) {
            for (Mapping m : olds) if (m.newLine == pickedMapping.newLine) pickedOld.add(m.oldLine);   // Every old line merged into it
            pickedNew.add(pickedMapping.newLine); pickedNew.addAll(pickedMapping.alsoNew);             // Every new part it was split into
        } else if (fromOld) pickedOld.add(line);
        else pickedNew.add(line);
        diffList.refresh();
        int partnerRow = -1;   // Row of the partner
        if (fromOld && !pickedNew.isEmpty()) partnerRow = indexOf(false, Collections.min(pickedNew));
        if (!fromOld && !pickedOld.isEmpty()) partnerRow = indexOf(true, Collections.min(pickedOld));
        if (partnerRow >= 0) ensureVisible(partnerRow);   // Jump to it if it is off screen
        updateStatusBar(store.latest(active));
    }

    // Esc, or the same line clicked again
    private void clearPick() {
        clearPickState();
        diffList.refresh();
        updateStatusBar(active == null ? null : store.latest(active));   // Back to "Last saved by"
    }

    // Forget the pick without repainting
    private void clearPickState() {
        pickedOld.clear(); pickedNew.clear(); pickedLine = 0; pickedMapping = null;
    }

    // Row (in the drawn list) showing a line, or -1
    private int indexOf(boolean old, int line) {
        List<DiffRow> items = diffList.getItems();
        for (int r = 0; r < items.size(); r++) if ((old ? items.get(r).oldLine : items.get(r).newLine) == line) return r;
        return -1;   // Hidden or not there
    }

    // Scroll only if the row is off screen
    private void ensureVisible(int row) {
        if (diffList.lookup(".virtual-flow") instanceof VirtualFlow<?> flow && flow.getFirstVisibleCell() != null && flow.getLastVisibleCell() != null
                && row > flow.getFirstVisibleCell().getIndex() && row < flow.getLastVisibleCell().getIndex()) return;
        diffList.scrollTo(Math.max(0, row - 6));   // a few rows above it
    }

    // Status bar text for the clicked line
    private Node pickDetails() {
        String who = pickedFromOld ? "Old line " + pickedLine : "New line " + pickedLine;
        Mapping m = pickedMapping;
        if (m == null) return Ui.meta(null, Ui.label(who + " was added: it has no partner in " + label(shownOlder), "tiny"), escHint());
        if (m.newLine <= 0) return Ui.meta(null, Ui.label(who + " was deleted: it has no partner in " + shownLatest.label(), "tiny"), escHint());
        List<Integer> olds = new ArrayList<>(pickedOld), news = new ArrayList<>(pickedNew);
        Collections.sort(olds); Collections.sort(news);
        List<Node> parts = new ArrayList<>();
        parts.add(Ui.label((olds.size() == 1 ? "Old line " : "Old lines ") + join(olds) + " → "   // "Old line 12 -> new line 14"
                + (news.size() == 1 ? "new line " : "new lines ") + join(news), "tiny", "medium"));
        String what = m.type.xmlName();            // e.g. "modified", "moved"
        if (news.size() > 1) what += ", split";    // One old line became several
        if (olds.size() > 1) what += ", merged";   // Several old lines became one
        if (m.cosmetic) what += ", comment-only";
        parts.add(Ui.label(what, "tiny"));
        if (m.type != ChangeType.UNCHANGED) parts.add(Ui.label(String.format(java.util.Locale.ROOT, "text %.2f, context %.2f", m.contentSim, m.contextSim), "muted", "tiny"));
        if (m.stage != null && !m.stage.isEmpty()) parts.add(Ui.label("matched in step " + m.stage, "muted", "tiny"));
        parts.add(escHint());
        return Ui.meta(null, parts.toArray(new Node[0]));
    }

    // How to clear a pick
    private static Label escHint() { return Ui.label("Esc to clear", "muted", "tiny"); }

    // "v4", or the empty start
    private static String label(Version v) { return v == null ? "the empty file" : v.label(); }

    // "3, 4"
    private static String join(List<Integer> xs) {
        StringBuilder sb = new StringBuilder();
        for (int x : xs) { if (sb.length() > 0) sb.append(", "); sb.append(x); }
        return sb.toString();
    }

    // XML export

    // "Export XML…" pressed
    private void exportXml() {
        if (session == null || active == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export line mapping as XML");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("XML files", "*.xml"));
        chooser.setInitialFileName(exportName());   // e.g. HelloWorld_v4-v5.xml
        java.io.File start = new java.io.File(profile.exportFolder.isBlank() ? System.getProperty("user.home") : profile.exportFolder);
        if (start.isDirectory()) chooser.setInitialDirectory(start);   // Only if it still exists
        java.io.File file = chooser.showSaveDialog(root.getScene().getWindow());
        if (file != null) exportTo(file.toPath());
    }

    // Default file name
    String exportName() {
        String base = active.fileName().replaceAll("\\.[^.]*$", "");   // "HelloWorld"
        return base + "_" + label(shownOlder).replace("the empty file", "empty") + "-" + shownLatest.label() + ".xml";   // "HelloWorld_v4-v5.xml"
    }

    // Analyze the selected adjacent pair as a bug fix.
    private void analyzeBugOrigin() {
        if (active == null || shownOlder == null || shownLatest == null
                || shownLatest.number() != shownOlder.number() + 1) {
            notice("Select the version immediately before the fix.", true);
            return;
        }
        TrackedFile file = active;
        int fixVersion = shownLatest.number();
        int gen = generation;
        bugOriginButton.setDisable(true);
        diffWorker.execute(() -> {
            try {
                List<Version> versions = store.versions(file);
                List<List<String>> history = new ArrayList<>(fixVersion);
                for (int i = 1; i <= fixVersion; i++) {
                    history.add(TextFiles.lines(store.content(file, i)));
                }
                BugOriginAnalyzer.Analysis analysis = BugOriginAnalyzer.analyze(file.relPath(), history, versions, fixVersion);
                Platform.runLater(() -> {
                    if (gen != generation || active == null || !active.id().equals(file.id())) return;
                    bugOriginButton.setDisable(false);
                    showBugOriginResults(analysis);
                });
            } catch (IOException | RuntimeException e) {
                Platform.runLater(() -> {
                    if (gen != generation) return;
                    bugOriginButton.setDisable(false);
                    notice("Could not run Bug analyser: " + e.getMessage(), true);
                });
            }
        });
    }

    // Show candidate revisions; these are leads for review, not proof of causation.
    private void showBugOriginResults(BugOriginAnalyzer.Analysis analysis) {
        StringBuilder text = new StringBuilder();
        if (analysis.findings().isEmpty()) {
            text.append("No removed or changed code lines were found in the selected fix.");
        } else {
            int shown = Math.min(20, analysis.findings().size());
            for (int i = 0; i < shown; i++) {
                BugOriginAnalyzer.Finding finding = analysis.findings().get(i);
                if (i > 0) text.append("\n\n");
                text.append("Fixed line ").append(finding.fixedLine()).append(" → ");
                if (finding.baseline()) {
                    text.append("already present in v1; earlier history is unavailable");
                } else {
                    text.append("possible source: v").append(finding.introducedVersion())
                            .append(", line ").append(finding.introducedLine())
                            .append(" (recorded by ").append(finding.author()).append(")");
                }
                if (!finding.text().isBlank()) text.append("\n    ").append(finding.text().strip());
            }
            if (analysis.findings().size() > shown) {
                text.append("\n\n…and ").append(analysis.findings().size() - shown).append(" more changed lines.");
            }
        }
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Bug analyser");
        alert.setHeaderText("Bug fix candidates: v" + analysis.buggyVersion() + " → v" + analysis.fixVersion());
        alert.setContentText(text.toString());
        alert.setGraphic(null);
        alert.getDialogPane().getStyleClass().add("lined-dialog");
        alert.getDialogPane().getStylesheets().add(MainView.class.getResource("line-d.css").toExternalForm());
        alert.getDialogPane().setStyle("-fx-font-family: \"" + Ui.sans + "\";");
        alert.getDialogPane().setMinWidth(520);
        if (root.getScene() != null) alert.initOwner(root.getScene().getWindow());
        alert.show();
    }

    // Write the mapping (all rows, hidden or not)
    void exportTo(java.nio.file.Path file) {
        try (java.io.OutputStream out = java.nio.file.Files.newOutputStream(file)) {
            session.writeXml(out);   // Prototype 3's XML writer
            java.nio.file.Path parent = file.toAbsolutePath().getParent();
            if (parent != null) { profile.exportFolder = parent.toString(); profile.save(); }
            notice("Saved " + file.getFileName() + " (" + label(shownOlder) + " → " + shownLatest.label() + ")", false);
        } catch (Exception e) {
            notice("Could not export: " + e.getMessage(), true);
        }
    }

    // List cells

    // One History entry
    private final class VersionCell extends ListCell<Version> {
        // Fill the row
        @Override protected void updateItem(Version v, boolean empty) {
            super.updateItem(v, empty);
            setText(null);
            if (empty || v == null || active == null) { setGraphic(null); setOnMouseClicked(null); return; }
            Version latest = store.latest(active);
            boolean isLatest = latest != null && v.number() == latest.number();
            boolean selected = latest != null && v.number() == olderNumber(active, latest);    // Compared with the latest?
            Label num = Ui.label(v.label(), "mono", "small", "medium");                        // "v4"
            Label plus = Ui.label("+" + v.added(), "added-text", "mono", "small");             // "+1"
            Label minus = Ui.label("\u2212" + v.removed(), "removed-text", "mono", "small");   // "-1"
            HBox top = new HBox(8, num, Ui.spacer(), plus, minus);
            Label who = Ui.label(v.author(), "medium");
            who.setMinWidth(0);
            HBox author = new HBox(8, Ui.avatar(v.author(), 20), who, Ui.label(Ui.when(v.time()), "muted", "small"));
            author.setAlignment(Pos.CENTER_LEFT);
            VBox item = new VBox(4, top, author);
            if (!v.note().isEmpty()) item.getChildren().add(Ui.label(v.note(), "muted", "tiny"));   // e.g. "Started tracking"
            item.getStyleClass().add("version-item");
            if (selected) item.getStyleClass().add("selected");
            if (isLatest) item.getStyleClass().add("latest");
            setGraphic(item);
            setOnMouseClicked(e -> { if (!isLatest) choose(v.number()); });
        }
    }

    // Version picker row
    private static final class PickerCell extends ListCell<Version> {
        private final boolean button;   // The closed picker?

        // Constructor
        PickerCell(boolean button) { this.button = button; }

        // Fill the row
        @Override protected void updateItem(Version v, boolean empty) {
            super.updateItem(v, empty);
            setText(null);
            if (empty || v == null) { setGraphic(button ? Ui.label("Empty file (before v1)", "muted", "small") : null); return; }
            setGraphic(Ui.meta(null, Ui.label(v.label(), "mono", "small", "medium"), Ui.label(v.author(), "small"),   // "v4 | jordan.k | Yesterday 14:02"
                    Ui.label(Ui.when(v.time()), "small")));
        }
    }

    // One row of both panes
    private final class DiffCell extends ListCell<DiffRow> {
        private final Label oldNo = Ui.label("", "line-no", "mono"), oldSign = Ui.label("", "sign", "mono");   // Left number + sign
        private final Label newNo = Ui.label("", "line-no", "mono"), newSign = Ui.label("", "sign", "mono");   // Right number + sign
        private final CodeLine oldCode = new CodeLine(), newCode = new CodeLine();   // Syntax-coloured code
        private final HBox oldSide = side(oldNo, oldSign, oldCode), newSide = side(newNo, newSign, newCode);   // The two halves
        private final HBox row;   // Whole row

        // Build once, reuse
        DiffCell() {
            Region divider = new Region();   // The single vertical divider
            divider.getStyleClass().add("pane-divider");
            divider.setMinWidth(1); divider.setPrefWidth(1); divider.setMaxWidth(1);
            row = new HBox(oldSide, divider, newSide);
            row.setMinHeight(24); row.setPrefHeight(24);
            getStyleClass().add("diff-cell");   // For the current-change style
            oldSide.setOnMouseClicked(e -> { if (e.getButton() == MouseButton.PRIMARY && getItem() != null) pick(true, getItem().oldLine); });   // Click a left line
            newSide.setOnMouseClicked(e -> { if (e.getButton() == MouseButton.PRIMARY && getItem() != null) pick(false, getItem().newLine); });   // Click a right line
        }

        // Number, sign, code
        private HBox side(Label no, Label sign, CodeLine code) {
            no.setMinWidth(38); no.setPrefWidth(38); no.setAlignment(Pos.CENTER_RIGHT);
            sign.setMinWidth(24); sign.setPrefWidth(24); sign.setAlignment(Pos.CENTER);
            HBox.setHgrow(code, Priority.ALWAYS);   // Code fills the rest (long lines are cut)
            HBox h = new HBox(no, sign, code);
            h.getStyleClass().add("diff-side");
            h.setAlignment(Pos.CENTER_LEFT);
            h.setPrefWidth(0); h.setMinWidth(0); HBox.setHgrow(h, Priority.ALWAYS);
            return h;
        }

        // Fill the row
        @Override protected void updateItem(DiffRow r, boolean empty) {
            super.updateItem(r, empty);
            setText(null);
            if (empty || r == null || session == null) { setGraphic(null); return; }
            boolean hide = hideCosmeticBox.isSelected();   // Comment-only changes drawn plain?
            fill(oldSide, oldNo, oldSign, oldCode, ChangeSummary.oldSide(r, hide), r.oldLine, session.oldFile, oldSyntax, pickedOld);
            fill(newSide, newNo, newSign, newCode, ChangeSummary.newSide(r, hide), r.newLine, session.newFile, newSyntax, pickedNew);
            boolean current = false;   // In the current change?
            if (summary != null && currentBlock >= 0) { int[] b = summary.blocks.get(currentBlock); current = getIndex() >= b[0] && getIndex() <= b[1]; }
            if (current) { if (!getStyleClass().contains("current")) getStyleClass().add("current"); } else getStyleClass().remove("current");
            setGraphic(row);
        }
        private void fill(HBox side, Label no, Label sign, CodeLine code, ChangeSummary.Side kind, int line, SourceFile file,
                          List<List<SyntaxHighlighter.Span>> syntax, Set<Integer> picked) {   // One half
            side.getStyleClass().removeAll("added", "removed", "moved", "empty", "picked");
            if (kind != ChangeSummary.Side.UNCHANGED) side.getStyleClass().add(kind.name().toLowerCase());   // e.g. "added"
            boolean has = line > 0;   // a line on this side?
            if (has && picked.contains(line)) side.getStyleClass().add("picked");   // Clicked line or its partner
            side.setCursor(has ? javafx.scene.Cursor.HAND : javafx.scene.Cursor.DEFAULT);
            no.setText(has ? String.valueOf(line) : "");
            sign.setText(kind == ChangeSummary.Side.ADDED ? "+" : kind == ChangeSummary.Side.REMOVED ? "\u2212" : kind == ChangeSummary.Side.MOVED ? "\u203A" : "");   // + - or >
            code.set(has ? file.raw.get(line - 1) : "", has && line <= syntax.size() ? syntax.get(line - 1) : null);
        }
    }
}
