#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
compiler=javac
if [[ -n "${JAVA_HOME:-}" ]]; then compiler="$JAVA_HOME/bin/javac"; fi
mkdir -p out
rm -rf out/classes
mkdir -p out/classes
find src/labjudge -type f -name '*.java' -print | LC_ALL=C sort | while IFS= read -r source; do
  printf '"%s"\n' "$source"
done > out/sources.args
"$compiler" --release 17 -encoding UTF-8 -d out/classes @out/sources.args
