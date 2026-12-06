;; Times ray.cljc, the naive ray tracer behind the ray benchmark. Algorithm from
;; "Ray Tracing in One Weekend" by Peter Shirley (CC0 1.0, see NOTICE.md); the
;; benchmark's shape from Jeaye Wilkerson's post "Tracing rays with jank".
;;
;; Args: width height samples depth runs out.ppm. Prints, in this order:
;;   runtime <name>
;;   run <i> <ms>        one line per run, render time only
;;   best <ms>
;;   checksum <n>        the same on every runtime, or something is wrong
;; and writes the last run's image to out.ppm.
;;
;;   cd bench/ray && clojure -M main.cljc 100 60 10 10 5 /tmp/ray.ppm
;;   cd bench/ray && jank --module-path . -O3 --eagerness eager run main.cljc -- 100 60 10 10 5 /tmp/ray.ppm
;;   cd bench/ray && jolt run main.cljc 100 60 10 10 5 /tmp/ray.ppm
;;   cd bench/ray && bb -cp . main.cljc 100 60 10 10 5 /tmp/ray.ppm
;;
;; jank needs --eagerness eager here: by default it compiles each function the
;; first time it runs, which puts about 16 s of compiling inside run 1.
(require 'ray)

(defn now-ns [] #?(:jank (current-time) :default (System/nanoTime)))

(defn tenth [ms] (/ (double (long (+ 0.5 (* 10.0 ms)))) 10.0))

(let [[w h samples depth runs out] *command-line-args*
      opts {:width (parse-long w) :height (parse-long h)
            :samples (parse-long samples) :depth (parse-long depth) :seed 7}
      runs (parse-long runs)]
  (println "runtime" #?(:bb "babashka" :jank "jank" :jolt "jolt" :clj "clojure"))
  (loop [i 1 best nil px nil]
    (if (<= i runs)
      (let [t0 (now-ns)
            px (ray/render opts)
            ms (/ (double (- (now-ns) t0)) 1.0e6)]
        (println "run" i (tenth ms))
        (recur (inc i) (if (or (nil? best) (< ms best)) ms best) px))
      (do (println "best" (tenth best))
          (println "checksum" (ray/checksum px))
          (spit out (ray/ppm px (:width opts) (:height opts)))))))
