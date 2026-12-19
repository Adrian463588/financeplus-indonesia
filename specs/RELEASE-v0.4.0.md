# FinancePlus Indonesia v0.4.0 · Personal Finance Sprints M09–M12 & `.fplus` v2

Rilis **v0.4.0** menambahkan mesin alokasi gaji **Hamilton (Largest Remainder)**, pelacakan biaya hidup harian dengan pemisahan ketat terhadap tabungan/investasi, grafik interaktif **Jetpack Compose `Canvas`** (Donut, Pengeluaran Harian, Gantt Pacing & Tagihan, Tren 6 Bulan), rekapan bulanan CSV/JSON, migrasi SQLite `v1 -> v2`, serta kontrak sinkronisasi **`.fplus` v2** di inti Rust bersama (`crates/finance-core`), jembatan UniFFI (`crates/finance-ffi`), Desktop Windows (`0.4.0`), dan Android (`versionCode 5`, `versionName "0.4.0"`).

## Unduh v0.4.0

- **Windows 10/11 x64 Installer (`.exe`)**: `FinancePlus-Indonesia-0.4.0-Setup-x64.exe` (`15.4 MiB`) · SHA-256: `e82e04363fdab79785b71b7bc77a90c7b6fead870516746c889d79c317b9ada0`
- **Windows 10/11 x64 Portabel (`.zip`)**: `FinancePlus-Indonesia-0.4.0-Windows-x64.zip` (`17.2 MiB`) · SHA-256: `fe30e8d54bff9582ff8bf4bd4c6da49912a680fc46e983e8a2a1e23e1ee482fa`
- **Android 8.0+ APK (`.apk`)**: `FinancePlus-Mobile-0.4.0-Android.apk` (`45.8 MiB`) · SHA-256: `5f2c7b4cbf4b44ca0f1346969109eb99aa591e98c006eaf583c9c0a02f9a8e04`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v0.4.0

- **M09 — Rencana Alokasi Gaji & Migrasi SQLite `v2` (`crates/finance-core/src/personal_finance.rs`, `storage/schema.rs`, `storage/personal_repo.rs`, `SalarySetupSheet.kt`):**
  - Aritmetika integer `i64`/`i128` bebas *floating-point* dengan metode **Largest Remainder (Hamilton)** sehingga jumlah seluruh pos selalu tepat sama dengan gaji bersih hingga rupiah terakhir.
  - Preset **Pareto 80/20**, **Klasik 50/30/20**, **50/20/20/10** (default), **70/20/10**, dan **Kustom** (wajib total 100%).
  - Target **Dana Darurat** dinamis dari rata-rata 3 bulan kebutuhan pokok dikali pengali profil risiko (`Lajang = 6`, `Keluarga = 9`, `Freelancer = 12`) lengkap dengan aturan *waterfall* pengalihan otomatis ke investasi saat target terpenuhi.
  - Tabel SQLite `STRICT` baru (`salary_plan`, `allocation_bucket`, `category_bucket_map`, `journal_bucket_meta`, `recurring_bill_payment`, `personal_sync_record`) dengan migrasi `v1 -> v2` tanpa bentrok dengan akun dompet lama (`1130`) karena Dana Darurat memakai `1150` dan Investasi `1160`.
- **M10 — Biaya Hidup Harian, Siklus Gajian & Tagihan Rutin (`PersonalDashboardScreen.kt`, `TransactionsScreen.kt`, `BudgetScreen.kt`, `QuickEntrySheet.kt`):**
  - Memisahkan secara ketat **biaya hidup** (`Kebutuhan`, `Keinginan`, `Donasi`) dari **transfer kekayaan** (`Dana Darurat`, `Investasi`).
  - Resolusi siklus gajian tanggal `1–31` dengan *clamping* otomatis untuk bulan pendek dan tahun kabisat.
  - Kartu **Aman Dibelanjakan Hari Ini**, indikator **Burn Rate Index** (bps), cakupan & estimasi bulan **Dana Darurat**, serta tombol **Eksekusi Split Gajian** idempoten.
  - Pengelompokan riwayat transaksi per hari dengan selisih terhadap batas harian, opsi *override* pos alokasi di `QuickEntrySheet`, dan status tagihan rutin (`Lunas`, `Akan datang`, `Terlambat`) + tombol **Catat Bayar**.
