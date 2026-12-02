#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
./build.sh
compiler=javac
runtime=java
if [[ -n "${JAVA_HOME:-}" ]]; then
  compiler="$JAVA_HOME/bin/javac"
  runtime="$JAVA_HOME/bin/java"
fi
rm -rf out/tests
mkdir -p out/tests
"$compiler" --release 17 -encoding UTF-8 -cp out/classes -d out/tests tests/EngineTests.java
"$runtime" -ea -Djava.awt.headless=true -cp out/classes:out/tests labjudge.EngineTests
