;; Draws docs/demos/loop-benchmark.svg, the chart in docs/guide/runtimes.md
;; ("A plain loop, outside the games"). The loop it times is Michiel
;; Borkent's SCI benchmark. Edit `rows` after a re-measure, then:
;;   bb scripts/loop_chart.clj docs/demos/loop-benchmark.svg

(require '[clojure.string :as str])

(def rows [["Clojure 1.12.3"    :clj  8.2]
           ["jank 0.1-alpha -O3" :jank 13.0]
           ["jolt 0.8.33"       :jolt 17.8]
           ["babashka 1.13.230" :bb   312]
           ["babashka 1.13.220" :bb   326]
           ["babashka 1.12.196" :bb   604]])

(def W 720) (def x0 190) (def plot-w 450) (def vmax 700)
(def top 96) (def pitch 44) (def bar-h 22)
(def H (+ top (* pitch (count rows)) 52))
(defn sx [v] (+ x0 (* plot-w (/ v vmax))))
(defn fmt [v] (if (< v 100) (format "%.1f" (double v)) (str (long v))))
(defn bar-path [x y w h]
  ;; square at the baseline, 4px rounded data end
  (let [r (min 4 (/ w 2))]
    (format "M%.1f,%.1f H%.1f Q%.1f,%.1f %.1f,%.1f V%.1f Q%.1f,%.1f %.1f,%.1f H%.1f Z"
            (double x) (double y) (double (- (+ x w) r)) (double (+ x w)) (double y)
            (double (+ x w)) (double (+ y r)) (double (- (+ y h) r)) (double (+ x w))
            (double (+ y h)) (double (- (+ x w) r)) (double (+ y h)) (double x))))

(def plot-bottom (+ top (* pitch (count rows))))

(def svg
  (str/join "\n"
            (concat
             [(format "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 %d %d\" width=\"%d\" height=\"%d\" role=\"img\" aria-labelledby=\"t d\" font-family=\"-apple-system, BlinkMacSystemFont, 'Segoe UI', Helvetica, Arial, sans-serif\">" W H W H)
              "<title id=\"t\">A 10-million-iteration loop on four Clojure runtimes</title>"
              "<desc id=\"d\">Best of 10 runs on an Apple M1 Pro, lower is better. Clojure 1.12.3: 8.2 ms. jank 0.1-alpha at -O3: 13.0 ms. jolt 0.8.33: 17.8 ms. babashka 1.13.230: 312 ms. babashka 1.13.220: 326 ms. babashka 1.12.196: 604 ms.</desc>"
              "<style>"
              ".bg{fill:#ffffff}.t1{fill:#191919}.t2{fill:#666666}.grid{stroke:#e6e6e6}.base{stroke:#999999}"
              ".jolt{fill:#257de0}.bb{fill:#f47230}.clj{fill:#00b894}.jank{fill:#f2a600}"
              "@media (prefers-color-scheme: dark){.bg{fill:#191919}.t1{fill:#efefef}.t2{fill:#9c9c9c}.grid{stroke:#333333}.base{stroke:#666666}.jolt{fill:#338ced}.bb{fill:#e76624}.clj{fill:#00a888}.jank{fill:#d28e05}}"
              "</style>"
              (format "<rect class=\"bg\" width=\"%d\" height=\"%d\" rx=\"8\"/>" W H)
              "<text class=\"t1\" x=\"24\" y=\"38\" font-size=\"18\" font-weight=\"600\">A 10-million-iteration loop (lower is better)</text>"
              "<text class=\"t2\" x=\"24\" y=\"62\" font-size=\"13\" font-family=\"ui-monospace, Menlo, monospace\">(loop [val 0 cnt 10000000] (if (pos? cnt) (recur (inc val) (dec cnt)) val))</text>"
              "<text class=\"t2\" x=\"24\" y=\"82\" font-size=\"13\">Best of 10 runs, one fresh process each, Apple M1 Pro under load, December 2026</text>"]
             (for [v [0 200 400 600]]
               (str (format "<line class=\"grid\" x1=\"%.1f\" x2=\"%.1f\" y1=\"%d\" y2=\"%d\"/>" (double (sx v)) (double (sx v)) (- top 4) plot-bottom)
                    (format "<text class=\"t2\" x=\"%.1f\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\">%d</text>" (double (sx v)) (+ plot-bottom 18) v)))
             [(format "<text class=\"t2\" x=\"%.1f\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\">milliseconds</text>" (double (sx 350)) (+ plot-bottom 38))]
             (map-indexed
              (fn [i [label k v]]
                (let [y (+ top (* i pitch) (/ (- pitch bar-h) 2))
                      w (- (sx v) x0)
                      cy (+ y (/ bar-h 2) 4.5)]
                  (str "<g><title>" label ": " (fmt v) " ms</title>"
                       (format "<text class=\"t1\" x=\"%d\" y=\"%.1f\" font-size=\"13\" text-anchor=\"end\">%s</text>" (- x0 12) (double cy) label)
                       (format "<path class=\"%s\" d=\"%s\"/>" (name k) (bar-path x0 y w bar-h))
                       (format "<text class=\"t1\" x=\"%.1f\" y=\"%.1f\" font-size=\"13\" font-weight=\"600\">%s ms</text>" (double (+ x0 w 8)) (double cy) (fmt v))
                       "</g>")))
              rows)
             [(format "<line class=\"base\" x1=\"%d\" x2=\"%d\" y1=\"%d\" y2=\"%d\"/>" x0 x0 (- top 4) plot-bottom)
              "</svg>"])))

(spit (first *command-line-args*) (str svg "\n"))
