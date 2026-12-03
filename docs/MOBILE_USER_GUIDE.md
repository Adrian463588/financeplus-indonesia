# Panduan Pengguna — FinancePlus Mobile (Android)

## 1. Memulai Secara Offline
1. Instal APK dan buka **FinancePlus Mobile**. Tidak dibutuhkan login, pembuatan akun cloud, ataupun unduhan model OCR tambahan.
2. Pilih ruang kerja:
   - **Pribadi:** Pembukuan mandiri lengkap (dompet tunai, bank, e-wallet, kartu kredit, pengeluaran, pemasukan, transfer, refund, anggaran, tabungan, pengingat manual, dan laporan).
   - **Perusahaan:** Pencatatan lapangan cabang (biaya, reimbursement, draf faktur, tutup kasir POS harian dengan hitungan selisih, dan stok opname) serta peninjauan snapshot laporan resmi dari aplikasi desktop Windows.
3. Kedua ruang kerja menggunakan database SQLite terisolasi dan bukti lampiran terenkripsi lokal (`ChaCha20-Poly1305` dengan kunci yang dilindungi Android Keystore).

## 2. Catat Transaksi & Pindai Struk (OCR Lokal)
1. Tekan tombol **+** (*Catat transaksi*) di kanan bawah.
2. Pilih jenis transaksi: **Keluar**, **Masuk**, **Transfer**, **Refund**, atau **Bayar Utang**.
   - **Transfer** antar-dompet otomatis menjaga kekayaan bersih tetap sama dan tidak dihitung sebagai pemasukan/pengeluaran ganda.
   - **Split** membagi pengeluaran ke dua kategori beban dengan total eksak.
3. Gunakan **Kamera Struk** atau **Galeri OCR** untuk mengekstrak teks struk secara offline lewat ML Kit + parser Rust. Periksa kolom **Pemasok**, **Tanggal**, dan **Total** pada panel tinjauan OCR lalu konfirmasi secara manual sebelum menyimpan.

## 3. Pertukaran Offline Android ↔ Windows Desktop (`.fplus`)
Pertukaran data antarperangkat memakai kontainer `.fplus` terenkripsi (Argon2id + ChaCha20-Poly1305) dan bertanda tangan Ed25519 (tidak menyalin file SQLite mentah):
1. **Desktop → Android (Referensi & Snapshot):**
   - Pada **FinancePlus Indonesia (Windows)** → buka menu **Pengaturan** → panel **Pertukaran Mobile (.fplus)**.
   - Isi `Workspace ID`, `Entity ID`, dan kata sandi paket (minimal 6 karakter), lalu pilih **Ekspor Referensi (.fplus)**.
   - Salin berkas `.fplus` ke Android (USB/Share lokal), lalu di aplikasi Android mode **Perusahaan** → tab **Transfer** → pilih **Impor Referensi / ACK / Snapshot (.fplus)**.
2. **Android → Desktop (Capture Cabang):**
   - Pada tab **Transfer** di Android, masukkan kata sandi yang disepakati lalu pilih **Ekspor Antrean ke .fplus**.
   - Di aplikasi Windows → **Pengaturan** → **Pertukaran Mobile (.fplus)** → klik **Impor & Tinjau (.fplus)** untuk memeriksa daftar transaksi sebelum klik **Setujui, Posting & Simpan ACK (.fplus)**.
3. **Desktop → Android (ACK & Snapshot Terbarukan):**
   - Impor berkas ACK `.fplus` kembali di Android untuk memperbarui status capture (`Diposting` / `Ditolak` beserta alasannya) dan memperbarui snapshot resmi desktop. Impor ulang berkas yang sama menghasilkan **0 jurnal duplikat**.

## 4. Cadangan & Pemulihan Terenkripsi (`.fplusbak`)
- Buka **Pengaturan** → **Cadangan Terenkripsi (.fplusbak)** → masukkan kata sandi cadangan yang kuat (minimal 6 karakter) → **Buat Cadangan**.
- Untuk memulihkan di perangkat baru, pilih **Pulihkan Cadangan Terenkripsi (.fplusbak)** pada layar awal atau di menu **Pengaturan**. Kata sandi yang salah ditolak tanpa mengubah data aktif.
