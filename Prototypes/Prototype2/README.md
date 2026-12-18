# Line-d — Prototype 2

Prototype 2 maps every line of an old version of a file to its line in the new version (or `-1` if deleted), shows both files side by side in the terminal, and writes the mapping as XML. Compared with Prototype 1, it treats braces and blank lines separately, looks for modified lines near their old position before searching the whole file, and detects lines that were split or merged. It has no UI.

The report is [Prototype2_Report.pdf](Prototype2_Report.pdf). It covers the methods, the comparison with Prototype 1, and what could and could not be improved.

**Results:** 98.92% on the original dataset, 88.59% on the new dataset and 92.55% combined (see [Test results](#test-results)).

---

## How to run

**Requirements:** JDK 17 or newer. JavaFX is not used yet, so plain `javac`/`java` is enough. (The `pom.xml` still lists JavaFX 21 so the build matches the later UI.)

Run every command from this folder (`Prototypes/Prototype2`).

### Build

```sh
javac -d out src/main/java/*.java
```

With Maven, `mvn compile` builds the same classes into `target/classes`. Use `-cp target/classes` in place of `-cp out` below.

### Run the evaluation on both datasets

```sh
java -Xmx1g -cp out DatasetEval                 # per-case tables + summary table
java -Xmx1g -cp out DatasetEval --mismatches    # also list every wrong mapping
```

By default `DatasetEval` reads `../../Dataset/original` and `../../Dataset/new`. You can pass other folders: `java -cp out DatasetEval <originalDir> <newDir>`. The saved output is [results/evaluation_results.txt](results/evaluation_results.txt).

### Compare two files

```sh
java -cp out Main old.java new.java                 # side-by-side view, then the XML
java -cp out Main old.java new.java mapping.xml     # side-by-side view, XML written to a file
java -cp out Main --no-color old.java new.java      # no ANSI colours (NO_COLOR also works)
java -cp out Main                                   # no arguments: testdata/ cases (old format) + demo view
```

With Maven: `mvn javafx:run -Djavafx.args="old.java new.java mapping.xml"`. The view takes its width from the `COLUMNS` environment variable (default 160).

The view marks each line with a colour and a character: `~` modified, `>` moved, `*` moved and modified, `-` deleted, `+` added.

XML output:

```xml
<lineMapping oldFile="old.java" newFile="new.java" oldLines="14" newLines="15">
  <summary unchanged="10" modified="3" moved="0" moved-modified="0" deleted="1" added="1"/>
  <line old="3" new="3" type="modified" score="0.955" splitInto="4"/>
  <line old="7" new="-1" type="deleted"/>
  <added new="8"/>
</lineMapping>
```

---

## Techniques used

Everything runs from `LineMapper.map()` ([LineMapper.java#L93](src/main/java/LineMapper.java#L93)). The algorithm has five steps.

| Step | Technique | Code |
|---|---|---|
| Normalise | Lines are trimmed and their whitespace collapsed, as in Prototype 1. Each line also gets an *indent key* (indent width + text) and a flag for "low information" (no letter or digit: braces, blank lines, lone symbols). | `SourceFile` [SourceFile.java#L50](src/main/java/SourceFile.java#L50), `isLowInfo` [#L61](src/main/java/SourceFile.java#L61), `indentWidth` [#L71](src/main/java/SourceFile.java#L71) |
| 1. Anchors | LCS over the **significant** lines only (lines with a letter or digit). Braces and blank lines are left out so they can't pull the diff towards the wrong `}`. Every pair is **unchanged**. | `step1Anchors` [LineMapper.java#L124](src/main/java/LineMapper.java#L124), `significant` [#L455](src/main/java/LineMapper.java#L455), `LcsDiff.lcs` [LcsDiff.java#L17](src/main/java/LcsDiff.java#L17) |
| 2. Gap-local matching | The lines between two neighbouring anchors form a *gap*. Inside each gap, leftover lines are aligned **in order** with a small dynamic program, like sequence alignment. The same program may join 2 or 3 lines to detect a **split** (1 old → k new) or a **merge** (k old → 1 new), if that beats the 1:1 match by at least 0.05. | `gapsBetween` [#L143](src/main/java/LineMapper.java#L143), `step2GapAlign` [#L160](src/main/java/LineMapper.java#L160), split/merge options [#L187](src/main/java/LineMapper.java#L187) |
| 3. Global matching | Lines still unmatched are compared across the whole file, greedily, best score first, with stricter thresholds (score ≥ 0.6, text ≥ 0.7). This finds moved lines. | `step3Global` [#L301](src/main/java/LineMapper.java#L301), `pair` [#L446](src/main/java/LineMapper.java#L446) |
| 4. Low-information lines | Each run of braces and blank lines is attached to the significant line above it and matched to the run under that line's partner: first by indent key, then by text. Leftovers are matched inside their gap. A brace inherits "moved" from its owner line. | `step4LowInfo` [#L330](src/main/java/LineMapper.java#L330), `matchRuns` [#L354](src/main/java/LineMapper.java#L354), `matchLists` [#L362](src/main/java/LineMapper.java#L362) |
| 5. Classification | Same text or different text, and same gap or different gap, give unchanged / modified / moved / moved-modified. | `step5Build` [#L402](src/main/java/LineMapper.java#L402), `inSameGap` [#L388](src/main/java/LineMapper.java#L388) |
| Similarity | `0.6 × Levenshtein similarity + 0.4 × cosine similarity of the context` (token bags of the 4 significant lines above and below). | `Similarity` [Similarity.java#L32](src/main/java/Similarity.java#L32), `contexts` [LineMapper.java#L462](src/main/java/LineMapper.java#L462), `Config` [#L30](src/main/java/LineMapper.java#L30) |
| Output | Side-by-side terminal view with ANSI colours; XML via StAX, with `splitInto` for split lines. | `DiffView.print` [DiffView.java#L49](src/main/java/DiffView.java#L49), `XmlIO.write` [XmlIO.java#L35](src/main/java/XmlIO.java#L35) |
| Evaluation | `DatasetEval` runs the mapper on both datasets and applies the accuracy formula below. | [DatasetEval.java](src/main/java/DatasetEval.java) |

Comments follow one style in all three prototypes: a Javadoc header on each class, a `//` comment above each method and each logical block, and short aligned comments at the end of imports, fields and simple statements.

---

## Changes

### Compared with Prototype 1

| Prototype 1 | Prototype 2 | Why |
|---|---|---|
| LCS over all lines, braces and blank lines included | LCS over significant lines only; braces and blank lines are matched afterwards by their owner line (steps 1 and 4) | Identical `}` lines pulled the diff to the wrong brace (P1 errors in 02, 03, 05, 07) |
| One whole-file greedy pass for every leftover line | In-order matching inside each gap first (step 2), then a stricter whole-file pass (step 3) | Whole-file matching paired lines across unrelated methods and shuffled similar lines |
| One old line → one new line only | Split and merge detection, up to 3 lines | Line splits such as test 08 and RefreshLocal |
| Table printed to the terminal | Side-by-side coloured view (`DiffView`) | Easier to check the result by eye |

### For this step

- **Added `DatasetEval.java`**, which evaluates on the original dataset and on the new dataset ([../../Dataset](../../Dataset/README.md)) and prints the results in one common format. The same file is used in all three prototypes. The algorithm itself is **unchanged**.
- **Reformatted the comments** in every source file to that style. For Prototypes 2 and 3, this replaced the end-of-line comment on every line and the `// ----` separators. For Prototype 1, member Javadocs became `//` comments, and short comments were added where methods and imports had none. Only comments and blank lines changed: with comments removed, the code is identical, and the test results are the same.
- **Re-ran the old tests in the new format** (Total / Correct / Incorrect / Accuracy). The earlier output files are kept in [results/previous_format/](results/previous_format/).
- The compiled `out/` folder is not included (it is in `.gitignore`).

---

## Test results

Accuracy (%) = (number of correctly identified mappings / total number of ground-truth mappings evaluated) × 100

A mapping is correct when the tool gives the expected new line number, or `-1` when the line was really deleted.

| Dataset | Total | Correct | Incorrect | Accuracy |
|---|---:|---:|---:|---:|
| Original dataset (13 hand-made cases) | 185 | 183 | 2 | 98.92% |
| New dataset (Eclipse benchmark, 28 comparisons) | 298 | 264 | 34 | 88.59% |
| **Combined dataset** | **483** | **447** | **36** | **92.55%** |

The 36 incorrect mappings break down as 13 mapped to the wrong line, 15 marked deleted when they were not, and 8 matched when they should have been deleted. Prototype 1 had 68 incorrect mappings on the same data (85.92%).

### New dataset, per test

| Case | Total | Correct | Incorrect | Accuracy | wrong line | missed | false match | vs P1 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| ASTResolving (1->2) | 18 | 14 | 4 | 77.78% | 2 | 2 | 0 | 0 |
| ArrayReference (1->2) | 12 | 11 | 1 | 91.67% | 0 | 1 | 0 | −1 |
| BaseTypes (1->2 ... 1->7) | 60 | 60 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| BuildPathsPropertyPage (1->2) | 13 | 10 | 3 | 76.92% | 0 | 2 | 1 | −1 |
| CPListLabelProvider (1->2) | 12 | 11 | 1 | 91.67% | 0 | 0 | 1 | +1 |
| CompilationUnitDocumentProvider (1->2) | 17 | 16 | 1 | 94.12% | 1 | 0 | 0 | +1 |
| DeltaProcessor (1->2) | 12 | 10 | 2 | 83.33% | 0 | 0 | 2 | +1 |
| DialogCustomize (1->2) | 8 | 4 | 4 | 50.00% | 4 | 0 | 0 | −4 |
| DirectoryDialog (1->2) | 3 | 3 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| DoubleCache (1->2) | 12 | 6 | 6 | 50.00% | 0 | 6 | 0 | +4 |
| FontData (1->2) | 14 | 11 | 3 | 78.57% | 3 | 0 | 0 | +1 |
| GC (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| GC2 (1->2) | 11 | 11 | 0 | 100.00% | 0 | 0 | 0 | +1 |
| JavaCodeScanner (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| JavaModelManager (1->2) | 6 | 6 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| JavaPerspectiveFactory (1->2) | 8 | 8 | 0 | 100.00% | 0 | 0 | 0 | +6 |
| PluginSearchScope (1->2) | 8 | 8 | 0 | 100.00% | 0 | 0 | 0 | +5 |
| RefreshLocal (1->2) | 6 | 6 | 0 | 100.00% | 0 | 0 | 0 | +2 |
| ResourceCompareInput (1->2) | 15 | 14 | 1 | 93.33% | 1 | 0 | 0 | +2 |
| ResourceInfo (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 | 0 |
| SaveManager (1->2) | 6 | 5 | 1 | 83.33% | 0 | 0 | 1 | +2 |
| TabFolder (1->2) | 12 | 6 | 6 | 50.00% | 2 | 2 | 2 | 0 |
| asdf (1->2) | 6 | 5 | 1 | 83.33% | 0 | 0 | 1 | 0 |
| **TOTAL** | **298** | **264** | **34** | **88.59%** | 13 | 13 | 8 | **+20** |

*wrong line*: mapped to a different line. *missed*: said deleted, but the line still exists. *false match*: matched a line that was really deleted. *vs P1*: change in correct mappings compared with Prototype 1. The six BaseTypes versions are combined in one row; each is listed in the results file. As a sanity check each file was also mapped to itself (VERSION 1): 246 of 248 correct, and the 2 misses are errors in the ground truth (see [Dataset/README.md](../../Dataset/README.md#known-issues-in-the-ground-truth)). These are not counted above.

### Original dataset, per case

| Case | Total | Correct | Incorrect | Accuracy | wrong line | missed | false match |
|---|---:|---:|---:|---:|---:|---:|---:|
| 01_identical | 11 | 11 | 0 | 100.00% | 0 | 0 | 0 |
| 02_addition | 12 | 12 | 0 | 100.00% | 0 | 0 | 0 |
| 03_deletion | 19 | 19 | 0 | 100.00% | 0 | 0 | 0 |
| 04_modification | 17 | 17 | 0 | 100.00% | 0 | 0 | 0 |
| 05_movement | 14 | 13 | 1 | 92.86% | 0 | 1 | 0 |
| 06_whitespace | 9 | 9 | 0 | 100.00% | 0 | 0 | 0 |
| 07_mixed | 23 | 22 | 1 | 95.65% | 0 | 1 | 0 |
| 08_hard | 14 | 14 | 0 | 100.00% | 0 | 0 | 0 |
| 09_move_and_modify | 10 | 10 | 0 | 100.00% | 0 | 0 | 0 |
| 10_nested_blocks | 14 | 14 | 0 | 100.00% | 0 | 0 | 0 |
| 11_duplicates_and_move | 20 | 20 | 0 | 100.00% | 0 | 0 | 0 |
| 12_allman_braces | 10 | 10 | 0 | 100.00% | 0 | 0 | 0 |
| 13_extract_method | 12 | 12 | 0 | 100.00% | 0 | 0 | 0 |
| **TOTAL** | **185** | **183** | **2** | **98.92%** | 0 | 2 | 0 |

Cases 10–13 were written before Prototype 2's code (held-out cases). The two misses are ambiguous blank lines next to moved methods: the expected file accepts either of two new blank lines, and the tool marks them deleted.

### What the new dataset shows

- **In-order gap matching works on real edits.** JavaPerspectiveFactory and PluginSearchScope went from 2/8 and 3/8 to 8/8: lines with replaced literals or rewritten conditions are now paired in order, not shuffled between look-alike neighbours.
- **Split and merge detection helps, but stops at 3 lines.** RefreshLocal (a line split) is now 6/6. DoubleCache improved from 2/12 to 6/12: each six-line `System.arraycopy(...)` call became one line, and only the last 3 lines of each call can be joined (`maxJoin = 3`).
- **Regression: gap matching inside the wrong gap** (DialogCustomize, 8/8 → 4/8). About 220 lines were added above the method and other methods were reordered. The LCS lined up this part of the old file with a later stretch of the new file (new lines 1280–1420), so the method's real copy (new 1090–1103) was outside its gap. Step 2 runs before the whole-file step, so it paired the edited-looking lines with look-alikes in the wrong gap (`comboScope.deselectAll()` → `comboAction.deselectAll()`) before step 3 could reach the exact copies. Prototype 1 has no gap step: its single whole-file pass takes the best score first, and the exact copies win.
- **Still hard:** crossing moves with renamed variables (TabFolder, 6/12), `if`/`else if` chains turned into a `switch` (ASTResolving, 14/18), and heavily repeated code (FontData).

---

## Layout

```
pom.xml                  Maven build (Java 17, JavaFX 21 listed for the later UI, main class Main)
Prototype2_Report.pdf    the report
src/main/java/
  Main.java              entry point: old test run + demo, or compare two files
  DatasetEval.java       evaluation on both datasets (new in this step)
  LineMapper.java        the 5-step algorithm and its parameters
  DiffView.java          side-by-side terminal view
  SourceFile.java        loading, normalising, low-information lines, indent keys
  LcsDiff.java           longest common subsequence
  Similarity.java        Levenshtein and cosine similarity
  Mapping.java           one old -> new entry (with split parts)
  ChangeType.java        unchanged / modified / moved / moved-modified / deleted / added
  XmlIO.java             XML output, expected.xml input
  Evaluate.java          old per-case evaluator used by Main
testdata/                13 cases (10-13 held-out); tools/make_cases.py writes them
results/                 evaluation_results.txt (this step), large-file comparison, sample mapping
results/previous_format/ the earlier evaluation output and the Prototype 1 baseline
tools/synthetic.py       large-file test; compares prototypes on identical inputs
```
