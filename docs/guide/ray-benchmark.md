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

![Best render per runtime: Clojure 2.6 s, jank 4.8 s, jolt 2.4 s, jolt with native regions 0.16 s, babashka 10.9 s](../demos/ray-benchmark.svg)

| runtime | best | slowest round's best | best first render |
|---|---|---|---|
| jolt 0.8.34, native regions | 0.156 s | 0.161 s | 0.157 s |
| jolt 0.8.34 | 2.35 s | 2.47 s | 2.36 s |
| Clojure 1.12.3, JDK 25 | 2.57 s | 2.98 s | 2.71 s |
| jank 0.1-alpha, `-O3` | 4.78 s | 4.94 s | 5.22 s |
| babashka 1.13.230 | 10.93 s | 11.02 s | 10.93 s |

The first row is different code, written over double arrays in `jolt.native`
regions, and it has [its own section](#jolt-with-native-regions) below. The
other four run the same file.

All twenty-five processes printed the same image checksum, `1573463632`, so
every row computed the same image. A checksum can't say the picture is right, since a
bug shared by all five would agree with itself, so the render above was checked
by eye: the glass sphere shows the scene upside down and the metal one reflects
its neighbours.

Of the four running the same code, jolt comes out first, ahead of Clojure,
with jank 1.9 to 2.0 times their time and babashka about 4.7 times jolt's. That is close to the reverse of
the [loop benchmark](runtimes.md), where Clojure and jank were both well ahead
of plain jolt. A tight loop over longs rewards a JIT or a C++ compiler. This
tracer spends its time allocating small maps and looking keywords up in them,
and Chez Scheme's allocator and collector seem to handle that well. Nobody
profiled it, though. It's a guess from putting the two results side by side.

The post's ordering differs too. jank ended up slightly faster than Clojure on
Jeaye's tracer, and here it's 1.9 times slower. With a different program on a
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

It renders the benchmark in 0.156 s, about 15 times faster than plain jolt's
2.35 s. Since it's different code, that row compares jolt with itself and
nothing else. Nobody has rewritten the tracer over primitive arrays for the
other runtimes, and they'd likely speed up too.

One trap came up writing it. Before jolt 0.8.34, a `cond` inside a region,
and an `if` or `when` with no else branch whose value is used, returned `nil`
without an error, so every `if` here that produces a value has both branches.
jolt 0.8.34 fixed both halves in
[jolt-lang/jolt#2134](https://github.com/jolt-lang/jolt/pull/2134), from
[#2133](https://github.com/jolt-lang/jolt/pull/2133). A `cond` that ends in
`true` or `:else` now returns its value, and the render loop uses one, so
`ray_native.clj` needs jolt 0.8.34 or newer. A
one-armed `if` or `when` used for its value is a compile error that asks for an
else, since a region has no nullable values to return.

## What to know before quoting it

Both jolt rows are the 0.8.34 release, built from its tag (`c9560a078`). The
rounds before these ran on a development build 64 commits past 0.8.33, at
loads from 8.8 to 15.3, and gave 2.50 s plain and 0.164 s native, so 0.8.34
came out 6% and 5% faster. Between the same two sets babashka, which didn't
change, came out 8% faster and jank 2% slower, so the machine moved as much
as jolt did. Read 0.8.34 as "no slower" rather than as a speed-up.

jank runs with `--eagerness eager`. Left to its default, jank compiles each
function at `-O3` the first time it's called, and that put about 16 s of
compiling inside the first timed render. Eager mode compiles at load, before
the clock starts, so a jank process sits for about 20 s before its first render.

These rounds ran with nothing else heavy on the machine and the load average
between 1.7 and 3.1. babashka stayed within 1% across rounds, the native jolt
row within 3%, jank within 4% and plain jolt within 5%. Clojure is the
exception: four rounds gave bests from 2.91 to 2.98 s and one gave 2.57 s, a
16% spread, so its "best" is one good round. jolt still beat it in every
round. A run of the same rounds on a busier machine, at loads from 4.9 to 6.9,
had the same order. The "best first render" column is the fastest first render
over the five rounds. Clojure's sits 0.14 s above its best, which is the JIT
warming up. jank's fastest first render, 5.22 s, is slower than its best in
every round.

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
