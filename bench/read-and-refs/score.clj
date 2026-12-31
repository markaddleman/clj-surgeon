(require '[clojure.edn :as edn] '[clojure.string :as str] '[cheshire.core :as j] '[babashka.fs :as fs])
(def t (into {} (map (juxt :id identity)) (mapcat val (edn/read-string (slurp "tasks.edn")))))
(defn refs [s] (set (map #(str/replace % #"^\./" "") (re-seq #"[\w./*!-]+\.clj[cs]?:\d+" s))))
(defn median [xs] (let [v (vec (sort xs)) n (count v)] (/ (+ (v (quot n 2)) (v (quot (dec n) 2))) 2.0)))
(def rows (for [f (sort (map str (fs/glob "../runs" "k*.meta"))) :let [b (str/replace f #"\.meta$" "") {:keys [task arm]} (edn/read-string (slurp f))
                 log (when (fs/exists? (str b ".log")) (map #(j/parse-string % true) (str/split-lines (slurp (str b ".log")))))
                 ans (when (fs/exists? (str b ".answer")) (slurp (str b ".answer")))]
           :when ans]
  (merge {:run (fs/file-name b) :task task :arm arm :actions (count log) :tokens (quot (reduce + 0 (map :n log)) 4) :ms (reduce + 0 (map :ms log))}
    (if-let [k (:key (t task))] {:ok (every? #(re-find (re-pattern (str "(?i)" %)) ans) k)}
      (let [k (set (str/split-lines (slurp (str "key/" task ".txt")))) g (refs ans)] {:ok (= k g) :missed (count (remove g k)) :extra (count (remove k g))})))))
(run! prn (sort-by (juxt :task :arm) rows))
(println (count rows) "runs")
(doseq [[class arms] {"C" ["A" "M" "S"] "R" ["A" "L" "R"]} arm arms :let [rs (filter #(and (= arm (:arm %)) (str/starts-with? (:task %) class)) rows)] :when (seq rs)]
  (println class arm "correct" (count (filter :ok rs)) "of" (count rs) "| tokens sum" (reduce + (map :tokens rs)) "median" (median (map :tokens rs)) "| actions median" (median (map :actions rs)) "sum" (reduce + (map :actions rs))))
(doseq [[class test ctrls] [["C" "S" ["A" "M"]] ["R" "R" ["A" "L"]]] c ctrls :let [by (group-by (juxt :task :arm) rows) ts (filter #(str/starts-with? % class) (keys t))
   rat (for [x ts :let [a (first (by [x test])) b (first (by [x c]))] :when (and a b)] (/ (:tokens a) (double (max 1 (:tokens b)))))] :when (seq rat)]
  (println class test "against" c "median ratio of tokens" (format "%.2f" (median rat)) (mapv #(format "%.2f" %) rat)))
