;; Times ray_native.clj, the jolt-only ray tracer whose hot path runs in
;; jolt.native regions. Algorithm from "Ray Tracing in One Weekend" by Peter
;; Shirley (CC0 1.0, see NOTICE.md); the benchmark's shape from Jeaye
;; Wilkerson's post "Tracing rays with jank", with no code taken.
;;
;; Different code from main.cljc's tracer, written over double arrays, but it
;; renders the same pixels (check_native.clj). Args and output as main.cljc:
;; width height samples depth runs out.ppm, then runtime, run, best, checksum.
;;
;;   cd bench/ray && jolt run main_native.clj 100 60 10 10 5 /tmp/ray.ppm
;;
;; Under jolt run the regions are compiled by jolt's MIR JIT when this file
;; loads, before the clock starts. Needs jolt 0.8.34 or newer, for cond in a
;; region.
(require 'ray 'ray-native)

(defn tenth [ms] (/ (double (long (+ 0.5 (* 10.0 ms)))) 10.0))

(let [[w h samples depth runs out] *command-line-args*
      opts {:width (parse-long w) :height (parse-long h)
            :samples (parse-long samples) :depth (parse-long depth) :seed 7}
      runs (parse-long runs)]
  (println "runtime" "jolt-native")
  (loop [i 1 best nil px nil]
    (if (<= i runs)
      (let [t0 (System/nanoTime)
            px (ray-native/render-native opts)
            ms (/ (double (- (System/nanoTime) t0)) 1.0e6)]
        (println "run" i (tenth ms))
        (recur (inc i) (if (or (nil? best) (< ms best)) ms best) px))
      (do (println "best" (tenth best))
          (println "checksum" (ray/checksum px))
          (spit out (ray/ppm px (:width opts) (:height opts)))))))
