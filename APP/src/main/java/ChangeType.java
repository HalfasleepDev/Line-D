// ChangeType.java (Kinds of change Line-d can report for a line)

// One value per kind of change
public enum ChangeType {
    UNCHANGED,        // Same text, same relative position
    MODIFIED,         // Different text, same relative position
    MOVED,            // Same text, different relative position
    MOVED_MODIFIED,   // Different text and a different position
    DELETED,          // Old line with no partner (new line = -1)
    ADDED;            // New line that no old line maps to

    // Name written in the XML, e.g. "moved-modified"
    public String xmlName() {
        return name().toLowerCase().replace('_', '-');   // MOVED_MODIFIED -> moved-modified
    }

    // Reverse of xmlName, used to read expected.xml
    public static ChangeType fromXml(String s) {
        return valueOf(s.trim().toUpperCase().replace('-', '_'));   // moved-modified -> MOVED_MODIFIED
    }

    // True for both kinds of move
    public boolean isMove() {
        return this == MOVED || this == MOVED_MODIFIED;   // Used to pass "moved" on to braces
    }
}
