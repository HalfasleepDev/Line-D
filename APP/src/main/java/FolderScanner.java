// FolderScanner.java (Lists the files in a folder that can be tracked)
// Skips hidden and build folders, binary files and files over 5 MB

import java.io.IOException;                           // file errors
import java.nio.file.FileVisitResult;                 // walk control
import java.nio.file.Files;                           // file helpers
import java.nio.file.Path;                            // file locations
import java.nio.file.SimpleFileVisitor;               // folder walker
import java.nio.file.attribute.BasicFileAttributes;   // size, type
import java.util.ArrayList;                           // growable list
import java.util.Comparator;                          // sorting
import java.util.List;                                // list interface
import java.util.Set;                                 // ignored names

// Static helpers only
public final class FolderScanner {
    // One trackable file
    public record Candidate(String relPath, long size) { }

    public static final int MAX_FILES = 2000;                                                  // Stop listing after this many
    private static final Set<String> SKIP_DIRS = Set.of(                                       // Folders never worth tracking
            "target", "build", "out", "bin", "dist", "node_modules", "__pycache__", "venv");   // Build output, dependencies

    // No instances
    private FolderScanner() { }

    // Trackable files, sorted by path
    public static List<Candidate> scan(Path root) throws IOException {
        List<Candidate> out = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            // Entering a folder
            @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                if (d.equals(root)) return FileVisitResult.CONTINUE;   // Always enter the root
                String n = d.getFileName().toString();
                return n.startsWith(".") || SKIP_DIRS.contains(n) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            // One file
            @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                String n = f.getFileName().toString();
                if (!a.isRegularFile() || n.startsWith(".") || a.size() > TextFiles.MAX_BYTES) return FileVisitResult.CONTINUE;
                if (!TextFiles.isText(f)) return FileVisitResult.CONTINUE;
                out.add(new Candidate(relative(root, f), a.size()));
                return out.size() >= MAX_FILES ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;   // Stop at the cap
            }

            // Unreadable entry
            @Override public FileVisitResult visitFileFailed(Path f, IOException e) {
                return FileVisitResult.CONTINUE;
            }
        });
        out.sort(Comparator.comparing((Candidate c) -> c.relPath().contains("/"))
                .thenComparing(c -> c.relPath().toLowerCase()));
        return out;
    }

    // Path with "/" separators
    public static String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');   // Same on every OS
    }
}
