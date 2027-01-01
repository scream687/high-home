#!/bin/zsh
# Checks the home screen's rules on this computer. Uses the JUnit files Gradle already downloaded.
set -e; cd "${0:A:h}"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"; export PATH="$JAVA_HOME/bin:$PATH"
CP="$(find ~/.gradle/caches -name 'junit-4.13.2.jar' | head -1):$(find ~/.gradle/caches -name 'hamcrest-core-1.3.jar' | head -1)"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
javac -nowarn -d "$T" -cp "$CP:${ANDROID_HOME:-$HOME/Library/Android/sdk}/platforms/android-36/android.jar" src/app/carhome/launcher/{Logic,Orders,Meaning,Factory,Get,Needle}.java test/unit/app/carhome/launcher/LogicTest.java && java -cp "$T:$CP:${ANDROID_HOME:-$HOME/Library/Android/sdk}/platforms/android-36/android.jar" org.junit.runner.JUnitCore app.carhome.launcher.LogicTest | grep -vE '^\s+at (org.junit|java|jdk)'
