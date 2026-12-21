# Line-D app — v0.1
---

This merges the prototypes with a JavaFX User Interface with folder tracking.

## How to Build and Run

Java 17, and JavaFX21 needed.

To run:
```sh
mvn javafx:run                                                       # start the app

export PATH_TO_FX=$(echo ~/javafx-sdk-21*/lib)                       # or with javac
javac --module-path "$PATH_TO_FX" --add-modules javafx.controls -d out src/main/java/*.java
cp src/main/java/line-d.css out/
java  --module-path "$PATH_TO_FX" --add-modules javafx.controls -cp out LinedApp
```

## How it works
**Profile is tied to one name per computer.** The name typed on the setup page is saved in `~/.line-d/profile.properties`, outside every project, with the last folder opened. Every version this computer records carries that name; the initials are shown top right. Line-d cannot see who edited a file, only whose Line-d recorded the save.

**Tracking a folder.**
1. Setup page: your name, the folder (Browse… or type a path), and the files to track. Hidden folders, `target/`, `build/`, `out/`, `node_modules/`, binary files and files over 5 MB are not listed. A folder with 10 files or fewer starts with everything ticked. In a git repository, Line-d offers to add `.line-d/` to `.gitignore`.
2. **Start tracking** creates `.line-d/` inside the folder and records **v1** of each file ("Started tracking").
3. While Line-d is open, a `WatchService` watches the folders that hold tracked files. Each file waits 500 ms after its last event (editors fire several events per save, or save through a temporary file and rename), then is read. A version is recorded only if its bytes changed (SHA-256).
4. **Changes made while Line-d was closed** are found on the next launch (file bytes differ from the latest version). They are recorded under this computer's name, with the file's modification time and the note "Changed while Line-d was closed".
5. Files tab in the sidebar: tick to start tracking a file, untick to stop. Stopping keeps the history, and ticking again continues it.
6. A tracked file that is deleted or renamed is shown as missing (red tab, status bar). Rename detection is not in v0.1.

**History inside the tracked folder.**

```
<folder>/.line-d/
  tracked.tsv                id <tab> active <tab> path            one line per file
  files/f1/versions.tsv      number, time, author, +, -, sha256, line ending, changed lines, note
  files/f1/v1.txt, v2.txt…   full copy of each version
```

Every version is a full copy, so comparing any two versions is one DiffSession.compare call.

### Screens

**Diff screen** (concept 3). History lists the open file's versions, newest first. Pick one, there or in the picker above the left pane, to compare it with the latest; by default the version before the latest is shown, and this follows new saves. A modified line counts as one removed (left, red) plus one added (right, green); a moved line is shown with `›` and is not counted. Previous / Next step through the change blocks. A grey dot on a tab means that file has new versions you have not looked at.

**Click-to-jump.** Click a line in either pane to highlight it and its partner in the other version: every part of a split line, and every old line of a merge. If the partner is off screen, the panes scroll to it. The status bar explains the match, e.g. `Old line 5 → new line 11 | modified, comment-only | text 0.68, context 0.63 | matched in step 2-gap`. For a deleted or added line, it says the line has no partner. Click the line again, or press Esc, to clear.

**Hide comment-only changes** (checkbox in the status bar, remembered in the profile). Uses Prototype 3's `cosmetic` flag, which marks edits that change only comments or blank lines. When ticked:
- a line whose comment changed is drawn as unchanged;
- comment-only or blank lines that were added or deleted are left out, and the real line numbers are kept, so the numbering skips them;
- the counts and Previous / Next ignore these edits, and the toolbar says how many are hidden (e.g. "4 comment-only hidden").

### History

Saves the line mapping of the two versions on screen with Prototype 3's XML writer, including `cosmetic="true"` flags, whatever the hide option is set to. The default name is like `Utils_v2-v3.xml`, and the folder last used is remembered.

### Sysntax highlighting

