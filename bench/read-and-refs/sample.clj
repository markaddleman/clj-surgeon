(require '[babashka.process :as p] '[cheshire.core :as j] '[clojure.string :as str])
(def paths {"malli" ["src" "test"] "reitit" ["modules" "test" "examples" "perf-test"] "sci" ["src" "test"]})
(def out (into {} (for [[r ps] paths]
  [r (:analysis (j/parse-string (:out (apply p/shell {:out :string :err :string :continue true :dir r} "clj-kondo" "--lint" (concat ps ["--config" "{:analysis true :output {:format :json}}"]))) true))])))
(def rnd (java.util.Random. 20261231))
(defn shuf [xs] (let [a (java.util.ArrayList. xs)] (java.util.Collections/shuffle a rnd) (vec a)))
(doseq [[r a] (sort out)]
  (let [defs (->> (:var-definitions a) (filter #(and (:defined-by %) (str/includes? (:defined-by %) "defn") (re-find #"^(src|modules)/" (:filename %)))) (group-by (juxt :ns :name)))
        us (group-by (juxt :to :name) (:var-usages a))
        cand (for [[k ds] (sort-by key defs) :let [u (get us k) locs (distinct (map (juxt :filename :row) u)) fs (distinct (map first locs))]
                   :when (and (<= 4 (count locs) 20) (<= 3 (count fs)))] [(str/join "/" k) (count locs) (count fs)])
        forms (for [[k ds] (sort-by key defs) :let [d (first ds) n (- (:end-row d) (:row d))] :when (<= 8 n 80)] [(str/join "/" k) n (:filename d)])]
    (println r "REFS" (count cand)) (run! println (take 5 (shuf cand)))
    (println r "FORMS" (count forms)) (run! println (take 6 (shuf forms)))))
