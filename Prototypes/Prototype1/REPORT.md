# Line-d — Prototype 1 Report

**Date:** 9 December 2026
**Goal of this prototype:** given two versions of a file, find which line in the new version each old line corresponds to (or `-1`), detect additions, deletions, modifications and movement, and output the mapping as XML. No UI, no git.

**Outcome in one line:** the approach works. It maps **92.2%** of lines correctly on nine hand-made test cases and **99.6–99.8%** on large synthetic files. Almost all errors come from three fixable causes: ambiguous duplicate lines such as `}`, pass 2 matching lines across unrelated methods, and no detection of a line split into two.

---

## 1. What was used

| Item | Choice |
|---|---|
| Language | Java 17 (JDK 17 or newer); the code itself only needs Java 11 features |
| Libraries | None. Only the JDK standard library; XML uses the built-in `javax.xml` (StAX writer, DOM reader) |
| Version control logic | None used. The diff is implemented from scratch (no git, no diff library) |
| Build | Same setup as our COMP3220 clinic project: `javac`/`java` with the JavaFX 21 SDK on the module path, or Maven (`pom.xml`, `mvn javafx:run`). JavaFX is on the module path but not used yet |
| Test harness | Custom `Evaluate` class plus hand-written `expected.xml` per case. A Python script generates large synthetic tests |

## 2. Method

The algorithm is a simplified version of the hybrid approach in LHDiff (Asaduzzaman et al., 2013): a standard diff first, then similarity matching for the lines the diff could not pair. It runs in four steps.

### Pass 0 — Normalise
Each line is trimmed and every run of whitespace is collapsed to one space. All comparisons use the normalised text, while the original text is kept for display. Each line is also split into tokens (identifiers, numbers, single punctuation characters) for the context measure.

*Effect:* re-indentation, tabs vs spaces and trailing spaces do not count as changes (test case 06).

### Pass 1 — Unchanged lines (LCS)
A longest-common-subsequence diff runs over the normalised lines, which is the core of Unix `diff`. Every line pair in the LCS is marked **unchanged** and becomes an *anchor*.
- The common prefix and suffix are matched first, so the O(n·m) dynamic-programming table only covers the part of the file that differs.
- Lines are mapped to integer ids before the DP, so the inner loop compares ints instead of strings.

### Pass 2 — Matching changed lines (similarity)
Every old line not matched in Pass 1 is compared to every new line not matched in Pass 1:

```
score = 0.6 × contentSim + 0.4 × contextSim
```

- **contentSim** = 1 − (Levenshtein distance / length of the longer line)
- **contextSim** = cosine similarity of the token counts of the 4 nearest non-blank lines above and the 4 below

A pair is a candidate only if:
- `score ≥ 0.5`
- `contentSim ≥ 0.4`, so a line cannot match only because its neighbours match
- for low-information lines (blank, `{`, `}`), `contextSim ≥ 0.6`

Candidates are accepted **greedily, highest score first**. A tie goes to the pair whose relative position in the file is closer. Each line can be used only once.

### Pass 3 — Classification
| Text after normalisation | New line still between the same Pass 1 anchors? | Type |
|---|---|---|
| Identical (Pass 1) | – | `unchanged` |
| Identical (Pass 2) | yes / no | `unchanged` / `moved` |
| Different (Pass 2) | yes / no | `modified` / `moved-modified` |
| Old line with no match | – | `deleted` (new = `-1`) |
| New line nothing maps to | – | `added` |

### Output
```xml
<lineMapping oldFile=".." newFile=".." oldLines="23" newLines="24">
  <summary unchanged="15" modified="2" moved="4" moved-modified="2" deleted="0" added="1"/>
  <line old="6" new="11" type="modified" score="0.762"/>
  <line old="20" new="6" type="moved" score="0.913"/>
  <added new="2"/>
</lineMapping>
```
One `<line>` is written for every old line, in order. `score` is only written for Pass 2 matches.

## 3. How it was evaluated

**A. Hand-made test cases (`testdata/`).** There are nine small Java file pairs, each built to test one thing. The expected mapping was written by hand from the intended edit *before* the tool was run, so the test is not circular. Where the correct answer is genuinely ambiguous (for example, which of two blank lines survived), the expected file lists alternatives (`new="10|14"`).

