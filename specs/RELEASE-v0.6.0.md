# FinancePlus Indonesia v0.6.0 · Deep Reference Enrichment, Pareto 80/20 & Web Expense Studio (`M17–M20`, `W14–W16`)

Rilis **v0.6.0** menghadirkan pengayaan fitur clean-room hasil audit 18 repositori open-source (`R01–R18`, [REFERENCE_ANALYSIS_LEDGER.md](../docs/REFERENCE_ANALYSIS_LEDGER.md)) ke **Rust Core (`crates/finance-core`)**, **Android Native (`versionCode 7`)**, dan studio **Web Financial Expense (`web/`)** yang terisolasi dari runtime Rust, dengan **paritas matematis 0 selisih** melalui [`docs/golden-math-vectors.json`](../docs/golden-math-vectors.json).

## Unduh v0.6.0

- **Windows 10/11 x64 NSIS Installer (`.exe`)**: `FinancePlus-Indonesia-0.6.0-Setup-x64.exe` (`15.5 MiB`) · SHA-256: `d67a8662f8bd5cbbd5cfd52cca31758ff537a67def799bb113ad7fa203358c96`
- **Windows 10/11 x64 Bundel Portabel (`.zip`, berisi `financeplus.exe`)**: `FinancePlus-Indonesia-0.6.0-Windows-x64.zip` (`17.3 MiB`) · SHA-256: `d961e3f7c0531802830bd94bf57300477d474ac5c8de3387568c7cc0302e9a23`
- **Android 8.0+ Release APK (`.apk`)**: `FinancePlus-Mobile-0.6.0-Android.apk` (`47.5 MiB`) · SHA-256: `814fd57cb59a09a3356c79d6e8771542d396f842a8b24a59a3ca89714c741fcf`
- **Android 8.0+ Debug APK (`.apk`, QA/Uji)**: `FinancePlus-Mobile-0.6.0-Android-Debug.apk` (`54.4 MiB`) · SHA-256: `78b7a6280484ea5f4c8330a300003c2282321c338e2e0f84186a36045de52305`
- **Checksum gabungan**: `SHA256SUMS.txt`

## Pembaruan Utama v0.6.0

- **Phase 0 — Audit Clean-Room 18 Referensi (`docs/REFERENCE_ANALYSIS_LEDGER.md`):**
  - 15 repositori GitHub API terverifikasi commit/SPDX (`R01–R07`, `R09–R14`, `R17`, `R18`), 1 pencarian (`R08`), dan 2 tidak terjangkau (`R15` TLS Codeberg kadaluarsa — tidak di-bypass, `R16` HTTP 404). Nol kode/aset disalin.
- **M17 — Pareto 80/20, Roll-Over Amplop & Biaya Peluang:**
  - `compute_pareto_analysis` (*Vital Few* cutoff `k*`, PCR, simulasi hemat 15%/20%, bebas kontaminasi transfer Dana Darurat/Investasi).
  - Roll-over amplop per kategori (`RESET`, `CARRY_POSITIVE`, `CARRY_SIGNED`, `SWEEP_TO_WEALTH`), validasi Zero-Based, cadangan tetap terkunci, dan chip pengingat biaya peluang (`WANTS >= Rp 100.000`, `7% / 10 thn`).
- **M18 — FX Multi-Mata Uang, Kategori Bersarang, Utang & Emas:**
  - Migrasi SQLite aditif `v3 -> v4` (`envelope_config`, `fx_rate_snapshot`, `nested_category_meta`, `debt_account`, `investment_holding`).
  - Konversi kurs FX integer *micro-rate*, buku utang & piutang + simulator **Avalanche vs Snowball**, serta pencatatan **Emas Fisik** (`gold_weight_mg`).
