// TrackedFile.java (One file of the tracked folder that Line-d keeps a history for)
// relPath always uses "/" so the history works on every operating system

public record TrackedFile(String id,          // Folder name under .line-d/files/, e.g. "f3"
                          String relPath,     // Path inside the tracked folder, e.g. "src/Main.java"
                          boolean active) {   // False = no longer tracked (history is kept)

    // Last part, e.g. "Main.java"
    public String fileName() {
        int slash = relPath.lastIndexOf('/');
        return slash < 0 ? relPath : relPath.substring(slash + 1);
    }
}