- **M11 — Grafik Compose `Canvas` & Rekapan Bulanan (`FinanceCharts.kt`, `ReportsScreen.kt`):**
  - **Donut Chart** (beralih **Kategori** vs **Alokasi**, seleksi sentuh dengan rincian tengah).
  - **Grafik Batang Pengeluaran Harian** yang menyesuaikan lebar layar penuh dengan garis putus batas harian, sumbu hari (`Hari 1` – `Hari 16` – `Hari 31`), kode warna ambang (`Aman`, `101–125%`, `>125%`), dan *bottom sheet* rincian transaksi per tanggal.
  - **Timeline Pacing & Tagihan (Gantt)** dengan penanda vertikal `Hari ini` untuk pos anggaran dan jendela jatuh tempo tagihan rutin.
  - **Rekapan Bulanan & Tren 6 Bulan** (`Masuk` *slate-teal*, `Biaya Hidup` terakota, `Tabungan/Inv` hijau) + dukungan penuh *privacy masking* (`Rp •••••••`).
- **M12 — Ekspor Rekapan & Kontrak Sinkronisasi `.fplus` v2 (`exchange.rs`, `src/mobile_exchange.rs`, `ReportsScreen.kt`):**
  - Ekspor rekapan bulanan **CSV** (RFC 4180 + netralisasi *formula injection*) dan **JSON**.
  - Kontainer terenkripsi **`.fplus` v2** (`schema_version = 2`, kompatibel mundur membaca `v1`) dengan *bundle* `personal_finance.json`, rekonsiliasi LWW deterministik, serta deteksi konflik.

## Ringkasan Verifikasi

- **Rust workspace (`0.4.0`):** `cargo fmt --all -- --check`, `cargo clippy --workspace --all-targets -- -D warnings`, dan `cargo test --workspace --locked` lulus (`core_invariants`: 6, `personal_finance_m09_m12`: 7, `documents`: 1, `ledger`: 1, `mobile_roundtrip`: 1, `workflow`: 2 lulus / 1 diabaikan `local_onnx_reads_pdf_and_raster_images` karena memerlukan `FINANCEPLUS_TEST_MODELS`).
- **Windows Desktop (`0.4.0`):** `cargo build --release --locked`, `scripts/package.ps1 -Version 0.4.0`, dan `financeplus.exe --capture-demo docs/screenshots` lulus.
- **Android unit tests & lint (`versionCode 5`, `versionName "0.4.0"`):** `:core:designsystem:testDebugUnitTest` (3 di `ChartMathTest`, 5 di `FormattersTest`), `:core:platform:testDebugUnitTest` (6 lulus), `:app:testDebugUnitTest` (8 lulus), dan `:app:lintDebug` (58 total: 51 `GradleDependency`, 6 `AndroidGradlePluginVersion`, 1 `OldTargetApi` — 0 peringatan kode/manifest/resource).
- **Android instrumented UI pada perangkat fisik (`SM_G988B`, `RRCN3008VYE`):** `FinancePlusComposeTest` (1 lulus) dan `FinancePlusLayoutTest` (4 lulus dalam `5.301s` pasca perbaikan `DailySpendBarChart`), serta verifikasi visual 6 tangkapan layar M09–M12 (`02`, `05`, `06`, `13`, `14`, `15`).
- **Catatan lingkungan keamanan:** `gitleaks git` pada 15 commit menghasilkan **0 temuan**. `cargo-audit` di `scripts/security.ps1` terblokir sertifikat CA proxy lokal (`UnknownIssuer`) saat mengakses `advisory-db.git`.
