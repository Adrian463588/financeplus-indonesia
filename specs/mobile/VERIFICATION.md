# Verification Evidence — FinancePlus Mobile (`M00`–`M06`)

- **Date:** `2026-12-03`
- **Desktop Baseline Commit:** `4de3ed3` (`Adrian463588/financeplus-indonesia`)
- **Host:** Windows 11 (`x86_64-pc-windows-msvc`), Rust `1.100.0`, JDK `21`, Android SDK `compileSdk 35`, NDK `27.0.12077973`.

## Executed Checks & Results

| Gate / Command | Scope | Result | Notes |
|---|---|---|---|
| `cargo fmt --check` | Entire Rust workspace (`financeplus`, `finance-core`, `finance-ffi`) | **Passed** (exit `0`) | Zero formatting diffs |
| `cargo clippy --workspace --all-targets -- -D warnings` | Entire Rust workspace | **Passed** (exit `0`) | Zero warnings (`unsafe_code = "forbid"`) |
| `cargo test --workspace` | Desktop + `finance-core` + `finance-ffi` + `mobile_roundtrip` | **Passed** (`10` passed, `0` failed, `1` ignored) | Ignored test: `local_onnx_reads_pdf_and_raster_images` (requires external `FINANCEPLUS_TEST_MODELS`) |
| `scripts/build-android-rust.ps1` | Host `finance_ffi.dll` + `uniffi-bindgen` + `cargo ndk` (`arm64-v8a`, `x86_64`) | **Passed** (exit `0`) | Built `libfinance_ffi.so` with `-Wl,-z,max-page-size=16384` |
| REA MCP (`inspect_binary_hardening`, `inspect_native_exports`) + NDK `llvm-readelf -l` | `arm64-v8a` & `x86_64` `libfinance_ffi.so` | **Passed** | `NX` enabled, `RELRO+BIND_NOW` enabled, `RPATH/RUNPATH` disabled, `194` exports (`0` issues), all `PT_LOAD` segments aligned to `0x4000` (16 KB) |
| `.\gradlew.bat :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --no-daemon` | Android Gradle build, JVM tests, Lint, APK packaging | **Passed** (exit `0`) | `3` JVM unit tests passed (`FinanceUiFormatTest` 2, `PreferencesModelTest` 1); `lintDebug` passed |
| APK Native Library Inspection (`zipfile` + `sha256`) | `android/app/build/outputs/apk/debug/app-debug.apk` | **Passed** | `66,145,072` bytes, SHA-256 `b113a3d6db2023344a3933407c12bc093825642ec11487a3d6a8a96b01c1cd32`; packages `libfinance_ffi.so`, `libjnidispatch.so`, and `libmlkit_google_ocr_pipeline.so` for both `arm64-v8a` and `x86_64` |

## Requirement & Test Matrix Coverage

| Test ID | Coverage | Status | Evidence Source |
|---|---|---|---|
| `T01`–`T03` | Workspace isolation, quick entry, transfers, split allocation, credit card purchase+repayment without double expense, leap day & quarter boundary reconciliation | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T04` | Indonesian structured & thermal receipt OCR parser + explicit confidence (`High`/`Low`/`Unknown`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T06` | Business workspace capture isolation & POS cash variance (`expected` vs `physical`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T07`–`T08` | Full `.fplus` v1 round-trip (`Desktop Reference -> Mobile -> Capture -> Desktop Staging/Approve -> ACK/Snapshot -> Mobile`), duplicate replay (`0` duplicates), wrong workspace rejection | **Passed (Rust)** | `tests/mobile_roundtrip.rs` |
| `T09`–`T11` | Encrypted evidence blobs, passphrase `.fplusbak` backup/restore, wrong passphrase rejection, CSV formula injection mitigation, ZIP path traversal & AEAD tamper rejection | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T12`–`T16` | Android Compose instrumented UI / TalkBack / 200% font screenshots / physical phone + clean Windows VM air-gapped UAT / Macrobenchmark / independent security & finance sign-off | **Not Run** | Emulator/physical device UI session and clean Windows VM UAT not executed in this build step; requires interactive device/VM run |

## Known Limitations
- Desktop Windows GUI (`src/ui.rs`) keeps existing v0.1.0 behavior; `.fplus` desktop compatibility adapter (`src/mobile_exchange.rs`) is verified via Rust integration tests (`tests/mobile_roundtrip.rs`) and ready to wire into future desktop UI controls.
- Release APK/AAB signing (`keystore`) is intentionally omitted; debug APK verified for build & native packaging.
