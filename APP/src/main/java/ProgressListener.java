// ProgressListener.java (Hook a UI uses to follow and cancel a long mapping run)
// LineMapper checks isCancelled() between steps and inside long loops

// Implemented by the caller
public interface ProgressListener {
    void step(int index, int total, String name);   // a new step started (1..total)

    default void finished() {}   // The run completed

    default boolean isCancelled() { return false; }   // True asks the mapper to stop

    ProgressListener NONE = (index, total, name) -> { };   // Listener that ignores everything
}
