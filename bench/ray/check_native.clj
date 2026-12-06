;; Checks for ray_native.clj, the jolt-only version of the ray tracer whose hot
;; path runs in jolt.native regions. It must render the same pixels as ray.cljc.
;; Algorithm from "Ray Tracing in One Weekend" by Peter Shirley (CC0 1.0, see
;; NOTICE.md); the benchmark's shape from Jeaye Wilkerson's post "Tracing rays
;; with jank", with no code taken. docs/guide/ray-benchmark.md has the results.
;; Prints PASS or FAIL per check and exits non-zero on any FAIL.
;;
;;   cd bench/ray && jolt run check_native.clj
(require 'ray 'ray-native 'jolt.native)

(def failures (atom 0))

(defn check [name expected actual]
  (if (= expected actual)
    (println "PASS" name)
    (do (swap! failures inc)
        (println "FAIL" name "expected" (pr-str expected) "actual" (pr-str actual)))))

;; The regions must run as native code, or the benchmark times plain Jolt.
(check "jit" true (jolt.native/jit?))

;; Ten doubles per sphere: cx cy cz radius kind ar ag ab fuzz ior. The first
;; sphere is the ground, diffuse grey.
(let [w (ray/scene) a (ray-native/scene-array w)]
  (check "scene-array"
         [(* 10 (count w)) [0.0 -1000.0 0.0 1000.0 0.0 0.5 0.5 0.5 0.0 0.0]]
         [(alength a) (vec (take 10 a))]))

;; The same tiny render check.cljc pins for the other four runtimes.
(check "tiny-checksum" 2966265507
       (ray/checksum (ray-native/render-native
                      {:width 8 :height 5 :samples 2 :depth 4 :seed 7})))

;; Every linear colour equal to ray.cljc's, compared as doubles before they are
;; turned into bytes, so a drift in the last bits fails too. The small render
;; reaches all three materials and the sky; the benchmark-size one also reaches
;; a metal ray being absorbed, which the small one never does.
(defn raw [o] (vec (mapcat (fn [c] [(:x c) (:y c) (:z c)]) (ray/render-raw o))))

(doseq [[name o] [["same-colours-small" {:width 24 :height 14 :samples 4 :depth 6 :seed 3}]
                  ["same-colours-bench" {:width 100 :height 60 :samples 30 :depth 10 :seed 7}]]]
  (check name true (= (raw o) (vec (ray-native/render-raw-native o)))))

(println (if (zero? @failures) "ALL PASS" (str @failures " FAILED")))
(when (pos? @failures) (System/exit 1))
