# Notice

This repository is under the Eclipse Public License 2.0, in [LICENSE](LICENSE).
Every game in it is a port of somebody else's work, so this file records where
each one came from and reproduces the licence it arrived under.

The rule for this repo: **a port lands with its credit, in the same commit.**
Not afterwards, and not only in the root README. Each game directory carries the
attribution, each runtime's README repeats it, and each source file opens with
it, because a directory copied out on its own takes no README with it.

## helitorus

From `examples/helitorus.clj` in
[babashka/ffi](https://github.com/babashka/ffi/blob/main/examples/helitorus.clj),
written by **Michiel Borkent** ([@borkdude](https://github.com/borkdude)) and
committed as
[`1034e56`](https://github.com/babashka/ffi/commit/1034e56) on 2026-08-28.

That example is where all of it came from: the helix wound around a torus, the
swept tube, the per-ring painter ordering, the 2D cross-product backface test,
the lighting and the hsl palette. The ports here keep the maths unchanged and
change only how each runtime reaches raylib.

The jolt port arrived by way of the `helitorus` example in
[jlt-commons/raylib-jlt](https://github.com/jlt-commons/raylib-jlt), which is
itself a port of the same original. Its twenty-one shared constants and the
`hsl(337..349, 100..78%, 17..72%)` palette are how you can check that for
yourself.

His own header credits it one step further back, to a Scittle demo that drew the
same figure to a 2D canvas (`scittle/resources/public/helitorus.html`). We have
not been able to check that file directly, so this is his attribution repeated
rather than one we verified.

babashka/ffi is MIT licensed:

```
MIT License

Copyright © 2026 Michiel Borkent

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## mesh-instancing

From `examples/shaders/shaders_mesh_instancing.c` in
[raylib](https://github.com/raysan5/raylib/blob/master/examples/shaders/shaders_mesh_instancing.c),
by **Ramon Santamaria** ([@raysan5](https://github.com/raysan5)) and
contributors. Unlike helitorus, this one is raylib's own example rather than
anyone's port of anything: it is not in babashka/ffi, and the lineage stops
here.

The instancing idea, the shader structure and the ten thousand cubes come from
that original. The lighting and fog shaders here follow the jolt port in
[jlt-commons/raylib-jlt](https://github.com/jlt-commons/raylib-jlt), which is
itself a port of the same C example.

What the ports here added is a second mode. raylib builds its matrices once and
orbits the camera, which measures a GPU; `spin` rebuilds every matrix every
frame, which measures the runtime. Say which mode a number came from.

raylib's examples are zlib/libpng licensed, and zlib asks two things that
survive being ported: that the origin is not misrepresented, and that altered
versions are plainly marked. The header of each source file is that marking and
has to stay accurate.

```
Copyright (c) 2013-2026 Ramon Santamaria (@raysan5)

This software is provided "as-is", without any express or implied warranty. In no event
will the authors be held liable for any damages arising from the use of this software.

Permission is granted to anyone to use this software for any purpose, including commercial
applications, and to alter it and redistribute it freely, subject to the following restrictions:

  1. The origin of this software must not be misrepresented; you must not claim that you
  wrote the original software. If you use this software in a product, an acknowledgment
  in the product documentation would be appreciated but is not required.

  2. Altered source versions must be plainly marked as such, and must not be misrepresented
  as being the original software.

  3. This notice may not be removed or altered from any source distribution.
```

## ray benchmark

`bench/ray/` is not a port. It is a ray tracer written for this repo, and two
sources shaped it.

The algorithm follows **"Ray Tracing in One Weekend"** by **Peter Shirley**,
with Trevor David Black and Steve Hollasch on later editions, published at
[raytracing.github.io](https://raytracing.github.io/) (checked at
[`0ab7db4`](https://github.com/RayTracing/raytracing.github.io/commit/0ab7db4c08fe)
on 2026-12-06). The diffuse, metal and glass materials, the Schlick
reflectance and the camera all come from the book. The book and its code are
dedicated to the public domain under CC0 1.0, reproduced in full below.

The benchmark's shape, naive map-based Clojure timed across runtimes, comes
from **Jeaye Wilkerson**'s post
["Tracing rays with jank"](https://jank-lang.org/blog/2026-06-01-optimization/)
(2026-06-01), which times his own tracer on Clojure and jank. His tracer is
published without a licence, so **no code was taken from it**. This one was
written from the book instead, and its numbers are not comparable to his.

```
Creative Commons Legal Code

CC0 1.0 Universal

    CREATIVE COMMONS CORPORATION IS NOT A LAW FIRM AND DOES NOT PROVIDE
    LEGAL SERVICES. DISTRIBUTION OF THIS DOCUMENT DOES NOT CREATE AN
    ATTORNEY-CLIENT RELATIONSHIP. CREATIVE COMMONS PROVIDES THIS
    INFORMATION ON AN "AS-IS" BASIS. CREATIVE COMMONS MAKES NO WARRANTIES
    REGARDING THE USE OF THIS DOCUMENT OR THE INFORMATION OR WORKS
    PROVIDED HEREUNDER, AND DISCLAIMS LIABILITY FOR DAMAGES RESULTING FROM
    THE USE OF THIS DOCUMENT OR THE INFORMATION OR WORKS PROVIDED
    HEREUNDER.

Statement of Purpose

The laws of most jurisdictions throughout the world automatically confer
exclusive Copyright and Related Rights (defined below) upon the creator
and subsequent owner(s) (each and all, an "owner") of an original work of
authorship and/or a database (each, a "Work").

Certain owners wish to permanently relinquish those rights to a Work for
the purpose of contributing to a commons of creative, cultural and
scientific works ("Commons") that the public can reliably and without fear
of later claims of infringement build upon, modify, incorporate in other
works, reuse and redistribute as freely as possible in any form whatsoever
and for any purposes, including without limitation commercial purposes.
These owners may contribute to the Commons to promote the ideal of a free
culture and the further production of creative, cultural and scientific
works, or to gain reputation or greater distribution for their Work in
part through the use and efforts of others.

For these and/or other purposes and motivations, and without any
expectation of additional consideration or compensation, the person
associating CC0 with a Work (the "Affirmer"), to the extent that he or she
is an owner of Copyright and Related Rights in the Work, voluntarily
elects to apply CC0 to the Work and publicly distribute the Work under its
terms, with knowledge of his or her Copyright and Related Rights in the
Work and the meaning and intended legal effect of CC0 on those rights.

1. Copyright and Related Rights. A Work made available under CC0 may be
protected by copyright and related or neighboring rights ("Copyright and
Related Rights"). Copyright and Related Rights include, but are not
limited to, the following:

  i. the right to reproduce, adapt, distribute, perform, display,
     communicate, and translate a Work;
 ii. moral rights retained by the original author(s) and/or performer(s);
iii. publicity and privacy rights pertaining to a person's image or
     likeness depicted in a Work;
 iv. rights protecting against unfair competition in regards to a Work,
     subject to the limitations in paragraph 4(a), below;
  v. rights protecting the extraction, dissemination, use and reuse of data
     in a Work;
 vi. database rights (such as those arising under Directive 96/9/EC of the
     European Parliament and of the Council of 11 March 1996 on the legal
     protection of databases, and under any national implementation
     thereof, including any amended or successor version of such
     directive); and
vii. other similar, equivalent or corresponding rights throughout the
     world based on applicable law or treaty, and any national
     implementations thereof.

2. Waiver. To the greatest extent permitted by, but not in contravention
of, applicable law, Affirmer hereby overtly, fully, permanently,
irrevocably and unconditionally waives, abandons, and surrenders all of
Affirmer's Copyright and Related Rights and associated claims and causes
of action, whether now known or unknown (including existing as well as
future claims and causes of action), in the Work (i) in all territories
worldwide, (ii) for the maximum duration provided by applicable law or
treaty (including future time extensions), (iii) in any current or future
medium and for any number of copies, and (iv) for any purpose whatsoever,
including without limitation commercial, advertising or promotional
purposes (the "Waiver"). Affirmer makes the Waiver for the benefit of each
member of the public at large and to the detriment of Affirmer's heirs and
successors, fully intending that such Waiver shall not be subject to
revocation, rescission, cancellation, termination, or any other legal or
equitable action to disrupt the quiet enjoyment of the Work by the public
as contemplated by Affirmer's express Statement of Purpose.

3. Public License Fallback. Should any part of the Waiver for any reason
be judged legally invalid or ineffective under applicable law, then the
Waiver shall be preserved to the maximum extent permitted taking into
account Affirmer's express Statement of Purpose. In addition, to the
extent the Waiver is so judged Affirmer hereby grants to each affected
person a royalty-free, non transferable, non sublicensable, non exclusive,
irrevocable and unconditional license to exercise Affirmer's Copyright and
Related Rights in the Work (i) in all territories worldwide, (ii) for the
maximum duration provided by applicable law or treaty (including future
time extensions), (iii) in any current or future medium and for any number
of copies, and (iv) for any purpose whatsoever, including without
limitation commercial, advertising or promotional purposes (the
"License"). The License shall be deemed effective as of the date CC0 was
applied by Affirmer to the Work. Should any part of the License for any
reason be judged legally invalid or ineffective under applicable law, such
partial invalidity or ineffectiveness shall not invalidate the remainder
of the License, and in such case Affirmer hereby affirms that he or she
will not (i) exercise any of his or her remaining Copyright and Related
Rights in the Work or (ii) assert any associated claims and causes of
action with respect to the Work, in either case contrary to Affirmer's
express Statement of Purpose.

4. Limitations and Disclaimers.

 a. No trademark or patent rights held by Affirmer are waived, abandoned,
    surrendered, licensed or otherwise affected by this document.
 b. Affirmer offers the Work as-is and makes no representations or
    warranties of any kind concerning the Work, express, implied,
    statutory or otherwise, including without limitation warranties of
    title, merchantability, fitness for a particular purpose, non
    infringement, or the absence of latent or other defects, accuracy, or
    the present or absence of errors, whether or not discoverable, all to
    the greatest extent permissible under applicable law.
 c. Affirmer disclaims responsibility for clearing rights of other persons
    that may apply to the Work or any use thereof, including without
    limitation any person's Copyright and Related Rights in the Work.
    Further, Affirmer disclaims responsibility for obtaining any necessary
    consents, permissions or other rights required for any use of the
    Work.
 d. Affirmer understands and acknowledges that Creative Commons is not a
    party to this document and has no duty or obligation with respect to
    this CC0 or use of the Work.
```

## raylib

Every port links against [raylib](https://www.raylib.com), which is zlib/libpng
licensed. raylib is not bundled here, and each example loads whatever copy the
system provides.

## A sibling repo, and why this file exists

[b12n-oss/raylib-pacman](https://github.com/b12n-oss/raylib-pacman) does the
same thing for Pac-Man, and it also began from one of Michiel Borkent's
babashka/ffi examples. That repo linked the example but never named him, and it
took him asking before the credit went in. This file is here so that does not
happen twice.
