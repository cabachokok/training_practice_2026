#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
if [[ -n "${JAVA_HOME:-}" ]]; then JAVAC="$JAVA_HOME/bin/javac"; else JAVAC=javac; fi
"$JAVAC" -encoding UTF-8 -cp "lib/sqlite-jdbc-3.55.0.0.jar" -d out src/planetarium/*.java
