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
- [x] M07-T1: Wire `.fplus` staging preview & approve/export panel into Windows desktop `Pengaturan` (`src/mobile_exchange.rs`, `src/ui.rs`, `src/ui/screens.rs`, `tests/mobile_roundtrip.rs`).
- [x] M07-T2: Add `imePadding()`, compact 2-col `PosCashCountDialog`, reactive `SystemBarStyle`, and Compose E2E test (`FinancePlusComposeTest`) verified offline on `emulator-5554` with curated Light/Dark screenshots (`specs/mobile/screenshots/`).
- [x] M07-T3: Resolve `RUSTSEC-2026-0620` (`ed25519-dalek` `3.0.0` / `curve25519-dalek` `5.1.0`), verify `./scripts/security.ps1` + release build + `docs/MOBILE_USER_GUIDE.md`, and push updates to GitHub.
- [x] M08-T1: Verify on real physical Android device `RRCN3008VYE` (`SM-G988B`, Android 13, `arm64-v8a`), fix `2.0x` font-scale `"Perusahaa"` clipping (`FlowRow` + `.heightIn(min = 48.dp)`), Samsung `HoneyBoard` `ImeAction.Done` focus clearing, and bottom nav `TextOverflow.Ellipsis`; re-verify `:app:connectedDebugAndroidTest` (`8.16s` passed) and `981 ms` cold launch, then push.
- [x] M09-T1: Execute OpenSpec change `android-professional-redesign-rust-hardening` (`specs/mobile/changes/android-professional-redesign-rust-hardening/`): split `storage.rs` + encrypt `device_identity.signing_secret_hex` (`enc:` ChaCha20-Poly1305 AEAD), upgrade `:core:designsystem` Light/Dark palette & Rupiah grouping formatters, split `PersonalScreens.kt`, adopt `NavigationSuiteScaffold`, harden `QuickEntrySheet` & `FinanceViewModel`, and pass Rust + Gradle + real-device `SM-G988B` (`1.0x`/`2.0x`) verification.
