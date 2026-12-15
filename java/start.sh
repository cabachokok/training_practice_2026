#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bash build.sh
if [[ -n "${JAVA_HOME:-}" ]]; then JAVA="$JAVA_HOME/bin/java"; else JAVA=java; fi
exec "$JAVA" -cp "out:lib/sqlite-jdbc-3.55.0.0.jar" planetarium.App
