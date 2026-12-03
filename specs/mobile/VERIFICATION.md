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
| `.\gradlew.bat :core:platform:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --no-daemon` | Android Gradle build, JVM tests, Lint, APK packaging | **Passed** (exit `0`) | `3` JVM unit tests passed (`PreferencesModelTest` 1, `FinanceUiFormatTest` 2); `lintDebug` passed |
| APK Inspection (`zipfile` + `sha256`) | `android/app/build/outputs/apk/debug/app-debug.apk` | **Passed** | `66,145,072` bytes, SHA-256 `b3787e78c0c9a71670d68a3216ea940e8efd27b5eb9324458f509741d45699b0`; bundles `libfinance_ffi.so`, `libjnidispatch.so`, and `libmlkit_google_ocr_pipeline.so` for `arm64-v8a` & `x86_64` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` (`ANDROID_SERIAL=RRCN3008VYE`) | Real physical phone (`SM-G988B`, Galaxy S20 Ultra, Android 13, API 33, `arm64-v8a`, `1080x2400 @ 420dpi`) | **Passed** (`1` passed, `0` failed, `0` skipped, `8.16s`) | Executed **after** final Kotlin & native `curve25519-dalek 5.1.0` build; verified hardware `arm64-v8a` UniFFI loading, Samsung `HoneyBoard` IME `ImeAction.Done` flow, Personal Rp 50.000 ledger entry, tabs, Business switch, `PosCashCountDialog`, and `Aktivitas` |
| `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` (`ANDROID_SERIAL=emulator-5554`) | Offline emulator (`codex_psikotes_api33`, API 33, `x86_64`, airplane mode ON) | **Passed** (`1` passed, `0` failed, `81.178s`) | Ran offline airplane-mode E2E check prior to `curve25519-dalek 5.1.0` / `FlowRow` & `ImeAction.Done` final edits |
| Real-device Cold Launch & Accessibility Audit (`RRCN3008VYE`, `SM-G988B`) | `am start -W`, `font_scale = 2.0`, `uiautomator` touch targets & semantics | **Passed** | Cold start `981 ms` (`1456 ms` initial post-install cold start); verified `07_sm_g988b_font2x_onboarding.png` & `08_sm_g988b_font2x_home.png` (`FlowRow` prevented `"Perusahaa"` clip, `.heightIn(min = 48.dp)` & `TextOverflow.Ellipsis` kept bottom nav aligned); all sampled interactive targets measured `>= 126px` (`>= 48dp` at `420dpi`) with TalkBack `contentDescription` labels |
| Visual UI QA (`adb shell screencap` + `read_file`) | Curated screenshots under `specs/mobile/screenshots/` (`01`–`08`) | **Passed** | Verified Light & Dark themes (emerald palette + white Dark-Mode status bar icons via reactive `SystemBarStyle`) on `emulator-5554` and `2.0x` dark theme on physical `SM-G988B` |

## Requirement & Test Matrix Coverage

| Test ID | Coverage | Status | Evidence Source |
|---|---|---|---|
| `T01`–`T03` | Workspace isolation, quick entry, transfers, split allocation, credit card purchase+repayment without double expense, leap day & quarter boundary reconciliation | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T04` | Indonesian structured & thermal receipt OCR parser + explicit confidence (`High`/`Low`/`Unknown`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T05`, `T12`–`T14` | Offline onboarding, Light/Dark themes & system bars, `font_scale = 2.0` scaling without button/nav clipping, >=48dp touch targets & TalkBack labels, Personal -> Business POS variance E2E | **Passed (SM-G988B Real Device + Emulator Visual QA)** | `android/app/src/androidTest/java/id/financeplus/mobile/FinancePlusComposeTest.kt` & `specs/mobile/screenshots/` |
| `T06` | Business workspace capture isolation & POS cash variance (`expected` vs `physical`) | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T07`–`T08` | Full `.fplus` v1 round-trip (`Desktop Reference -> Mobile -> Capture -> Desktop Preview/Approve -> ACK/Snapshot -> Mobile`), duplicate replay (`0` duplicates), wrong workspace rejection, Desktop UI integration | **Passed (Rust)** | `tests/mobile_roundtrip.rs`, `src/mobile_exchange.rs`, `src/ui/screens.rs` |
| `T09`–`T11` | Encrypted evidence blobs, passphrase `.fplusbak` backup/restore, wrong passphrase rejection, CSV formula injection mitigation, ZIP path traversal & AEAD tamper rejection | **Passed (Rust)** | `crates/finance-core/tests/core_invariants.rs` |
| `T15`–`T16` | Physical camera thermal receipt capture/OCR walkthrough, TalkBack audio swipe walkthrough, clean Windows VM air-gapped `.fplus` GUI UAT, Macrobenchmark (`-androidTest`), release keystore signing | **Not Run** | Physical camera receipt test / interactive TalkBack audio / clean VM GUI UAT and release signing credentials intentionally omitted |

## Known Limitations
- Desktop Windows GUI `Pertukaran Mobile (.fplus)` panel in `Pengaturan` (`src/ui.rs`, `src/ui/screens.rs`) renders cleanly in `--capture-demo` and its backend round-trip + preview parser (`preview_fplus_for_desktop`) pass Rust integration tests; end-to-end interactive mouse-click desktop GUI testing was not automated.
- Airplane-mode offline test ran on `emulator-5554` earlier in the session; the post-UI-polish real-device run on `SM-G988B` (`RRCN3008VYE`) executed with Wi-Fi enabled (app itself has zero `INTERNET` permission in `AndroidManifest.xml`).
- Release APK/AAB signing (`keystore`) is intentionally omitted; debug APK verified for build, `arm64-v8a` hardware execution, and native packaging.

---

## Addendum — OpenSpec Change `android-professional-redesign-rust-hardening` (`M09`)
- **Branch:** `refactor/android-professional-ui-rust`
- **Full Evidence Bundle:** `specs/mobile/changes/android-professional-redesign-rust-hardening/{VALIDATION_REPORT.md, TEST_MATRIX.md, FINAL_CHECKLIST.md}` + `screenshots/{before,after}/`
- **Rust Gates (Final Run):** `cargo fmt --all -- --check`, `cargo clippy --workspace --all-targets --locked -- -D warnings`, `cargo test --workspace --locked` (`6/6` `core_invariants` including `t07` signing-key wrapping & cross-device backup migration, `1/1` `documents`, `1/1` `ledger`, `1/1` `mobile_roundtrip`, `2/2` non-ignored `workflow`), and `./scripts/security.ps1` passed.
- **Android Gates (Final Run on `RRCN3008VYE` / `SM-G988B` Android 13):**
  - Unit tests: `10/10` passed (`FormattersTest` 5, `PreferencesModelTest` 1, `FinanceUiFormatTest` 4).
  - `:app:lintDebug`, `:app:assembleDebug` (`66,145,072` B), `:app:assembleDebugAndroidTest` passed.
  - `FinancePlusComposeTest::offlinePersonalAndBusinessEndToEndFlow` passed in `7.716s` on hardware `RRCN3008VYE` (including QuickEntry inline error preservation + sticky footer + concise nav).
  - Real-device `1.0x Dark`, `1.0x Light`, and `2.0x Dark` visual audits (`screenshots/after/01..06.png`) verified unclipped `Beranda`/`Catatan`/`Anggaran`/`Laporan` tabs and unobstructed `"Simpan Transaksi"`; cold launch median `989 ms`.
