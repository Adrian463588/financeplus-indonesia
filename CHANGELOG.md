# Changelog

All notable changes to **Finance Plus Indonesia** are documented in this file.

## [0.6.0-dev] — 2026-12-19 (`feat/ref-enrichment-m17-m20-w14-w16`)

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
