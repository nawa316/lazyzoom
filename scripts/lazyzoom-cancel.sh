#!/data/data/com.termux/files/usr/bin/bash
# Batalkan semua perintah LazyZoom yang mengantre / sedang berjalan.
set -u
export ANDROID_DATA=/data
export ANDROID_ROOT=/system
am broadcast -a io.github.nawa316.lazyzoom.CANCEL >/dev/null
echo "antrean LazyZoom dibatalkan"
