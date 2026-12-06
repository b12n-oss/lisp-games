# A naive ray tracer

The two games here spend their time on arithmetic over primitive buffers and on
writes into foreign memory. Most Clojure builds maps, looks keys up in them and
builds new maps, so this benchmark times that kind of code: a small ray tracer
where every vector, ray, sphere and hit is a map, written once and run
unchanged on all four runtimes.

![The benchmark scene: three large spheres in diffuse, glass and metal, and smaller ones scattered on a grey ground](../demos/ray-benchmark.png)

That image is the same scene at 400x240. The benchmark renders it at 100x60.

## Where it comes from

The idea is Jeaye Wilkerson's. His post
["Tracing rays with jank"](https://jank-lang.org/blog/2026-06-01-optimization/)
(June 2026) times a deliberately naive Clojure ray tracer on JVM Clojure and on
jank, to see how well jank copes with idiomatic map-heavy code. His tracer has
no licence, so this repo doesn't use it. `bench/ray/ray.cljc` was written for
this repo from Peter Shirley's
["Ray Tracing in One Weekend"](https://raytracing.github.io/), which is CC0,
with the same diffuse, metal and glass materials. [credit.md](credit.md) and
`NOTICE.md` have the details.

Since it's a different program, its numbers can't be set against his. His
tracer took 2.53 s on Clojure 1.12.4 on an x86_64 Linux machine, which tells
you nothing about this one.

## The numbers

Best render out of five rounds, each round one fresh process per runtime that
renders three times, on an Apple M1 Pro. 100x60 pixels, 30 samples per pixel,
up to 10 bounces:

![Best render per runtime: Clojure 2.7 s, jank 4.6 s, jolt 2.5 s, babashka 11.7 s](../demos/ray-benchmark.svg)

| runtime | best | slowest round's best | best first render |
|---|---|---|---|
| jolt 0.8.33-64-g317dd9603 | 2.49 s | 2.52 s | 2.50 s |
| Clojure 1.12.3, JDK 25 | 2.68 s | 2.98 s | 2.88 s |
| jank 0.1-alpha, `-O3` | 4.57 s | 4.72 s | 4.92 s |
| babashka 1.13.230 | 11.74 s | 11.90 s | 11.74 s |

All twenty processes printed the same image checksum, `1573463632`, so the four
runtimes did the same work. A checksum can't say the picture is right, since a
bug shared by all four would agree with itself, so the render above was checked
by eye: the glass sphere shows the scene upside down and the metal one reflects
its neighbours.

jolt comes out first, just ahead of Clojure, with jank a little under twice
their time and babashka about 4.7 times jolt's. That is close to the reverse of
the [loop benchmark](runtimes.md), where Clojure and jank were both well ahead
of plain jolt. A tight loop over longs rewards a JIT or a C++ compiler. This
tracer spends its time allocating small maps and looking keywords up in them,
and Chez Scheme's allocator and collector seem to handle that well. Nobody
profiled it, though. It's a guess from putting the two results side by side.

The post's ordering differs too. jank ended up slightly faster than Clojure on
Jeaye's tracer, and here it's 1.7 times slower. With a different program on a
different machine, and a Homebrew jank (`jank-0.1-alpha`) that nobody checked
against the work the post describes, the two results don't contradict each
other.

## What to know before quoting it

The jolt row is a development build, 64 commits past 0.8.33. On this render
the 0.8.33 release was about 3% slower: three alternating pairs gave 2.60 to
2.62 s for the release and 2.52 to 2.54 s for the build.

jank runs with `--eagerness eager`. Left to its default, jank compiles each
function at `-O3` the first time it's called, and that put about 16 s of
compiling inside the first timed render. Eager mode compiles at load, before
the clock starts, so a jank process sits for about 20 s before its first render.

The machine was busy, with other jobs holding the load average between 7 and 9.
On the loop benchmark two sets of rounds at loads from 7 to 14 agreed within
2%. Here each runtime's bests stayed within about 3% across rounds, except
Clojure, whose bests ran from 2.68 to 2.98 s. That 11% spread is wider than
the 8% between Clojure and jolt, so "just ahead" is about as far as the jolt
lead goes. The "best first render" column is the fastest first render over the
five rounds, and Clojure's sits 0.2 s above its best, inside that same spread.

jank needed two small workarounds, both in ordinary Clojure that the other
runtimes run the same way. A `loop` bound in a `let` inside another `loop`
makes jank 0.1-alpha emit C++ that won't compile, so the per-pixel sample loop
is its own function. And jank's `mod` returns a double once its operands pass
32 bits, so the random-number step goes back through `long`.

## Why the images match

Each runtime has its own floating-point library and its own idea of division,
so getting identical pixels took two rules, both written at the top of
`ray.cljc`.

No long ever meets a division, because `(/ 1 3)` is a ratio on Clojure, jolt
and babashka and `0` on jank. Everything in the geometry is a double, and longs
show up only as loop counters, the random-number state and the checksum.

The maths sticks to `+ - * /` and `sqrt`, which IEEE 754 pins exactly, and
leaves out `tan` and `pow`, which may differ in the last bit between the JVM,
Chez and C++. The camera has a fixed viewport rather than a field-of-view
angle, gamma uses `sqrt`, and the random numbers come from a seeded 32-bit
generator that `render` threads through by hand.

## Running it

```sh
BB_BINS="/path/to/bb-1.13.230" scripts/ray_round.sh 5
```

`RAY="width height samples depth"` changes the render, and `RUNS` the renders
per process. Each runtime's own command, and the checks, are at the top of
`bench/ray/main.cljc` and `bench/ray/check.cljc`. To redraw the chart, edit
`:rows` in `docs/demos/ray-benchmark.edn`, then:

```sh
bb scripts/bar_chart.clj docs/demos/ray-benchmark.edn docs/demos/ray-benchmark.svg
```
