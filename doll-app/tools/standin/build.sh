#!/usr/bin/env bash
# Builds two pretend apps for the test phone, a messenger and a film app: build.sh <folder>
# The real ones cannot be put on a test phone, and their buttons are what the hands have to find. These never leave it.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); mkdir -p "$1"; out=$(cd "$1" && pwd); tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
tools=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1); jar=$(ls "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
mkdir "$tmp/classes"; javac -nowarn -source 11 -target 11 -classpath "$jar" -d "$tmp/classes" "$here"/*.java
"${tools}d8" --min-api 26 --lib "$jar" --output "$tmp" $(find "$tmp/classes" -name '*.class')
keytool -genkeypair -keystore "$tmp/k.jks" -storepass testtest -keypass testtest -alias t -keyalg RSA -keysize 2048 -validity 30 -dname CN=test 2>/dev/null
"${tools}aapt2" compile --dir "$here/res" -o "$tmp/res.zip"
for app in chat films; do
  "${tools}aapt2" link -I "$jar" --manifest "$here/$app.xml" --min-sdk-version 26 --target-sdk-version 35 -o "$tmp/$app.apk" "$tmp/res.zip"
  (cd "$tmp" && zip -q "$app.apk" classes.dex); "${tools}zipalign" -f 4 "$tmp/$app.apk" "$tmp/$app-2.apk"
  "${tools}apksigner" sign --ks "$tmp/k.jks" --ks-pass pass:testtest --out "$out/$app.apk" "$tmp/$app-2.apk"
done
ls -l "$out/chat.apk" "$out/films.apk"
