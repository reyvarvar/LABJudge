#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
compiler=javac
if [[ -n "${JAVA_HOME:-}" ]]; then compiler="$JAVA_HOME/bin/javac"; fi
mkdir -p out/classes
"$compiler" --release 17 -encoding UTF-8 -d out/classes src/labjudge/*.java
