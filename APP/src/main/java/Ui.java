// Ui.java (Fonts, icons, small widgets, text formatting)
// Inter and JetBrains Mono are used or closest font
import java.nio.charset.StandardCharsets;   // data: stylesheet
import java.nio.file.Path;                  // folder paths
import java.time.Instant;                   // epoch -> date
import java.time.LocalDate;                 // today / yesterday
import java.time.LocalDateTime;             // date + time
import java.time.ZoneId;                    // local time zone
import java.time.format.DateTimeFormatter;  // formats
import java.util.Base64;                    // data: URL encoding
import java.util.List;                      // font lists
import java.util.Locale;                    // English month names
import javafx.scene.Group;                  // icon wrapper
import javafx.scene.Node;                   // any node
import javafx.scene.Scene;                  // the window content
import javafx.scene.control.Label;          // text
import javafx.scene.layout.HBox;            // rows
import javafx.scene.layout.Priority;        // grow rules
import javafx.scene.layout.Region;          // spacers, dividers
import javafx.scene.layout.StackPane;       // avatar
import javafx.scene.shape.SVGPath;          // icons
import javafx.scene.text.Font;              // installed fonts

// So much different than pyside6, do not like

// UI class
final class Ui {
    // Derived from figma, 24x24px
    static final String FOLDER = "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z";   // folder
    static final String FILE = "M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zM14 3v5h5";           // file

    static final String CLOSE = "M7 7l10 10M17 7L7 17";                 // x
    static final String CHEVRON = "M6 9l6 6 6-6";                       // Down chevron
    static final String UP = "M12 19V5M6 11l6-6 6 6";                   // Arrow up
    static final String DOWN = "M12 5v14M6 13l6 6 6-6";                 // Arrow down
    static final String RIGHT = "M4 12h15M13 6l6 6-6 6";                // Arrow right
    static final String DOWNLOAD = "M12 4v11M7 10l5 5 5-5M5 20h14";     // Save / export

    // Fonts
    static String sans = "System";          // Chosen sans-serif family
    static String mono = "Monospaced";      // Chosen monospace family

    private Ui() {} // Remove Instance

    // Fonts and stylesheets
    static void init(Scene scene) {
        List<String> installed = Font.getFamilies();    // Retreieve Font from the system

        // UI
        sans = pick(installed, "Inter", "Segoe UI", "SF Pro Text", "Helvetica Neue", "Cantarell", "Ubuntu", "Noto Sans", "DejaVu Sans", "System");
        // Code
        mono = pick(installed, "JetBrains Mono", "Cascadia Mono", "Consolas", "SF Mono", "Menlo", "Ubuntu Mono", "DejaVu Sans Mono", "Liberation Mono", "Monospaced");   // code

        String css = ".root { -fx-font-family: \"" + sans + "\"; }\n.mono { -fx-font-family: \"" + mono + "\"; }\n";   // font rules

        scene.getStylesheets().add(Ui.class.getResource("line-d.css").toExternalForm());   // colours and controls
        scene.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8)));   // fonts
    }

    // Pick installed font family
    private static String pick(List<String> installed, String... wanted) {

        for (String w : wanted) if (installed.contains(w)) return w; // Found font
        // Font fallback
        return wanted[wanted.length - 1];
    }

    // 24-grid icon at any size
    static Node icon(String path, double size, String... classes) {
        SVGPath p = new SVGPath();
        
        // Outline of svg icon
        p.setContent(path);

        p.getStyleClass().add("icon");
        p.getStyleClass().addAll(classes);
        p.setScaleX(size / 24); p.setScaleY(size / 24);
        Region box = new Region();
        box.setMinSize(size, size); box.setPrefSize(size, size); box.setMaxSize(size, size);
        StackPane slot = new StackPane(box, new Group(p));
        slot.setMinSize(size, size); slot.setMaxSize(size, size);

        // Return Icon
        return slot;
    }

    // label with style classes
    static Label label(String text, String... classes) {        
        Label l = new Label(text);
        l.getStyleClass().addAll(classes);
        return l;
    }
    
    // Almost like a spacer element in qt to the right
    static Region spacer() {                                    
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    // Thin vertical line between items (almost the dame in qt)
    static Region divider(double height) {
        // the line
        Region r = new Region();

        r.getStyleClass().add("vdiv");
        // Set to 1 px
        r.setMinSize(1, height); r.setPrefSize(1, height); r.setMaxSize(1, height);
        return r;
    }
    
    // Metadata Hbox "v4 | Tommy.k | Yesterday 14:02"
    static HBox meta(String cls, Node... parts) {
        HBox row = new HBox(8); // 8px gap

        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);      // centred vertically
        for (int i = 0; i < parts.length; i++) {                // each part
            if (i > 0) row.getChildren().add(divider(12));      // divider between parts
            row.getChildren().add(parts[i]);
        }
        if (cls != null) row.getStyleClass().add(cls);
        return row;
    }

    // Pill box label
    static Label pill(String text, boolean strong) {
        // Color level
        return label(text, "pill", strong ? "pill-strong" : "pill-neutral");
    }

    // Avatar Initals pane
    static StackPane avatar(String who, double size) {
        // Get initals
        Label l = label(Profile.initialsOf(who), "avatar-text");
        if (size < 22) l.setStyle("-fx-font-size: 8px;");
        // Center
        StackPane p = new StackPane(l);
        p.getStyleClass().add("avatar");
        p.setMinSize(size, size); p.setPrefSize(size, size); p.setMaxSize(size, size);   // fixed size
        return p;
    }

    // Date and Time
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");                           // 14:02
    private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");                       // 14:02:07
    private static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);           // Dec 16
    private static final DateTimeFormatter MDY = DateTimeFormatter.ofPattern("MMM d yyyy", Locale.ENGLISH);     // Dec 16 2025
    
    // General when
    static String when(long millis) {   // "Today 11:48", "Dec 16, 09:15"
        return when(millis, HM);        // minutes
    }
    
    // When with seconds
    static String whenSeconds(long millis) {    // "Today 11:48:03" for the status bar
        return when(millis, HMS);               // seconds
    }
    
    // String rule for when
    private static String when(long millis, DateTimeFormatter clock) {
        // local time
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        String time = t.format(clock);

        if (t.toLocalDate().equals(today)) return "Today " + time;
        if (t.toLocalDate().equals(today.minusDays(1))) return "Yesterday " + time;
        if (t.getYear() == today.getYear()) return t.format(MD) + ", " + time;

        return t.format(MDY) + ", " + time;
    }
    
    // Give the size of x to String
    static String size(long bytes) {
        if (bytes < 1024 * 1024) return Math.max(1, Math.round(bytes / 1024.0)) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
    }
    
    // String format of file path
    static String path(Path p) {
        String s = p.toAbsolutePath().normalize().toString();   // full path
        String home = System.getProperty("user.home");          // home folder
        // Shorten
        return s.startsWith(home) ? "~" + s.substring(home.length()) : s;   
    }
    
    // Line changed "Lines 5, 7, 10, 14 changed"
    static String lineList(List<Integer> lines) {
        if (lines.isEmpty()) return "No lines changed";

        StringBuilder sb = new StringBuilder(lines.size() == 1 ? "Line " : "Lines ");   // singular or plural
        int shown = Math.min(lines.size(), 8);  // at most 8 numbers
        for (int i = 0; i < shown; i++) { if (i > 0) sb.append(", "); sb.append(lines.get(i)); }    // numbers
        if (lines.size() > shown) sb.append(" and ").append(lines.size() - shown).append(" more");
        return sb.append(" changed").toString();
    }
}