// TextFiles.java (Helpers for reading tracked files: lines, line ending, SHA-256, text check)
// Bytes are read once: hashed, copied into the history as-is, and decoded leniently as UTF-8

import java.io.IOException;                      // file errors
import java.io.InputStream;                      // reading the first bytes
import java.nio.charset.StandardCharsets;        // UTF-8
import java.nio.file.Files;                      // file helpers
import java.nio.file.Path;                       // file locations
import java.security.MessageDigest;              // SHA-256
import java.security.NoSuchAlgorithmException;   // never thrown for SHA-256
import java.util.ArrayList;                      // growable list
import java.util.HexFormat;                      // bytes -> hex text
import java.util.List;                           // list interface

// Static helpers only
public final class TextFiles {
    public static final long MAX_BYTES = 5L * 1024 * 1024;   // Larger files are not tracked

    // No instances
    private TextFiles() { }

    // bytes -> lines without line endings
    public static List<String> lines(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);   // Bad bytes become U+FFFD
        if (text.startsWith("\uFEFF")) text = text.substring(1);   // Drop a byte-order mark
        List<String> out = new ArrayList<>();
        int start = 0;   // Start of the current line
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                out.add(text.substring(start, i));   // The line before it
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                start = i + 1;   // Next line starts after it
            }
        }
        if (start < text.length()) out.add(text.substring(start));   // Last line without an ending
        return out;                                                  // Same rule as Files.readAllLines
    }

    // "CRLF" or "LF" for the status bar
    public static String lineEnding(byte[] bytes) {
        for (int i = 0; i < bytes.length; i++) {
            if (bytes[i] == '\n') return i > 0 && bytes[i - 1] == '\r' ? "CRLF" : "LF";
        }
        return "LF";
    }

    // Content fingerprint
    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // Worth offering for tracking?
    public static boolean isText(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] head = in.readNBytes(8192);              // First 8 KB is enough
            for (byte b : head) if (b == 0) return false;   // a NUL byte means binary
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
