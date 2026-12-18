# Line-d — Datasets

Every prototype is scored on the two datasets below by `DatasetEval.java`, which is the same file in every prototype. Run it from a prototype folder with `java -cp out DatasetEval`; it reads `../../Dataset/original` and `../../Dataset/new` by default.

Accuracy (%) = (number of correctly identified mappings / total number of ground-truth mappings evaluated) × 100

A ground-truth mapping says "old line X is new line Y", or "old line X was deleted" (`-1`). The tool's answer is correct when it gives the same Y, or `-1` for a deleted line.

## original/ — hand-made cases (185 mappings)

We wrote these 13 small Java cases while building the prototypes. Each folder holds `old.java`, `new.java` and `expected.xml`:

```xml
<line old="6" new="11" type="modified"/>
<line old="10" new="6|10"/>      <!-- either answer is accepted (ambiguous blank line) -->
<line old="17" new="-1" type="deleted"/>
```

| Case | Lines | What it tests |
|---|---:|---|
| 01_identical | 11 | No change |
| 02_addition | 12 | Added lines |
| 03_deletion | 19 | Deleted lines |
| 04_modification | 17 | Edited lines |
| 05_movement | 14 | A method moved |
| 06_whitespace | 9 | Re-indentation and spacing only |
| 07_mixed | 23 | Additions, deletions, edits and a move together |
| 08_hard | 14 | A line split in two, plus edits |
| 09_move_and_modify | 10 | A line moved and edited |
| 10_nested_blocks | 14 | Nested braces (held-out case) |
| 11_duplicates_and_move | 20 | Duplicate lines plus a move (held-out case) |
| 12_allman_braces | 10 | Brace style changed (held-out case) |
| 13_extract_method | 12 | Code extracted into a new method (held-out case) |

Cases 01–09 were used to build Prototype 1. Cases 10–13 were written before Prototype 2's code and kept as held-out cases. The same 13 folders are also in `Prototypes/Prototype2/testdata` and `Prototypes/Prototype3/testdata`; Prototype 1's `testdata` has only 01–09.

## new/ — Eclipse benchmark (298 mappings)

This is the content of [EvaluationDataset.zip](EvaluationDataset.zip): real changes to Eclipse source files, from Reiss's line-tracking test suite (see `TestCaseDescription.txt`). There are 23 tests, and each one has:

- `Name_1.java`, `Name_2.java`, … : versions of one file (BaseTypes has 7 versions; the others have 2)
- `Name.xml` : the ground truth, one `<VERSION>` block per version

```xml
<TEST NAME="TEST18" FILE="ASTResolving.java">
 <VERSION NUMBER="1" CHECKED="TRUE">  <LOCATION ORIG="114" NEW="114" /> ... </VERSION>
 <VERSION NUMBER="2" CHECKED="TRUE">  <LOCATION ORIG="114" NEW="112" /> ... </VERSION>
</TEST>
```

`ORIG` is always a line of `Name_1.java`; `NEW` is the line in `Name_N.java` for `VERSION N`, or `-1` if the line was deleted. Several `ORIG` lines can share one `NEW` line when lines were merged.

**How it is scored:**

- Each `VERSION N ≥ 2` is one comparison, `Name_1.java → Name_N.java`. That gives 28 comparisons (22 tests with one each, plus BaseTypes with six) and **298 mappings**.
- `VERSION 1` maps `Name_1.java` to itself. It is run as a sanity check (248 mappings) but **not counted** in the accuracy, because every prototype gets it right trivially.
- XML comments (`<!-- ... -->`) in the ground truth are ignored, so commented-out entries are not scored.

| Test | Lines in v1 | Mappings | What changed |
|---|---:|---:|---|
| ASTResolving | 218 | 18 | many renames, `if` chain changed to `switch`, a few additions |
| ArrayReference | 193 | 12 | many deletions, a variable rename and moved lines |
| BaseTypes (v2–v7) | 13 | 60 | lines shifted by insertions above |
| BuildPathsPropertyPage | 143 | 13 | reordering |
| CPListLabelProvider | 200 | 12 | method renamed, many deletions in the body |
| CompilationUnitDocumentProvider | 411 | 17 | try/catch wrapped around existing code, edits, deletions, additions |
| DeltaProcessor | 2,038 | 12 | big change, many deletions and edits |
| DialogCustomize | 881 | 8 | unchanged method with many additions above it |
| DirectoryDialog | 238 | 3 | variable rename and additions |
| DoubleCache | 146 | 12 | multi-line statements joined into one line |
| FontData | 301 | 14 | many additions with repeated code, variable rename |
| GC | 2,208 | 13 | many deletions, variable rename, three lines moved |
| GC2 | 1,827 | 11 | (no description) |
| JavaCodeScanner | 122 | 13 | method renamed, many edits, a few additions |
| JavaModelManager | 1,439 | 6 | class fields that become public |
| JavaPerspectiveFactory | 57 | 8 | string literals changed to constants |
| PluginSearchScope | 107 | 8 | method rename, edits, deletions |
| RefreshLocal | 101 | 6 | a line split |
| ResourceCompareInput | 152 | 15 | a large method split in two |
| ResourceInfo | 318 | 13 | (no description) |
| SaveManager | 1,520 | 6 | severe change, some deletions and additions |
| TabFolder | 609 | 12 | many crossing moves, renamed variables |
| asdf | 11 | 6 | small toy example |

The descriptions come from `TestCaseDescription.txt`. BaseTypes, DoubleCache and asdf have no description there, so we describe them from the files; GC2 and ResourceInfo are left blank.

The `reiss*Output.out` files are the output of Reiss's own tool on the same tests. They are kept for reference and are not used by `DatasetEval`.

### Changes from the zip

Only these files were left out, so the folder works on every OS and in Git:

- the `__MACOSX/` folder (macOS resource forks)
- `CPListLabelProvider.xml~` and `SaveManager.xml~` (editor backups of the ground truth; the real `.xml` files are kept)
- `Users:parvez:Desktop:Data:e.textClipping` (a macOS clipping; its name contains `:`, which Windows doesn't allow)

Everything else is byte-for-byte the same as in the zip. The zip itself is kept here unchanged.

### Known issues in the ground truth

- **Two entries in `VERSION 1` are wrong.** VERSION 1 should map each line to itself, but two entries don't: `FontData.xml` maps line 104 to 103, and `SaveManager.xml` maps 217 to 218. This is why the sanity check shows 246/248 for every prototype. VERSION 1 is not counted, so this does not change the accuracy.
- `DoubleCache.xml` is marked `CHECKED="FALSE"`: its authors had not reviewed it.
- A few `VERSION 2` answers are judgment calls. Examples are a renamed line marked as deleted in ResourceCompareInput, and one of several identical repeated lines in FontData. We scored them as given.

## Line counts in the summary tables

| Dataset | Comparisons | Ground-truth mappings |
|---|---:|---:|
| Original dataset | 13 | 185 |
| New dataset | 28 | 298 |
| Combined dataset | 41 | 483 |
