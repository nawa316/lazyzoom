#!/usr/bin/env bash
# Build APK LazyZoom tanpa Gradle/Android Studio: aapt + javac + dx + jarsigner.
set -euo pipefail

# Di Termux, aapt (libutils) butuh env ini; di Linux/CI tidak.
if [ -d /data/data/com.termux ]; then
    export ANDROID_DATA=/data
    export ANDROID_ROOT=/system
fi

cd "$(dirname "$0")"

# android.jar API 25. Bisa dioverride: ANDROID_JAR=/path/android.jar
SDK="${ANDROID_JAR:-$HOME/android/android-25.jar}"
if [ ! -f "$SDK" ] && [ -n "${ANDROID_HOME:-}" ] \
        && [ -f "$ANDROID_HOME/platforms/android-25/android.jar" ]; then
    SDK="$ANDROID_HOME/platforms/android-25/android.jar"
fi
if [ ! -f "$SDK" ]; then
    echo "android.jar (API 25) tidak ditemukan."
    echo "Set ANDROID_JAR=/path/ke/android.jar atau taruh di ~/android/android-25.jar"
    exit 1
fi

OUT="build"
APK="LazyZoom.apk"
KS="${KS_FILE:-lazyzoom.jks}"
KS_PASS="${KS_PASS:-lazyzoom}"
KS_ALIAS="${KS_ALIAS:-lazyzoom}"

rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes"

echo "[1/5] aapt: resource + R.java"
aapt package -f -m \
    -J "$OUT/gen" \
    -M AndroidManifest.xml \
    -S res \
    -I "$SDK"

echo "[2/5] javac"
javac -nowarn -source 8 -target 8 \
    -bootclasspath "$SDK" \
    -d "$OUT/classes" \
    $(find src "$OUT/gen" -name '*.java')

echo "[3/5] dx: classes.dex"
dx --dex --output="$OUT/classes.dex" "$OUT/classes"

echo "[4/5] aapt: paket APK"
aapt package -f \
    -M AndroidManifest.xml \
    -S res \
    -I "$SDK" \
    -F "$OUT/app.unsigned.apk"
(cd "$OUT" && aapt add app.unsigned.apk classes.dex >/dev/null)

echo "[5/5] tanda tangan v1 (cukup untuk Android 7)"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -dname "CN=LazyZoom, O=nawa316, C=ID" >/dev/null
fi
cp "$OUT/app.unsigned.apk" "$APK"
jarsigner -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    "$APK" "$KS_ALIAS" >/dev/null

echo "OK -> $(pwd)/$APK ($(du -h "$APK" | cut -f1))"
