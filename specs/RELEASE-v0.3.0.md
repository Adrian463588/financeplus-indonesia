# FinancePlus Indonesia v0.3.0 · Desktop Windows & Mobile Android

Rilis **v0.3.0** menyatukan penomoran versi **Windows Desktop** dan **Android Mobile**, memperbarui manajemen ruang kerja di Pengaturan Android, menambahkan pengeditan cepat batas anggaran per kategori, menyertakan ikon launcher adaptif Android (termasuk ikon monokrom Android 13+), serta memperbarui banner dan panduan pengguna `README.md`.

## Unduh v0.3.0

- **Windows 10/11 x64 Installer (`.exe`)**: `FinancePlus-Indonesia-0.3.0-Setup-x64.exe` (`15.4 MiB`) · SHA-256: `4ef398dcc8df4c941efaa3ddb76d8e1156965b1b95c5c75b00836eb44f207adc`
- **Windows 10/11 x64 Portabel (`.zip`)**: `FinancePlus-Indonesia-0.3.0-Windows-x64.zip` (`17.2 MiB`) · SHA-256: `2d987efd5e41714a26d3781e286d0d9dd925124dab12f06781810836db8cfb03`
- **Android 8.0+ APK (`.apk`)**: `FinancePlus-Mobile-0.3.0-Android.apk` (`45.0 MiB`) · SHA-256: `25dc539234672439aaaab7cdd0766bc7028c0ae38356b52af59da4d704a3278c`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v0.3.0

- **Manajemen Ruang Kerja Android Lebih Ramah (`AppPreferences.kt`, `FinanceViewModel.kt`, `SettingsScreen.kt`):**
  - Menyimpan nama tampilan dan mode ruang kerja (`Pribadi` / `Perusahaan`) dengan migrasi kompatibel mundur dari daftar CSV lama.
  - Menampilkan kartu ruang kerja tersimpan dengan tombol **Buka** dan tombol hapus individual (dilengkapi dialog konfirmasi) menggantikan tombol slug ID mentah.
  - Menghapus satu ruang kerja mempertahankan tema, palet, dan ruang kerja lain yang masih tersimpan.
- **Edit Anggaran Sekali Ketuk (`BudgetScreen.kt`):**
  - Mengetuk kartu anggaran kategori di tab **Anggaran** langsung membuka dialog batas anggaran dengan kategori dan nominal aktif terisi otomatis.
- **Ikon Aplikasi Adaptif & Kebersihan Lint Android:**
  - Menambahkan `mipmap/ic_launcher` dan `mipmap/ic_launcher_round` vektor adaptif bernuansa mint-emerald lengkap dengan lapisan `<monochrome>` serta `tools:targetApi="tiramisu"` pada `AndroidManifest.xml` (menghasilkan 0 peringatan lint kode/manifest/sumber daya).
- **Penyelarasan Desktop & Dokumentasi (`Cargo.toml`, `src/ui/screens.rs`, `README.md`, `docs/banner.png`):**
  - Menyamakan versi `0.3.0` di Desktop Windows (terlihat di sidebar `Windows · Offline · v0.3.0`) dan Android (`versionCode 4`, `versionName "0.3.0"`).
  - Menambahkan banner repositori bernuansa pastel ([`docs/banner.png`](../docs/banner.png)), menyederhanakan `README.md` untuk pengguna umum, dan memperbarui seluruh 6 tangkapan layar Desktop + 12 tangkapan layar Mobile dengan data contoh yang terisi penuh.

## Ringkasan Verifikasi

- **Rust workspace (`0.3.0`):** `cargo fmt --check`, `cargo clippy --workspace --locked -- -D warnings`, dan `cargo test --workspace --locked` lulus (`finance-core` 6 lulus, `documents` 1 lulus, `ledger` 1 lulus, `mobile_roundtrip` 1 lulus, `workflow` 2 lulus / 1 diabaikan tanpa variabel model uji).
- **Android unit tests & lint:** `:core:designsystem:testDebugUnitTest` (5 lulus), `:core:platform:testDebugUnitTest` (6 lulus), `:app:testDebugUnitTest` (8 lulus), dan `:app:lintDebug` (0 peringatan kode/manifest/resource).
- **Android instrumented UI on real hardware (`SM_G988B`, `RRCN3008VYE`):** `FinancePlusComposeTest` (1 lulus) dan `FinancePlusLayoutTest` (3 lulus) setelah `pm clear`.
