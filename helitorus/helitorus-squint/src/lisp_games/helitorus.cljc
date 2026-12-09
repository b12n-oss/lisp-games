(ns lisp-games.helitorus)

(defmacro apply-defcfn [fn-vector fn-defs]
  (-> (map (fn [[ln acn]]
             (list 'def (name ln) (list 'get 'ac-fn-map acn)))
           fn-defs)
      (conj (list 'def 'ac-fn-map (list fn-vector fn-defs)))
      (conj 'do)))

(comment
  (defmacro map->defs [m]
    `(do
       ~@(map-indexed
           (fn [idx [k v]]
             `(def ~(symbol (name k))
                (str ~v ~(inc idx))))
           m)))
  :end-comment)
