(ns clj-surgeon.cat-symbol
  "Read one exact top-level form by its qualified symbol (`my.ns/my-fn`).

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

(defn- locate-namespace
  "{:file F} or an error map. A path that ends like the namespace is not
   enough: `solo/util/str.clj` also ends like `util.str`."
  [ns-name files]
  (let [hits (->> files (filter #(path-fits? ns-name %)) distinct sort
                  (filterv #(declares-ns? ns-name %)))]
    (case (count hits)
      1 {:file (first hits)}
      0 {:error (str "Namespace not found under :dir: " ns-name)
         :error-type :namespace-not-found
         :namespace ns-name}
      {:error (str "Namespace " ns-name " is in " (count hits) " files; pass :file to choose one")
       :error-type :ambiguous-namespace
       :namespace ns-name
       :files hits})))

(defn show
  "Read the form named by `:sym` from `files`, the sources found under :dir."
  [{:keys [sym] :as opts} files]
  (let [s (when (or (symbol? sym) (string? sym)) (symbol sym))]
    (if-not (and s (namespace s) (seq (name s)))
      {:error (str "Not a qualified symbol (expected my.ns/my-fn): " (pr-str sym))
       :error-type :invalid-symbol}
      (let [{:keys [file] :as located} (locate-namespace (namespace s) files)]
        (if (:error located)
          located
          (show-form/show (merge (select-keys opts [:platform])
                                 {:file file :form (symbol (name s))})))))))
