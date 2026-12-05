# The four runtimes

One section each: how it reaches C, what it will not carry, and what it costs.
Both games are in the tables on their own pages;
[reading-the-numbers.md](reading-the-numbers.md) says how to quote them.

## The short comparison

| | reaches C via | structs by value | primitive arrays |
|---|---|---|---|
| babashka | `babashka.ffi`, built into bb | yes, as maps | `aset-double` over plain `aset` |
| Clojure/JVM | raylib-clj, coffi on Panama | yes, as maps | `^"[D"` / `^"[I"` on the defs |
| jank | `cpp/` interop, the real header | yes, transparently | **none at all** |
| jolt | `jolt.ffi` via net.b12n/raylib | yes, `:by-value` plus a pointer | `^double/1` / `^int/1` |

Every one of the four carries structs by value. That is worth stating plainly,
because the sibling repo's documentation claimed otherwise about two of them
until September 2026.

## babashka

`babashka.ffi` ships inside bb, so a port is a source file and nothing else.
No build step, no dependencies, fastest of the four to get on screen.

It is not scalar-only. It passes structs by value in both directions,
including a 120-byte `Mesh` returned from `GenMeshCube`. Where a port here
packs a `Color` into a uint anyway, that is a choice rather than a workaround:
a four-byte all-integer struct rides in a single register on both ABIs, so the
packed int is the same memory with no map built per call.

The cost is that the game logic runs on an interpreter. At helitorus's default
resolution that is invisible, since all four runtimes hit the frame cap. At 900
rings it is a third of the frame rate, and in mesh-instancing's `spin` mode it
is the slowest of the four by a wide margin.

Needs bb **1.13.220**; `babashka.ffi` is absent in 1.12.212.

## Clojure on the JVM

raylib-clj binds raylib with coffi on Panama, so structs arrive as ordinary
Clojure maps and nothing is packed. The comfortable end of the four.

It is also the fastest, and by more in mesh-instancing than in helitorus,
because `mem/write-float` compiles to a direct store and that game is mostly
writes.

Two things to know. The array type hints are load-bearing: without `^"[D"` and
`^"[I"` every `aget` resolves reflectively, which measured thirty times slower.
And where raylib-clj does not bind a call, coffi's `defcfn` takes the C symbol
and the types and nothing else, so extending the binding inside your own file
is a few lines. The mesh-instancing port declares seven that way.

Needs a JDK 22 or newer, and three JVM flags that are all mandatory.

## jank

jank includes the real header, so `Mesh` and `Material` cross by value with no
ceremony at all. Of the four FFIs it is the one that never has to think about
struct layout.

What it does not have is primitive arrays. `double-array`, `int-array` and
`aget` all exist in `clojure.core.jank` and all throw `TODO: port ...`,
verified against upstream at 2026-09-20. Buffers are therefore `malloc`'d
natives, cast to `(:* double)` or `(:* float)`, and carried as `cpp/box`
values, because a native pointer cannot be a jank fn's parameter: arguments
arrive boxed and `cpp/aget` will not subscript them. That is the same
constraint as the one a jank fn meets from the other side, where it may not
*return* a native value.

**Measure the `-O3` binary.** The `:base` profile builds at `-O0` and the
difference is eleven times. `bb release` then `bb run-release`.

There is no JVM, so no `Math/*`, no `parse-long` and no `format`. C maths comes
from `math.h`, the clock from `GetTime`, integer parsing from `TextToInteger`.

## jolt

`jolt.ffi` through `net.b12n/raylib`, which is a real wrapper rather than a raw
binding, so most of the struct work is already done. It passes structs by value
with `[:by-value [:struct ...]]` on the parameter and a pointer to an allocated
layout buffer as the argument.

It sits second in helitorus and third in mesh-instancing, which is the one
place the two games disagree about ordering between neighbours. The wrapper
writes matrices field by field at word offsets, and that is a lot of individual
writes.

Needs `jolt` 0.8.0 or newer; the bindings are pinned by sha.

## A plain loop, outside the games

In December 2026 Michiel Borkent posted a chart in the Clojurians Slack
([#babashka](https://clojurians.slack.com/archives/CLX41ASCS/p1796496124965149))
showing SCI's loop performance across every babashka release since mid-2022,
best of five runs on an Apple M4 Max. Loop and long arithmetic had just got
faster in SCI, and master was down to 114 ms from 188 in the latest release.
The form it times:

```clojure
(loop [val 0 cnt 10000000] (if (pos? cnt) (recur (inc val) (dec cnt)) val))
```

Here is the same form, run through `time` and best of five again, on this
repo's M1 Pro:

![A 10-million-iteration loop on jolt and three babashka releases](../demos/loop-benchmark.svg)

| runtime | best of 5, M1 Pro | his chart, M4 Max |
|---|---|---|
| jolt 0.8.33 | 18.1 ms | |
| babashka 1.13.230 | 316 ms | |
| babashka 1.13.220 | 327 ms | 189 ms (1.13.219) |
| babashka 1.12.196 | 614 ms | 346 ms |

```sh
$ jolt -e '(time (loop [val 0 cnt 10000000] (if (pos? cnt) (recur (inc val) (dec cnt)) val)))'
"Elapsed time: 18.12 msecs"
10000000
```

1.13.230 is the latest release as of this measurement, and his chart stops at
1.13.226 before master, so it has no bar of its own there. Against 1.13.220 it
came out faster in all ten interleaved pairs, by about 4%. The master build
with the new SCI speedup wasn't measured here.

The two older babashka rows are there to place the machine. Both come out
about 1.75 times his figure, so the gap is the hardware and the same ratio
holds across versions. jolt compiles the loop to native code through Chez
Scheme while babashka interprets it, and that accounts for most of the 17x
against 1.13.230. Passing the count in from the command line instead of
writing it as a literal gave the same 18 ms, and ten times the count took ten
times as long (190 ms), so nothing was folded away at compile time.

One trap turned up while measuring this. Run from a directory outside
`~/dev`, the `bb` on the path resolved through mise to the global 1.12.196
rather than 1.13.220, and printed 620 ms. Check `bb --version` from the
directory you time in.

The rows live at the top of `scripts/loop_chart.clj`, so after a re-measure
edit them along with the table and redraw the chart:

```sh
bb scripts/loop_chart.clj docs/demos/loop-benchmark.svg
```

## One layout note that applies to all four

raylib declares `Matrix` as `m0 m4 m8 m12` then `m1 m5 m9 m13`, so in
**declaration order** the translation column sits at slots 3, 7 and 11. Every
port here has to get that right, and getting it wrong stacks every instance at
the origin, which is indistinguishable from several other bugs.
