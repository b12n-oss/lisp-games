This Helitorus runs with [Squint](https://github.com/squint-cljs/squint) (not on node or deno but) on the JavaScript runtime [Bun](https://bun.com/). Bun is a single executable, in comparison it delivers high framerates.

To set up the cloned repository:

```
bun init -y
bun install squint-cljs@latest
bun squint src_squint/loadlib.cljs
```

To run:

```
bun squint run helitorus.cljs
```
