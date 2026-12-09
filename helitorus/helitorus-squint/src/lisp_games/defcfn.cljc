(ns lisp-games.defcfn)

(defmacro apply-defcfn [dlopen-map-fn fn-defs]
  `(do
     (def ~'ac-fn-map (~dlopen-map-fn ~fn-defs))
     ~@(for [[ln acn] fn-defs]
         `(def ~(symbol (name ln)) (get ~'ac-fn-map ~acn)))))
