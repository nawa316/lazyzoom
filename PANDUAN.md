# LazyZoom — panduan pakai

## Izin yang dibutuhkan (sekali)
1. **Aksesibilitas** (wajib): Settings → Accessibility → LazyZoom → On.
2. **Penyimpanan** dan **Mikrofon** (diminta saat app dibuka).
3. **Ubah pengaturan sistem / WRITE_SETTINGS** untuk mengunci landscape saat
   merekam: tombol "Izin ubah pengaturan (kunci landscape)".

## Menambah jadwal
Tombol **+ Tambah**, isi:
- Nama (mis. `Kajian MMI`)
- Link Zoom — `https://…` atau `zoomus://…` / `zoommtg://…`
- Jam join, jam leave (boleh dimatikan), hari, rekam layar/suara, aktif

Contoh isi (kajian 03:30):
```
nama  : Kajian MMI
link  : zoomus://zoom.us/join?confno=96259453096&uname=Kajian%20MMI
join  : 03:30
leave : 05:00 (opsional)
hari  : Sen–Min
```

## Rekaman
- Lokasi: `Movies/LazyZoom/LazyZoom_YYYYMMDD_HHMMSS.mp4`
- 1024×768 (mengikuti layar yang dikunci landscape), 12 fps, ±2 Mbps
- Audio: mikrofon (audio internal tidak tersedia tanpa root di Android < 10)

## Log
`Android/data/io.github.nawa316.lazyzoom/files/lazyzoom.log`

Baris penting:
```
rotasi dikunci landscape (user_rotation=0)
rekam: izin disimpan code=-1 data=true audio=true
REKAM mulai: … (1024x768, audio=true)
tombol Keluar ditekan = true
konfirmasi leave = true
LEAVE selesai, inMeeting=false
```

## Perintah dari Termux (opsional)
```bash
# join sekarang
am broadcast -a io.github.nawa316.lazyzoom.JOIN --es url "zoomus://zoom.us/join?confno=96259453096"

# batalkan antrean
am broadcast -a io.github.nawa316.lazyzoom.CANCEL
```
Lihat `scripts/` untuk versi siap pakai.
