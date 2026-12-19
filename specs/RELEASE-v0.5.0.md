# FinancePlus Indonesia v0.5.0 · Multimodal AI Receipt Recognition (Sprints M13–M16)

Rilis **v0.5.0** menambahkan alur pemindaian struk Indonesia **offline-first** (kamera tunggal & multi-shot struk panjang hingga 4 foto, galeri batch hingga 10, dan **OS Share Sheet** `ACTION_SEND`/`ACTION_SEND_MULTIPLE`), parser deterministik untuk **6 domain struk Indonesia**, validator aritmetika integer (`MATH_VERIFIED`), proteksi duplikat & pemisahan **Top-Up Transfer**, split keranjang campuran **Hypermart** (`NEEDS` vs `WANTS`), memori koreksi merchant lokal, **Coach Keuangan** berbasis angka pasti, pusat privasi **AI & BYOK Keystore**, migrasi SQLite `v2 -> v3`, serta sinkronisasi **`.fplus` v3** yang kompatibel mundur dengan `v1`/`v2`.

## Unduh v0.5.0

- **Windows 10/11 x64 Installer (`.exe`)**: `FinancePlus-Indonesia-0.5.0-Setup-x64.exe` (`15.4 MiB`) · SHA-256: `5fd916e83e57fd9842bdd36fece1e37040e6999c6879b06189c46236769baa46`
- **Windows 10/11 x64 Portabel (`.zip`)**: `FinancePlus-Indonesia-0.5.0-Windows-x64.zip` (`17.3 MiB`) · SHA-256: `aa2204f91067ea8081bb8cabbd822771354c4826e9412c85edc9036cc1844a5a`
- **Android 8.0+ APK (`.apk`)**: `FinancePlus-Mobile-0.5.0-Android.apk` (`46.8 MiB`) · SHA-256: `25bf5ea1fe689148ebbc5800acd0fa8eaf5704d17447bfe7a999d009f9c222cd`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v0.5.0

- **M13 — Capture Pipeline, Multi-Shot & OS Share Sheet (`ReceiptScannerSheet.kt`, `ImagePreprocessHelper.kt`, `MlKitOcrHelper.kt`, `AndroidManifest.xml`):**
  - *Downscale* gambar aman-memori (`<= 1600px` sisi panjang), peningkatan kontras kertas termal, penggabungan vertikal struk panjang hingga 4 segmen, hash perseptual 64-bit (`dHash`), serta penangkapan `ACTION_SEND` (`image/*`, `application/pdf`) dan `ACTION_SEND_MULTIPLE`.
  - Antrean persisten `receipt_ingestion_queue` dan pembersihan retensi lampiran (`30`/`90`/`365` hari) tanpa menghapus data transaksi terstruktur.
- **M14 — Parser Struk Indonesia, Validator Matematika & Guard Duplikat/Top-Up (`crates/finance-core/src/receipt_ai.rs`):**
  - Mendukung normalisasi IDR (`Rp 45.000`, `45.000,-`, `45.000,00`, `(5.000)`, `-Rp5.000`) dan tanggal Indonesia (`Mei`, `Agu`/`Agt`, `Okt`, `Des`, `WIB`/`WITA`/`WIT`).
  - Parser deterministik untuk **Gojek** (`GoRide`/`GoCar`/`GoTransit`), **JakLingko & MRT Jakarta**, **GoFood & ShopeeFood**, **Dining/Cafe/Warung (PB1 10%, service charge, pembulatan, slip EDC)**, **Hypermart & groceries**, serta struk termal umum.
  - Validator integer `i64`: `MATH_VERIFIED` (`Δ = 0`), `ROUNDING_ADJUSTED` (`0 < Δ <= Rp 500`), `NEEDS_REVIEW` (`Δ > Rp 500`).
  - Deteksi duplikat (`order_id`, Hamming `dHash <= 6`, atau merchant + nominal + waktu `±15` menit) serta klasifikasi `wallet_topup` (`Top Up GoPay`, `Isi Saldo JakLingko`, `Top Up Kartu MRT`, dll.) sebagai transfer yang tidak menaikkan biaya hidup.
