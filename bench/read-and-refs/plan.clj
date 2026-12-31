(require '[clojure.edn :as edn] '[clojure.string :as str])
(def t (edn/read-string (slurp "tasks.edn")))
(def tools {"A" "" 
 "M" "You also have clj-surgeon. `surgeon-main :op :ls-tree :dir . :grep \"<text>\"` prints the outline of the files that hold the text. `surgeon-main :op :cat :file <file> :form <name>` prints one top-level form.\n"
 "S" "You also have clj-surgeon. `surgeon-cat :op :cat :sym my.ns/my-fn` prints one top-level form from its qualified name, with no file path. `surgeon-cat :op :cat :syms '[a.b/c d.e/f]'` prints several.\n"
 "L" "You also have clojure-lsp. `clojure-lsp references --from my.ns/my-fn --raw` prints every reference as file:line:column, with the definition.\n"
 "R" "You also have clj-surgeon. `surgeon-refs :op :refs :sym my.ns/my-fn` prints every reference as file:line, the form that holds it and its kind. The definition is only in the last line.\n"})
(def runs (vec (concat (for [x (:read t) a ["A" "M" "S"]] [x a (:q x)])
                       (for [x (:refs t) a ["A" "L" "R"]] [x a (str "List every line in the Clojure files of this repository (source, tests, examples, performance tests) where the code uses the var " (:sym x) ": calls, uses as a value, and :refer. Leave out its definition, declare forms, comments, docstrings and vars of the same name in other namespaces. The answer is a list of path:line, one per line, with paths relative to the repository root.")]))))
(let [a (java.util.ArrayList. runs)] (java.util.Collections/shuffle a (java.util.Random. 31))
  (doseq [[n [x arm q]] (map-indexed vector a) :let [id (format "k%02d" (inc n))]]
    (spit (str "../runs/" id ".repo") (:repo x))
    (spit (str "../runs/" id ".meta") (pr-str {:task (:id x) :arm arm}))
    (spit (str "../runs/" id ".prompt") (str q "\n" (when-not (:sym x) "")
      "\nThe repository is already the working directory of the command below. Use only the Bash tool, and run every shell command through this wrapper, one per call:\n\nq " id " <<'E'\n<your command>\nE\n\nUse rg, sed, cat and other shell commands as you like. " (tools arm)
      "Find the answer in the code, not from memory. Use as few commands and as little output as you need to be sure. Change no files.\n\nWhen you know the answer, submit it with the Bash tool, then reply only: done\n\na " id " <<'E'\n<your answer>\nE\n"))))
