# Line-d — Prototypes

Line-d maps each line of an old version of a source file to its line in the new version, or to `-1` if the line was deleted. It also labels each line as unchanged, modified, moved, moved-modified, deleted or added. All three prototypes are plain Java 17 command-line tools with no libraries and no git. They share the same build and the same XML output format.

| Prototype | What it achieves | README |
|---|---|---|
| **Prototype 1** | First working mapper. An LCS diff finds unchanged lines; leftover lines are matched across the whole file by `0.6 × Levenshtein + 0.4 × context` similarity; the result is written as XML. | [Prototype1/README.md](Prototype1/README.md) |
| **Prototype 2** | Better accuracy. Braces and blank lines are left out of the diff and matched afterwards by their owner line. Leftover lines are matched in order near their old position before the whole file is searched. Split and merged lines are detected. Adds a side-by-side terminal view. | [Prototype2/README.md](Prototype2/README.md) |
| **Prototype 3** | Same results as Prototype 2, but it scales. Hirschberg's linear-space LCS fits 20,000 lines in 48 MB, and a SimHash shortlist speeds up the whole-file step about 100 times on heavily changed files. Adds language and comment detection (`cosmetic` edits) and classes ready for a JavaFX UI. | [Prototype3/README.md](Prototype3/README.md) |

## Test results compared

All three prototypes were scored by the same evaluator (`DatasetEval.java`, identical in each prototype) on the same two datasets. The datasets are described in [../Dataset/README.md](../Dataset/README.md):

- **Original dataset:** 13 hand-made cases, 185 expected mappings.
- **New dataset:** the Eclipse benchmark from `EvaluationDataset.zip`, 23 files and 28 version comparisons, 298 expected mappings.

Accuracy (%) = (number of correctly identified mappings / total number of ground-truth mappings evaluated) × 100

### Summary

| Dataset | Total | Prototype 1 | Prototype 2 | Prototype 3 |
|---|---:|---:|---:|---:|
| Original dataset | 185 | 171 correct, **92.43%** | 183 correct, **98.92%** | 183 correct, **98.92%** |
| New dataset | 298 | 244 correct, **81.88%** | 264 correct, **88.59%** | 264 correct, **88.59%** |
| Combined dataset | 483 | 415 correct, **85.92%** | 447 correct, **92.55%** | 447 correct, **92.55%** |
| Time to map the new dataset* | | 5.6 s | 4.8 s | 1.9 s |

\*All 51 comparisons in the new dataset folder, one run on the same machine. This is a rough guide, not a benchmark; see [Prototype3/results/benchmark.txt](Prototype3/results/benchmark.txt) for the large-file benchmark.

### Per prototype

**[Prototype 1](Prototype1/README.md#test-results)**

| Dataset | Total | Correct | Incorrect | Accuracy |
|---|---:|---:|---:|---:|
| Original dataset | 185 | 171 | 14 | 92.43% |
| New dataset | 298 | 244 | 54 | 81.88% |
| Combined dataset | 483 | 415 | 68 | 85.92% |

**[Prototype 2](Prototype2/README.md#test-results)**

| Dataset | Total | Correct | Incorrect | Accuracy |
|---|---:|---:|---:|---:|
| Original dataset | 185 | 183 | 2 | 98.92% |
| New dataset | 298 | 264 | 34 | 88.59% |
| Combined dataset | 483 | 447 | 36 | 92.55% |

**[Prototype 3](Prototype3/README.md#test-results)**

| Dataset | Total | Correct | Incorrect | Accuracy |
|---|---:|---:|---:|---:|
| Original dataset | 185 | 183 | 2 | 98.92% |
| New dataset | 298 | 264 | 34 | 88.59% |
| Combined dataset | 483 | 447 | 36 | 92.55% |

### New dataset: where the prototypes differ

Only tests where the number of correct mappings changes between prototypes are listed. Prototype 3's answers are identical to Prototype 2's on every test.

| Test | Total | P1 correct | P2 / P3 correct | Main reason |
|---|---:|---:|---:|---|
| JavaPerspectiveFactory | 8 | 2 | 8 | In-order gap matching stops similar edited lines from being shuffled |
| PluginSearchScope | 8 | 3 | 8 | Same |
| DoubleCache | 12 | 2 | 6 | Merge detection joins up to 3 of the 6 lines of each statement |
| RefreshLocal | 6 | 4 | 6 | Line-split detection |
| ResourceCompareInput | 15 | 12 | 14 | Stricter thresholds for the whole-file step stop two false matches |
| SaveManager | 6 | 3 | 5 | Rewritten lines are paired near their old position, not with a look-alike about 800 lines further down |
| CPListLabelProvider, CompilationUnitDocumentProvider, DeltaProcessor, FontData, GC2 | 66 | 54 | 59 | One more correct mapping in each |
| ArrayReference, BuildPathsPropertyPage | 25 | 23 | 21 | One fewer correct mapping in each |
| DialogCustomize | 8 | 8 | 4 | After a 220-line insertion and reordering, P2's gap matching works inside the wrong gap |

The hardest tests for every prototype are TabFolder (6/12: crossing moves with renamed variables), DoubleCache (statements joined from 6 lines into one) and ASTResolving (14/18: an `if`/`else if` chain rewritten as a `switch`). Full per-test tables are in each prototype's README, and every wrong mapping is listed in each prototype's `results/evaluation_results.txt`.

## How to run any prototype

```sh
cd Prototypes/Prototype2                     # or Prototype1 / Prototype3
javac -d out src/main/java/*.java            # JDK 17+
java -Xmx1g -cp out DatasetEval              # evaluation on both datasets
java -cp out Main old.java new.java out.xml  # map two files
```

Each prototype's README has its full options (Maven, side-by-side view, benchmarks).

## Repository layout

```
Prototypes/
  README.md          this file
  Prototype1/        LCS + whole-file similarity matching, XML output
  Prototype2/        significant-line LCS, gap-local matching, split/merge, terminal view
  Prototype3/        Hirschberg LCS, SimHash shortlist, language/comment detection, UI scaffolding
Dataset/
  README.md          what each dataset is and how it is scored
  original/          13 hand-made cases (old.java, new.java, expected.xml)
  new/               Eclipse benchmark (Name_1.java ... Name_N.java, Name.xml)
  EvaluationDataset.zip   the new dataset as received
```
