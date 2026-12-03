# UI/UX Audit — FinancePlus Mobile (`android-professional-redesign-rust-hardening`)

**Device Baseline:** Samsung Galaxy S20 Ultra (`SM_G988B`, serial `RRCN3008VYE`), Android 13 (API 33), `1080×2400` @ `420dpi` (`411.4dp × 914.3dp`), Dark Mode + 3-button Navigation Bar.
**Baseline Artifacts:**
- [`before/01_onboarding_1x.png`](./screenshots/before/01_onboarding_1x.png)
- [`before/02_dashboard_1x.png`](./screenshots/before/02_dashboard_1x.png)
- [`before/03_quick_entry_1x.png`](./screenshots/before/03_quick_entry_1x.png)

---

## 1. Screen-by-Screen Findings & Root Causes

### 1.1 Onboarding (`OnboardingScreen.kt` -> `01_onboarding_1x.png`)
| Severity | Observation | Root Cause | Remediation |
|---|---|---|---|
| **High** | Technical badge `"100% Offline • SQLite Terenkripsi Lokal"` overclaims SQLite encryption. | `rusqlite = "0.43"` uses bundled plain SQLite (`ledger.sqlite` sandbox-private); ChaCha20-Poly1305 AEAD encrypts evidence blobs, `.fplus`, `.fplusbak`, and wrapped keys, not the SQLite database file itself. | Remove technical SQLite badge from Onboarding; surface accurate privacy copy in Onboarding and Settings (`Penyimpanan privat perangkat; arsip & cadangan terenkripsi ChaCha20-Poly1305`). |
| **Medium** | Headline `"Mulai Pembukuan Anda"` (`28sp`) + 3-line verbose description dominates top fold. | Hardcoded display sizing + dense explanatory prose pushes form rhythm down. | Use calm `titleLarge` (`22sp`/`30sp` line height), single-line subhead (`Mulai mencatat`), tighter form spacing, sticky `"Mulai"` CTA. |
| **Medium** | `"Saldo awal (Rp, opsional)"` accepts unformatted raw digits; `"Pribadi | Perusahaan"` filter chips lack clear hierarchy. | Plain `OutlinedTextField` without visual Rupiah grouping; compact chips. | Replace with `CurrencyAmountField` (`RupiahVisualTransformation`) and spacious 2-column workspace type cards (`>=48dp` height). |

### 1.2 Personal Dashboard & Navigation (`PersonalScreens.kt`, `MainActivity.kt`, `FinanceUiState.kt` -> `02_dashboard_1x.png`)
| Severity | Observation | Root Cause | Remediation |
|---|---|---|---|
| **Critical** | `Pemasukan` and `Pengeluaran` stack vertically as two full-height cards, consuming ~35% of screen height. | `PersonalScreens.kt:208` sets `val twoCol = maxWidth >= 380.dp`. On `1080px` phones (`411.4dp - 32dp` horizontal padding = `379.4dp`), condition evaluates `false`. | Change threshold to `maxWidth >= 300.dp && fontScale < 1.6f`, compact paired cards at `1x`, and stack cleanly only at `>=1.6x` font scale or sub-300dp widths. |
| **High** | Bottom nav labels `"Ringkasan"`, `"Transaksi"`, `"Anggaran"`, `"Laporan"` truncate into `"Ringk..."`, `"Trans..."`, `"Angga..."` under font scaling/narrow bars. | Multi-syllable labels inside fixed `NavigationBarItem`; `MainActivity.kt` hand-rolls `NavigationBar`/`NavigationRail` despite importing `material3-adaptive-navigation-suite`. | Shorten labels (`Beranda`, `Catatan`, `Anggaran`, `Laporan`; Business: `Beranda`, `Aktivitas`, `Dokumen`, `Sinkron`), `maxLines = 1`, `softWrap = false`, switch to `NavigationSuiteScaffold`. |
| **High** | Period selector (`Minggu ini | Bulan ini | Tahun ini`) uses horizontal scrolling and displays raw `"Periode 2026-12"`. | Raw `YYYY-MM` subtitle string + scrollable chip row clips at larger font scales. | Format localized Indonesian period header (`Desember 2026` via `formatIndonesianPeriod`) and use wrapping/segmented selector without clipping. |
| **High** | Empty state box (`Belum ada transaksi` + CTA button) duplicates the floating `+` FAB, and FAB overlaps the bottom-right border of the empty-state card. | Redundant CTA triggers + unconstrained box height inside scrollable content without bottom FAB clearance. | Compact empty state with single `"Catat pertama"` action when appropriate, plus consistent `contentPadding(bottom = 96.dp)` clearance. |
| **Medium** | `PersonalScreens.kt` is a 1,067-line monolith mixing Dashboard, Transactions, Budget, Reports, and Wallets UI. | Co-located views inside one file. | Split cleanly into `PersonalDashboardScreen.kt`, `TransactionsScreen.kt`, `BudgetScreen.kt`, `ReportsScreen.kt`, `WalletsScreen.kt`. |

### 1.3 Quick Entry Sheet (`QuickEntrySheet.kt` -> `03_quick_entry_1x.png`)
| Severity | Observation | Root Cause | Remediation |
|---|---|---|---|
| **Critical** | Sheet opens half-expanded (`~55%` height), hiding `"Simpan Transaksi"`, `"Catatan"`, and colliding `"Tanggal (YYYY-MM-DD)"` into the Samsung 3-button nav bar (`III O <`). | Default `rememberModalBottomSheetState()` without `skipPartiallyExpanded = true`; no sticky `navigationBarsPadding().imePadding()` footer; `horizontalScroll` strips cut off `"Bayar U..."`, wallets, and categories. | Set `skipPartiallyExpanded = true`, wrap fields in scrollable body, add docked footer with `navigationBarsPadding().imePadding()`, replace horizontal strips with `SegmentedButton` (`Keluar / Masuk / Transfer`) + expandable secondary types (`Refund`, `Bayar Utang`) + `FlowRow` selectors. |
| **High** | `Nominal (Rp)` displays ungrouped digits (`1500000` instead of `Rp 1.500.000`). | Raw string input field without visual transformation. | Use shared `CurrencyAmountField` (`RupiahVisualTransformation`) keeping raw `i64` minor-unit conversion exact. |
| **High** | Failed Rust validation dismisses sheet anyway and drops user input. | `MainActivity.kt` closes `showQuickEntry` synchronously before `viewModel.submit*` completes/validates. | Callback-driven submit (`onSuccess`) + unsaved-changes discard confirmation dialog (`Batalkan Perubahan?`) + client-side `idempotencyKey`. |

### 1.4 Architecture / State Bugs Found During UI Audit
- `FinanceViewModel.kt`: `init` observer triggers redundant `loadWorkspaceData` calls on preference changes; workspace refresh resets `selectedBranchId` back to index `0`.
- Screen-level components violate single-responsibility (`PersonalScreens.kt` 1,034 LOC) and lack centralized Material 3 motion/formatting tokens in `:core:designsystem`.
