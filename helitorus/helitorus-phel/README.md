# Helitorus on Phel

[Phel](https://phel-lang.org) compiles to PHP. This port uses PHP's foreign function interface (FFI) to call raylib and rlgl directly.

## Run

Install PHP 8.5 or newer with the FFI extension, Composer, Babashka and raylib 6.0 or newer. If PHP cannot find raylib, set `RAYLIB_PATH` to the full path of the shared library.

From this directory, run

```sh
composer install
bb doctor
bb check
bb helitorus
```

The launcher enables FFI for this PHP process. `bb check` loads the library and computes a frame without opening a window.

Drag to turn and scroll to zoom. Left and right change the winding count. Hold up or down to change the resolution.

```sh
bb helitorus 10                 # quit after 10 seconds of animation
bb helitorus 3 out.png 40 400   # capture frame 40 at 400 rings
bb shot                         # save helitorus.png at the default resolution
```

## How it works

The vertex loops use PHP arithmetic operators and reuse fixed-size arrays across frames. Phel computes the surface, sorts the rings by depth and sends one batch of triangles per ring to rlgl.

The display reports compute and draw time separately. The animation advances by at most 50 ms per frame. The frame rate uses the full frame time.

## Credit

Michiel Borkent ([@borkdude](https://github.com/borkdude)) wrote [the original Helitorus](https://github.com/babashka/ffi/blob/main/examples/helitorus.clj). This port follows the [Clojure version](../helitorus-clojure). See the [MIT notice](../../NOTICE.md#helitorus).
