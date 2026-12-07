#!/bin/sh
# ---------------------------------------------------------------------------
# Maven Start Wrapper for Unix-like systems
# ---------------------------------------------------------------------------
MAVEN_HOME=".mvn/wrapper"
MVN="$MAVEN_HOME/maven-wrapper.jar"
if [ ! -f "$MVN" ]; then
  echo "Downloading Maven Wrapper..."
  curl -sL "https://repo1.maven.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.2.0/maven-wrapper-3.2.0.jar" -o "$MVN"
fi
exec java -jar "$MVN" "$@"