- **M15 — Review Sheet, Split Hypermart & Active Learning (`ReceiptReviewSheet.kt`, `storage/receipt_repo.rs`):**
  - Pratinjau foto *zoomable* dengan kotak sorotan nominal total, rincian biaya/diskon, peringatan duplikat/top-up, dan **Dampak Alokasi Gaji** (*before → after* pemakaian pos, *Safe-to-Spend*, dan peringatan `BRI > 105%`).
  - Editor *mixed-basket* (`Kebutuhan` vs `Keinginan` per item + aksi massal) dengan 1 `receipts` induk → N jurnal anak tanpa *double counting*.
  - Memori koreksi lokal `merchant_correction_rules` dan manajemen **Aturan Cerdas** di Pengaturan.
- **M16 — Grounded AI Coach, Privasi/BYOK & `.fplus` v3 (`exchange.rs`, `OptionalCloudLlmClient.kt`, `KeystoreManager.kt`, `ReportsScreen.kt`, `SettingsScreen.kt`):**
  - Kartu **Coach Keuangan (Data Pasti)** (Kebocoran Biaya Antar, Peluang Hemat Komuter, Penyesuaian Target Dana Darurat, Kesehatan Alokasi) dengan dialog **Angka Pasti** berbasis SQLite lokal (nol kalkulasi LLM).
  - Mode **Offline Saja (Default)** vs **Hybrid Opt-In** dengan penyamaran PII (no. HP `+628`/`08`, email, kartu, alamat) sebelum *egress* dan penyimpanan BYOK API key terenkripsi di **Android Keystore** (`AES-256-GCM`).
  - Kontainer `.fplus` `v3` (`schema_version = 3`, menerima `1`, `2`, dan `3`) dengan metadata struk, item, dan aturan koreksi — tanpa pernah menyertakan kunci API.

## Ringkasan Verifikasi

- **Rust workspace (`0.5.0`):** `cargo fmt --all`, `cargo clippy --workspace --all-targets -- -D warnings`, dan `cargo test --workspace --locked` lulus (**23 lulus, 0 gagal, 1 diabaikan**: `core_invariants` 6, `personal_finance_m09_m12` 7, `receipt_ai_m13_m16` 5 termasuk **38/38** fixture struk Indonesia, `documents` 1, `ledger` 1, `mobile_roundtrip` 1, `workflow` 2 lulus / 1 diabaikan `local_onnx_reads_pdf_and_raster_images` karena memerlukan `FINANCEPLUS_TEST_MODELS`).
- **Windows Desktop (`0.5.0`):** `cargo build --release --locked`, `scripts/package.ps1 -Version 0.5.0`, dan `financeplus.exe --capture-demo docs/screenshots` (`Start-Process -Wait`, sidebar menampilkan `Windows · Offline · v0.5.0`).
- **Android (`versionCode 6`, `versionName "0.5.0"`):** `24/24` unit test lulus (`:core:designsystem`: 8, `:core:platform`: 8, `:app`: 8), `:app:lintDebug` (58 total: 51 `GradleDependency`, 6 `AndroidGradlePluginVersion`, 1 `OldTargetApi`, 0 peringatan kode/manifest/resource).
- **Android Real Device (`SM_G988B`, `RRCN3008VYE`):** `FinancePlusComposeTest` (1) + `FinancePlusLayoutTest` (5, termasuk `receiptReviewSheetShowsMathVerifiedDuplicateImpactAndSplitItems`) = **`OK (6 tests)` dalam `14.693s`**, verifikasi visual `02_personal_beranda.png` (`Scan AI`) dan `16_ai_settings_privacy.png`.
- **Host / Keamanan:** `iOS` (`VisionKit`/`CoreML`/Keychain) = `N/A — non-macOS host`. `cargo-audit` terblokir CA proxy lokal (`UnknownIssuer`) saat mengambil `advisory-db.git`.
