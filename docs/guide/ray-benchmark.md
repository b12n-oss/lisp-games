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

![Best render per runtime: Clojure 2.9 s, jank 4.7 s, jolt 2.5 s, jolt with native regions 0.16 s, babashka 11.9 s](../demos/ray-benchmark.svg)

| runtime | best | slowest round's best | best first render |
|---|---|---|---|
| jolt 0.8.33-64-g317dd9603, native regions | 0.164 s | 0.169 s | 0.164 s |
| jolt 0.8.33-64-g317dd9603 | 2.50 s | 2.55 s | 2.51 s |
| Clojure 1.12.3, JDK 25 | 2.85 s | 3.47 s | 3.03 s |
| jank 0.1-alpha, `-O3` | 4.68 s | 5.12 s | 4.92 s |
| babashka 1.13.230 | 11.89 s | 12.54 s | 11.91 s |

The first row is different code, written over double arrays in `jolt.native`
regions, and it has [its own section](#jolt-with-native-regions) below. The
other four run the same file.

All twenty-five processes printed the same image checksum, `1573463632`, so
every row computed the same image. A checksum can't say the picture is right, since a
bug shared by all five would agree with itself, so the render above was checked
by eye: the glass sphere shows the scene upside down and the metal one reflects
its neighbours.

Of the four running the same code, jolt comes out first, ahead of Clojure,
with jank 1.6 to 1.9 times their time and babashka about 4.8 times jolt's. That is close to the reverse of
the [loop benchmark](runtimes.md), where Clojure and jank were both well ahead
of plain jolt. A tight loop over longs rewards a JIT or a C++ compiler. This
tracer spends its time allocating small maps and looking keywords up in them,
and Chez Scheme's allocator and collector seem to handle that well. Nobody
profiled it, though. It's a guess from putting the two results side by side.

The post's ordering differs too. jank ended up slightly faster than Clojure on
Jeaye's tracer, and here it's 1.6 times slower. With a different program on a
different machine, and a Homebrew jank (`jank-0.1-alpha`) that nobody checked
against the work the post describes, the two results don't contradict each
other.

## jolt with native regions

`bench/ray/ray_native.clj` is the same tracer rewritten for jolt's
`jolt.native` regions, which `jolt run` compiles to machine code with its MIR
JIT when the file loads. A region can't hold maps, so the scene and camera that
`ray.cljc` builds are flattened into double arrays and one region renders every
pixel, with no allocation per ray. Its helpers repeat `ray.cljc`'s arithmetic
in the same order, down to multiplying by `1/length` where `ray.cljc` does, and
draw random numbers in the same sequence. `bench/ray/check_native.clj` checks
that its linear colours equal `ray.cljc`'s bit for bit, before they become
bytes, on a small render and on the benchmark-size one.

It renders the benchmark in 0.164 s, about 15 times faster than plain jolt's
2.50 s. Since it's different code, that row compares jolt with itself and
nothing else. Nobody has rewritten the tracer over primitive arrays for the
other runtimes, and they'd likely speed up too.

One trap came up writing it. Inside a region, `cond`, and an `if` or `when`
with no else branch whose value is used, return `nil` without an error, so
every `if` here that produces a value has both branches. The `nil` from an `if`
with no else branch is deliberate in jolt, and
[jolt-lang/jolt#2132](https://github.com/jolt-lang/jolt/issues/2132) asks
whether using its value should be a compile error. A fix so that `cond` ending
in `true` or `:else` returns its value went into jolt's `main` on 2026-12-06 as
[jolt-lang/jolt#2134](https://github.com/jolt-lang/jolt/pull/2134), from
[#2133](https://github.com/jolt-lang/jolt/pull/2133), and isn't in a release
yet.

## What to know before quoting it

Both jolt rows are a development build, 64 commits past 0.8.33. In a separate
run of the plain tracer the 0.8.33 release was about 3% slower: three
alternating pairs gave 2.60 to 2.62 s for the release and 2.52 to 2.54 s for
the build.

jank runs with `--eagerness eager`. Left to its default, jank compiles each
function at `-O3` the first time it's called, and that put about 16 s of
compiling inside the first timed render. Eager mode compiles at load, before
the clock starts, so a jank process sits for about 20 s before its first render.

The machine was busy, with other jobs holding the load average between 8.8 and 15.3.
Both jolt rows stayed within 3% across rounds, babashka within 6% and jank
within 10%. Clojure's bests ran from 2.85 to 3.47 s, a 22% spread that comes
mostly from one slow round, and that's wider than the 14% between Clojure and
jolt. An earlier set of rounds at loads from 7 to 9 had Clojure at 2.68 s and
the same order throughout. The "best first render" column is the fastest first
render over the five rounds, and Clojure's sits 0.18 s above its best, inside
that same spread.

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
`bench/ray/main.cljc` and `bench/ray/check.cljc`, and the native version's are
in `bench/ray/main_native.clj` and `bench/ray/check_native.clj`. To redraw the chart, edit
`:rows` in `docs/demos/ray-benchmark.edn`, then:

```sh
bb scripts/bar_chart.clj docs/demos/ray-benchmark.edn docs/demos/ray-benchmark.svg
```
