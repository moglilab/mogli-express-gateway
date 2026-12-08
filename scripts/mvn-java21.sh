#!/usr/bin/env bash
set -euo pipefail

for candidate in     "/usr/lib/jvm/java-21-openjdk-amd64"     "$HOME/.sdkman/candidates/java/21-tem"     "$HOME/.jdks/temurin-21.0.9"     "$HOME/.jdks/temurin-21.0.7"; do
    if [ -x "$candidate/bin/javac" ]; then
        export JAVA_HOME="$candidate"
        export PATH="$JAVA_HOME/bin:$PATH"
        break
    fi
done

exec mvn "$@"
