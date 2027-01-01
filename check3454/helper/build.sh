#!/usr/bin/env bash
# usage: build.sh OUT.apk KEYSTORE
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$ANDROID_HOME"/platforms/android-*/android.jar | sort -V | tail -1)
w=$(mktemp -d)
"$bt/aapt2" compile --dir "$here/res" -o "$w/res.zip"
"$bt/aapt2" link -o "$w/u.apk" -I "$jar" --manifest "$here/AndroidManifest.xml" "$w/res.zip"
javac -source 8 -target 8 -classpath "$jar" -d "$w/c" "$here"/src/check/tone/*.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$w" "$w"/c/check/tone/*.class
(cd "$w" && zip -q u.apk classes.dex)
"$bt/zipalign" -f 4 "$w/u.apk" "$w/a.apk"
"$bt/apksigner" sign --ks "$2" --ks-pass pass:android --out "$1" "$w/a.apk"
