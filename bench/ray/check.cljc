;; Checks for ray.cljc, the naive ray tracer behind the ray benchmark. The same
;; file runs on Clojure, jank, jolt and babashka. Algorithm from "Ray Tracing in
;; One Weekend" by Peter Shirley (CC0 1.0, see NOTICE.md); the benchmark's shape
;; from Jeaye Wilkerson's post "Tracing rays with jank", with no code taken.
;; docs/guide/ray-benchmark.md has the results. Prints PASS or FAIL per check
;; and exits non-zero on any FAIL.
;;
;;   cd bench/ray && clojure -M check.cljc
;;   cd bench/ray && jank --module-path . -O3 run check.cljc
;;   cd bench/ray && jolt run check.cljc
;;   cd bench/ray && bb -cp . check.cljc
(require 'ray)

(def failures (atom 0))

(defn check [name expected actual]
  (if (= expected actual)
    (println "PASS" name)
    (do (swap! failures inc)
        (println "FAIL" name "expected" (pr-str expected) "actual" (pr-str actual)))))

(defn draws [st n]
  (loop [st st n n acc []]
    (if (zero? n)
      acc
      (let [[x st'] (ray/rng-next st)]
        (recur st' (dec n) (conj acc x))))))

;; Computed independently: s' = (1664525 s + 1013904223) mod 2^32 from s = 42,
;; each divided by 2^32.
(check "rng-first-three"
       [0.2523451747838408 0.08812504541128874 0.5772811982315034]
       (draws (ray/rng 42) 3))

(check "v3-dot" 32.0 (ray/v-dot (ray/v3 1.0 2.0 3.0) (ray/v3 4.0 5.0 6.0)))
(check "v3-length" 5.0 (ray/v-length (ray/v3 3.0 4.0 0.0)))

(check "hit-front" 0.5
       (:t (ray/hit-sphere {:center (ray/v3 0.0 0.0 -1.0) :radius 0.5
                            :material {:kind :diffuse :albedo (ray/v3 0.5 0.5 0.5)}}
                           {:origin (ray/v3 0.0 0.0 0.0) :dir (ray/v3 0.0 0.0 -1.0)}
                           0.001 1.0e9)))

(check "hit-miss" nil
       (ray/hit-sphere {:center (ray/v3 0.0 5.0 -1.0) :radius 0.5
                        :material {:kind :diffuse :albedo (ray/v3 0.5 0.5 0.5)}}
                       {:origin (ray/v3 0.0 0.0 0.0) :dir (ray/v3 0.0 0.0 -1.0)}
                       0.001 1.0e9))

(let [raw (ray/render-raw {:width 4 :height 3 :samples 1 :depth 3 :seed 1})]
  (check "ratio-free" true
         (boolean (and (= 12 (count raw))
                       (every? (fn [c] (every? double? [(:x c) (:y c) (:z c)])) raw)))))

(let [px (ray/render {:width 8 :height 5 :samples 2 :depth 4 :seed 7})]
  (check "pixel-range" true
         (boolean (and (= 40 (count px))
                       (every? (fn [p] (every? (fn [c] (<= 0 c 255)) p)) px))))
  (check "tiny-checksum" 2966265507 (ray/checksum px)))

(check "ppm-header" "P3\n8 5\n255\n"
       (subs (ray/ppm (ray/render {:width 8 :height 5 :samples 1 :depth 2 :seed 7}) 8 5) 0 11))

(println (if (zero? @failures) "ALL PASS" (str @failures " FAILED")))
(when (pos? @failures)
  #?(:jank (cpp/exit 1) :default (System/exit 1)))