Both panes are coloured by `SyntaxHighlighter`, using the language Prototype 3 detects (the 19 languages in `Language`) and the same comment and string rules as `CommentScanner`, so `"http://x"` inside a string is not treated as a comment and a `/* ... */` comment is coloured on every line it covers. It colours keywords (from `Language.keywords`; SQL ignores case), type names (`String`, `HelloWorld`), strings, numbers, comments, annotations and decorators (`@Override`), HTML/XML tags and attributes, JSON keys, CSS properties and colours, and Markdown headings and `code`. Plain text is not coloured. The colours (lavender, blue, sand, pink, grey italic) stay clear of the diff's green and red so changes still stand out.

### Bug analyser (bonus)

The Bug analyser looks at a change made to fix a bug and traces the affected code through earlier saved versions. To use it, select the version just before the fix; the latest version is treated as the fixed one. Then click **Bug analyser**. It is available only when the two versions are next to each other in the history.

For each code line removed or changed by the fix, the Bug analyser checks earlier versions to find where that line was added or changed. It reports that version and line as a possible source, along with Line-d's saved author name and the line text. If the code was already present in v1, it reports that earlier history is unavailable instead of guessing.

**Example.** v1 contains `return value + 1;`; v2 changes it to `return value - 1;`; v3 adds a comment; and v4 restores `return value + 1;`. Comparing v3 with v4 should report v2 as a possible source.

**Evaluation.** `BugOriginTest` checks three example histories: finding v2 despite an intervening comment change, not blaming a later version when the bug is already present in v1, and ignoring a comment-only fix. All three checks pass. These small, controlled examples confirm the expected behavior, but do not show how accurate the Bug analyser is on real projects. That would require testing it against real bug fixes with known causes.

**Limitations.** A person must identify the bug fix, and the compared versions must be adjacent. The Bug analyser considers changed or removed code in one file; it can miss fixes that only add code or involve several files. It relies on line matching, which can make mistakes. If the saved history starts after the bug was introduced, it cannot identify the original change. The displayed author is the name saved by Line-d on that computer, not a verified source-control author. Treat results as clues to review, not proof.

## Files

| File | Role |
|---|---|
| `LinedApp` | Window, launch rules, setup → diff screen |
| `SetupView` | Setup page |
| `MainView` | Diff screen: top bar, History/Files sidebar, tabs, compare header, panes, status bar |
| `Ui`, `line-d.css` | Fonts, icons, colours (concept 3 tokens), time formats |
| `Profile` | The computer's name, last folder, hide option, last export folder |
| `FolderTracker` | Catch-up on launch, watching, debounce, recording versions |
| `VersionStore`, `TrackedFile`, `Version` | The `.line-d` history |
| `FolderScanner`, `TextFiles` | Which files can be tracked; reading, hashing, line splitting |
| `ChangeSummary` | +/− counts, change blocks, changed lines, red/green per side |
| `SyntaxHighlighter`, `CodeLine` | Coloured spans per line; drawing one coloured line in a pane |
| `BugOriginAnalyzer` | Core implementation used by the Bug analyser |
| `TrackerTest`, `SyntaxTest`, `BugOriginTest`, `DemoData`, `Snapshot` | Developer tools |
| `DiffSession`, `DiffRows`, `DiffRow`, `LineMapper`, `LcsDiff`, `SimHash`, `Similarity`, `SourceFile`, `Language`, `LanguageDetector`, `CommentScanner`, `LineKind`, `Mapping`, `ChangeType`, `ChangeStyle`, `ProgressListener`, `XmlIO` | Prototype 3 engine, copied unchanged |

## Tools
*(Assistance From AI)*
```sh
java -cp out TrackerTest                 # 20 checks of profile, history and folder watching (no UI)
java -cp out SyntaxTest                  # 19 checks of syntax highlighting (Java, Python, XML, JSON, SQL, CSS, plain text)
java -cp out BugOriginTest               # 3 synthetic checks of the Bug analyser
java -cp out DemoData ~/line-d-demo      # demo folder: the concept's HelloWorld history (3 authors, 5 versions),
                                         # and Utils.java v3 with comment-only edits to try the hide option
java ... -Dlined.home=/tmp/test-profile -cp out LinedApp                  # use a test profile instead of ~/.line-d
java ... -Dlined.snapshot=shot.png -Dlined.snapshot.delay=3000 -cp out LinedApp   # save a screenshot and quit
```