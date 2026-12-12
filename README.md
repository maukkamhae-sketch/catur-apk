# Catur Rank (APK pemain)
Pembungkus WebView untuk game. Saat pertama dibuka, app minta alamat server (misal `https://game.myditz.web.id`).
Kalau sudah punya alamat tetap, isi `DEFAULT_URL` di `MainActivity.java` supaya pemain tidak perlu mengetik.
Izin mic sudah ditangani untuk voice chat di Room online.

## Build
Upload folder ini ke repo GitHub, buka tab Actions > Build APK > Run workflow, unduh artifact `CaturRank-debug`.

## Alamat server otomatis (pemain tidak perlu mengetik)
APK membaca alamat server dari `server.txt` di repo ini (harus Public). Isinya satu baris, misal:
`https://nama-tunnel.trycloudflare.com`
Kalau alamat tunnel berubah, edit `server.txt` di GitHub (tombol pensil), commit, selesai. Pemain cukup membuka ulang app (GitHub bisa butuh beberapa menit untuk memperbarui).
Kalau sudah punya domain tetap, isi `DEFAULT_URL` di `MainActivity.java` dan file ini tidak dipakai.

## Ikon
Ikon ada di `app/src/main/res/mipmap-*` (bulat/adaptif untuk Android 8+, kotak untuk yang lebih lama).
