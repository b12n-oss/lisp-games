;; The ray tracer from ray.cljc with its hot path in jolt.native regions, for
;; jolt only. Algorithm from "Ray Tracing in One Weekend" by Peter Shirley
;; (https://raytracing.github.io/, CC0 1.0, see NOTICE.md); the benchmark's
;; shape from Jeaye Wilkerson's post "Tracing rays with jank"
;; (https://jank-lang.org/blog/2026-06-01-optimization/), with no code taken.
;;
;; This is different code from ray.cljc, so its timing isn't a like-for-like
;; row. The scene and camera still come from ray.cljc, flattened into double
;; arrays, and one native region renders every pixel with no maps. It must
;; render the same pixels, so every helper below repeats ray.cljc's arithmetic
;; in the same order: v-unit multiplies by (/ 1.0 len), dot products and
;; Schlick's power group left to right, and the random draws come in the same
;; sequence. check_native.clj compares the two pixel for pixel.
;;
;; A region has no nullable values, so every if that yields a value here has
;; both branches. From jolt 0.8.34 a one-armed if or when used for its value
;; is a compile error, and a cond needs a catch-all (:else) to return one.
(ns ray-native
  (:require [ray]
            [jolt.native :refer [native defnative]]))

;; ---------------------------------------------------------------- layout

;; Ten doubles per sphere.
(def ^:private stride 10)

(defn scene-array
  "The spheres as cx cy cz radius kind ar ag ab fuzz ior, kind 0.0 diffuse,
  1.0 metal, 2.0 glass, unused slots 0.0."
  [world]
  (double-array
   (mapcat (fn [{:keys [center radius material]}]
             (let [{:keys [kind albedo fuzz ior]} material]
               [(:x center) (:y center) (:z center) radius
                (case kind :diffuse 0.0 :metal 1.0 :glass 2.0)
                (if albedo (:x albedo) 0.0) (if albedo (:y albedo) 0.0)
                (if albedo (:z albedo) 0.0)
                (or fuzz 0.0) (or ior 0.0)]))
           world)))

(defn camera-array
  "origin, horizontal, vertical and lower-left, x y z each."
  [{:keys [origin horizontal vertical lower-left]}]
  (double-array (mapcat (fn [v] [(:x v) (:y v) (:z v)])
                        [origin horizontal vertical lower-left])))

;; ---------------------------------------------------------------- helpers

;; ray/rng-next: the 32-bit LCG, its state in st[0].
(defnative rnd! [st]
  (let [s (mod (+ (* 1664525 (aget st 0)) 1013904223) 4294967296)]
    (aset st 0 s)
    (/ (double s) 4294967296.0)))

;; ray/rand-in-unit-sphere: draws in threes until the point is inside.
(defnative rand-in-unit-sphere! [st p]
  (loop [k 0]
    (let [a (rnd! st) b (rnd! st) c (rnd! st)
          x (- (* 2.0 a) 1.0) y (- (* 2.0 b) 1.0) z (- (* 2.0 c) 1.0)]
      (if (< (+ (+ (* x x) (* y y)) (* z z)) 1.0)
        (do (aset p 0 x) (aset p 1 y) (aset p 2 z) k)
        (recur (inc k))))))

(defnative abs* [x] (if (< x 0.0) (- x) x))

;; ray/hit-sphere for sphere i. On a hit writes t, point and normal into hit
;; (0 t, 1-3 point, 4-6 normal, 7 front? as 1.0 or 0.0) and answers 1.
(defnative hit-sphere! [scene i ox oy oz dx dy dz t-min t-max hit]
  (let [b (* i 10)
        cx (aget scene b) cy (aget scene (+ b 1)) cz (aget scene (+ b 2))
        radius (aget scene (+ b 3))
        ocx (- ox cx) ocy (- oy cy) ocz (- oz cz)
        a (+ (+ (* dx dx) (* dy dy)) (* dz dz))
        half-b (+ (+ (* ocx dx) (* ocy dy)) (* ocz dz))
        c (- (+ (+ (* ocx ocx) (* ocy ocy)) (* ocz ocz)) (* radius radius))
        disc (- (* half-b half-b) (* a c))]
    (if (< disc 0.0)
      0
      (let [sq (Math/sqrt disc)
            near (/ (- (- half-b) sq) a)
            far (/ (+ (- half-b) sq) a)
            in-near (< t-min near t-max)
            in-far (< t-min far t-max)]
        (if (or in-near in-far)
          (let [t (if in-near near far)
                px (+ ox (* dx t)) py (+ oy (* dy t)) pz (+ oz (* dz t))
                inv (/ 1.0 radius)
                nx (* (- px cx) inv) ny (* (- py cy) inv) nz (* (- pz cz) inv)
                front (< (+ (+ (* dx nx) (* dy ny)) (* dz nz)) 0.0)]
            (aset hit 0 t)
            (aset hit 1 px) (aset hit 2 py) (aset hit 3 pz)
            (if front
              (do (aset hit 4 nx) (aset hit 5 ny) (aset hit 6 nz) (aset hit 7 1.0))
              (do (aset hit 4 (* nx -1.0)) (aset hit 5 (* ny -1.0)) (aset hit 6 (* nz -1.0))
                  (aset hit 7 0.0)))
            1)
          0)))))

;; ray/hit-world: spheres in scene order, t-max narrowed to the best t so far.
;; Answers the index of the nearest sphere hit, or -1.
(defnative hit-world! [scene n ox oy oz dx dy dz t-min t-max hit]
  (loop [i 0 tm t-max found -1]
    (if (< i n)
      (if (= 1 (hit-sphere! scene i ox oy oz dx dy dz t-min tm hit))
        (recur (inc i) (aget hit 0) i)
        (recur (inc i) tm found))
      found)))

;; ray/reflectance, Schlick's approximation.
(defnative reflectance [cosine ior]
  (let [r (/ (- 1.0 ior) (+ 1.0 ior))
        r0 (* r r)
        m (- 1.0 cosine)]
    (+ r0 (* (* (* (* (* (- 1.0 r0) m) m) m) m) m))))

;; ray/scatter for the sphere at idx. Writes the attenuation into att and the
;; scattered direction into sd, and answers 1, or 0 when a metal absorbs it.
(defnative scatter! [scene idx st dx dy dz hit att sd p]
  (let [b (* idx 10)
        kind (aget scene (+ b 4))
        nx (aget hit 4) ny (aget hit 5) nz (aget hit 6)]
    (if (= kind 2.0)
      ;; glass
      (let [ior (aget scene (+ b 9))
            ratio (if (= (aget hit 7) 1.0) (/ 1.0 ior) ior)
            ilen (/ 1.0 (Math/sqrt (+ (+ (* dx dx) (* dy dy)) (* dz dz))))
            ux (* dx ilen) uy (* dy ilen) uz (* dz ilen)
            ndot (- (+ (+ (* ux nx) (* uy ny)) (* uz nz)))
            cos-t (if (< ndot 1.0) ndot 1.0)
            sin-t (Math/sqrt (- 1.0 (* cos-t cos-t)))
            x (rnd! st)]
        (aset att 0 1.0) (aset att 1 1.0) (aset att 2 1.0)
        (if (or (> (* ratio sin-t) 1.0) (> (reflectance cos-t ratio) x))
          (let [k (* 2.0 (+ (+ (* ux nx) (* uy ny)) (* uz nz)))]
            (aset sd 0 (- ux (* nx k))) (aset sd 1 (- uy (* ny k))) (aset sd 2 (- uz (* nz k))))
          (let [rdot (- (+ (+ (* ux nx) (* uy ny)) (* uz nz)))
                rcos (if (< rdot 1.0) rdot 1.0)
                perpx (* (+ ux (* nx rcos)) ratio)
                perpy (* (+ uy (* ny rcos)) ratio)
                perpz (* (+ uz (* nz rcos)) ratio)
                k (- (Math/sqrt (abs* (- 1.0 (+ (+ (* perpx perpx) (* perpy perpy)) (* perpz perpz))))))]
            (aset sd 0 (+ perpx (* nx k))) (aset sd 1 (+ perpy (* ny k))) (aset sd 2 (+ perpz (* nz k)))))
        1)
      (do
        (aset att 0 (aget scene (+ b 5))) (aset att 1 (aget scene (+ b 6)))
        (aset att 2 (aget scene (+ b 7)))
        (rand-in-unit-sphere! st p)
        (let [qx (aget p 0) qy (aget p 1) qz (aget p 2)]
          (if (= kind 0.0)
            ;; diffuse: normal + unit(p), or the normal when that's near zero
            (let [il (/ 1.0 (Math/sqrt (+ (+ (* qx qx) (* qy qy)) (* qz qz))))
                  ex (+ nx (* qx il)) ey (+ ny (* qy il)) ez (+ nz (* qz il))]
              (if (and (< (abs* ex) 1.0e-8) (< (abs* ey) 1.0e-8) (< (abs* ez) 1.0e-8))
                (do (aset sd 0 nx) (aset sd 1 ny) (aset sd 2 nz))
                (do (aset sd 0 ex) (aset sd 1 ey) (aset sd 2 ez)))
              1)
            ;; metal: reflect(unit(dir), normal) + p * fuzz, kept if it leaves
            (let [fuzz (aget scene (+ b 8))
                  ilen (/ 1.0 (Math/sqrt (+ (+ (* dx dx) (* dy dy)) (* dz dz))))
                  ux (* dx ilen) uy (* dy ilen) uz (* dz ilen)
                  k (* 2.0 (+ (+ (* ux nx) (* uy ny)) (* uz nz)))
                  ex (+ (- ux (* nx k)) (* qx fuzz))
                  ey (+ (- uy (* ny k)) (* qy fuzz))
                  ez (+ (- uz (* nz k)) (* qz fuzz))]
              (aset sd 0 ex) (aset sd 1 ey) (aset sd 2 ez)
              (if (> (+ (+ (* ex nx) (* ey ny)) (* ez nz)) 0.0) 1 0))))))))

(defnative zero3! [out] (aset out 0 0.0) (aset out 1 0.0) (aset out 2 0.0) 0)

;; ray/ray-color: writes the colour of one ray into out. Values read from the
;; shared scratch arrays are bound to locals before the recursive call
;; overwrites them.
(defnative ray-color! [scene n st ox oy oz dx dy dz depth hit att sd p out]
  (if (<= depth 0)
    (zero3! out)
    (let [idx (hit-world! scene n ox oy oz dx dy dz 0.001 1.0e9 hit)]
      (if (< idx 0)
        (let [il (/ 1.0 (Math/sqrt (+ (+ (* dx dx) (* dy dy)) (* dz dz))))
              t (* 0.5 (+ (* dy il) 1.0))
              s (- 1.0 t)]
          (aset out 0 (+ (* 1.0 s) (* 0.5 t)))
          (aset out 1 (+ (* 1.0 s) (* 0.7 t)))
          (aset out 2 (+ (* 1.0 s) (* 1.0 t)))
          0)
        (if (= 1 (scatter! scene idx st dx dy dz hit att sd p))
          (let [ar (aget att 0) ag (aget att 1) ab (aget att 2)
                px (aget hit 1) py (aget hit 2) pz (aget hit 3)
                sx (aget sd 0) sy (aget sd 1) sz (aget sd 2)]
            (ray-color! scene n st px py pz sx sy sz (dec depth) hit att sd p out)
            (aset out 0 (* ar (aget out 0)))
            (aset out 1 (* ag (aget out 1)))
            (aset out 2 (* ab (aget out 2)))
            0)
          (zero3! out))))))

;; ---------------------------------------------------------------- render

(defn render-raw-native
  "Every pixel's averaged linear colour, r g b in turn, rows from the top, as
  ray/render-raw computes them. opts as ray/render."
  [{:keys [width height samples depth seed]}]
  (let [scene (scene-array (ray/scene))
        cam (camera-array (ray/camera width height))
        width (long width) height (long height)
        samples (long samples) depth (long depth) seed (long seed)]
    (native [^doubles scene ^doubles cam ^long width ^long height
             ^long samples ^long depth ^long seed]
            (let [n (quot (alength scene) 10)
                  st (long-array 1)
                  hit (double-array 8) att (double-array 3) sd (double-array 3)
                  p (double-array 3) c (double-array 3) col (double-array 3)
                  out (double-array (* (* width height) 3))
                  ox (aget cam 0) oy (aget cam 1) oz (aget cam 2)
                  hx (aget cam 3) hy (aget cam 4) hz (aget cam 5)
                  vx (aget cam 6) vy (aget cam 7) vz (aget cam 8)
                  lx (aget cam 9) ly (aget cam 10) lz (aget cam 11)
                  wd (double (dec width)) hd (double (dec height))
                  inv (/ 1.0 (double samples))]
              (aset st 0 (mod seed 4294967296))
              (loop [j (dec height) i 0 k 0]
                (cond
                  (< j 0) out
                  (= i width) (recur (dec j) 0 k)
                  :else
                    (let [sum (loop [s 0 rx 0.0 gx 0.0 bx 0.0]
                                (if (= s samples)
                                  (do (aset c 0 rx) (aset c 1 gx) (aset c 2 bx) 0)
                                  (let [du (rnd! st) dv (rnd! st)
                                        u (/ (+ (double i) du) wd)
                                        v (/ (+ (double j) dv) hd)
                                        dx (- (+ (+ lx (* hx u)) (* vx v)) ox)
                                        dy (- (+ (+ ly (* hy u)) (* vy v)) oy)
                                        dz (- (+ (+ lz (* hz u)) (* vz v)) oz)]
                                    (ray-color! scene n st ox oy oz dx dy dz depth hit att sd p col)
                                    (recur (inc s) (+ rx (aget col 0)) (+ gx (aget col 1))
                                           (+ bx (aget col 2))))))]
                      (aset out k (* (aget c 0) inv))
                      (aset out (+ k 1) (* (aget c 1) inv))
                      (aset out (+ k 2) (* (aget c 2) inv))
                      (recur j (inc i) (+ k 3)))))))))

(defn render-native
  "Every pixel as [r g b] longs in 0..255, the same as ray/render."
  [opts]
  (let [a (render-raw-native opts)]
    (mapv (fn [k] [(ray/to-byte (aget a k)) (ray/to-byte (aget a (+ k 1)))
                   (ray/to-byte (aget a (+ k 2)))])
          (range 0 (alength a) 3))))
