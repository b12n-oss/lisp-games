#!/bin/zsh
# Times bench/ray, a naive ray tracer written from "Ray Tracing in One
# Weekend" (Peter Shirley, CC0) in the style of Jeaye Wilkerson's post
# "Tracing rays with jank", on Clojure, jank (-O3), jolt, jolt with its hot
# path in jolt.native regions, and one or more babashka binaries.
# docs/guide/ray-benchmark.md has the results.
#
#   scripts/ray_round.sh [rounds]                         # default 3
#   BB_BINS="/path/to/bb-new /path/to/bb-old" scripts/ray_round.sh
#   RAY="100 60 30 10" scripts/ray_round.sh               # width height samples depth
#
# Each round runs every runtime once, in a fresh process that renders RUNS
# times (default 3). Per runtime it keeps the first render, which on the JVM
# includes JIT warm-up, and the best. jank runs with --eagerness eager so its
# -O3 compile happens at load, outside the timed renders. Every render must
# print the same checksum; any mismatch is a FAIL and exit 1.
set -u
rounds=${1:-3}
ray=(${=RAY:-100 60 30 10})
runs=${RUNS:-3}
# Resolve the default bb before the cd below: a mise shim picks its version
# from the cwd.
bbs=(${=BB_BINS:-$({ mise which bb || command -v bb } 2>/dev/null)})
here=${0:A:h}
cd $here/../bench/ray

work=$(mktemp -d)
# zsh runs a string trap on INT or TERM and then carries on, so cleanup goes on
# EXIT and an interrupt exits outright rather than finishing with no results.
trap 'rm -rf "$work"' EXIT
trap 'print -u2 "interrupted"; exit 130' INT TERM

jv=$(jolt --version | awk '{print $2}' | tr -d v)
# jolt-<ver>-native times bench/ray/main_native.clj: the same pixels from
# different code, the hot path in jolt.native regions over double arrays.
names=(clojure jank "jolt-$jv" "jolt-$jv-native")
for b in $bbs; do names+=("bb-$($b --version | awk '{print $2}' | tr -d v)"); done

run_one() {  # $1 = index into names
  local i=$1 out=$work/ppm
  case $i in
    1) clojure -M main.cljc $ray $runs $out ;;
    2) jank --module-path . -O3 --eagerness eager run main.cljc -- $ray $runs $out ;;
    3) jolt run main.cljc $ray $runs $out ;;
    4) jolt run main_native.clj $ray $runs $out ;;
    *) ${bbs[$((i-4))]} -cp . main.cljc $ray $runs $out ;;
  esac 2>&1
}

print "ray $ray, $runs renders per process, $rounds rounds"
print "load ${(j: :)names}   (best ms per process)"
for r in $(seq $rounds); do
  line="$(sysctl -n vm.loadavg | awk '{print $2}')"
  for i in $(seq ${#names}); do
    o=$(run_one $i)
    first=$(print -r -- $o | awk '$1=="run" && $2==1 {print $3}')
    best=$(print -r -- $o | awk '$1=="best" {print $2}')
    sum=$(print -r -- $o | awk '$1=="checksum" {print $2}')
    if [[ -z $best || -z $sum ]]; then
      print "FAIL ${names[$i]} printed no result:"; print -r -- $o | tail -5; exit 1
    fi
    print "${names[$i]} $first $best $sum" >> $work/all.txt
    line="$line $best"
  done
  print $line
done

print
print "per runtime: first-run best, best, worst best, checksum"
for n in $names; do
  awk -v n=$n '$1==n' $work/all.txt | sort -k3 -n | awk -v n=$n '
    NR==1 {best=$3; sum=$4} {worst=$3; if (f=="" || $2+0<f+0) f=$2}
    END {printf "%-14s %10s %10s %10s %s\n", n, f, best, worst, sum}'
done

if [[ ! -s $work/all.txt ]]; then print "FAIL no results were recorded"; exit 1; fi
sums=$(awk '{print $4}' $work/all.txt | sort -u)
if [[ $(print -r -- $sums | wc -l | tr -d ' ') != 1 ]]; then
  print "FAIL checksums differ:"; awk '{print $1, $4}' $work/all.txt | sort -u; exit 1
fi
print "checksum $sums on every render"
