# Line-d — Prototype 3

Prototype 3 keeps Prototype 2's mapping results and makes the tool scale and ready for a UI. Like the earlier prototypes, it maps every line of an old version of a file to its line in the new version (or `-1` if deleted), shows both files side by side in the terminal, and writes the mapping as XML.

What it adds:

- a linear-memory LCS, so 20,000-line files fit in 48 MB
- a SimHash shortlist, which makes the whole-file step about 100 times faster on heavily changed files
- detection of the language (19 languages or plain text) and comments, so comment-only edits are flagged `cosmetic`
- classes that separate the work from the terminal output, so a JavaFX UI can be added later ([UI_SCAFFOLDING.md](UI_SCAFFOLDING.md))

The report is one page: [Prototype3_Report.pdf](Prototype3_Report.pdf).

**Results:** 98.92% on the original dataset, 88.59% on the new dataset and 92.55% combined. Accuracy is the same as Prototype 2, but the new dataset runs about 2.5 times faster (see [Test results](#test-results)).

---

## How to run

**Requirements:** JDK 17 or newer. JavaFX is not used yet, so plain `javac`/`java` is enough. (The `pom.xml` still lists JavaFX 21 for the planned UI.) Python 3 is needed only for `tools/benchmark.py`.

Run every command from this folder (`Prototypes/Prototype3`).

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

### Compare two files and other tools

```sh
java -cp out Main old.java new.java [mapping.xml]    # side-by-side view + XML
java -cp out Main --stats old.java new.java          # also time per step and number of Levenshtein calls
java -cp out Main --shortlist=0 old.java new.java    # SimHash off: compare every pair, as in Prototype 2
java -cp out Main --quiet old.java new.java m.xml    # no view (large files)
java -cp out Main --no-color old.java new.java       # no colours
java -cp out Main                                    # no arguments: testdata/ cases (old format) + demo
java -cp out SelfTest                                # Hirschberg, comment scanner and language checks
python3 tools/benchmark.py --p2 ../Prototype2/out    # large-file speed and memory benchmark
```

With Maven: `mvn javafx:run -Djavafx.args="old.java new.java mapping.xml"`.

XML additions compared with Prototype 2:

```xml
<lineMapping oldFile="Old.java" newFile="New.java" oldLines="6" newLines="6" language="java" languageSource="extension">
  <line old="2" new="2" type="modified" score="0.879" cosmetic="true"/>   <!-- only the comment changed -->
  <line old="3" new="-1" type="deleted" cosmetic="true"/>                 <!-- a comment line was removed -->
  <line old="5" new="5" type="modified" score="0.915"/>                   <!-- a real code change -->
  <added new="4" cosmetic="true"/>
</lineMapping>
```

---

## Techniques used

The mapping still uses Prototype 2's five steps. `LineMapper.map()` is at [LineMapper.java#L119](src/main/java/LineMapper.java#L119).

| Step / part | Technique | Code |
|---|---|---|
| 1. Anchors | LCS of significant lines (lines with a letter or digit), now with **Hirschberg's linear-space algorithm**. Matching lines at the start and end are trimmed first. The algorithm then finds the middle split point with one forward and one backward DP row, and recurses on both halves. Small sub-problems (≤ 2²⁰ cells) use the full table. Memory is O(n + m); time stays O(n × m). | `step1Anchors` [LineMapper.java#L160](src/main/java/LineMapper.java#L160), `LcsDiff.lcs` [LcsDiff.java#L34](src/main/java/LcsDiff.java#L34), `hirschberg` [#L53](src/main/java/LcsDiff.java#L53), `forwardRow`/`backwardRow` [#L78](src/main/java/LcsDiff.java#L78), `quadratic` [#L115](src/main/java/LcsDiff.java#L115) |
| 2. Gap-local matching | In-order alignment with split/merge detection, as in Prototype 2. A gap whose table would exceed 250,000 cells falls back to the shortlisted greedy matching (linear memory, no split/merge). | `step2GapAlign` [LineMapper.java#L196](src/main/java/LineMapper.java#L196), fallback [#L204](src/main/java/LineMapper.java#L204) |
| 3. Global matching | Greedy best-first matching across the file with stricter thresholds. **SimHash shortlist:** each line has a 64-bit SimHash fingerprint built from 3-character shingles hashed with FNV-1a. For each old line, only the K = 12 new lines with the smallest Hamming distance get the costly Levenshtein comparison. | `step3Global` [#L344](src/main/java/LineMapper.java#L344), `greedyMatch` [#L355](src/main/java/LineMapper.java#L355), `SimHash.of` [SimHash.java#L24](src/main/java/SimHash.java#L24), `SimHash.nearest` [#L63](src/main/java/SimHash.java#L63) |
| 4. Low-information lines | Braces and blank lines are attached to their owner line and matched by indent key, then by text, as in Prototype 2. | `step4LowInfo` [LineMapper.java#L387](src/main/java/LineMapper.java#L387) |
| 5. Classification | unchanged / modified / moved / moved-modified, plus a **`cosmetic`** flag when the code without comments is identical. | `step5Build` [#L459](src/main/java/LineMapper.java#L459), cosmetic test [#L481](src/main/java/LineMapper.java#L481) |
| On-demand context | Context token bags are built and cached only for lines that are actually compared, not for every line up front. | `ctxOld`/`ctxNew` [LineMapper.java#L533](src/main/java/LineMapper.java#L533), `contextOf` [#L545](src/main/java/LineMapper.java#L545) |
| Language detection | Detects the language from the file extension; if that fails, from the shebang line, and then by scoring regex patterns on the content. 19 languages or plain text. Each language records its comment syntax, quote characters and keywords. | `LanguageDetector.detect` [LanguageDetector.java#L120](src/main/java/LanguageDetector.java#L120), `byContent` [#L136](src/main/java/LanguageDetector.java#L136), `Language` [Language.java](src/main/java/Language.java) |
| Comment scanning | A per-line scanner that follows strings and block comments across lines. It labels each line blank, comment, code or code+comment, and keeps a code-only version of the line. | `CommentScanner` [CommentScanner.java#L23](src/main/java/CommentScanner.java#L23), `scanLine` [#L29](src/main/java/CommentScanner.java#L29), `LineKind` [LineKind.java](src/main/java/LineKind.java) |
| UI scaffolding | `DiffSession` is one comparison: rows, partner lookups and XML export. `DiffRows`/`DiffRow` hold the side-by-side layout. `ChangeStyle` holds colours and CSS classes. `ProgressListener` handles progress and cancelling on a background thread. | `DiffSession.compare` [DiffSession.java#L45](src/main/java/DiffSession.java#L45), `DiffRows.build` [DiffRows.java#L46](src/main/java/DiffRows.java#L46), `ChangeStyle.of` [ChangeStyle.java#L45](src/main/java/ChangeStyle.java#L45), progress/cancel hooks [LineMapper.java#L567](src/main/java/LineMapper.java#L567) |
| Similarity | `0.6 × Levenshtein + 0.4 × context cosine`, as in Prototypes 1 and 2. | `Similarity` [Similarity.java#L32](src/main/java/Similarity.java#L32), `Config` [LineMapper.java#L39](src/main/java/LineMapper.java#L39) |
| Evaluation | `DatasetEval` scores both datasets. `SelfTest` checks Hirschberg against the full table, the comment scanner, and language detection on `testdata_languages/`. | [DatasetEval.java](src/main/java/DatasetEval.java), `SelfTest` [SelfTest.java#L25](src/main/java/SelfTest.java#L25) |

Comments follow one style in all three prototypes: a Javadoc header on each class, a `//` comment above each method and each logical block, and short aligned comments at the end of imports, fields and simple statements.

---

## Changes

### Compared with Prototype 2

| Prototype 2 | Prototype 3 | Effect |
|---|---|---|
| Full O(n × m) LCS table | Hirschberg linear-space LCS | 20,000-line comparison in 48 MB (Prototype 2 ran out of memory at 512 MB) |
| Context bags built for every line before matching | Built only when a line is compared, then cached | Less memory on large files |
| Step 3 computes Levenshtein for every leftover pair | SimHash shortlist, K = 12 | Step 3 on a heavily restructured 20,000-line file: 36.4 s → 0.28 s, same accuracy (81.6%) |
| Step 2 always builds the full gap table | Greedy fallback above 250,000 cells | No memory blow-up when a whole file is rewritten |
| No idea of language or comments | `Language`, `LanguageDetector`, `CommentScanner`, `cosmetic` flag | Comment-only edits can be ignored later (for example, when finding bug-introducing changes) |
| `Main.show()` did loading, mapping and printing together | `DiffSession`, `DiffRows`, `ChangeStyle`, `ProgressListener` | A JavaFX UI can reuse everything; see [UI_SCAFFOLDING.md](UI_SCAFFOLDING.md) |

Mapping decisions are unchanged: on both datasets Prototype 3 gives exactly the same answers as Prototype 2 (the two results files are identical except for the run time).

### For this step

- **Added `DatasetEval.java`**, which evaluates on the original dataset and on the new dataset ([../../Dataset](../../Dataset/README.md)) and prints the results in one common format. The same file is used in all three prototypes. The algorithm itself is **unchanged**.
- **Reformatted the comments** in every source file to that style. For Prototypes 2 and 3, this replaced the end-of-line comment on every line and the `// ----` separators. For Prototype 1, member Javadocs became `//` comments, and short comments were added where methods and imports had none. Only comments and blank lines changed: with comments removed, the code is identical, and the test results are the same.
- **Re-ran the old tests in the new format** (Total / Correct / Incorrect / Accuracy). The earlier output file is kept in [results/previous_format/](results/previous_format/). The benchmark and self-test outputs are unchanged.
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

The 36 incorrect mappings break down as 13 mapped to the wrong line, 15 marked deleted when they were not, and 8 matched when they should have been deleted. Mapping all 28 comparisons of the new dataset (plus the 23 identity checks) took 1.9 s, against 4.8 s for Prototype 2 and 5.6 s for Prototype 1 (same machine, one run each).

### New dataset, per test

| Case | Total | Correct | Incorrect | Accuracy | wrong line | missed | false match |
|---|---:|---:|---:|---:|---:|---:|---:|
| ASTResolving (1->2) | 18 | 14 | 4 | 77.78% | 2 | 2 | 0 |
| ArrayReference (1->2) | 12 | 11 | 1 | 91.67% | 0 | 1 | 0 |
| BaseTypes (1->2 ... 1->7) | 60 | 60 | 0 | 100.00% | 0 | 0 | 0 |
| BuildPathsPropertyPage (1->2) | 13 | 10 | 3 | 76.92% | 0 | 2 | 1 |
| CPListLabelProvider (1->2) | 12 | 11 | 1 | 91.67% | 0 | 0 | 1 |
| CompilationUnitDocumentProvider (1->2) | 17 | 16 | 1 | 94.12% | 1 | 0 | 0 |
| DeltaProcessor (1->2) | 12 | 10 | 2 | 83.33% | 0 | 0 | 2 |
| DialogCustomize (1->2) | 8 | 4 | 4 | 50.00% | 4 | 0 | 0 |
| DirectoryDialog (1->2) | 3 | 3 | 0 | 100.00% | 0 | 0 | 0 |
| DoubleCache (1->2) | 12 | 6 | 6 | 50.00% | 0 | 6 | 0 |
| FontData (1->2) | 14 | 11 | 3 | 78.57% | 3 | 0 | 0 |
| GC (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| GC2 (1->2) | 11 | 11 | 0 | 100.00% | 0 | 0 | 0 |
| JavaCodeScanner (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| JavaModelManager (1->2) | 6 | 6 | 0 | 100.00% | 0 | 0 | 0 |
| JavaPerspectiveFactory (1->2) | 8 | 8 | 0 | 100.00% | 0 | 0 | 0 |
| PluginSearchScope (1->2) | 8 | 8 | 0 | 100.00% | 0 | 0 | 0 |
| RefreshLocal (1->2) | 6 | 6 | 0 | 100.00% | 0 | 0 | 0 |
| ResourceCompareInput (1->2) | 15 | 14 | 1 | 93.33% | 1 | 0 | 0 |
| ResourceInfo (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| SaveManager (1->2) | 6 | 5 | 1 | 83.33% | 0 | 0 | 1 |
| TabFolder (1->2) | 12 | 6 | 6 | 50.00% | 2 | 2 | 2 |
| asdf (1->2) | 6 | 5 | 1 | 83.33% | 0 | 0 | 1 |
| **TOTAL** | **298** | **264** | **34** | **88.59%** | 13 | 13 | 8 |

*wrong line*: mapped to a different line. *missed*: said deleted, but the line still exists. *false match*: matched a line that was really deleted. The six BaseTypes versions are combined in one row; each is listed in the results file. As a sanity check each file was also mapped to itself (VERSION 1): 246 of 248 correct, and the 2 misses are errors in the ground truth (see [Dataset/README.md](../../Dataset/README.md#known-issues-in-the-ground-truth)). These are not counted above.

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

### What the new dataset shows

- **The speed-ups don't cost accuracy on real code.** With the SimHash shortlist and Hirschberg, every one of the 298 answers is the same as Prototype 2's.
- **The new dataset's files are small** (11 to 2,208 lines), so the memory and speed gains matter less here than on the 20,000-line synthetic benchmark ([results/benchmark.txt](results/benchmark.txt)).
- **The remaining errors are Prototype 2's.** Only the last 3 lines of a 6-line statement can be merged (DoubleCache). Step 2 can match inside the wrong gap after a large insertion and reordering (DialogCustomize). Crossing moves with renames (TabFolder) and `if` → `switch` rewrites (ASTResolving) are still hard. See [Prototype 2's README](../Prototype2/README.md#what-the-new-dataset-shows) for details.

---

## Layout

```
pom.xml, Prototype3_Report.pdf, UI_SCAFFOLDING.md
src/main/java/
  Main.java             command line (uses DiffSession)
  DatasetEval.java      evaluation on both datasets (new in this step)
  DiffSession.java      [UI] one comparison: rows, partners, language, XML export
  DiffRows.java         [UI] side-by-side row layout + row indexes
  DiffRow.java          [UI] one row
  ChangeStyle.java      [UI] marker / ANSI / CSS class / colours per change type
  ProgressListener.java [UI] progress + cancel hook for a background task
  DiffView.java         terminal renderer
  LineMapper.java       the 5-step algorithm (+ SimHash shortlist, gap fallback, timings)
  LcsDiff.java          Hirschberg linear-space LCS
  SimHash.java          64-bit SimHash fingerprints, nearest-K by Hamming distance
  Language.java         languages: comment syntax, quotes, keywords
  LanguageDetector.java extension / shebang / content scoring
  CommentScanner.java   code vs comment per line;  LineKind.java
  SourceFile.java, Similarity.java, Mapping.java, ChangeType.java, XmlIO.java
  Evaluate.java         old per-case evaluator used by Main;  SelfTest.java
testdata/               13 mapping cases (10-13 held-out)
testdata_languages/     21 labelled language samples
results/                evaluation_results.txt (this step), self-test, benchmark, sample mapping
results/previous_format/  the earlier evaluation output
tools/                  make_cases.py, synthetic.py, benchmark.py
```
