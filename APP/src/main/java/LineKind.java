// LineKind.java (What a line contains, as found by CommentScanner)

// One value per kind of line
public enum LineKind {
    BLANK,              // Nothing but whitespace
    COMMENT,            // Only comment text (or inside /* ... */)
    CODE,               // Code, no comment
    CODE_AND_COMMENT;   // Code followed or preceded by a comment

    // Does the line change program behaviour?
    public boolean hasCode() {
        return this == CODE || this == CODE_AND_COMMENT;   // Only lines with code do
    }
}
