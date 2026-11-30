#!/data/data/com.termux/files/usr/bin/bash
# Kirim perintah JOIN ke LazyZoom dari Termux.
# Pemakaian: lazyzoom-join.sh ["zoomus://..."]
set -u
export ANDROID_DATA=/data
export ANDROID_ROOT=/system

APP="io.github.nawa316.lazyzoom"
URL="${1:-zoomus://zoom.us/join?confno=96259453096&uname=Kajian%20MMI}"

if ! pm list packages 2>/dev/null | grep -q "^package:$APP$"; then
    echo "LazyZoom belum terpasang ($APP)"
    exit 1
fi

am broadcast -a "$APP.JOIN" --es url "$URL" >/dev/null
echo "perintah JOIN dikirim: $URL"
