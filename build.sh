#!/bin/sh
set -eu
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}}"
BT="$SDK/build-tools/${BUILD_TOOLS_VERSION:-34.0.0}"
ANDROID_JAR="$SDK/platforms/android-${ANDROID_API:-34}/android.jar"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export JAVA_HOME
mkdir -p build/classes build/dex
"$BT/aapt" package -f -M AndroidManifest.xml -I "$ANDROID_JAR" -F build/base.apk
"$JAVA_HOME/bin/javac" -g -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d build/classes src/local/aito/componentprobe/*.java
"$BT/d8" --min-api 30 --lib "$ANDROID_JAR" --output build/dex build/classes/local/aito/componentprobe/*.class
cp build/base.apk build/probe-unsigned.apk
(cd build/dex && zip -q ../probe-unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/probe-unsigned.apk build/component-probe.apk
if [ ! -f build/local.keystore ]; then "$JAVA_HOME/bin/keytool" -genkeypair -keystore build/local.keystore -storepass android -keypass android -alias local -dname 'CN=AITO Local Probe' -keyalg RSA -validity 3650 >/dev/null 2>&1; fi
"$BT/apksigner" sign --ks build/local.keystore --ks-pass pass:android build/component-probe.apk
"$BT/apksigner" verify build/component-probe.apk
