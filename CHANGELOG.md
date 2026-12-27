# Changelog

All notable changes to **Finance Plus Indonesia** are documented in this file.

## [1.1.0] — 2026-12-27

### Added
- **Android SAF Persistent Auto-Save Vault (`versionCode 9`, `versionName "1.1.0"`):**
  - Automatic debounced (`500 ms`) atomic mirroring of all workspaces' SQLite ledgers, encrypted receipt evidence blobs, device signing identity, and app preferences to a user-selected Storage Access Framework folder (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`).
  - Uses existing Rust `FPBAK1` encrypted backup/restore (`rusqlite::backup`, `PRAGMA integrity_check(1)`, and `AndroidKeyStore` master-key re-wrapping) so backups remain recoverable after app **crash** or **uninstall/reinstall**.
  - Supports 1-tap automatic recovery (`financeplus-vault.key` generated via `SecureRandom`) or optional custom passphrase (`>= 6` chars, wrapped in `AndroidKeyStore` via `KeystoreManager`).
  - Pure-Kotlin JSON manifest (`SafVaultManifest.kt`), SHA-256 verification before restore, stale backup pruning, lifecycle flush on `MainActivity.onStop()`, **Folder Penyimpanan Otomatis (SAF)** UI in `SettingsScreen`, and **Pulihkan dari Folder SAF** in `OnboardingScreen`.
  - Added `SafVaultManifestTest` (4 unit tests) and `FinancePlusLayoutTest` SAF tests at `fontScale = 2.0f`.

### Fixed
- **Quick Entry Manual Recording Crash & UX Redesign (`3be014a`):**
  - Hardened `CurrencyAmountField` using internal `TextFieldValue` + `composition = null` with `sanitizeRupiahDigits` / `formatGroupedAmountInput` (eliminates `VisualTransformation` `OffsetMapping` crash while typing/pasting Rupiah amounts).
  - Replaced `QuickEntrySheet` `ModalBottomSheet` (conflicting `imePadding()` / `BackHandler` / `AlertDialog`) with a full-screen `Scaffold` form and reusable Material 3 `FinanceDropdownField` dropdowns.
  - Replaced blocking empty-note error modal with inline `isError` + `supportingText` + focus/scroll recovery.

### Changed
- Rebuilt desktop release (`financeplus.exe`), NSIS installer (`Setup-x64.exe`), portable bundle (`Windows-x64.zip`), refreshed all 6 desktop screenshots (`v1.1.0`), and built Android `v1.1.0` Release & Debug APKs.

## [1.0.0] — 2026-12-19

### Changed
- **Android UI/UX Redesign & Simplification (`v1.0.0`, `versionCode 8`):**
  - Token palette refreshed (`#F8FAFC` canvas, `#FFFFFF` surface, `#1B5E43` primary, `#E8F3EE` subtle, `#0F172A` primary text, `#475569` secondary text, `#B91C1C` expense) and hardened to **WCAG 2.2 AA** (`outline` `#94A3B8` → `#64748B` at `4.76:1`, `income` `#15803D` → `#166534` at `6.28:1` on `incomeContainer`, disabled backup/sync controls `#475569` on `#E2E8F0` at `6.15:1`).
  - **Beranda:** Simplified `Sisa Anggaran Harian` card (removed alarmist warning pills and projection clutter), balanced `+ Catat Transaksi` / `Scan Struk` actions, capped recent transactions to 3 rows, fixed `Anggaran Terpakai` spacing.
  - **Anggaran:** Compact salary allocation header, capped monthly budgets to 3 with `Lihat Semua`, `+ Buat Target` empty state, merged `Utang & Tagihan` (fixed missing `state.debts` rendering and hid zero-balance liabilities).
  - **Laporan:** Consistent 1-decimal `Rasio Tabungan` (`bpsPercentLabel`), stacked `Kategori` / `Akun` filter pills (safe at `2.0x` font scale), static 100% wealth buckets removed from pacing timeline, normalized 2-bar `Tren 6 Bulan` (`Jul–Des` + `Skala maks`), simplified `Ringkasan 80/20` (top 3 horizontal bars), removed `Coach Keuangan` banner and inline 6-button export grid → consolidated into **`Ekspor Laporan & Cadangan`** bottom sheet without version-number leakage (`v4`/`v2–v4`).
  - **Lab Kekayaan (`WealthLabDialog`):** Streamlined to 2 tabs (`Analisis 80/20`, `Aset & Utang`); `ParetoComboChart` redesigned with numbered bars (`1–5`) and vertical ranked legend; `Kebijakan Amplop` overlap fixed (header + switch stacked above full-width `Reset | Carry+ | Carry± | Sweep` control); removed 90-day runway, Monte Carlo chart, gold rebalance nag, QIF button, and 10-year opportunity cost toggle; conditional `Avalanche vs Snowball` when active debts `>= 2`.
  - **Tinjau Struk, Gaji & Pengaturan:** Raw enum `"MATH_VERIFIED"` → `"Total Cocok"`, hardcoded `Color(0xFF18794E)` → `semantic.income`, `"Hamilton"` label removed from `SalarySetupSheet`, `SettingsScreen` upgraded with `+ Tambah Ruang Kerja` and 2-segment `Offline Saja | Hybrid Opt-In`.
