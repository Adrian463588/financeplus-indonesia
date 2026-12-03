# Architecture Review — Rust Core & Android Presentation

## 1. Current State & Security Findings

### Rust Core (`crates/finance-core`, `crates/finance-ffi`)
- **Memory & Safety Hygiene:** Zero `unsafe` blocks across `finance-core` and `finance-ffi`; deterministic integer minor-unit arithmetic (`i64`) preserved across ledger, reporting, FX, and budget computations.
- **SQLite Storage Reality:** `rusqlite = "0.43"` compiles bundled **standard SQLite**, NOT SQLCipher. `ledger.sqlite` relies on Android app-sandbox private storage (`0700`) and file-based encryption at OS level. Meanwhile, **ChaCha20-Poly1305 AEAD + Argon2id + Ed25519** protect evidence attachments, `.fplus` portable snapshots, and `.fplusbak` backups, anchored in Android Keystore (`KeystoreManager.kt`).
- **CRITICAL SECURITY FINDING (`storage.rs:1738-1753`):**
  `ensure_device_identity()` inserts `signing_secret_hex` into `device_identity` as plaintext UTF-8 hex (`?2`), and `MobileStore::device_identity()` (`storage.rs:316-324`) reads column `signing_secret_hex` directly without unwrapping. If an attacker extracts `ledger.sqlite` (e.g., via root or unencrypted backup vector), the Ed25519 signing private key is exposed in plaintext despite `master_key` being available from Android Keystore.
- **Monolith Maintainability:** `crates/finance-core/src/storage.rs` (`~2,092` lines) mixes DDL schema setup, repository queries, business transfer/settlement workflows, and `.fplus` / `.fplusbak` backup logic in one file.

### Android Presentation (`:core:designsystem`, `:core:bridge`, `:core:platform`, `:app`)
- **State Concurrency Bugs (`FinanceViewModel.kt`):**
  1. `init` launches duplicate preference observation that redundantly triggers `loadWorkspaceData`.
  2. Workspace reload paths overwrite/reset `selectedBranchId` back to `0` (`selectedBranchId` loss on refresh/submit).
  3. QuickEntry dialog dismisses optimistically before Rust validation finishes, discarding user input on `CoreError::Validation`.
  4. Multiple fast taps on `"Simpan Transaksi"` lack client-side idempotency guard until submit completes.
- **UI Monolith (`PersonalScreens.kt`, 1,067 LOC):** Combines 5 distinct screens inside a single file, slowing review and navigation maintenance.

---

## 2. Target Architecture Changes

### 2.1 Rust Modularization + At-Rest Signing Key Wrapping (`crates/finance-core/src/storage/`)
Replace monolithic `storage.rs` with focused submodules sharing `pub struct MobileStore` (preserving all existing FFI and desktop `.fplus` contracts):
- `storage/mod.rs` — `MobileStore`, `open()`, `device_identity()` (decrypts `enc:`-prefixed `signing_secret_hex` via `master_key`, re-exports submodules).
- `storage/schema.rs` — Connection PRAGMAs, `PRAGMA user_version = 1` schema initialization, `ensure_device_identity()` (wraps generated `signing_secret_hex` with ChaCha20-Poly1305 `enc:` using `master_key`; transparently upgrades any existing plaintext `signing_secret_hex` row on open).
- `storage/ledger_repo.rs` — Wallets, personal transactions (with idempotent `source_event_id` support), budgets, dashboard metrics, category/period queries.
- `storage/business_repo.rs` — Workspaces, branches, business entries, documents/OCR linkage, inter-branch transfers & approvals.
- `storage/backup.rs` — Encrypted `.fplusbak` export/restore and `.fplus` v1 signed portable bundle creation/inspection.

### 2.2 Android Clean Boundaries
- **`:core:designsystem`**: Owns color tokens, typography scale (`tnum`), `SpacingTokens`, `MotionTokens`, `FinanceShapes`, `Formatters.kt`, `CurrencyAmountField`, `AppTopBar`, `FinancialBalanceCard`, `FinancialSummaryCard`, `TransactionListItem`, `PeriodSelector`, `AppEmptyState`/`AppErrorState`/`AppLoadingState`.
- **`:app` (`ui/` split)**: `OnboardingScreen.kt`, `PersonalDashboardScreen.kt`, `TransactionsScreen.kt`, `BudgetScreen.kt`, `ReportsScreen.kt`, `WalletsScreen.kt`, `QuickEntrySheet.kt`, `BusinessScreens.kt`, `SettingsScreen.kt`, `CameraReceiptDialog.kt`.
- **Honest Cryptographic Copy**: Settings and Onboarding clearly distinguish OS-sandboxed `ledger.sqlite` + Keystore-wrapped `signing_secret_hex` from ChaCha20-Poly1305 AEAD encrypted attachments / `.fplus` / `.fplusbak`.
