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

;; Every pixel equal to ray.cljc's, on a render big enough to reach all three
;; materials and the sky.
(let [o {:width 24 :height 14 :samples 4 :depth 6 :seed 3}]
  (check "same-pixels" true (= (ray/render o) (ray-native/render-native o))))

(println (if (zero? @failures) "ALL PASS" (str @failures " FAILED")))
(when (pos? @failures) (System/exit 1))
