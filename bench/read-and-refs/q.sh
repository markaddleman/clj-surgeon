#!/bin/bash
# q RUN  (command on stdin): run it in the repository of the run, print at most 30000 characters, log it
r=$1; d=/var/tmp/meas; c=$(cat); repo=$(cat $d/runs/$r.repo) || exit 9
s=$(date +%s%3N); cd $d/$repo; o=$(timeout 110 bash -c "$c" 2>&1 | head -c 30000); printf '%s\n' "$o"
jq -nc --arg c "$c" --arg n "${#o}" --arg ms "$(( $(date +%s%3N)-s ))" --rawfile o <(printf '%s' "$o") '{c:$c,n:($n|tonumber),ms:($ms|tonumber),o:$o}' >> $d/runs/$r.log
