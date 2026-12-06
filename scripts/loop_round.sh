#!/bin/zsh
# Times Michiel Borkent's SCI loop benchmark,
#   (loop [val 0 cnt 10000000] (if (pos? cnt) (recur (inc val) (dec cnt)) val))
# on Clojure, jank (-O3), jolt, jolt inside a jolt.native region, and one or
# more babashka binaries. Each round runs every runtime once, in a fresh
# process, so slow drift hits all of them alike.
# docs/guide/runtimes.md ("A plain loop, outside the games") has the results.
#
#   scripts/loop_round.sh [rounds]                        # default 10
#   BB_BINS="/path/to/bb-new /path/to/bb-old" scripts/loop_round.sh
#
# BB_BINS defaults to the bb that `bb` resolves to in the directory you run
# this from. Prints one line per round, then the best and worst per column. Check the load column: anything well above 1 means
# another job is competing for the cores.
set -u
rounds=${1:-10}
# Resolve the default bb here, before the cd below. A mise shim picks its
# version from the cwd, and the temp dir would get the global one instead.
bbs=(${=BB_BINS:-$({ mise which bb || command -v bb } 2>/dev/null)})
F='(time (loop [val 0 cnt 10000000] (if (pos? cnt) (recur (inc val) (dec cnt)) val)))'
# The same loop as a native region, which jolt -e compiles to machine code with
# its MIR JIT when f is defined, outside the timed call. A jolt build binary
# would hand it to the C compiler instead, which solves this loop in closed
# form and deletes it, so there is nothing to time there.
FN="(require '[jolt.native :refer [native]]) (defn f [n] (native [^long n] (loop [val 0 cnt n] (if (pos? cnt) (recur (inc val) (dec cnt)) val)))) (time (f 10000000))"

work=$(mktemp -d)
# zsh runs a string trap on INT or TERM and then carries on, so cleanup goes on
# EXIT and an interrupt exits outright rather than finishing with no results.
trap 'rm -rf "$work"' EXIT
trap 'print -u2 "interrupted"; exit 130' INT TERM
# Clojure reads deps.edn from the cwd, so pin it here rather than inherit one.
print '{:deps {org.clojure/clojure {:mvn/version "1.12.3"}}}' > $work/deps.edn
print -r -- "$F" > $work/loop.jank
cd $work

ms() { grep -o '[0-9.]* m' | head -1 | tr -d ' m' }

jv=$(jolt --version | awk '{print $2}' | tr -d v)
header="load clojure jank-O3 jolt-$jv jolt-$jv-native"
for b in $bbs; do header="$header bb-$($b --version | awk '{print $2}' | tr -d v)"; done
print "$header"

out=$work/rounds.txt
for i in $(seq $rounds); do
  line="$(sysctl -n vm.loadavg | awk '{print $2}')"
  line="$line $(clojure -M -e "$F" 2>&1 | ms)"
  line="$line $(jank -O3 run loop.jank 2>&1 | ms)"
  line="$line $(jolt -e "$F" 2>&1 | ms)"
  line="$line $(jolt -e "$FN" 2>&1 | ms)"
  for b in $bbs; do line="$line $($b -e "$F" 2>&1 | ms)"; done
  print "$line" | tee -a $out
done

if [[ ! -s $out ]]; then print "FAIL no rounds were recorded"; exit 1; fi
cols=$(( 5 + ${#bbs} ))
for which in best worst; do
  printf '%-6s' "$which:"
  for c in $(seq $cols); do
    if [[ $which == best ]]; then v=$(awk -v c=$c '{print $c}' $out | sort -n | head -1)
    else v=$(awk -v c=$c '{print $c}' $out | sort -n | tail -1); fi
    printf ' %s' "$v"
  done
  print
done
