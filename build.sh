#!/data/data/com.termux/files/usr/bin/bash
# Build APK LazyZoom tanpa Android Studio (aapt + javac + dx + jarsigner).
set -euo pipefail

# aapt (libutils) butuh env ini, kalau tidak langsung abort.
export ANDROID_DATA=/data
export ANDROID_ROOT=/system

cd "$(dirname "$0")"

SDK="$HOME/android/android-25.jar"
OUT="build"
KS="lazyzoom.jks"
APK="LazyZoom.apk"

[ -f "$SDK" ] || { echo "android.jar tidak ada di $SDK"; exit 1; }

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

echo "[5/5] tanda tangan (v1, cukup untuk Android 7)"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -alias lazyzoom -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass lazyzoom -keypass lazyzoom \
        -dname "CN=LazyZoom, O=Kajian MMI, C=ID" >/dev/null
fi
cp "$OUT/app.unsigned.apk" "$APK"
jarsigner -keystore "$KS" -storepass lazyzoom -keypass lazyzoom "$APK" lazyzoom >/dev/null

echo "OK -> $(pwd)/$APK ($(du -h "$APK" | cut -f1))"
