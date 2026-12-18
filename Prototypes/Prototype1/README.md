# Line-d — Prototype 1

Prototype 1 is a command-line tool that takes two versions of a file and maps every line of the old version to its line in the new version, or to `-1` if the line was deleted. It also reports added lines and labels each mapping as unchanged, modified, moved, moved-modified, deleted or added. The result is written as XML. It is plain Java (no libraries, no git, no diff library) and has no UI.

The full write-up of the method is in [REPORT.md](REPORT.md).

**Results:** 92.43% on the original dataset, 81.88% on the new dataset and 85.92% combined (see [Test results](#test-results)).

---

## How to run

**Requirements:** JDK 17 or newer. JavaFX is not used by this prototype, so plain `javac`/`java` is enough. (The `pom.xml` still lists JavaFX 21 so the build matches the later UI.)

Run every command from this folder (`Prototypes/Prototype1`).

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

### Map two files

```sh
java -cp out Main old.java new.java              # mapping table, then the XML
java -cp out Main old.java new.java mapping.xml  # mapping table, XML written to a file
java -cp out Main                                # no arguments: the 9 cases in testdata/ (old report format)
```

With Maven: `mvn javafx:run -Djavafx.args="old.java new.java mapping.xml"`.

Example output for `testdata/07_mixed`:

```xml
<lineMapping oldFile="old.java" newFile="new.java" oldLines="23" newLines="24">
  <summary unchanged="15" modified="2" moved="4" moved-modified="2" deleted="0" added="1"/>
  <line old="6" new="11" type="modified" score="0.762"/>
  <line old="20" new="6" type="moved" score="0.913"/>
  <added new="2"/>
</lineMapping>
```

**Large files:** the LCS table needs n × m memory. For files of about 20,000 lines, run with `java -Xmx3g`.

---

## Techniques used

The algorithm is a simplified version of the hybrid approach in LHDiff (Asaduzzaman et al., 2013): a standard diff first, then similarity matching for the lines the diff could not pair. Everything runs from `LineMapper.map()` ([LineMapper.java#L84](src/main/java/LineMapper.java#L84)).

| Step | Technique | Code |
|---|---|---|
| 0. Normalise | Each line is trimmed and runs of whitespace are collapsed to one space, so re-indentation and tabs vs spaces are not changes. Each line is also split into tokens (identifiers, numbers, punctuation). | `SourceFile.normalise` [SourceFile.java#L52](src/main/java/SourceFile.java#L52), `Similarity.tokenize` [Similarity.java#L17](src/main/java/Similarity.java#L17) |
| 1. Unchanged lines | Longest common subsequence (LCS) over the normalised lines, the core of Unix `diff`. Lines are turned into integer ids first, and the full O(n × m) table is filled. Every LCS pair is **unchanged** and becomes an *anchor*. | `LcsDiff.lcs` [LcsDiff.java#L18](src/main/java/LcsDiff.java#L18), pass 1 [LineMapper.java#L93](src/main/java/LineMapper.java#L93) |
| 2. Similar lines | Every leftover old line is scored against every leftover new line: `score = 0.6 × content + 0.4 × context`. *Content* is normalised Levenshtein similarity. *Context* is the cosine similarity of the token bags of the 4 non-blank lines above and below. Pairs are accepted greedily, best score first. Thresholds: score ≥ 0.5, content ≥ 0.4, and blank lines and braces need context ≥ 0.6. | pass 2 [LineMapper.java#L101](src/main/java/LineMapper.java#L101), `Similarity.levenshtein` [#L27](src/main/java/Similarity.java#L27), `Similarity.cosine` [#L54](src/main/java/Similarity.java#L54), `contexts` [LineMapper.java#L174](src/main/java/LineMapper.java#L174), parameters in `Config` [LineMapper.java#L24](src/main/java/LineMapper.java#L24) |
| 3. Classification | Same text or different text, and inside or outside the anchors around the old line, give unchanged / moved / modified / moved-modified. Old lines left over are **deleted** (`-1`); new lines nothing maps to are **added**. | pass 3 [LineMapper.java#L137](src/main/java/LineMapper.java#L137), `ChangeType` [ChangeType.java](src/main/java/ChangeType.java) |
| Output | XML through the JDK's StAX writer; `expected.xml` files are read with the DOM parser (DOCTYPE disabled). | `XmlIO.write` [XmlIO.java#L30](src/main/java/XmlIO.java#L30), `XmlIO.readExpected` [XmlIO.java#L78](src/main/java/XmlIO.java#L78) |
| Evaluation | `DatasetEval` runs the mapper on both datasets and applies the accuracy formula below. | [DatasetEval.java](src/main/java/DatasetEval.java) |

Comments follow one style in all three prototypes: a Javadoc header on each class, a `//` comment above each method and each logical block, and short aligned comments at the end of imports, fields and simple statements.

---

## Changes

Prototype 1 is the first prototype, so there is no earlier version to compare with. For this step:

- **Added `DatasetEval.java`**, which evaluates on the original dataset and on the new dataset ([../../Dataset](../../Dataset/README.md)) and prints the results in one common format. The same file is used in all three prototypes, so their numbers can be compared directly. The algorithm itself is **unchanged**.
- **Reformatted the comments** in every source file to that style. For Prototypes 2 and 3, this replaced the end-of-line comment on every line and the `// ----` separators. For Prototype 1, member Javadocs became `//` comments, and short comments were added where methods and imports had none. Only comments and blank lines changed: with comments removed, the code is identical, and the test results are the same.
- **Re-ran the old tests in the new format.** The original dataset now has all 13 hand-made cases, including the 4 cases written later for Prototype 2, so all three prototypes are scored on the same 185 lines. The earlier output (9 cases, `mapping`/`type` columns) is kept in [results/previous_format/](results/previous_format/).
- Removed the compiled `out/` folder from the repository (it is in `.gitignore`).

---

## Test results

Accuracy (%) = (number of correctly identified mappings / total number of ground-truth mappings evaluated) × 100

A mapping is correct when the tool gives the expected new line number, or `-1` when the line was really deleted.

| Dataset | Total | Correct | Incorrect | Accuracy |
|---|---:|---:|---:|---:|
| Original dataset (13 hand-made cases) | 185 | 171 | 14 | 92.43% |
| New dataset (Eclipse benchmark, 28 comparisons) | 298 | 244 | 54 | 81.88% |
| **Combined dataset** | **483** | **415** | **68** | **85.92%** |

The 68 incorrect mappings break down as 30 mapped to the wrong line, 20 marked deleted when they were not, and 18 matched when they should have been deleted.

### New dataset, per test

| Case | Total | Correct | Incorrect | Accuracy | wrong line | missed | false match |
|---|---:|---:|---:|---:|---:|---:|---:|
| ASTResolving (1->2) | 18 | 14 | 4 | 77.78% | 1 | 3 | 0 |
| ArrayReference (1->2) | 12 | 12 | 0 | 100.00% | 0 | 0 | 0 |
| BaseTypes (1->2 ... 1->7) | 60 | 60 | 0 | 100.00% | 0 | 0 | 0 |
| BuildPathsPropertyPage (1->2) | 13 | 11 | 2 | 84.62% | 0 | 0 | 2 |
| CPListLabelProvider (1->2) | 12 | 10 | 2 | 83.33% | 0 | 0 | 2 |
| CompilationUnitDocumentProvider (1->2) | 17 | 15 | 2 | 88.24% | 1 | 0 | 1 |
| DeltaProcessor (1->2) | 12 | 9 | 3 | 75.00% | 0 | 0 | 3 |
| DialogCustomize (1->2) | 8 | 8 | 0 | 100.00% | 0 | 0 | 0 |
| DirectoryDialog (1->2) | 3 | 3 | 0 | 100.00% | 0 | 0 | 0 |
| DoubleCache (1->2) | 12 | 2 | 10 | 16.67% | 0 | 10 | 0 |
| FontData (1->2) | 14 | 10 | 4 | 71.43% | 4 | 0 | 0 |
| GC (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| GC2 (1->2) | 11 | 10 | 1 | 90.91% | 0 | 0 | 1 |
| JavaCodeScanner (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| JavaModelManager (1->2) | 6 | 6 | 0 | 100.00% | 0 | 0 | 0 |
| JavaPerspectiveFactory (1->2) | 8 | 2 | 6 | 25.00% | 6 | 0 | 0 |
| PluginSearchScope (1->2) | 8 | 3 | 5 | 37.50% | 2 | 1 | 2 |
| RefreshLocal (1->2) | 6 | 4 | 2 | 66.67% | 2 | 0 | 0 |
| ResourceCompareInput (1->2) | 15 | 12 | 3 | 80.00% | 1 | 0 | 2 |
| ResourceInfo (1->2) | 13 | 13 | 0 | 100.00% | 0 | 0 | 0 |
| SaveManager (1->2) | 6 | 3 | 3 | 50.00% | 1 | 2 | 0 |
| TabFolder (1->2) | 12 | 6 | 6 | 50.00% | 2 | 2 | 2 |
| asdf (1->2) | 6 | 5 | 1 | 83.33% | 0 | 0 | 1 |
| **TOTAL** | **298** | **244** | **54** | **81.88%** | 20 | 18 | 16 |

*wrong line*: mapped to a different line. *missed*: said deleted, but the line still exists. *false match*: matched a line that was really deleted. The six BaseTypes versions are combined in one row; each version is listed separately in the results file. As a sanity check, each file was also mapped to itself (VERSION 1 in the ground truth): 246 of 248 are correct, and the 2 misses are errors in the ground truth itself (see [Dataset/README.md](../../Dataset/README.md#known-issues-in-the-ground-truth)). These are not counted above.

### Original dataset, per case

| Case | Total | Correct | Incorrect | Accuracy | wrong line | missed | false match |
|---|---:|---:|---:|---:|---:|---:|---:|
| 01_identical | 11 | 11 | 0 | 100.00% | 0 | 0 | 0 |
| 02_addition | 12 | 11 | 1 | 91.67% | 1 | 0 | 0 |
| 03_deletion | 19 | 17 | 2 | 89.47% | 0 | 1 | 1 |
| 04_modification | 17 | 17 | 0 | 100.00% | 0 | 0 | 0 |
| 05_movement | 14 | 12 | 2 | 85.71% | 2 | 0 | 0 |
| 06_whitespace | 9 | 9 | 0 | 100.00% | 0 | 0 | 0 |
| 07_mixed | 23 | 19 | 4 | 82.61% | 3 | 0 | 1 |
| 08_hard | 14 | 13 | 1 | 92.86% | 1 | 0 | 0 |
| 09_move_and_modify | 10 | 10 | 0 | 100.00% | 0 | 0 | 0 |
| 10_nested_blocks | 14 | 14 | 0 | 100.00% | 0 | 0 | 0 |
| 11_duplicates_and_move | 20 | 16 | 4 | 80.00% | 3 | 1 | 0 |
| 12_allman_braces | 10 | 10 | 0 | 100.00% | 0 | 0 | 0 |
| 13_extract_method | 12 | 12 | 0 | 100.00% | 0 | 0 | 0 |
| **TOTAL** | **185** | **171** | **14** | **92.43%** | 10 | 2 | 2 |

### What the new dataset shows

- **Multi-line statements joined into one line** (DoubleCache, 2/12): six old lines of one `System.arraycopy(...)` call become a single new line. Prototype 1 can only map one old line to one new line, so it marks the rest as deleted.
- **Lines that changed a lot** (JavaPerspectiveFactory 2/8, PluginSearchScope 3/8): string literals replaced by constants, or conditions rewritten. Pass 2 picks pairs by score alone and ignores line order, so in a block of similar lines (six `layout.addShowViewShortcut(...)` calls) the edited lines get shuffled between each other. Prototype 2's in-order gap matching fixes both of these tests.
- **Repeated code and crossing moves** (FontData, TabFolder): several near-identical lines compete, and greedy best-score-first matching sometimes takes the wrong copy.
- **Strong cases:** pure insertions or deletions around unchanged code (BaseTypes, GC, ResourceInfo, DialogCustomize) are mapped perfectly because the LCS anchors them.

---

## Layout

```
pom.xml              Maven build (Java 17, JavaFX 21 listed for the later UI, main class Main)
REPORT.md            full report: method, results, limits
src/main/java/
  Main.java          entry point: no arguments = old test run; two files = map them
  DatasetEval.java   evaluation on both datasets (new in this step)
  SourceFile.java    loads a file, normalises whitespace, tokenises lines
  LcsDiff.java       pass 1: longest common subsequence
  Similarity.java    Levenshtein and cosine similarity
  LineMapper.java    passes 1-3 and their parameters
  Mapping.java       one old -> new entry
  ChangeType.java    unchanged / modified / moved / moved-modified / deleted / added
  XmlIO.java         writes the mapping XML; reads expected.xml
  Evaluate.java      old per-case evaluator used by Main
testdata/            the 9 cases this prototype was built with
results/             evaluation_results.txt (this step), synthetic large-file test, sample mapping
results/previous_format/   the earlier evaluation output
tools/               make_cases.py (writes testdata), synthetic.py (large-file test)
```
