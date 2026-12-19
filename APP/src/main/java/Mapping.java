// Mapping.java (One entry of the line mapping: old line -> new line)
// Line numbers are 1-based; a deleted line has newLine = -1, an added line has oldLine = -1

import java.util.Collections;   // for the empty default list
import java.util.List;          // list of extra new lines

// Immutable value object
public final class Mapping {
    public final int oldLine;             // Line number in the old file, or -1
    public final int newLine;             // Line number in the new file, or -1
    public final ChangeType type;         // What kind of change this is
    public final double contentSim;       // Text similarity of the two lines, 0..1
    public final double contextSim;       // Similarity of the surrounding lines, 0..1
    public final double score;            // Combined score that chose this match
    public final String stage;            // Which step of the algorithm made the match
    public final List<Integer> alsoNew;   // Extra new lines when one old line was split
    public final boolean cosmetic;        // Only comments/blank lines changed (no code)

    public Mapping(int oldLine, int newLine, ChangeType type,                            // Constructor without split lines
                   double contentSim, double contextSim, double score, String stage) {   // Scores + stage
        this(oldLine, newLine, type, contentSim, contextSim, score, stage, Collections.emptyList());
    }

    public Mapping(int oldLine, int newLine, ChangeType type,                          // Full constructor
                   double contentSim, double contextSim, double score, String stage,   // Scores + stage
                   List<Integer> alsoNew) {                                            // New lines the old line was split into
        this(oldLine, newLine, type, contentSim, contextSim, score, stage, alsoNew, false);
    }

    public Mapping(int oldLine, int newLine, ChangeType type,                          // Constructor with the cosmetic flag
                   double contentSim, double contextSim, double score, String stage,   // Scores + stage
                   List<Integer> alsoNew, boolean cosmetic) {                          // Split lines + comment-only flag
        this.oldLine = oldLine;                                                        // Store old line number
        this.newLine = newLine;                                                        // Store new line number
        this.type = type;
        this.contentSim = contentSim;
        this.contextSim = contextSim;
        this.score = score;
        this.stage = stage;                                     // Store algorithm step name
        this.alsoNew = Collections.unmodifiableList(alsoNew);   // Store split lines, read-only
        this.cosmetic = cosmetic;                               // Store the comment-only flag
    }

    // Readable form for debugging, e.g. "3 -> 5 (modified)"
    @Override
    public String toString() {
        return oldLine + " -> " + newLine + " (" + type.xmlName() + ")";
    }
}
