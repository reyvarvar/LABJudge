#!/usr/bin/env bash
set -euo pipefail
root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
"$root/build.sh"
runtime=java
if [[ -n "${JAVA_HOME:-}" ]]; then runtime="$JAVA_HOME/bin/java"; fi
exec "$runtime" -ea -cp "$root/out/classes" labjudge.LabJudge "$@"
