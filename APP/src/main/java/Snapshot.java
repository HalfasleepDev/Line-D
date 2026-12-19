// Snapshot.java (Screenshot mode for the report and UI checks)
// Usage: java ... -Dlined.snapshot=shot.png [-Dlined.snapshot.delay=2500] -cp out LinedApp
// AI assistance

import java.awt.image.BufferedImage;       // pixels for ImageIO
import java.io.File;                       // output file
import javafx.animation.PauseTransition;   // wait before the shot
import javafx.application.Platform;        // quit
import javafx.scene.Scene;                 // what to capture
import javafx.scene.image.PixelReader;     // read pixels
import javafx.scene.image.WritableImage;   // the snapshot
import javafx.util.Duration;               // delay
import javax.imageio.ImageIO;              // PNG writer

// Static helper only
final class Snapshot {
    // No instances
    private Snapshot() { }

    // Called once the window is shown
    static void maybe(Scene scene) {
        String out = System.getProperty("lined.snapshot");
        if (out == null || out.isBlank()) return;
        long delay = Long.getLong("lined.snapshot.delay", 2500);   // Let the tracker and diff finish
        PauseTransition wait = new PauseTransition(Duration.millis(delay));
        wait.setOnFinished(e -> {
            try {
                WritableImage img = scene.snapshot(null);
                int w = (int) img.getWidth(), h = (int) img.getHeight();
                BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                PixelReader pr = img.getPixelReader();
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) bi.setRGB(x, y, pr.getArgb(x, y));
                ImageIO.write(bi, "png", new File(out));
                System.out.println("Saved " + out);
            } catch (Exception ex) {
                ex.printStackTrace();
            }
            Platform.exit();
        });
        wait.play();
    }
}
