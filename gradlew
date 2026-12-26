#!/bin/sh
# Gradle Wrapper launcher (Gradle 8.7). Invokes org.gradle.wrapper.GradleWrapperMain
# from gradle/wrapper/gradle-wrapper.jar (official 8.7 wrapper JAR,
# SHA-256 cb0da6751c2b753a16ac168bb354870ebb1e162e9083f116729cec9c781156b8).
set -e
APP_HOME=$(cd "$(dirname "$0")" && pwd)
if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVACMD="$JAVA_HOME/bin/java"
else
  JAVACMD="java"
fi
exec "$JAVACMD" ${GRADLE_OPTS:-} ${JAVA_OPTS:-} \
  -classpath "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
  org.gradle.wrapper.GradleWrapperMain "$@"
