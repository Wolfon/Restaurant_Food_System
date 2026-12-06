#!/usr/bin/env bash
set -euo pipefail

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    JAVA_CMD="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1; then
    JAVA_CMD="$(command -v java)"
else
    JAVA_CMD=""
    for candidate in "$HOME"/.jdks/*/bin/java; do
        if [[ -x "$candidate" ]]; then
            JAVA_CMD="$candidate"
            export JAVA_HOME="${candidate%/bin/java}"
            break
        fi
    done
    if [[ -z "$JAVA_CMD" ]]; then
        echo "Could not find Java. Please install JDK 17+ or set JAVA_HOME." >&2
        exit 1
    fi
fi

MVN_CMD=""
if command -v mvn >/dev/null 2>&1; then
    MVN_CMD="$(command -v mvn)"
else
    for ide_dir in \
        /Applications/IntelliJ\ IDEA*.app/Contents \
        "$HOME"/Applications/IntelliJ\ IDEA*.app/Contents \
        /opt/idea* \
        "$HOME"/.local/share/JetBrains/Toolbox/apps/IDEA*/*; do
        if [[ -x "$ide_dir/plugins/maven-plugin/lib/maven3/bin/mvn" ]]; then
            MVN_CMD="$ide_dir/plugins/maven-plugin/lib/maven3/bin/mvn"
            break
        elif [[ -x "$ide_dir/plugins/maven/lib/maven3/bin/mvn" ]]; then
            MVN_CMD="$ide_dir/plugins/maven/lib/maven3/bin/mvn"
            break
        fi
    done
fi

if [[ -z "$MVN_CMD" ]]; then
    echo "Could not find Maven on PATH or in IntelliJ IDEA installation." >&2
    echo "Please install Maven or run Main.java from IntelliJ IDEA." >&2
    exit 1
fi

"$MVN_CMD" -q compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt </dev/null
DEP_CP="$(cat target/classpath.txt)"

exec "$JAVA_CMD" --enable-native-access=ALL-UNNAMED -cp "target/classes:$DEP_CP" com.restaurant.inventory.Main "$@"
