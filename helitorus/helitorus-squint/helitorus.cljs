(ns helitorus
  (:require ["bun:ffi" :refer [dlopen FFIType suffix]])
  (:require-macros [helitorus :refer [apply-defcfn]]))

(defn dlopen-map [libpath]
  (fn [fnames]
    (let [ffitype    {:int    FFIType.i32
                      :uint   FFIType.u32
                      :uint8  FFIType.u8
                      :float  FFIType.f32
                      :string FFIType.cstring
                      :void   FFIType.void}
          dlopen-map (fn [funs]
                       (apply merge
                              (map (fn [[_ n a r]]
                                     {n {:args    (mapv ffitype a)
                                         :returns (ffitype r)}})
                                   funs)))]
      (:symbols (dlopen libpath (dlopen-map fnames))))))

;; (def path (str "libraylib." suffix))
(def raylibpath "/usr/local/Cellar/raylib/5.5/lib/libraylib.dylib")

(apply-defcfn (dlopen-map raylibpath)
              [[:init-window "InitWindow" [:int :int :string] :void]])

(init-window 50 50 "torus")

(js/console.log (str "raylib done"))
