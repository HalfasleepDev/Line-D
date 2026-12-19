// Profile.java (The one name registered on this computer, plus last folder and view settings)
// Stored in ~/.line-d/profile.properties; tests can use -Dlined.home=/some/dir

import java.io.IOException;                 // file errors
import java.io.Reader;                      // properties input
import java.io.Writer;                      // properties output
import java.nio.charset.StandardCharsets;   // UTF-8 files
import java.nio.file.Files;                 // file helpers
import java.nio.file.Path;                  // file locations
import java.util.Locale;                    // upper-casing initials
import java.util.Properties;                // key=value file

// Settings for this computer
public final class Profile {
    public String name = "";               // Display name shown next to every save
    public String lastFolder = "";         // Folder opened on the next launch
    public boolean hideCosmetic = false;   // "Hide comment-only changes" ticked?
    public String exportFolder = "";       // Where "Export XML…" last saved

    // Where the settings live
    static Path folder() {
        String override = System.getProperty("lined.home");
        if (override != null && !override.isBlank()) return Path.of(override);
        return Path.of(System.getProperty("user.home"), ".line-d");
    }

    // The properties file
    private static Path file() {
        return folder().resolve("profile.properties");   // Inside the settings folder
    }

    // Read settings, or defaults
    public static Profile load() {
        Profile p = new Profile();
        Path f = file();
        if (!Files.isRegularFile(f)) return p;
        Properties props = new Properties();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            props.load(r);
        } catch (IOException e) {
            return p;
        }
        p.name = clean(props.getProperty("name", ""));
        p.lastFolder = props.getProperty("lastFolder", "").trim();
        p.hideCosmetic = Boolean.parseBoolean(props.getProperty("hideCosmetic", "false"));
        p.exportFolder = props.getProperty("exportFolder", "").trim();
        return p;
    }

    // Write settings
    public void save() throws IOException {
        Files.createDirectories(folder());   // Make ~/.line-d if needed
        Properties props = new Properties();
        props.setProperty("name", clean(name));
        props.setProperty("lastFolder", lastFolder == null ? "" : lastFolder);
        props.setProperty("hideCosmetic", String.valueOf(hideCosmetic));
        props.setProperty("exportFolder", exportFolder == null ? "" : exportFolder);
        try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            props.store(w, "Line-d profile for this computer");   // Write with a header comment
        }
    }

    // Set up yet?
    public boolean hasName() {
        return !clean(name).isEmpty();
    }

    // e.g. "alex.r" -> "AR"
    public String initials() {
        return initialsOf(name);
    }

    // Initials for any author name
    public static String initialsOf(String who) {
        String[] parts = clean(who).split("[\\s._\\-]+");   // Split on spaces, dots, dashes
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) sb.append(part.charAt(0));
            if (sb.length() == 2) break;   // Two letters at most
        }
        if (sb.length() == 1 && parts[0].length() > 1) sb.append(parts[0].charAt(1));   // One word: first two letters
        return sb.length() == 0 ? "?" : sb.toString().toUpperCase(Locale.ROOT);
    }

    // Safe single-line name
    public static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\t\\r\\n]+", " ").trim();   // No tabs/newlines (history files are tab-separated)
    }
}
