# Tasks Breakdown — FinancePlus Mobile

- [x] M00-T1: Clone baseline repo (`4de3ed3`) and verify desktop `cargo test` passes.
- [x] M00-T2: Author SDD artifacts (`specs/mobile/*`) and reference adoption matrix via `gh api`.
- [x] M00-T3: Convert root `Cargo.toml` to workspace; scaffold `crates/finance-core` & `crates/finance-ffi`.
- [x] M01-T1: Implement `domain.rs` & `storage.rs` (workspaces, wallets, balanced double-entry journals, reversals, split lines, budgets, goals, liabilities, reminders).
- [x] M02-T1: Implement `ocr.rs` Indonesian/English receipt parser & encrypted evidence vault.
- [x] M03-T1: Implement `reporting.rs` period aggregates (daily/weekly/monthly/quarterly/yearly/custom) & formula-safe CSV export.
- [x] M04-T1: Implement business field captures, POS cash count variance, stock opname, and signed snapshot storage.
- [x] M05-T1: Implement `.fplus` v1 container (`exchange.rs`) + desktop adapter (`src/mobile_exchange.rs`) + comprehensive Rust T01–T11 tests (`cargo test --workspace` + `clippy` clean).
- [x] M06-T1: Build `libfinance_ffi.so` (`arm64-v8a`, `x86_64`, 16 KB aligned) & generate Kotlin UniFFI bindings; verify via REA MCP & `llvm-readelf`.
- [x] M06-T2: Implement Android `:core:designsystem`, `:core:bridge`, `:core:platform`, and `:app` screens + JVM unit tests.
- [x] M06-T3: Complete Gradle `lintDebug` + `assembleDebug` APK verification, record evidence in `specs/mobile/VERIFICATION.md`, commit & push.
