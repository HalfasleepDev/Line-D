// CodeLine.java (One line of code drawn with syntax colours, for the diff panes)
// Never wrapped: keeps its natural width and is cut at the pane edge

import java.util.List;                 // spans
import javafx.scene.layout.Region;     // base class
import javafx.scene.shape.Rectangle;   // clip
import javafx.scene.text.Text;         // coloured pieces
import javafx.scene.text.TextFlow;     // pieces in a row

// One line of code
final class CodeLine extends Region {
    private final TextFlow flow = new TextFlow();   // The pieces

    // Build once, reuse
    CodeLine() {
        getChildren().add(flow);
        Rectangle clip = new Rectangle();               // Cut long lines at the edge
        clip.widthProperty().bind(widthProperty());     // As wide as this region
        clip.heightProperty().bind(heightProperty());   // As high as this region
        setClip(clip);
        setMinWidth(0); setPrefWidth(0); setMaxWidth(Double.MAX_VALUE);   // Takes whatever width the pane gives
    }

    // Show a line
    void set(String line, List<SyntaxHighlighter.Span> spans) {
        flow.getChildren().clear();
        int pos = 0;   // Characters drawn so far
        if (spans != null) {
            for (SyntaxHighlighter.Span sp : spans) {                         // In order along the line
                if (sp.start() < pos || sp.end() > line.length()) continue;   // Overlapping or stale span: skip
                piece(line.substring(pos, sp.start()), null);                 // Plain text before it
                piece(line.substring(sp.start(), sp.end()), "tok-" + sp.kind().name().toLowerCase());
                pos = sp.end();
            }
        }
        piece(line.substring(pos), null);   // Plain text after the last span
    }

    // Add one Text
    private void piece(String text, String cls) {
        if (text.isEmpty()) return;
        Text t = new Text(text.replace("\t", "    "));   // Tabs as 4 spaces
        t.getStyleClass().addAll("code-text", "mono");   // Base colour and font
        if (cls != null) t.getStyleClass().add(cls);
        flow.getChildren().add(t);
    }

    // Natural width, centred vertically
    @Override protected void layoutChildren() {
        double w = flow.prefWidth(-1), h = flow.prefHeight(w);
        flow.resizeRelocate(0, Math.round((getHeight() - h) / 2), w, h);
    }

    // One diff row
    @Override protected double computePrefHeight(double width) { return 24; }

    // May shrink
    @Override protected double computeMinHeight(double width) { return 0; }
}
