# **Line-D**
*A file change and version tracking application in Java*
---

**University of Windsor, COMP 3110 Group Project.** `Fall 2026`

## Group Members
| Name | Github username |
| --- | --- |
| `Gregory Eloi` | `@HalfasleepDev` |
| `Kaitlyn Carbonaro` | `@hoadi` |
| `Tanner Beausoleil` | `@SomeRando9843` |
| `Lucas Hoogstra` | `@LucasH-uwin` |
| `Jack Hatch` | `@Hatchet09` |

[Powerpoint Introduction] (docs/powerpoint/Introductions.pptx)
https://uwin365-my.sharepoint.com/:p:/g/personal/hoogstrl_uwindsor_ca/cQpG3Hm7jyUyT5O5P71MPQCDEgUD7URoy-s5HSIQ2SI2zHZFag

---

Line-D is a line-level diff tool that tracks **where each line went** between two versions of a file. It finds lines that were moved, edited, split into several lines or merged into one, and it can tell a code change apart from a comment-only edit. 

The repository holds three engine prototypes and **Line-D App v0.1**, a JavaFX desktop app.

![Line-D comparing two versions of a file](docs/gifs/compare.gif)

---

## Contents
 
- [Demo](#demo)
- [Requirements](#requirements)
- [How to run the app](#how-to-run-the-app)
<!--
- [How to run the tests and evaluation](#how-to-run-the-tests-and-evaluation)
- [Project layout](#project-layout)
- [How matching works](#how-matching-works)
- [Results](#results)
- [Known limits](#known-limits)
- [Roadmap](#roadmap)
-->
---

## Demo
 
### Setting up a tracked folder
Pick a folder to track and set the name this computer will use for its changes.
 
![Setup page](docs/gifs/setup.gif)
 
### Comparing two versions
Side-by-side diff with syntax highlighting. Added, deleted, edited, moved, split and merged lines each have their own style. Use **Previous / Next** to move between changes.
 
![Diff screen](docs/gifs/compare.gif)
 
### Click-to-jump
Click a line to highlight it and its partner(s) on the other side, including every part of a split or merge. The status bar shows why the lines were matched: match type, text and context scores, and the algorithm step that found the match.
 
![Click-to-jump](docs/gifs/click-to-jump.gif)
 
### Hiding comment-only changes
Tick **Hide comment-only changes** in the status bar to hide edits that only touch comments or blank lines. The change counts and Previous / Next skip them as well. The setting is remembered.
 
![Hide comment-only changes](docs/gifs/hide-comments.gif)
 
### History and XML export
Every saved version is kept in the tracked folder's history. **Export XML…** in the compare header writes the current line mapping to an XML file.
 
![History and export](docs/gifs/history-export.gif)

### Identification of Bug-Introducing Changes
To use the Bug Analyser, select the version just before the fix; the latest version is treated as the fixed one. Then click **Bug analyser**. It is available only when the two versions are next to each other in the history.

![Bug Analyser](docs/gifs/bug-analyser.gif)

---

## Requirements
 
| | Version |
|---|---|
| Java (JDK) | 17 |
| JavaFX | 21 |
| Maven | needed for `mvn javafx:run` |
 
No other libraries are used: there is no git dependency and no third-party diff library.
 
If you run without Maven, download the JavaFX 21 SDK and point `PATH_TO_FX` at its `lib` folder:
 
```bash
# macOS / Linux
export PATH_TO_FX=/path/to/javafx-sdk-21/lib
 
# Windows (PowerShell)
$env:PATH_TO_FX = "C:\path\to\javafx-sdk-21\lib"
```
 
---
 
## How to run the app
 
```bash
cd Line-D/APP
mvn javafx:run
```
 
The main class is `LinedApp`.
 
### First launch
1. Enter the name this computer will use. It's saved in `~/.Line-D/profile.properties`, and you set it **once per computer**.
2. Choose the folder you want to track.
3. Open a file and compare any two versions of it.
 
### Where data is stored
- **History** is kept inside the tracked folder, in `.Line-D/`, with a full copy of each version.
- If the tracked folder is a git repository, the app offers to add `.Line-D/` to `.gitignore`.
- **Edits made while the app was closed** are recorded the next time it starts. They're saved under this computer's name, with the file's modification time and the note *"Changed while Line-D was closed"*.

<!--
---

## How to run the tests and evaluation
 
### App tests
Run these from `Line-d/APP`:
 
| Test | What it checks | Status |
|---|---|---|
| `TrackerTest` | History tracking (20 checks) | All passing |
| `SyntaxTest` | Syntax highlighting (19 checks) | All passing |
 
`DemoData` builds the demo history used in the screenshots and GIFs.
 
TODO: add the exact command used to run TrackerTest, SyntaxTest and DemoData.
 
### Accuracy evaluation
Each prototype has its own copy of `DatasetEval.java`.
 
**Accuracy** = correct mappings / ground-truth mappings × 100.
 
Two datasets are used:
- **Original:** 13 hand-written cases (185 mappings).
- **Reiss / Eclipse benchmark:** `Dataset/EvaluationDataset.zip`, 23 tests, 28 comparisons, VERSION ≥ 2 only (298 mappings).
 
TODO: add the exact command used to run DatasetEval.
 
---
## Project layout
 
```
Line-d/
├── APP/                     Line-d App v0.1 (JavaFX, main class LinedApp)
├── Prototypes/
│   ├── Prototype1/          LCS + similarity matching, XML output
│   ├── Prototype2/          Significant-line LCS, gap matching, split/merge
│   └── Prototype3/          P2 matching in linear space, SimHash shortlist,
│                            language detection, UI scaffolding
└── Dataset/
    └── EvaluationDataset.zip
```
 
The app's engine is a copy of Prototype 3's code with no changes. The app adds history tracking (`Tracker`), syntax highlighting (`SyntaxHighlighter`, `CodeLine`) and the JavaFX UI on top of it.
 
---
 
## How matching works
 
| | Prototype1 | Prototype2 | Prototype3 |
|---|---|---|---|
| Matching | LCS on all lines, then a similarity search over the whole file (0.6 text + 0.4 context) | LCS on significant lines only, with braces and blank lines attached to their owner line. Matches in order inside each gap first, then across the whole file with stricter thresholds. Detects splits and merges. | Same as Prototype2 |
| Memory | O(n × m) LCS table; a 20k-line file needs more than 512 MB | Same table, smaller because braces are left out | Hirschberg linear-space LCS, with context computed on demand: **48 MB** for 20k lines |
| Speed | — | — | A SimHash shortlist (K = 12) cuts the whole-file step from **36 s to 0.3 s** on a heavily restructured 20k-line file, with the same accuracy |
 
Prototype3 also detects **19 languages** plus plain text. Its comment scanner flags edits that only change comments or blank lines as `cosmetic`.
 
---
 
## Results
 
| Dataset | Prototype1 | Prototype2 | Prototype3 |
|---|---|---|---|
| Original (185 mappings) | 92.43% | 98.92% | 98.92% |
| Reiss / Eclipse (298 mappings) | 81.88% | 88.59% | 88.59% |
| **Combined (483 mappings)** | **85.92%** | **92.55%** | **92.55%** |
 
Prototype3 gives exactly the same answers as Prototype2 on both datasets. It is faster and uses far less memory. Prototype2 also scored 100% on 4 held-out hand cases.
 
**Where it struggles:**
- **DialogCustomize:** Prototype2/Prototype3 drop from 8/8 to 4/8, because after a large insertion the gap matching works in the wrong gap.
- **TabFolder, DoubleCache:** these contain 6-line merges, and `maxJoin` is 3.
- **ASTResolving:** among the hardest cases.
- The benchmark's ground truth has 2 wrong VERSION 1 entries (FontData 104, SaveManager 217).
 
---
 
## Known limits
 
- Two blank lines next to moved methods can be ambiguous.
- The SimHash shortlist still compares fingerprints for every leftover pair. LSH banding would fix this.
- Weights and thresholds haven't been tuned yet.
- The language-detection samples were written by the team.
- **App v0.1** doesn't detect file renames and can't switch between names on one computer.
 
---
 
## Roadmap
 
- Rename detection in the app
- Bug analyser for tracing possible bug-fix sources
- A test set built from real commits, for tuning weights and thresholds
- LSH banding for the SimHash shortlist
-->
