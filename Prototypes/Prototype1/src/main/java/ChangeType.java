/** How a line changed between the old and the new version of a file. */
public enum ChangeType {
    // Same text (after normalisation), same relative position.
    UNCHANGED,

    // Different text, same relative position.
    MODIFIED,

    // Same text, different relative position.
    MOVED,

    // Different text and a different relative position.
    MOVED_MODIFIED,

    // Old line with no counterpart in the new file (mapped to -1).
    DELETED,

    // New line that no old line maps to.
    ADDED;

    // Name used in the XML output, e.g. "moved-modified".
    public String xmlName() {
        return name().toLowerCase().replace('_', '-');
    }

    // Reverse of xmlName, used to read expected.xml
    public static ChangeType fromXml(String s) {
        return valueOf(s.trim().toUpperCase().replace('-', '_'));
    }
}
