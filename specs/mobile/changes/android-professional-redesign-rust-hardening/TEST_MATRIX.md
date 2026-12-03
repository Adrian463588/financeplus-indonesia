# Test Matrix — `android-professional-redesign-rust-hardening`

| Layer / ID | Scope & Cases Covered | Command / Runner | Observed Result |
|---|---|---|---|
| **Rust Core Format** | Entire workspace formatting | `cargo fmt --all -- --check` | **Passed** (`exit 0`) |
| **Rust Core Clippy** | `financeplus`, `finance-core`, `finance-ffi` strict lint | `cargo clippy --workspace --all-targets --locked -- -D warnings` | **Passed** (`0` warnings) |
| **Rust Core Invariants** (`T01`–`T11` + `t07`) | Ledger double-entry, split allocations, OCR parsing, POS variance, `.fplus` + `.fplusbak`, ChaCha20-Poly1305 wrapping of `device_identity.signing_secret_hex`, legacy plaintext migration, wrong-key rejection, cross-device `.fplusbak` restore re-wrapping | `cargo test --workspace --locked` | **Passed**: `6/6` in `core_invariants`, `1/1` in `documents`, `1/1` in `ledger`, `1/1` in `mobile_roundtrip`, `2/2` non-ignored in `workflow` (`1` ignored `local_onnx_reads_pdf_and_raster_images` requires external `FINANCEPLUS_TEST_MODELS`) |
| **Supply-Chain & Secrets** | Dependency advisories + secret scan | `powershell -ExecutionPolicy Bypass -File scripts\security.ps1` | **Passed** (`0` vulnerabilities, `6` allowed warnings, `0` leaked secrets) |
| **JNI Native Cross-Build** | Host `finance_ffi.dll`, UniFFI Kotlin bindings, `arm64-v8a` & `x86_64` `.so` | `powershell -ExecutionPolicy Bypass -File scripts\build-android-rust.ps1` | **Passed** (`arm64-v8a`: `5,067,024` B; `x86_64`: `5,151,808` B) |
| **Android `:core:designsystem` Unit** | `FormattersTest`: Indonesian digit grouping, IDR parsing, localized periods/dates, monotonic `RupiahGroupingMapping` offsets | `.\gradlew.bat :core:designsystem:testDebugUnitTest --no-daemon` | **Passed** (`5/5` passed, `0` failed, `0` skipped) |
| **Android `:core:platform` Unit** | `PreferencesModelTest`: secure offline preference defaults | `.\gradlew.bat :core:platform:testDebugUnitTest --no-daemon` | **Passed** (`1/1` passed, `0` failed, `0` skipped) |
| **Android `:app` Unit** | `FinanceUiFormatTest`: IDR minor formatting, initial UI state, concise bottom nav tab labels (`<= 9` chars), `resolveSelectedBranchId` preservation | `.\gradlew.bat :app:testDebugUnitTest --no-daemon` | **Passed** (`4/4` passed, `0` failed, `0` skipped) |
| **Android Static Analysis & APK** | Android Lint + Debug/AndroidTest APK build | `.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon` | **Passed** (`app-debug.apk`: `66,145,072` B / `63.08 MiB`) |
| **Real-Device Compose E2E** (`SM-G988B`) | `FinancePlusComposeTest` (`RRCN3008VYE`, Android 13 API 33, `arm64-v8a`): Onboarding -> QuickEntry validation persistence (`"50.000"` preserved on error) -> Submit -> Concise Tabs (`Beranda`/`Catatan`/`Anggaran`/`Laporan`) -> Business POS Count -> `Aktivitas` | `adb -s RRCN3008VYE shell am instrument -w -r --user 0 id.financeplus.mobile.test/androidx.test.runner.AndroidJUnitRunner` | **Passed** (`1/1` passed in `7.716s`) |
| **Real-Device Accessibility & Theme QA** | Cold launch `am start -W`, `1.0x Dark`, `1.0x Light`, `2.0x Dark` visual checks via `screencap` + `read_file` inspection | `adb -s RRCN3008VYE` | **Passed**: Cold start median `989 ms` (`994`, `964`, `989`); `0` clipped nav labels & sticky `"Simpan Transaksi"` unobstructed at `2.0x` |

### Intentionally Not Run / Out of Scope
- Physical camera thermal-receipt capture & live TalkBack audio swipe walkthrough (requires manual interactive hardware session).
- Airplane-mode emulator check for this specific UI refactor (static offline guarantees intact: `AndroidManifest.xml` has zero `INTERNET` permission).
- Release keystore signing & desktop Windows GUI click automation.
