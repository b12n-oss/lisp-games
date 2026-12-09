(ns loadlib
  (:require ["node:fs" :as fs]
            ["node:path" :as path]))

;; copied from https://github.com/babashka/ffi/blob/main/src/babashka/ffi.cljs

(defn os-key []
  (case js/process.platform
    "darwin" :mac
    "win32" :windows
    :linux))

(defn platform-lib-name
  "Converts a bare library name like \"raylib\" to \"libraylib.dylib\", \"libraylib.so\", or \"raylib.dll\"."
  [lib-name suffix]
  )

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
