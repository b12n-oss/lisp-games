;; Draws a horizontal bar chart of benchmark results as an SVG, one bar per
;; row, coloured by runtime (:clj :jank :jolt :bb), with dark-mode colours and
;; a tooltip per bar. The rows and labels live in an EDN file beside the SVG:
;;   bb scripts/bar_chart.clj docs/demos/loop-benchmark.edn docs/demos/loop-benchmark.svg
;;   bb scripts/bar_chart.clj docs/demos/ray-benchmark.edn docs/demos/ray-benchmark.svg

(require '[clojure.string :as str]
         '[clojure.edn :as edn])

(def spec (edn/read-string (slurp (first *command-line-args*))))
(def rows (:rows spec))
(def unit (:unit spec))
(def vmax (:vmax spec))

(def W 720) (def x0 190) (def plot-w 450)
(def top 96) (def pitch 44) (def bar-h 22)
(def H (+ top (* pitch (count rows)) 52))
(defn sx [v] (+ x0 (* plot-w (/ v vmax))))
(defn fmt [v] (cond (< v 1) (format "%.2f" (double v)) (< v 100) (format "%.1f" (double v)) :else (str (long v))))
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
              (str "<title id=\"t\">" (:title spec) "</title>")
              (str "<desc id=\"d\">" (:desc spec) " " (str/join " " (for [[label _ v] rows] (str label ": " (fmt v) " " unit "."))) "</desc>")
              "<style>"
              ".bg{fill:#ffffff}.t1{fill:#191919}.t2{fill:#666666}.grid{stroke:#e6e6e6}.base{stroke:#999999}"
              ".jolt{fill:#257de0}.bb{fill:#f47230}.clj{fill:#00b894}.jank{fill:#f2a600}"
              "@media (prefers-color-scheme: dark){.bg{fill:#191919}.t1{fill:#efefef}.t2{fill:#9c9c9c}.grid{stroke:#333333}.base{stroke:#666666}.jolt{fill:#338ced}.bb{fill:#e76624}.clj{fill:#00a888}.jank{fill:#d28e05}}"
              "</style>"
              (format "<rect class=\"bg\" width=\"%d\" height=\"%d\" rx=\"8\"/>" W H)
              (str "<text class=\"t1\" x=\"24\" y=\"38\" font-size=\"18\" font-weight=\"600\">" (:heading spec) "</text>")
              (str "<text class=\"t2\" x=\"24\" y=\"62\" font-size=\"13\" font-family=\"ui-monospace, Menlo, monospace\">" (:code spec) "</text>")
              (str "<text class=\"t2\" x=\"24\" y=\"82\" font-size=\"13\">" (:subtitle spec) "</text>")]
             (for [v (:ticks spec)]
               (str (format "<line class=\"grid\" x1=\"%.1f\" x2=\"%.1f\" y1=\"%d\" y2=\"%d\"/>" (double (sx v)) (double (sx v)) (- top 4) plot-bottom)
                    (format "<text class=\"t2\" x=\"%.1f\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\">%d</text>" (double (sx v)) (+ plot-bottom 18) v)))
             [(format "<text class=\"t2\" x=\"%.1f\" y=\"%d\" font-size=\"12\" text-anchor=\"middle\">%s</text>" (double (sx (/ vmax 2))) (+ plot-bottom 38) (:axis spec))]
             (map-indexed
              (fn [i [label k v]]
                (let [y (+ top (* i pitch) (/ (- pitch bar-h) 2))
                      w (- (sx v) x0)
                      cy (+ y (/ bar-h 2) 4.5)]
                  (str "<g><title>" label ": " (fmt v) " " unit "</title>"
                       (format "<text class=\"t1\" x=\"%d\" y=\"%.1f\" font-size=\"13\" text-anchor=\"end\">%s</text>" (- x0 12) (double cy) label)
                       (format "<path class=\"%s\" d=\"%s\"/>" (name k) (bar-path x0 y w bar-h))
                       (format "<text class=\"t1\" x=\"%.1f\" y=\"%.1f\" font-size=\"13\" font-weight=\"600\">%s %s</text>" (double (+ x0 w 8)) (double cy) (fmt v) unit)
                       "</g>")))
              rows)
             [(format "<line class=\"base\" x1=\"%d\" x2=\"%d\" y1=\"%d\" y2=\"%d\"/>" x0 x0 (- top 4) plot-bottom)
              "</svg>"])))

(spit (second *command-line-args*) (str svg "\n"))
