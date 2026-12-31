#!/bin/zsh
# Asks the Java version and the Rust version the same questions: ./compare.sh <folder of weather answers> <org.json jar>
set -e; HERE="${0:A:h}"; WEATHER="${1:A}"; JSON="${2:A}"; cd "$HERE/../.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"; export PATH="$JAVA_HOME/bin:$PATH"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; A=src/app/carhome/launcher
python3 "$HERE/questions.py" "$WEATHER" > "$T/q"
sed 's/JSONException | RuntimeException/RuntimeException/' $A/Weather.java > "$T/Weather.java" # On a computer the first is a kind of the second.
javac -nowarn -d "$T/out" -cp "$JSON" "$HERE"/stub/*.java $A/{Logic,Orders,Meaning}.java "$T/Weather.java" "$HERE/Answers.java" 2>&1 | grep -v '^Note' || true
java -cp "$T/out:$JSON" app.carhome.launcher.Answers "$T/q" "$T/java"
(cd rust && nice cargo run -q --release --example answers "$T/q" "$T/rust")
python3 "$HERE/show.py" "$T/q" "$T/java" "$T/rust"
