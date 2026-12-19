# FinancePlus Indonesia v1.0.0 · UI/UX Redesign, WCAG 2.2 AA & Production Polish

Rilis **v1.0.0** menyederhanakan dan memoles seluruh layar **FinancePlus Mobile** (`versionCode 8`, `versionName "1.0.0"`) dengan disiplin desain **WCAG 2.2 AA**, tata letak bebas tumpang tindih, penghapusan *clutter* / jargon teknis, serta bundel rilis **Windows x64** (`v1.0.0` NSIS `.exe` + portabel `.zip`) dan **Android** (Release `.apk` + Debug `.apk`) yang siap diunduh langsung.

## Unduh v1.0.0

- **Windows 10/11 x64 NSIS Installer (`.exe`)**: `FinancePlus-Indonesia-1.0.0-Setup-x64.exe` (`15.5 MiB`) · SHA-256: `07d9dc29ca95423bc988ce3b773653eb8e930ee623b02872e7ae3ac22b690032`
- **Windows 10/11 x64 Bundel Portabel (`.zip`, berisi `financeplus.exe`)**: `FinancePlus-Indonesia-1.0.0-Windows-x64.zip` (`17.3 MiB`) · SHA-256: `36e71024c20fe2f1fd3db6ff346bc35f46c26706ead45ec5b9cbd8997511ae3d`
- **Android 8.0+ Release APK (`.apk`)**: `FinancePlus-Mobile-1.0.0-Android.apk` (`47.5 MiB`) · SHA-256: `fee348256fa55106e8d37e9499016490318821f40e9d349531b2aa747a5e9c8a`
- **Android 8.0+ Debug APK (`.apk`, QA/Uji)**: `FinancePlus-Mobile-1.0.0-Android-Debug.apk` (`54.4 MiB`) · SHA-256: `ec97110e0a6ca1061769a9813364bded436c869a488555ff9d5492089d6edae0`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v1.0.0

- **Design System & Kontras WCAG 2.2 AA (`Theme.kt`):**
  - Palet terang diperbarui ke `#F8FAFC` / `#FFFFFF` / `#1B5E43` / `#0F172A` / `#475569` / `#B91C1C` dengan `outline` `#64748B` (`4.76:1` di `#FFFFFF`, `4.55:1` di `#F8FAFC`), `income` `#166534` (`6.28:1` di `#E8F3EE`, `7.13:1` di `#FFFFFF`), serta tombol disabled terbaca (`#475569` di `#E2E8F0` = `6.15:1`) di `SettingsScreen` dan `BusinessSyncScreen`.
- **Penyederhanaan Beranda, Anggaran & Laporan:**
  - `Beranda`: kartu `Sisa Anggaran Harian` tenang tanpa badge peringatan/proyeksi, `+ Catat Transaksi` + `Scan Struk` proporsional, 3 transaksi terbaru.
  - `Anggaran`: ringkasan alokasi gaji kompak, maks 3 kategori + `Lihat Semua`, `+ Buat Target`, dan `Utang & Tagihan` kini merender `state.debts` (sebelumnya kosong saat ada `Paylater`).
  - `Laporan`: `Rasio Tabungan` konsisten `bpsPercentLabel()`, toggle stacked `Kategori`/`Akun` aman di `2.0x`, `Tren 6 Bulan` ternormalisasi (`Jul–Des` + `Skala maks`), kartu `Ringkasan 80/20`, dan seluruh aksi ekspor/cadangan/sinkron dikonsolidasikan ke bottom sheet **`Ekspor Laporan & Cadangan`** tanpa tag `v4`/`v2–v4`.
- **Lab Kekayaan & Perbaikan Grafik (`WealthLabDialog`, `EnrichmentCharts`):**
  - Diringkas menjadi 2 tab (`Analisis 80/20`, `Aset & Utang`), `ParetoComboChart` memakai batang bernomor `1–5` + legenda vertikal bebas tabrakan label, toggle `Kebijakan Amplop` ditumpuk rapi dengan segmented penuh (`Reset | Carry+ | Carry± | Sweep`).
  - Menghapus `Runway 90 Hari`, `Monte Carlo 1.000 Run`, nag rebalance emas, `Ekspor QIF`, dan toggle biaya peluang 10 tahun dari tampilan mobile harian (mesin matematis `finance-core` & Web Studio tetap utuh).
- **Penghapusan Jargon & Enum Mentah:**
  - `MATH_VERIFIED` → `Total Cocok` (`ReceiptReviewSheet.kt`), hardcoded hex diganti `semantic.income`, `"Hamilton"` dihapus dari `SalarySetupSheet.kt`, `+ Tambah Ruang Kerja` & 2-segment `Offline Saja | Hybrid Opt-In` di `SettingsScreen.kt`.

## Ringkasan Verifikasi

- **Rust workspace (`1.0.0`):** `cargo test --workspace --locked` lulus (**25 lulus, 0 gagal, 1 diabaikan**: `local_onnx_reads_pdf_and_raster_images`).
- **Paritas Rust ↔ Web TS:** `node --test web/tests/golden-parity.test.ts` lulus (`0` minor-unit drift).
- **Windows Desktop (`1.0.0`):** `cargo build --release --locked`, `scripts/package.ps1 -Version 1.0.0` (NSIS `.exe` + ZIP portabel), dan 6 screenshot menu desktop diperbarui (`Windows · Offline · v1.0.0`).
- **Android (`versionCode 8`, `versionName "1.0.0"`):** `24/24` unit test lulus, `:app:lintDebug` lulus, Release APK & Debug APK sukses dibangun.
- **Perangkat Fisik Samsung Galaxy S20 Ultra (`SM_G988B`, `RRCN3008VYE`):** `versionCode=8 versionName=1.0.0` terpasang, seluruh 18 screenshot menu (`01`–`18`) diperbarui langsung dari perangkat (`19_forecast_mc.png` dipertahankan sebagai arsip `v0.6.0`), `FONT_SCALE 1.3x` & `2.0x` OK, zero crash di `logcat`, dan uji instrumen `FinancePlusLayoutTest` + `FinancePlusComposeTest` lulus **`OK (6 tests)` dalam `13.397s`**.