| Case | What it tests |
|---|---|
| 01_identical | no changes |
| 02_addition | an import, a method in the middle and a method at the end added |
| 03_deletion | a comment and a whole method removed |
| 04_modification | renamed field, changed constants, rewritten statements |
| 05_movement | a method moved from the bottom to the top |
| 06_whitespace | re-indented with tabs and extra spaces, plus one real change |
| 07_mixed | all four kinds of change in one realistic edit |
| 08_hard | a line split in two, a line replaced by unrelated code, heavy edits |
| 09_move_and_modify | lines reordered *and* edited at the same time |

Metrics:
- **mapping accuracy:** old lines given exactly the expected new line (or `-1`)
- **type accuracy:** for lines with an expected type, the type assigned
- errors are split into **wrong line**, **missed match** (should map, got `-1`) and **false match** (should be `-1`, got a line)

**B. Large synthetic files (`tools/synthetic.py`).** Real Java lines are repeated to 1,000, 5,000 and 20,000 lines. About 5% random edits are then applied (append a comment, rename an identifier, change a statement, delete a line, insert a line) while the script tracks where each line came from, which gives an exact ground truth at scale.

## 4. Results

### A. Hand-made cases (`results/evaluation.txt`)

| Case | Lines | Mapping | Type | Wrong | Missed | False |
|---|---:|---:|---:|---:|---:|---:|
| 01_identical | 11 | 100.0% | 100.0% | 0 | 0 | 0 |
| 02_addition | 12 | 91.7% | 100.0% | 1 | 0 | 0 |
| 03_deletion | 19 | 89.5% | 88.2% | 0 | 1 | 1 |
| 04_modification | 17 | 100.0% | 100.0% | 0 | 0 | 0 |
| 05_movement | 14 | 85.7% | 83.3% | 2 | 0 | 0 |
| 06_whitespace | 9 | 100.0% | 100.0% | 0 | 0 | 0 |
| 07_mixed | 23 | 82.6% | 77.8% | 3 | 0 | 1 |
| 08_hard | 14 | 92.9% | 100.0% | 1 | 0 | 0 |
| 09_move_and_modify | 10 | 100.0% | 100.0% | 0 | 0 | 0 |
| **Total** | **129** | **92.2%** | **92.9%** | **7** | **1** | **2** |

### B. Synthetic large files (`results/synthetic.txt`)

| Lines | Overall accuracy | Accuracy on changed lines only | Missed | False | Wrong | Mapping time |
|---:|---:|---:|---:|---:|---:|---:|
| 1,000 | 99.6% | 90.6% (29/32) | 3 | 1 | 0 | ~60 ms |
| 5,000 | 99.7% | 92.4% (158/171) | 12 | 2 | 0 | ~300 ms |
| 20,000 | 99.8% | 94.5% (620/656) | 36 | 7 | 0 | ~3.0 s |

"Changed lines" are lines that were edited or deleted. Accuracy on these lines is the more honest measure, because unchanged lines are easy.

**At 20,000 lines the program ran out of memory with the default JVM heap (1.5 GB here).** It only completed with `-Xmx3g`; see 5.4.

## 5. Analysis: what went wrong and why

All 10 hand-test errors were examined. They fall into three groups.

