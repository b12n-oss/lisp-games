#!/bin/zsh
# Regression test for scripts/loop_round.sh: an interrupted run must exit
# non-zero and must not print the best/worst summary. zsh runs a string trap
# on INT and then carries on, which once let an interrupted run delete its
# results, keep going and exit 0.
#
#   scripts/loop_round_test.sh            # BB_BINS is passed through if set
cd ${0:A:h}/..
out=$(mktemp)
scripts/loop_round.sh 4 > $out 2>&1 &
pid=$!
until grep -q '^[0-9.]* [0-9.]' $out 2>/dev/null; do
  kill -0 $pid 2>/dev/null || { print "FAIL loop_round.sh ended before its first round:"; tail -3 $out; exit 1 }
  sleep 0.5
done
kill -INT $pid
wait $pid; code=$?
if [[ $code -ne 0 ]] && ! grep -q '^best:' $out; then
  print "PASS interrupted run exits $code without a summary"; rm -f $out
else
  print "FAIL interrupted run exited $code"; tail -3 $out; rm -f $out; exit 1
fi
