#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bash build.sh
if [[ -n "${JAVA_HOME:-}" ]]; then JAVAC="$JAVA_HOME/bin/javac"; JAVA="$JAVA_HOME/bin/java"; else JAVAC=javac; JAVA=java; fi
"$JAVAC" -encoding UTF-8 -cp "out:lib/sqlite-jdbc-3.55.0.0.jar" -d out test/planetarium/*.java
"$JAVA" -Djava.awt.headless=true -cp "out:lib/sqlite-jdbc-3.55.0.0.jar" planetarium.SelfTest
"$JAVA" -Djava.awt.headless=true -Dplanetarium.db="/tmp/planetarium-test-$$.sqlite" -cp "out:lib/sqlite-jdbc-3.55.0.0.jar" planetarium.DesktopSelfTest
"$JAVA" -Djava.awt.headless=true -cp "out:lib/sqlite-jdbc-3.55.0.0.jar" planetarium.SamplePackageSelfTest ../test-data/valid_package ../test-data/invalid_checksum ../test-data/missing_manifest ../test-data/malformed_manifest ../test-data/missing_manifest_entry
