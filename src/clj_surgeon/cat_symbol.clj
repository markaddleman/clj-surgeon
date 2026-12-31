(ns clj-surgeon.cat-symbol
  "Read exact top-level forms by qualified symbol (`my.ns/my-fn`).

   The path rule (`my.ns-x` -> `my/ns_x.clj`) picks candidate files, and the
   `ns` form of the file must name the namespace. The read itself is
   `show-form/show`, so output and guards are those of `:file F :form NAME`."
  (:require
   [clj-surgeon.show-form :as show-form]
   [clojure.string :as str]
   [rewrite-clj.zip :as z]))

(defn- path-fits? [ns-name file]
  (let [suffix (str "/" (-> ns-name (str/replace "-" "_") (str/replace "." "/")))]
    (some #(str/ends-with? (str file) (str suffix %)) [".clj" ".cljc" ".cljs"])))

(defn declared-ns
  "The name in the first top-level `ns` form of a source string, or nil."
  [source]
  (some-> (->> (z/of-string source)
               (iterate z/right)
               (take-while some?)
               (filter #(and (z/list? %) (= 'ns (some-> % z/down z/sexpr))))
               first)
          z/down z/right z/sexpr str))

(defn- declares-ns? [ns-name file]
  (= ns-name (try (declared-ns (slurp file)) (catch Exception _e nil))))

(defn- distance
  "Levenshtein distance of two strings."
  [a b]
  (peek (reduce (fn [prev ca]
                  (reduce (fn [row [j cb]]
                            (conj row (min (inc (peek row))
                                           (inc (nth prev (inc j)))
                                           (+ (nth prev j) (if (= ca cb) 0 1)))))
                          [(inc (first prev))]
                          (map-indexed vector b)))
                (vec (range (inc (count b))))
                a)))

(defn- close-namespaces
  "Up to eight namespaces spelled like `ns-name`, guessed from the file paths."
  [ns-name files]
  (let [parts (count (str/split ns-name #"\."))
        guess (fn [file]
                (->> (str/split (str/replace (str file) #"\.clj[cs]?$" "") #"/")
                     (take-last parts)
                     (map #(str/replace % "_" "-"))
                     (str/join ".")))]
    (->> (distinct (map guess files))
         (remove #{ns-name})
         (map (juxt #(distance ns-name %) identity))
         (filter #(<= (first %) 3))
         sort
         (map second)
         (take 8)
         vec)))

(defn- locate-namespace
  "{:file F} or an error map. A path that ends like the namespace is not
   enough: `solo/util/str.clj` also ends like `util.str`."
  [ns-name files]
  (let [by-path (->> files (filter #(path-fits? ns-name %)) distinct sort)
        hits (filterv #(declares-ns? ns-name %) by-path)]
    (case (count hits)
      1 {:file (first hits)}
      0 (let [near (close-namespaces ns-name files)]
          (cond-> {:error (str "Namespace not found under :dir: " ns-name
                               (when (seq near) (str ". Close names: " (str/join ", " near)))
                               (when (seq by-path)
                                 (str ". The path fits, but no readable ns form names it: "
                                      (str/join ", " by-path))))
                   :error-type :namespace-not-found
                   :namespace ns-name}
            (seq near) (assoc :candidates near)))
      {:error (str "Namespace " ns-name " is in " (count hits) " files; pass :file to choose one")
       :error-type :ambiguous-namespace
       :namespace ns-name
       :files hits})))

(defn- resolve-symbol
  "{:file F :name N} or an error map for one requested value."
  [sym files]
  (let [s (when (or (symbol? sym) (string? sym)) (symbol sym))]
    (if (and s (namespace s) (seq (name s)))
      (assoc (locate-namespace (namespace s) files) :symbol s :name (symbol (name s)))
      {:error (str "Not a qualified symbol (expected my.ns/my-fn): " (pr-str sym))
       :error-type :invalid-symbol})))

(defn- read-resolved
  "One file is one read in request order; several files are one all-or-nothing read."
  [resolved platform]
  (let [by-file (group-by :file resolved)
        order (distinct (map :file resolved))
        reads (mapv #(merge platform {:file % :forms (mapv :name (by-file %))}) order)]
    (if (= 1 (count reads))
      (show-form/show (first reads))
      (show-form/show (merge platform {:spec {:reads reads
                                             :expect {:file-count (count reads)
                                                      :form-count (count resolved)}}})))))

(defn show
  "Read the form named by `:sym`, or the forms named by `:syms`, from `files`,
   the sources found under :dir."
  [{:keys [sym syms] :as opts} files]
  (let [platform (select-keys opts [:platform])]
    (cond
      (not (contains? opts :syms))
      (let [{:keys [file] :as one} (resolve-symbol sym files)]
        (if (:error one) one (show-form/show (merge platform {:file file :form (:name one)}))))

      (contains? opts :sym)
      {:error "Supply :sym or :syms, not both" :error-type :conflicting-read-inputs}

      (not (and (vector? syms) (seq syms)))
      {:error ":syms must be a nonempty EDN vector of qualified symbols" :error-type :invalid-syms}

      :else
      (let [resolved (mapv #(resolve-symbol % files) syms)
            failures (filterv :error resolved)]
        (case (count failures)
          0 (read-resolved resolved platform)
          1 (first failures)
          {:error (str (count failures) " symbols could not be resolved; no source is returned")
           :error-type :symbol-resolution-failed
           :failures failures})))))
