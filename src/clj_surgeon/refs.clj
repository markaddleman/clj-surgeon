(ns clj-surgeon.refs
  "Cross-file references of one var, from the clj-kondo analysis.

   clj-kondo resolves aliases, `:refer`, `:rename` and shadowing locals. Text is
   read for one purpose: only files that contain the var's name go to clj-kondo."
  (:require
   [babashka.process :as proc]
   [clojure.edn :as edn]
   [clojure.string :as str]))

(defn- kind [usages]
  (cond
    (some :refer usages) :refer
    (some (complement :arity) usages) :value
    (some :alias usages) :alias-call
    :else :call))

(defn usages->refs
  "One map per source position, sorted: clj-kondo reports a .cljc call once for
   each language, and a function passed as an argument twice."
  [usages ns-name var-name]
  (->> usages
       (filter #(= [ns-name var-name] [(str (:to %)) (str (:name %))]))
       (group-by (juxt :filename :row :col))
       vals
       (map (fn [same-place]
              (let [u (or (first (filter :name-row same-place)) (first same-place))
                    k (kind same-place)]
                {:file (:filename u)
                 :line (or (:name-row u) (:row u))
                 :col (or (:name-col u) (:col u))
                 :ns (str (:from u))
                 :form (cond (= :refer k) "(ns)"
                             (:from-var u) (str (:from-var u))
                             :else "(top-level)")
                 :kind k})))
       (sort-by (juxt :file :line :col))
       vec))

(defn- analyze!
  "The clj-kondo result for `files`, or a refusal map."
  [dir files]
  (let [config {:output {:format :edn}
                :linters {:syntax {:level :error}}
                :analysis {:var-usages true :var-definitions true}}
        {:keys [exit out err]}
        (try (apply proc/shell {:out :string :err :string :continue true :dir dir}
                    "clj-kondo" "--lint" (concat files ["--parallel" "--cache" "false"
                                                        "--config" (pr-str config)]))
             (catch java.io.IOException e {:err (ex-message e)}))]
    ;; 0 clean, 2 warnings, 3 errors: the analysis is complete in all three.
    (if (#{0 2 3} exit)
      (edn/read-string out)
      {:error (str "clj-kondo did not finish the analysis: " (str/trim (str err)))
       :error-type :analysis-failed})))

(defn- format-text [refs sym definition broken]
  (str/join "\n"
    (concat
      (for [{:keys [file line ns form kind context]} refs]
        (str file ":" line " " ns "/" form " " (name kind) (when context (str "\n    " context))))
      [(str (count refs) " reference(s) to " sym " in " (count (distinct (map :file refs))) " file(s); "
            (if definition
              (str "defined at " (:filename definition) ":" (:row definition))
              "no definition found"))]
      (when (seq broken)
        [(str "Incomplete: syntax errors may hide references in " (str/join ", " broken))]))))

(defn- with-context
  "Each reference with its trimmed source line."
  [dir refs]
  (let [lines (memoize #(vec (str/split-lines (slurp (str dir "/" %)))))]
    (mapv #(assoc % :context (str/trim (get (lines (:file %)) (dec (:line %)) ""))) refs)))

(defn find-refs
  "The references of the qualified symbol `sym` in `files`, paths relative to `dir`.
   `:format :edn` returns data in place of text; `:context` adds the source lines."
  [{:keys [context] output-format :format} sym dir files]
  (let [[ns-name var-name] ((juxt namespace name) sym)
        candidates (filterv #(str/includes? (slurp (str dir "/" %)) var-name) files)
        {:keys [analysis findings] :as result} (if (seq candidates) (analyze! dir candidates) {})]
    (if (:error result)
      result
      (let [refs (cond->> (usages->refs (:var-usages analysis) ns-name var-name)
                   context (with-context dir))
            definition (first (filter #(= [ns-name var-name] [(str (:ns %)) (str (:name %))])
                                      (:var-definitions analysis)))
            broken (distinct (keep #(when (= :syntax (:type %)) (:filename %)) findings))]
        (if (= :edn output-format)
          {:sym sym
           :defined-at (when definition {:file (:filename definition) :line (:row definition)})
           :incomplete-files (vec broken)
           :refs refs}
          (format-text refs sym definition broken))))))
