(ns lisp-games.bun-loadlib
  (:require ["bun:ffi" :refer [dlopen FFIType suffix]]
            ["node:fs" :as fs]
            ["node:path" :as path]))

;; copied from https://github.com/babashka/ffi/blob/main/src/babashka/ffi.cljs

(defn os-key []
  (case js/process.platform
    "darwin" :mac
    "win32" :windows
    :linux))

(defn search-dirs
  "Directories probed for bare library names after the system's own dlopen
  search fails."
  []
  (case (os-key)
    :mac ["/opt/homebrew/lib" "/usr/local/lib" "/opt/local/lib" "/usr/lib"]
    :windows []
    (concat
     (when-let [p (unchecked-get js/process.env "LD_LIBRARY_PATH")]
       (remove str/blank? (str/split p #":")))
     (let [multiarch (if (= "arm64" js/process.arch)
                       "aarch64-linux-gnu"
                       "x86_64-linux-gnu")]
       ["/usr/local/lib"
        "/usr/lib64"
        "/usr/lib"
        (str "/usr/lib/" multiarch)
        "/lib64"
        "/lib"
        (str "/lib/" multiarch)]))))

(defn full-lib-name [lib-name suffix]
  (let [platform-lib-name
        (if (= (os-key) :windows)
          (str lib-name "." suffix)
          (str "lib" lib-name "." suffix))]
    (or
      (some (fn [dir]
              (let [full-path (path/join dir platform-lib-name)]
                (when (fs/existsSync full-path)
                  full-path)))
            (search-dirs))
      platform-lib-name)))

(defn dlopen-map-fn [lib-name]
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
      (:symbols (dlopen (full-lib-name lib-name suffix) (dlopen-map fnames))))))
