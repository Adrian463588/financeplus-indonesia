# Verification Evidence — FinancePlus Mobile (`M00`–`M07`)

- **Date:** `2026-12-03`
- **Desktop Baseline Commit:** `4de3ed3` (`Adrian463588/financeplus-indonesia`)
- **Host:** Windows 11 (`x86_64-pc-windows-msvc`), Rust `1.100.0`, JDK `21`, Android SDK `compileSdk 35`, NDK `27.0.12077973`.

## Executed Checks & Results

| Gate / Command | Scope | Result | Notes |
|---|---|---|---|
| `cargo fmt --all -- --check` | Entire Rust workspace (`financeplus`, `finance-core`, `finance-ffi`) | **Passed** (exit `0`) | Verified after final `ed25519-dalek 3.0.0` / `curve25519-dalek 5.1.0` upgrade |
| `cargo clippy --workspace --all-targets --locked -- -D warnings` | Entire Rust workspace | **Passed** (exit `0`) | Zero warnings (`unsafe_code = "forbid"`) |
| `cargo test --workspace --locked` | Desktop + `finance-core` + `finance-ffi` + `mobile_roundtrip` | **Passed** (`10` passed, `0` failed, `1` ignored) | `5` core invariant + `5` desktop/exchange integration tests passed; ignored: `local_onnx_reads_pdf_and_raster_images` (requires external `FINANCEPLUS_TEST_MODELS`) |
| `cargo build --release --locked` | Windows desktop GUI (`target/release/financeplus.exe`) | **Passed** (exit `0`) | `16,180,224` bytes; desktop `Pengaturan` `.fplus` panel screenshot verified via `--capture-demo` (`pengaturan.png`) |
| `./scripts/security.ps1` | `cargo-audit` v0.23.0 + `gitleaks` v8.30.1 | **Passed** (exit `0`) | `0` vulnerabilities (`RUSTSEC-2026-0620` fixed by upgrading `ed25519-dalek` `2.2.0 -> 3.0.0` / `curve25519-dalek` `4.1.3 -> 5.1.0`), `6` allowed unmaintained/upstream warnings; `0` secrets leaked across `682.14 KB` |
| `scripts/build-android-rust.ps1` | Host `finance_ffi.dll` + `uniffi-bindgen` + `cargo ndk` (`arm64-v8a`, `x86_64`) | **Passed** (exit `0`) | Built `libfinance_ffi.so` with `-Wl,-z,max-page-size=16384` |
| REA MCP (`inspect_binary_hardening`) + NDK `llvm-readelf -l` | Rebuilt `arm64-v8a/libfinance_ffi.so` | **Passed** | `5,014,648` bytes (SHA-256 `d8187eb82925ae54dff8d910dc0fe89f60ac30dcb27e2254a8559c1d45ba316b`); `NX` enabled, `RELRO+BIND_NOW` enabled, `RPATH/RUNPATH` disabled, all `4` `PT_LOAD` segments aligned to `0x4000` (16 KB) |
| `.\gradlew.bat :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon` | Android Gradle build, JVM tests, Lint, APK packaging | **Passed** (exit `0`) | `3` JVM unit tests passed (`FinanceUiFormatTest` 2, `PreferencesModelTest` 1); `lintDebug` passed |
| APK Inspection (`zipfile` + `sha256`) | `android/app/build/outputs/apk/debug/app-debug.apk` | **Passed** | `66,145,072` bytes, SHA-256 `ee4f9e6b798ed339abfed79608ed20d36780f59718603d540654207c473130a4`; bundles `libfinance_ffi.so`, `libjnidispatch.so`, and `libmlkit_google_ocr_pipeline.so` for `arm64-v8a` & `x86_64` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` | Compose instrumented E2E (`FinancePlusComposeTest`) on offline `emulator-5554` (`codex_psikotes_api33`, API 33, airplane mode ON) | **Passed** (`1` passed, `0` failed, `81.178s`) | Executed immediately prior to Rust `curve25519-dalek 5.1.0` Cargo patch (`0` Kotlin/Compose code changes afterward); verified onboarding, Personal Rp 50.000 entry, tabs, Business switch, `PosCashCountDialog` (`Selisih (Variance)`), and `Aktivitas` |
| Visual UI QA (`adb exec-out`/pull `screencap` + `read_file`) | Curated screenshots under `specs/mobile/screenshots/` | **Passed** | Inspected Light & Dark flows (`01_onboarding_light.png`, `02_personal_home_light.png`, `02b_quick_entry_light.png`, `03_reports_dark.png`, `04_settings_dark.png`, `05_business_home_light.png`, `06_pos_dialog_light.png`); caught & fixed Snackbar overlap on business CTAs, clipped `PosCashCountDialog` variance card, and dark status-bar icons in Dark Mode via reactive `SystemBarStyle` |

## Requirement & Test Matrix Coverage

| Test ID | Coverage | Status | Evidence Source |
|---|---|---|---|
| `T01`–`T03` | Workspace isolation, quick entry, transfers, split allocation, credit card purchase+repayment without double expense, leap day & quarter boundary reconciliation | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T04` | Indonesian structured & thermal receipt OCR parser + explicit confidence (`High`/`Low`/`Unknown`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T05`, `T12`–`T14` | Offline Android onboarding, Light & Dark theme/status bars, Personal quick entry -> Business workspace switch -> POS cash count & variance visibility | **Passed (Emulator Compose + Visual QA)** | `android/app/src/androidTest/java/id/financeplus/mobile/FinancePlusComposeTest.kt` & `specs/mobile/screenshots/` |
| `T06` | Business workspace capture isolation & POS cash variance (`expected` vs `physical`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T07`–`T08` | Full `.fplus` v1 round-trip (`Desktop Reference -> Mobile -> Capture -> Desktop Preview/Approve -> ACK/Snapshot -> Mobile`), duplicate replay (`0` duplicates), wrong workspace rejection, Desktop UI integration | **Passed (Rust)** | `tests/mobile_roundtrip.rs`, `src/mobile_exchange.rs`, `src/ui/screens.rs` |
| `T09`–`T11` | Encrypted evidence blobs, passphrase `.fplusbak` backup/restore, wrong passphrase rejection, CSV formula injection mitigation, ZIP path traversal & AEAD tamper rejection | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T15`–`T16` | Physical handset camera OCR manual UAT, TalkBack screen reader pass, clean Windows VM air-gapped `.fplus` GUI UAT, Macrobenchmark (`-androidTest`), release keystore signing | **Not Run** | Physical hardware / clean VM session and release signing credentials intentionally excluded from automated emulator run |

## Known Limitations
- Desktop Windows GUI `Pertukaran Mobile (.fplus)` panel in `Pengaturan` (`src/ui.rs`, `src/ui/screens.rs`) renders cleanly in `--capture-demo` and its backend round-trip + preview parser (`preview_fplus_for_desktop`) pass Rust integration tests; end-to-end interactive mouse-click desktop GUI testing was not automated.
- `:app:connectedDebugAndroidTest` ran and passed prior to bumping `ed25519-dalek` (`2.2.0 -> 3.0.0`) / `curve25519-dalek` (`4.1.3 -> 5.1.0`); Kotlin/Compose UI code did not change after that run, and Rust round-trip crypto/JNI native libraries were rebuilt and re-verified via `cargo test --workspace --locked` + `assembleDebug`.
- Release APK/AAB signing (`keystore`) is intentionally omitted; debug APK verified for build & native packaging.
