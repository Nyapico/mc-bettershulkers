#!/usr/bin/env bash
set -euo pipefail
TASK_ROOT="$(cd "$(dirname "$0")" && pwd)"
TASK_JAVA="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
TASK_OUT="${BUILD_OUT:-$TASK_ROOT/build}"
TASK_DIST="${BUILD_DIST:-$TASK_ROOT/dist}"
TASK_API="${PAPER_API:-/home/user/.gradle/caches/modules-2/files-2.1/io.papermc.paper/paper-api/1.21.8-R0.1-SNAPSHOT/1afdc21a255229fa86b344c8c324fd8d57c8eb3e/paper-api-1.21.8-R0.1-SNAPSHOT.jar}"
test -f "$TASK_API"
TASK_CP="$TASK_API"
while IFS= read -r dependency; do TASK_CP="$TASK_CP:$dependency"; done < <(rg --files /opt/minecraft/libraries /home/user/.m2/repository/net/kyori /home/user/.m2/repository/com/google/guava /home/user/.m2/repository/org/jetbrains | rg '\.jar$' | sort)
mkdir -p "$TASK_OUT/classes" "$TASK_DIST"
rg --files "$TASK_ROOT/src/main/java" | sort > "$TASK_OUT/sources.txt"
"$TASK_JAVA/bin/javac" --release 21 -proc:none -encoding UTF-8 -cp "$TASK_CP" -d "$TASK_OUT/classes" @"$TASK_OUT/sources.txt"
cp -R "$TASK_ROOT/src/main/resources/." "$TASK_OUT/classes/"
cp "$TASK_ROOT/LICENSE" "$TASK_OUT/classes/LICENSE"
"$TASK_JAVA/bin/jar" --create --date=2026-10-09T00:00:00Z --file "$TASK_DIST/BetterShulkers-1.2.5-safe.1.jar" -C "$TASK_OUT/classes" .
printf '%s' "$TASK_CP" > "$TASK_OUT/classpath.txt"
