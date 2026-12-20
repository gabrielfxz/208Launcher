#!/usr/bin/env bash
# Compila o APK sem Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requer tools/jdk e tools/sdk (build-tools android-14 + platform android-34) ao lado deste script.
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="$PWD/tools/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
JAVA=tools/jdk/bin/java
JAVAC=tools/jdk/bin/javac
KEYTOOL=tools/jdk/bin/keytool
BT=tools/sdk/build-tools/android-14
ANDROID_JAR=tools/sdk/platforms/android-34/android.jar
APP=app/src/main

rm -rf build
mkdir -p build/gen build/classes build/dex dist

"$BT/aapt2" compile --dir "$APP/res" -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  --java build/gen \
  -A "$APP/assets" \
  --min-sdk-version 26 --target-sdk-version 34 \
  build/res.zip

find "$APP/java" build/gen -name '*.java' > build/sources.txt
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

find build/classes -name '*.class' > build/classes.txt
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex @build/classes.txt

cp build/unsigned.apk build/with-dex.apk
(cd build/dex && zip -q ../with-dex.apk classes.dex)
"$BT/zipalign" -f 4 build/with-dex.apk build/aligned.apk

if [ ! -f tools/debug.keystore ]; then
  "$KEYTOOL" -genkeypair -keystore tools/debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=208 Launcher Debug,O=Gabriel,C=BR" >/dev/null 2>&1
fi

"$BT/apksigner" sign --ks tools/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out dist/208-launcher-v1.0.2.apk build/aligned.apk
"$BT/apksigner" verify --print-certs dist/208-launcher-v1.0.2.apk | head -3 || true
"$BT/aapt2" dump badging dist/208-launcher-v1.0.2.apk | head -8 || true
ls -lh dist/208-launcher-v1.0.2.apk
