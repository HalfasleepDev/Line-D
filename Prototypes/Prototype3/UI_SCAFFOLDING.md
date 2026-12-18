# Line-d: what Prototype 2 needs to become a UI

Prototype 3 builds **no UI**. It reorganises the code so that a JavaFX screen can be added later without changing the algorithm. This note goes through Prototype 2 part by part and says what a UI needs from each one and what Prototype 3 added for it.

## 1. Prototype 2, part by part

| Prototype 2 part | What it did | What the UI needs | Prototype 3 change |
|---|---|---|---|
| `Main.show()` | Loaded both files, timed and ran the mapping, printed the view, all in one method | Separate calls that can run on a background thread, report progress and be cancelled | **`DiffSession`**: one call returns everything for a comparison. **`ProgressListener`**: step names, `finished()`, `isCancelled()` |
| `DiffView.print()` | Decided which lines share a row (deleted lines, split/merge rows) **and** drew them with ANSI codes | The same row layout for a `TableView`/`ListView`, plus "which row shows line X" to scroll both panes together | **`DiffRows`** + **`DiffRow`**: layout and indexes only. `DiffView` now only draws |
| Colour constants in `DiffView` | ANSI colours and marker characters | The same mapping as CSS classes and colours | **`ChangeStyle`**: marker, ANSI code, text/background hex and `cssClass()` for each change type |
| `LineMapper.Config` | Public tunable fields | A settings dialog | Kept as it is, and passed through `DiffSession.compare(..., settings, ...)`. New fields: `shortlist`, `gapTableMaxCells` |
| `LineMapper` working fields | Instance state for one run | Runs on a worker thread | **Not thread-safe**. `DiffSession` creates a new mapper for every run, and a finished session is read-only |
| `Mapping` (scores, `stage`) | Per-line details | A details panel ("why were these two lines matched?") | Kept. New `cosmetic` flag for comment-only changes |
| `Result.stageCounts` | Printed with `--stats` | Status bar | Kept. New `stepMillis` and `levenshteinCalls` |
| `XmlIO.write` | XML to a file or stdout | "Export XML…" menu | `DiffSession.writeXml(OutputStream)` |
| `SourceFile.raw` | Line text | Cell text | Kept. New `language`, `kinds` and `codeOnly` for highlighting |
| `Evaluate` | Accuracy on the test cases | Not part of the UI | Stays a command-line developer tool. `SelfTest` was added next to it |

## 2. Planned screen (not built)

```
+-----------------------------------------------------------------------------------+
| [Open old…] [Open new…] [Swap] [Compare]   Language: Java (extension)   [Export] |
+--------------------------------------+--------------------------------------------+
| OLD  Parser.java                     | NEW  Parser.java                           |
|  3 ~ String trimmed = …; int value…  |  3 ~ String trimmed = input.trim();        |
|                                      |  4 ~ int value = …   (split from old 3)    |
|  7 - log("parsed " + value);         |                                            |
|                                      |  8 + metrics.increment("parse.count");     |
+--------------------------------------+--------------------------------------------+
| Details: old 3 -> new 3, modified, step 2-gap-split, text 1.00, context 0.95      |
| 10 unchanged  3 modified  0 moved  1 deleted  1 added       mapped in 12 ms       |
+-----------------------------------------------------------------------------------+
```

- **Two panes, one list.** Both panes show `session.rows()` and scroll together. Each pane uses its own cell factory to show the old or new side of a `DiffRow`. Cell styles come from `row.style().cssClass()`.
- **Click to jump.** Clicking old line *i* calls `partnerOfOld(i)`, then `rowOfNew(...)`, and selects and highlights that row. The reverse direction uses `partnerOfNew`.
- **Filters.** "Hide unchanged rows" and "Hide comment-only changes" are list filters on `row.type` and `row.cosmetic`; the algorithm doesn't need to run again.
- **Syntax highlighting.** Use `Language.keywords` to colour keywords, and `CommentScanner` to find comments and strings. A RichTextFX `CodeArea`, or `TextFlow` cells, would be needed for colour within a line.
- **Settings.** Bind a small form to the fields of `LineMapper.Config`.

## 3. Threading sketch (for the JavaFX phase)

```java
Task<DiffSession> task = new Task<>() {
    @Override protected DiffSession call() throws Exception {
        return DiffSession.compare(oldPath, newPath, settings, new ProgressListener() {
            public void step(int i, int total, String name) { updateMessage(name); updateProgress(i, total); }
            public boolean isCancelled() { return Task.this.isCancelled(); }   // the Task's own cancel flag
        });
    }
};
task.setOnSucceeded(e -> showSession(task.getValue()));   // runs on the JavaFX thread
new Thread(task, "line-d-mapper").start();
```

## 4. Open questions for the group

1. A `TableView` with two columns, or two `ListView`s with linked scrolling? `TableView` keeps rows aligned automatically.
2. Should RichTextFX be added for colour within a line (keywords, comments), or are plain coloured rows enough for the course?
3. Should comment-only changes be hidden by default?
