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
