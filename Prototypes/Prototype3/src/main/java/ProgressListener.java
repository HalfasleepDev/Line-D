/**
 * Hook a UI uses to follow (and stop) a long mapping run.
 *
 * A JavaFX front end will run LineMapper inside a javafx.concurrent.Task on a background
 * thread. The Task implements this interface: step() -> updateMessage/updateProgress,
 * isCancelled() -> Task.isCancelled(). LineMapper checks isCancelled() between steps and
 * inside long loops, and stops with a CancellationException.
 */
public interface ProgressListener {
    // A new step started (1..total)
    void step(int index, int total, String name);

    // The run completed
    default void finished() {}

    // True asks the mapper to stop
    default boolean isCancelled() { return false; }

    ProgressListener NONE = (index, total, name) -> { };   // Listener that ignores everything
}
