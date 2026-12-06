#!/bin/zsh
# Regression test for scripts/ray_round.sh: an interrupted run must exit
# non-zero and must not claim "checksum ... on every render". zsh runs a string
# trap on INT and then carries on, which once let an interrupted run print an
# empty checksum and exit 0. Takes about a minute (one jank compile).
#
#   scripts/ray_round_test.sh            # BB_BINS is passed through if set
cd ${0:A:h}/..
out=$(mktemp)
RAY="8 5 1 2" RUNS=1 scripts/ray_round.sh 4 > $out 2>&1 &
pid=$!
until grep -q '^[0-9.]* [0-9.]' $out 2>/dev/null; do
  kill -0 $pid 2>/dev/null || { print "FAIL ray_round.sh ended before its first round:"; tail -3 $out; exit 1 }
  sleep 0.5
done
kill -INT $pid
wait $pid; code=$?
if [[ $code -ne 0 ]] && ! grep -q 'on every render' $out; then
  print "PASS interrupted run exits $code without claiming success"; rm -f $out
else
  print "FAIL interrupted run exited $code"; tail -3 $out; rm -f $out; exit 1
fi