### 5.1 Duplicate low-information lines (`}`): 7 of 10 errors
LCS treats every `}` as the same line. When a method is added, removed or moved, LCS often pairs a closing brace with the brace of a *different* method:
- 02 old 11 → new 23 instead of 17 (`subtract`'s brace paired with `sum`'s)
- 03 old 10 → `-1` and old 14 → 9 (the wrong method's brace kept)
- 05 old 9/13 swapped
- 07 old 18/22 swapped

The line *counts* are right, but the brace is assigned to the wrong method. This is the biggest weakness and a well-known one for plain LCS diffs.

### 5.2 Pass 2 matches lines across unrelated code: 2 errors
In 07, `System.out.println(row);` (old 11) was matched to `System.out.println("Date: " + ...)` (new 12) in a different method, and `System.out.println("End of report");` (old 17, actually deleted) was matched to the rewritten print in `printRows`. All of these lines start with `System.out.println(`, so their content similarity is 0.49–0.55 regardless of what they print. Pass 2 matches lines anywhere in the file, and its greedy choice picked the wrong pairs.

A useful signal was ignored: both wrong matches were classified `moved-modified`, meaning they jumped across anchors with only moderate similarity. That combination is suspicious.

### 5.3 Line split not detected: 1 error
In 08, one line was split into `String trimmed = ...;` and `int value = ...;`. The old line is more similar to the longer second half (0.55 vs 0.43), so it mapped to new line 4 instead of 3. The prototype does not try to join consecutive new lines.

### 5.4 Scaling
- **Memory:** the LCS table is O(n·m) integers. Prefix/suffix trimming helps only when the edits are clustered. With edits spread through a 20,000-line file, the table is about 20,000² ints, roughly 1.6 GB, which exceeds the default heap.
- **Time:** Pass 2 compares every leftover old line with every leftover new line, with an O(length²) Levenshtein each time. This was fine up to 20k lines with 5% changes, but it will slow down sharply when many lines change.
- **Short lines:** most synthetic misses were tiny lines (`}`, `*/`, `*`) with a small edit (`} x`). A 2-character change to a 1-character line gives a content similarity well under 0.4, so the line is reported as deleted.
- **Duplicated code:** in an earlier synthetic run (before the project was moved to the Maven layout, which changed the generated text), an edited line was matched to an identical copy about 2,700 lines away, because Pass 2 has no distance penalty.

### 5.5 What worked well
- Pure whitespace changes, pure modifications and identical files: 100%.
- Whole moved blocks are detected correctly as `moved` (05, 07: the methods' content lines).
- Reordered *and* edited lines (09) were mapped correctly.
- Unrelated replacement lines (08, old 7, content similarity 0.18) were correctly reported as `-1` rather than forced into a match. The `minContent` floor works.

## 6. Improvements for Prototype 2 (by expected impact)

1. **Handle duplicate/low-information lines separately in Pass 1.** Run the LCS (or a *patience diff*, which anchors on lines that occur exactly once in both files) on meaningful lines only. Then fill in `}`, `{` and blank lines by position between the anchors. *Targets 5.1, the largest error group.*
2. **Match inside anchor gaps first.** In Pass 2, first match leftover lines only within the same gap between two anchors, which is where modifications almost always are. Only then search the whole file for moves, with a stricter threshold for cross-gap matches (for example, content ≥ 0.7). *Targets 5.2 and the far-away duplicate.*
3. **Better content similarity for code.** Combine character Levenshtein with token-level similarity, and down-weight common boilerplate tokens (`System`, `out`, `println`) using token frequency (TF-IDF-style weighting). *Targets 5.2.*
4. **Line-split and line-merge detection.** For an unmatched or weakly matched old line, try concatenating 2–3 consecutive new lines and keep the combination if it scores higher (LHDiff does this). Decide as a group how a split should appear in the XML (first line only, or a list).
5. **Linear-space diff.** Replace the O(n·m) table with Myers' O((n+m)·D) algorithm or Hirschberg's linear-space LCS. *Targets the OOM in 5.4.*
6. **Faster candidate search.** Use SimHash fingerprints to keep only the top-k candidates per line before running Levenshtein.
7. **Length-aware thresholds.** Relax `minContent` for very short lines when the context matches strongly.
8. **Bigger and more realistic test set.** Use pairs of real commits from open-source Java projects, and the instructor's dataset if one exists. Then grid-search the weights (0.6/0.4) and thresholds (0.5 / 0.4 / 0.6), which are first guesses that have not been tuned.
9. **Engineering.** Turn `Evaluate` into JUnit tests run by `mvn verify`. Agree on the final XML schema with the instructor. Keep `LineMapper.map()` as the single entry point the JavaFX UI will call later.

## 7. Known limitations to keep in mind
- Ground truth for blank lines and braces can be genuinely ambiguous. Decide a team policy and apply it consistently to test data.
- `moved` vs `unchanged` depends on which block LCS keeps. When two blocks swap, either one can be called "moved" (case 09).
- Files are read as UTF-8. Other encodings are not handled.
- The tool compares lines, not syntax. It has no knowledge of Java structure (methods, blocks).

## 8. Reproducing these results
```sh
export PATH_TO_FX=$(echo ~/javafx-sdk-21*/lib)
javac --module-path "$PATH_TO_FX" --add-modules javafx.controls -d out src/main/java/*.java
java  --module-path "$PATH_TO_FX" --add-modules javafx.controls -cp out Main    # section 4A
mvn javafx:run                                                                  # section 4A, through Maven
python3 tools/synthetic.py                                                      # section 4B (after the javac step; uses -Xmx3g)
```

## Reference
Asaduzzaman, M., Roy, C. K., Schneider, K. A., & Di Penta, M. (2013). *LHDiff: A Language-Independent Hybrid Approach for Tracking Source Code Lines.* IEEE International Conference on Software Maintenance (ICSM).
