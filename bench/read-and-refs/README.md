# Do `:cat :sym` and `:refs` save an agent work?

Written and committed before the first scored run.

**Projects**, each at one commit: metosin/malli 52ef7c2, metosin/reitit d64885a, babashka/sci b65b481.

**Tasks** (`tasks.edn`): 8 for reading by qualified name, 8 for references. `sample.clj` drew the functions with a fixed seed: functions of 8 to 80 lines for reading, functions with 4 to 20 references in 3 or more files for references. The questions about the drawn functions were then written by hand, with a fixed answer.

**Arms.** One fresh agent for each run, model Sonnet, one run for each task and arm (48 runs), in random order.

| Class | Control 1 | Control 2 | Tested |
|---|---|---|---|
| Read by name | rg and sed | also `:ls-tree :grep` and `:cat :file :form` of upstream main | also `:cat :sym` and `:syms` |
| References | rg and sed | also `clojure-lsp references` | also `:refs` |

Every arm may use rg, sed and any other shell command. The agent gets the exact command of its tool, as a skill file would give it.

**Best case for the tool.** Upstream reads the source paths of only one build file in a project, so both verbs found nothing in sci. All arms with clj-surgeon have the repair of that fault.

**Measured:** shell commands (actions), characters printed by them divided by 4 (tokens read), and correctness. The wrapper `q` logs each command. Scoring is by a script with fixed answers, so no judge sees the arm. A reference answer is correct when its set of file:line equals the key. The key is what clj-kondo and clojure-lsp both give without the definition, checked by hand against a text search.

**Pass rule for each class**, from the original project's plan (its xray experiment). All of these, against the better control:

1. tokens read at least 30% lower, both in the sum over the 8 tasks and in the median of the 8 paired ratios;
2. median actions not higher;
3. not fewer correct answers;
4. no wrong answer that comes from wrong output of the tool.

The better control is the one with more correct answers, and with equal answers the one with fewer tokens read. Otherwise: drop the verb.

## Result (2026-12-31)

All 48 answers were correct, so only the cost differs. `results.txt` has each run and `commands.jsonl` each command.

| Class | Arm | Tokens read, sum of 8 | Median actions |
|---|---|---|---|
| Read by name | rg and sed (better control) | 5,308 | 2 |
| Read by name | with `:ls-tree` and `:cat :form` | 6,389 | 1 |
| Read by name | with `:cat :sym` and `:syms` | 2,854 | 1 |
| References | rg and sed | 15,657 | 2 |
| References | with clojure-lsp (better control) | 9,215 | 2 |
| References | with `:refs` | 9,609 | 2.5 |

- **`:cat :sym` and `:syms` pass:** 46% fewer tokens read, a median ratio of 0.49, and one command in place of two. The saving is about 300 tokens for each read.
- **`:refs` fails:** 4% more tokens than the clojure-lsp arm, a median ratio of 1.06, and more actions. All 8 runs also ran a text search beside `:refs`, so the search was not saved. Against rg and sed alone it reads fewer tokens (median ratio 0.85), which is also short of the 30% that the rule asks for.

**Limits.** One run for each task and arm, one model, so the spread between equal runs is not known. The tools were optional: the agents used clojure-lsp in 4 of 8 runs and upstream's clj-surgeon in 1 of 8, and used the tested verb in 16 of 16. Close names for a namespace that is not found were not measured. In task C2 `:cat :sym` refused, because a .clj and a .cljs file have the same namespace, and that run cost more than rg.
