# Tumbuh Berdua

Aplikasi Android native (**Kotlin + Jetpack Compose + Material 3**, `minSdk 26`) bertema **Botanica Fajar** untuk pasangan yang menumbuhkan satu pohon bersama setiap pagi. Seluruh visual pohon, langit sesuai waktu, lencana milestone, partikel daun, hingga efek suara alam pagi dibuat 100% di kode tanpa aset gambar atau audio eksternal.

## Fitur Utama

- **Satu Pohon Berdua (Real-time Firestore)**: Setiap ruangan menampung maksimal 2 orang dengan kode 6 karakter (`ABCDEFGHJKLMNPQRSTUVWXYZ23456789`).
- **Jendela Bangun Pagi (`04:00–10:00`)**: Tombol **Aku Bangun! ☀️** hanya aktif sekali per hari per orang pada pukul `04:00–10:00` waktu lokal perangkat (+1 EXP per orang, +1 bonus jika keduanya bangun di hari yang sama, maksimal 3 EXP/hari) dengan transaksi Firestore anti-race-condition.
- **4 Tahap Pertumbuhan Pohon (`TreeConfig.kt`)**:
  - `0–19 EXP`: **Tunas** (`I · tunas`)
  - `20–49 EXP`: **Bibit** (`II · bibit`)
  - `50–99 EXP`: **Muda** (`III · muda`)
  - `100+ EXP`: **Tinggi** (`IV · tinggi` berbunga dan berbuah)
- **Catatan Pagi Bersama (Shared Journal)**: Pesan singkat hingga 100 karakter saat menekan **Aku Bangun! ☀️**, tersimpan di dokumen ruangan dan tampil di bawah pohon.
- **Milestones & Selebrasi**: Melacak lama hari bersama dan streak (`3, 7, 14, 30, 60, 100` hari) dengan lencana *wax-seal* dan animasi selebrasi saat dibuka pada hari milestone.
- **Suara Alam Pagi Prosedural (`MorningAmbientAudioEngine`)**: Gemerisik daun dan kicau burung pagi via `AudioTrack` saat berinteraksi dengan pohon di pagi hari (`04:00–11:00`), disertai tombol mute cepat dan pratinjau di Pengaturan.
- **Pengingat Lokal Harian**: `AlarmManager` (inexact) + `WorkManager` pukul `06:00` (default aktif) dan slot opsional `09:00`, `12:00`, `15:30`, `18:00` yang memeriksa status Firestore sebelum menampilkan notifikasi.

## Keamanan & Model Autentikasi

- **Google Sign-In Wajib untuk Fitur Cloud**: Semua pembacaan dan penulisan Firestore (`rooms/{roomCode}`) dikunci oleh `firestore.rules` dan hanya mengizinkan `uid` terautentikasi yang terdaftar di `memberUids` ruangan (maksimal 2 anggota).
- **Mode Pratinjau Tanpa Akun (`GuestPreviewScreen`)**: Di bawah tombol **Masuk dengan Google**, pengguna dapat memilih **Masuk Tanpa Akun (Pratinjau Terkunci)**. Mode ini **tidak** membuat akun anonim dan **tidak** mengakses Firestore—pengguna hanya dapat melihat tampilan pohon secara lokal sementara seluruh fitur ruangan, siram pohon, catatan pagi, dan profil tetap terkunci hingga masuk dengan Google.
- **Halaman Profil (`ProfileScreen`)**: Menampilkan status autentikasi (email Google & tombol Keluar, atau tombol **Kaitkan Akun (Google)** jika memakai sesi anonim di proyek Firebase eksternal).

## Build & CI lewat GitHub

Repository ini dilengkapi workflow GitHub Actions di `.github/workflows/android-ci.yml`:
- Menggunakan **JDK 21** dan **Gradle 9.3.1** (`gradle/actions/setup-gradle@v4`, karena wrapper jar tidak disimpan di repo).
- Menyiapkan `debug.keystore` otomatis dari `debug.keystore.base64` (atau membuat keystore debug sementara di CI).
- Menjalankan `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, dan `:app:assembleDebug`.