- **Desktop Windows (`v1.0.0`):** Rebuilt release binary, NSIS installer (`.exe`), portable bundle (`.zip`), and refreshed 6 menu screenshots displaying `v1.0.0`.

## [0.6.0] — 2026-12-19

### Added
- **Phase 0 (Clean-Room Reference Audit):** `docs/REFERENCE_ANALYSIS_LEDGER.md` auditing `R01–R18` (15 reachable GitHub API, 1 search-only, 2 unavailable disclosed honestly) and `docs/golden-math-vectors.json`.
- **Rust Core (`crates/finance-core` — M17–M20):**
  - `src/wealth_enrichment.rs`: Pareto 80/20 (`compute_pareto_analysis`), Envelope Roll-Over (`Reset`, `CarryPositive`, `CarrySigned`, `SweepToWealth`), Ring-Fenced Safe-to-Spend, Zero-Based validation, Opportunity Cost Nudge FV, Debt Avalanche vs. Snowball simulator, FX integer micro-rate conversion, Investment & Physical Gold rebalancing drift (`> 5%`), 90-day cashflow runway forecast, Inflation-Adjusted 10/20/30y FV, Deterministic `Mulberry32` 1,000-run Monte Carlo (`6 ms`), Indonesian/English Voice parser, QIF export/import.
  - Additive SQLite **`v3 -> v4`** migration (`envelope_config`, `fx_rate_snapshot`, `nested_category_meta`, `debt_account`, `investment_holding`).
  - `EXCHANGE_PROTOCOL` **`v4`** (`export_personal_sync_v4_fplus`, backward-compatible with `v1`/`v2`/`v3`).
- **UniFFI Bridge (`crates/finance-ffi`):** `src/enrichment_types.rs` + typed methods on `FinanceEngine`.
- **Android Native (`android/`):**
  - `EnrichmentCharts.kt`: Compose `Canvas` `ParetoComboChart`, `CashflowRunwayChart`, `MonteCarloFanChart`.
  - `WealthLabDialog.kt`: 3-tab lab (`Pareto 80/20`, `Amplop & Utang`, `Proyeksi & Aset`) + QIF export.
  - `QuickEntrySheet.kt`: On-device Voice Quick-Entry mic button (`id-ID` `SpeechRecognizer`) + toggleable Opportunity Cost Nudge chip.
  - `FinanceWidgets.kt`: 2 native Android Home Screen Widgets (`Aman Hari Ini` quick-add/scan/voice + `Progres Amplop & Dana Darurat`).
- **Web Financial Expense Studio (`web/` — W14–W16, isolated from Rust runtime):**
  - Zero-dependency ES/TypeScript studio sharing exact `docs/golden-math-vectors.json` parity (`0` minor-unit drift; MC `p10=55876433, p50=60556574, p90=64838321, prob_bps=9370`).
  - Interactive Pareto SVG combo chart, nested-category expense table, Envelope Roll-Over matrix, 90-day runway, FV/Monte Carlo sliders, Debt Avalanche vs. Snowball, Rebalancing drift, CSV/QIF Import Wizard, WebCrypto AES-256-GCM `.fpbackup`, `.fplus` v2/v3/v4 JSON portability, `@media print` Executive Report.

### Prior Releases
- **`v0.5.0` (`af80266`):** M13–M16 Multimodal AI Receipt Recognition, 38 golden Indonesian receipt fixtures, SQLite v3, `.fplus` v3, live Samsung S20 Ultra ADB QA fixes.
- **`v0.4.0` (`ddeb88c`):** M09–M12 Personal Finance, Hamilton salary split, Emergency Fund waterfall, Compose `Canvas` charts, `.fplus` v2.
