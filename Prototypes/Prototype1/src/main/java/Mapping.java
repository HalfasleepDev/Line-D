/**
 * One entry of the line mapping. Line numbers are 1-based.
 * For a deleted line newLine is -1; for an added line oldLine is -1.
 */
public final class Mapping {
    public final int oldLine;       // Line number in the old file, or -1
    public final int newLine;       // Line number in the new file, or -1
    public final ChangeType type;   // What kind of change this is

    // Similarity of the two lines' text, 0..1 (1 for exact matches).
    public final double contentSim;

    // Similarity of the surrounding lines, 0..1.
    public final double contextSim;

    // Combined score used to choose the match.
    public final double score;

    // Stores all fields
    public Mapping(int oldLine, int newLine, ChangeType type,
                   double contentSim, double contextSim, double score) {
        this.oldLine = oldLine;
        this.newLine = newLine;
        this.type = type;
        this.contentSim = contentSim;
        this.contextSim = contextSim;
        this.score = score;
    }

    // e.g. "3 -> 5 (modified)"
    @Override
    public String toString() {
        return oldLine + " -> " + newLine + " (" + type.xmlName() + ")";
    }
}