- **M19 — Proyeksi 90 Hari, FV 10/20/30 Thn, Monte Carlo & Rebalancing:**
  - Runway kas likuid 90 hari (deteksi tanggal *cash crunch*), proyeksi FV riil (disesuaikan inflasi), **Monte Carlo 1.000 run** deterministik (`Mulberry32`, ~`6 ms` Rust / ~`9 ms` Web TS), dan peringatan *rebalancing drift* (`|drift| > 5%`).
- **M20 — Voice Entry, Widget Layar Utama, QIF & `.fplus` v4:**
  - Input suara lokal (`id-ID` `SpeechRecognizer` + parser Rupiah alami `28 ribu`, `1,5 juta`).
  - 2 widget layar utama native Android (`Aman Hari Ini` dengan deep-link `+ Catat`, `Scan AI`, `Suara`, serta `Progres Amplop & Dana Darurat`); seluruh label XML memakai `strings.xml`.
  - Ekspor/impor **QIF** idempoten dan sinkronisasi **`.fplus` v4** (kompatibel mundur dengan `v1`, `v2`, dan `v3`).
- **W14–W16 — Web Financial Expense Studio (`web/`):**
  - Aplikasi analisis pengeluaran offline-first tanpa dependensi npm eksternal: grafik SVG Pareto 80/20, matriks amplop, runway 90 hari, slider FV/Monte Carlo, komparator utang, rebalancing, Import Wizard CSV/QIF, cadangan WebCrypto **AES-256-GCM `.fpbackup`**, impor/ekspor JSON `.fplus` v2–v4, dan laporan cetak PDF.

## Ringkasan Verifikasi

- **Rust workspace (`0.6.0`):** `cargo test --workspace --locked` lulus (**25 lulus, 0 gagal, 1 diabaikan**: `core_invariants` 6, `enrichment_m17_m20` 2, `personal_finance_m09_m12` 7, `receipt_ai_m13_m16` 5 termasuk 38 fixture struk Indonesia, `documents` 1, `ledger` 1, `mobile_roundtrip` 1, `workflow` 2 lulus / 1 diabaikan `local_onnx_reads_pdf_and_raster_images`).
- **Paritas Rust ↔ Web TS:** `node --test web/tests/golden-parity.test.ts` lulus (`0` minor-unit drift; Monte Carlo `p10=55876433 p50=60556574 p90=64838321 prob_bps=9370`).
- **Windows Desktop (`0.6.0`):** `cargo build --release --locked`, `scripts/package.ps1 -Version 0.6.0` (NSIS installer `15.5 MiB` + ZIP portabel `17.3 MiB`), serta tangkapan ulang 6 screenshot menu desktop (`ringkasan.png` menampilkan `Windows · Offline · v0.6.0`).
- **Android (`versionCode 7`, `versionName "0.6.0"`):** Unit test (`24/24` lulus), `:app:lintDebug` (`0` error, `0` `HardcodedText`, 60 info/warning: 51 `GradleDependency`, 6 `AndroidGradlePluginVersion`, 2 `Overdraw`, 1 `OldTargetApi`), Release APK (`47.5 MiB`) & Debug APK (`54.4 MiB`) sukses dibangun.
- **Perangkat Fisik Samsung Galaxy S20 Ultra (`SM_G988B`, `RRCN3008VYE`):** `am instrument` (`FinancePlusComposeTest`, `FinancePlusLayoutTest`) lulus **`OK (6 tests)` dalam `14.615s`**; APK Debug `v0.6.0` terpasang (`versionCode=7 versionName=0.6.0`) dan 7 screenshot menu terbaru (`02`, `05`, `06`, `15`, `17`, `18`, `19`) ditangkap langsung dari perangkat tanpa crash.
- **Catatan / Keterbatasan:** Label sumbu-X pada grafik Pareto 5 kategori (`17_pareto_80_20.png`) masih cukup rapat dan dicatat untuk penyempurnaan minor berikutnya. `Playwright` E2E pada `web/` dan penempatan widget fisik ke launcher belum dieksekusi pada sesi ini. `cargo-audit` terblokir CA proxy lokal (`UnknownIssuer`).
