# Implementation Plan — FinancePlus Mobile (M00–M06 P0 Foundation + P1 Stock/Reminder)

1. **Workspace & Rust Core (`crates/finance-core`):**
   - `domain.rs`: Money (`i64`), Currency, WorkspaceMode, Account/Wallet, Journal/Posting, Category/Split, Budget, SavingsGoal, Liability/Receivable, RecurringReminder, BusinessCapture, PosCashCount, StockOpname, ReportingSnapshot, AckOutcome.
   - `crypto.rs`: Argon2id KDF, ChaCha20-Poly1305 AEAD, Ed25519 keypair & detached signature verification, SHA-256 content hashing.
   - `storage.rs`: SQLite `STRICT` schema v1 (personal + business + exchange + outbox + import_receipt), workspace isolation, encrypted evidence store, passphrase-encrypted backup/restore.
   - `ocr.rs`: Deterministic Indonesian/English receipt & invoice parser with explicit confidence levels (`High`, `Low`, `Unknown`).
   - `reporting.rs`: Period calculation (`Daily`, `Weekly`, `Monthly`, `Quarterly`, `Yearly`, `Custom`), report-to-ledger reconciliation, RFC4180 UTF-8 CSV with spreadsheet formula neutralization.
   - `exchange.rs`: `.fplus` v1 container read/write, zip-bomb/traversal/symlink guards, signature & hash checks, idempotency & conflict matrix.
2. **Desktop Compatibility Adapter (`src/mobile_exchange.rs`):**
   - Stage `.fplus` packages against desktop `Ledger`, preview/approve/post into `migrations/001.sql` tables, export company reference `.fplus` & signed ACK/snapshot.
3. **UniFFI Bridge (`crates/finance-ffi`):**
   - `FinanceEngine` FFI facade, typed `FinanceError`, `uniffi-bindgen` Kotlin generation, `cargo-ndk` (`arm64-v8a`, `x86_64`) with 16 KB ELF page alignment (`-z max-page-size=16384`).
4. **Android Native App (`android/`):**
   - `:core:designsystem`: Emerald/Lavender/Ocean + Dark M3 tokens, tabular IDR formatting, adaptive navigation (`NavigationBar` / `NavigationRail`), anti-slop components.
   - `:core:bridge`: Generated UniFFI bindings + `FinanceRepository` (`Dispatchers.IO`, `StateFlow`).
   - `:core:platform`: Android Keystore AEAD wrapper, `BiometricPrompt`, CameraX + Photo Picker + SAF, bundled ML Kit OCR adapter, `PdfDocument` report exporter.
   - `:app`: Onboarding, Personal (`Ringkasan`, `Transaksi`, `Anggaran`, `Laporan`, `Catat`, `Dompet`), Business (`Ringkasan`, `Aktivitas`, `Dokumen`, `Transfer`, `Kas Harian`, `Stok Opname`), `Pengaturan` + unit tests.
5. **Verification:** `cargo fmt --check`, `cargo clippy --workspace --all-targets -- -D warnings`, `cargo test --workspace`, REA ELF/APK inspection, `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
