#!/bin/sh
# Bootstrap Gradle Wrapper JAR on first launch (internet required).
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ ! -s "$JAR" ]; then
  echo "Downloading Gradle Wrapper JAR (first launch only)..."
  URL="https://raw.githubusercontent.com/gradle/gradle/v8.2.1/gradle/wrapper/gradle-wrapper.jar"
  if command -v curl >/dev/null 2>&1; then
    curl -fLsS --connect-timeout 20 "$URL" -o "$JAR" || exit 1
  elif command -v wget >/dev/null 2>&1; then
    wget -q "$URL" -O "$JAR" || exit 1
  else
    echo "curl or wget is required to download the Gradle Wrapper JAR" >&2
    exit 1
  fi
fi
if [ -z "$JAVA_HOME" ]; then
  JAVA=java
else
  JAVA="$JAVA_HOME/bin/java"
fi
exec "$JAVA" -classpath "$JAR" org.gradle.wrapper.GradleWrapperMain "$@"
