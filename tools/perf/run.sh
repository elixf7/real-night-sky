#!/usr/bin/env bash
# Phase 11 performance pass: one measured dev run.
#   tools/perf/run.sh <name> <shader pack zip | none> [extra gradle args...]
# Sets the Iris shader pack for the run (run/config/iris.properties; the original is kept in
# scratch/perf/iris.properties.orig and put back afterwards), runs the client with SKYWATCH_DEV_PERF=1,
# then collects the log and the perf-*.png screenshots into scratch/perf/<name>/.
set -u
cd "$(dirname "$0")/../.."
name="$1"; pack="$2"; shift 2
out="scratch/perf/$name"
mkdir -p "$out"
props=run/config/iris.properties
[ -f scratch/perf/iris.properties.orig ] || cp "$props" scratch/perf/iris.properties.orig
if [ "$pack" = "none" ]; then
  sed -i -E 's/^enableShaders=.*/enableShaders=false/' "$props"
else
  sed -i -E "s/^enableShaders=.*/enableShaders=true/; s/^shaderPack=.*/shaderPack=$pack/" "$props"
fi
rm -f run/screenshots/perf-*.png
SKYWATCH_DEV_PERF=1 ./gradlew.bat runClient "$@" --args="--quickPlaySingleplayer Skytest --width 1920 --height 1080" > "$out/run.log" 2>&1
code=$?
mv run/screenshots/perf-*.png "$out/" 2>/dev/null
cp scratch/perf/iris.properties.orig "$props"
grep "\[perf\]" "$out/run.log" | sed 's/^\[[0-9:]*\] \[[^]]*\] (realnightsky) \[perf\] //' > "$out/perf.txt"
echo "exit $code; $(wc -l < "$out/perf.txt") perf lines; $(ls "$out" | grep -c png) shots"
