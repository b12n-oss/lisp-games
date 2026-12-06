;; A naive ray tracer, for timing how Clojure-family runtimes cope with plain,
;; map-heavy Clojure. The same file runs on Clojure, jank, jolt and babashka.
;;
;; The algorithm follows "Ray Tracing in One Weekend" by Peter Shirley
;; (https://raytracing.github.io/, CC0 1.0, see NOTICE.md): diffuse, metal and
;; glass spheres under a sky gradient. The benchmark's shape, naive maps timed
;; across runtimes, comes from Jeaye Wilkerson's post "Tracing rays with jank"
;; (https://jank-lang.org/blog/2026-06-01-optimization/). No code was taken
;; from his tracer; this one was written for this repo.
;;
;; Deliberately naive: every vector, ray, sphere and hit is a map. Two rules
;; keep the four runtimes rendering identical pixels:
;;   - no long ever meets a division: (/ 1 3) is a ratio on three of the
;;     runtimes and 0 on jank. Every quantity in the geometry is a double;
;;     longs appear only as loop counters, the LCG state and the checksum;
;;   - the maths is + - * / and sqrt only, which IEEE 754 pins exactly, and the
;;     random numbers come from a seeded LCG threaded through by hand.
(ns ray)

(defn sqrt [x] #?(:jank (cpp/jank.runtime.sqrt x) :default (Math/sqrt x)))

;; ---------------------------------------------------------------- random

;; 32-bit LCG (Numerical Recipes constants). The state stays below 2^32 and the
;; multiplier below 2^21, so (* a s) < 2^53 and never overflows a long. jank
;; 0.1-alpha returns a double from mod once the operands pass 32 bits, exact
;; but a double, so each step goes back through long.
(defn mod32 [x] (long (mod x 4294967296)))

(defn rng [seed] {:s (mod32 seed)})

(defn rng-next [{:keys [s]}]
  (let [s' (mod32 (+ (* 1664525 s) 1013904223))]
    [(/ (double s') 4294967296.0) {:s s'}]))

;; ---------------------------------------------------------------- vectors

(defn v3 [x y z] {:x x :y y :z z})
(defn v+ [a b] (v3 (+ (:x a) (:x b)) (+ (:y a) (:y b)) (+ (:z a) (:z b))))
(defn v- [a b] (v3 (- (:x a) (:x b)) (- (:y a) (:y b)) (- (:z a) (:z b))))
(defn v* [a b] (v3 (* (:x a) (:x b)) (* (:y a) (:y b)) (* (:z a) (:z b))))
(defn v-scale [a k] (v3 (* (:x a) k) (* (:y a) k) (* (:z a) k)))
(defn v-dot [a b] (+ (* (:x a) (:x b)) (* (:y a) (:y b)) (* (:z a) (:z b))))
(defn v-cross [a b]
  (v3 (- (* (:y a) (:z b)) (* (:z a) (:y b)))
      (- (* (:z a) (:x b)) (* (:x a) (:z b)))
      (- (* (:x a) (:y b)) (* (:y a) (:x b)))))
(defn v-length-sq [a] (v-dot a a))
(defn v-length [a] (sqrt (v-length-sq a)))
(defn v-unit [a] (v-scale a (/ 1.0 (v-length a))))

(defn abs* [x] (if (neg? x) (- x) x))

(defn near-zero? [a]
  (and (< (abs* (:x a)) 1.0e-8) (< (abs* (:y a)) 1.0e-8) (< (abs* (:z a)) 1.0e-8)))

(defn rand-in-unit-sphere
  "A point inside the unit sphere, by rejection. Returns [point rng-state]."
  [st]
  (loop [st st]
    (let [[a st] (rng-next st)
          [b st] (rng-next st)
          [c st] (rng-next st)
          p (v3 (- (* 2.0 a) 1.0) (- (* 2.0 b) 1.0) (- (* 2.0 c) 1.0))]
      (if (< (v-length-sq p) 1.0) [p st] (recur st)))))

(defn reflect [v n] (v- v (v-scale n (* 2.0 (v-dot v n)))))

(defn refract [uv n eta]
  (let [cos-t (min (- (v-dot uv n)) 1.0)
        perp (v-scale (v+ uv (v-scale n cos-t)) eta)
        para (v-scale n (- (sqrt (abs* (- 1.0 (v-length-sq perp))))))]
    (v+ perp para)))

(defn reflectance
  "Schlick's approximation, with the fifth power written as multiplies."
  [cosine ior]
  (let [r (/ (- 1.0 ior) (+ 1.0 ior))
        r0 (* r r)
        m (- 1.0 cosine)]
    (+ r0 (* (- 1.0 r0) m m m m m))))

;; ---------------------------------------------------------------- rays and hits

(defn ray-at [{:keys [origin dir]} t] (v+ origin (v-scale dir t)))

(defn hit-sphere
  "The nearest hit of ray on sphere with t in (t-min, t-max), or nil."
  [{:keys [center radius material]} r t-min t-max]
  (let [oc (v- (:origin r) center)
        a (v-length-sq (:dir r))
        half-b (v-dot oc (:dir r))
        c (- (v-length-sq oc) (* radius radius))
        disc (- (* half-b half-b) (* a c))]
    (when-not (neg? disc)
      (let [sq (sqrt disc)
            near (/ (- (- half-b) sq) a)
            far (/ (+ (- half-b) sq) a)
            t (cond (< t-min near t-max) near
                    (< t-min far t-max) far)]
        (when t
          (let [p (ray-at r t)
                outward (v-scale (v- p center) (/ 1.0 radius))
                front? (neg? (v-dot (:dir r) outward))]
            {:t t :point p :front? front? :material material
             :normal (if front? outward (v-scale outward -1.0))}))))))

(defn hit-world [world r t-min t-max]
  (reduce (fn [best s]
            (if-let [h (hit-sphere s r t-min (if best (:t best) t-max))] h best))
          nil world))

(defn scatter
  "Returns [attenuation scattered-ray-or-nil rng-state]."
  [r {:keys [point normal front? material]} st]
  (case (:kind material)
    :diffuse
    (let [[p st] (rand-in-unit-sphere st)
          d (v+ normal (v-unit p))]
      [(:albedo material) {:origin point :dir (if (near-zero? d) normal d)} st])

    :metal
    (let [[p st] (rand-in-unit-sphere st)
          d (v+ (reflect (v-unit (:dir r)) normal) (v-scale p (:fuzz material)))]
      [(:albedo material) (when (pos? (v-dot d normal)) {:origin point :dir d}) st])

    :glass
    (let [ior (:ior material)
          ratio (if front? (/ 1.0 ior) ior)
          u (v-unit (:dir r))
          cos-t (min (- (v-dot u normal)) 1.0)
          sin-t (sqrt (- 1.0 (* cos-t cos-t)))
          [x st] (rng-next st)
          d (if (or (> (* ratio sin-t) 1.0) (> (reflectance cos-t ratio) x))
              (reflect u normal)
              (refract u normal ratio))]
      [(v3 1.0 1.0 1.0) {:origin point :dir d} st])))

(defn ray-color
  "Returns [colour rng-state]."
  [r world depth st]
  (if (<= depth 0)
    [(v3 0.0 0.0 0.0) st]
    (if-let [h (hit-world world r 0.001 1.0e9)]
      (let [[att scattered st] (scatter r h st)]
        (if scattered
          (let [[c st] (ray-color scattered world (dec depth) st)]
            [(v* att c) st])
          [(v3 0.0 0.0 0.0) st]))
      (let [t (* 0.5 (+ (:y (v-unit (:dir r))) 1.0))]
        [(v+ (v-scale (v3 1.0 1.0 1.0) (- 1.0 t)) (v-scale (v3 0.5 0.7 1.0) t)) st]))))

;; ---------------------------------------------------------------- scene

(defn diffuse [r g b] {:kind :diffuse :albedo (v3 r g b)})

(def big-spheres
  [{:center (v3 0.0 -1000.0 0.0) :radius 1000.0 :material (diffuse 0.5 0.5 0.5)}
   {:center (v3 -1.2 0.5 -1.0) :radius 0.5 :material (diffuse 0.4 0.2 0.1)}
   {:center (v3 0.0 0.5 -1.0) :radius 0.5 :material {:kind :glass :ior 1.5}}
   {:center (v3 1.2 0.5 -1.0) :radius 0.5
    :material {:kind :metal :albedo (v3 0.7 0.6 0.5) :fuzz 0.0}}])

(defn scene
  "The ground, three large spheres and up to 30 small ones on a jittered 6x5
  grid, placed from seed 1. Small spheres too close to a large one are left out."
  []
  (loop [st (rng 1) cells (for [i (range 6) j (range 5)] [i j]) acc big-spheres]
    (if-let [[[i j] & more] (seq cells)]
      (let [[a st] (rng-next st)
            [b st] (rng-next st)
            [m st] (rng-next st)
            [c1 st] (rng-next st)
            [c2 st] (rng-next st)
            [c3 st] (rng-next st)
            center (v3 (+ -2.5 (double i) (- (* 0.6 a) 0.3))
                       0.15
                       (+ -2.6 (* 0.8 (double j)) (- (* 0.6 b) 0.3)))
            clear? (every? (fn [s] (> (v-length (v- center (:center s))) 0.7))
                           (rest big-spheres))
            material (cond (< m 0.6) (diffuse (* c1 c2) (* c2 c3) (* c3 c1))
                           (< m 0.85) {:kind :metal
                                       :albedo (v3 (+ 0.5 (* 0.5 c1)) (+ 0.5 (* 0.5 c2))
                                                   (+ 0.5 (* 0.5 c3)))
                                       :fuzz (* 0.5 c1)}
                           :else {:kind :glass :ior 1.5})]
        (recur st more (if clear? (conj acc {:center center :radius 0.15 :material material}) acc)))
      acc)))

;; ---------------------------------------------------------------- camera and render

(defn camera
  "A fixed camera at (0 1 3) looking at (0 0 -1), with a viewport 2 high at
  distance 1, so a 90 degree vertical field of view with no tan in sight."
  [width height]
  (let [aspect (/ (double width) (double height))
        from (v3 0.0 1.0 3.0)
        w (v-unit (v- from (v3 0.0 0.0 -1.0)))
        u (v-unit (v-cross (v3 0.0 1.0 0.0) w))
        v (v-cross w u)
        horizontal (v-scale u (* 2.0 aspect))
        vertical (v-scale v 2.0)]
    {:origin from :horizontal horizontal :vertical vertical
     :lower-left (v- (v- (v- from (v-scale horizontal 0.5)) (v-scale vertical 0.5)) w)}))

(defn sample-pixel
  "The summed colour of one pixel over samples jittered rays. Returns
  [colour rng-state]. Its own function rather than a loop inside render-raw's
  loop: jank 0.1-alpha emits broken C++ for a loop bound in a let inside
  another loop that then recurs."
  [{:keys [origin horizontal vertical lower-left]} world i j wd hd samples depth st]
  (loop [n 0 st st sum (v3 0.0 0.0 0.0)]
    (if (= n samples)
      [sum st]
      (let [[du st] (rng-next st)
            [dv st] (rng-next st)
            u (/ (+ (double i) du) wd)
            v (/ (+ (double j) dv) hd)
            dir (v- (v+ (v+ lower-left (v-scale horizontal u)) (v-scale vertical v))
                    origin)
            [c st] (ray-color {:origin origin :dir dir} world depth st)]
        (recur (inc n) st (v+ sum c))))))

(defn render-raw
  "The averaged linear colour of every pixel, row 0 at the top, as v3 maps."
  [{:keys [width height samples depth seed]}]
  (let [world (scene)
        cam (camera width height)
        wd (double (dec width))
        hd (double (dec height))
        inv (/ 1.0 (double samples))]
    (loop [j (dec height) i 0 st (rng seed) out []]
      (cond
        (neg? j) out
        (= i width) (recur (dec j) 0 st out)
        :else
        (let [[sum st] (sample-pixel cam world i j wd hd samples depth st)]
          (recur j (inc i) st (conj out (v-scale sum inv))))))))

(defn clamp [x lo hi] (if (< x lo) lo (if (> x hi) hi x)))

(defn to-byte [c] (long (* 255.999 (clamp (sqrt c) 0.0 1.0))))

(defn render
  "Every pixel as [r g b] longs in 0..255, gamma 2, row 0 at the top."
  [opts]
  (mapv (fn [c] [(to-byte (:x c)) (to-byte (:y c)) (to-byte (:z c))]) (render-raw opts)))

(defn checksum
  "A 32-bit rolling hash of every channel, for comparing renders across runtimes."
  [pixels]
  (reduce (fn [h [r g b]]
            (let [h (mod32 (+ (* 31 h) r))
                  h (mod32 (+ (* 31 h) g))]
              (mod32 (+ (* 31 h) b))))
          0 pixels))

(defn ppm [pixels width height]
  (apply str "P3\n" width " " height "\n255\n"
         (map (fn [[r g b]] (str r " " g " " b "\n")) pixels)))
