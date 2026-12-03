# Validation Report — `android-professional-redesign-rust-hardening`

**Target Branch:** `refactor/android-professional-ui-rust` (branched from `main` `dc0876f`)
**Verification Device:** Physical Samsung Galaxy S20 Ultra (`SM_G988B`, serial `RRCN3008VYE`), Android 13 (API 33), `arm64-v8a`, `1080×2400` @ `420dpi`, 3-button Navigation Bar.

---

## 1. Before vs After Quantitative Comparison

| Metric / Aspect | Baseline (`main` `dc0876f`) | Redesigned (`refactor/android-professional-ui-rust`) | Verification Source |
|---|---|---|---|
| **Plaintext Ed25519 Signing Key in SQLite** | Stored plaintext UTF-8 hex in `device_identity` | Encrypted at rest with ChaCha20-Poly1305 AEAD (`enc:`) + device-ID AAD; legacy auto-migrated; cross-device `.fplusbak` re-wraps cleanly | `core_invariants::t07_device_signing_secret_wrapped_at_rest_and_migrated` |
| **Rust Storage Architecture** | 1 monolith (`storage.rs`, `2,092` lines) | 5 modules (`storage/{mod,schema,ledger_repo,business_repo,backup}.rs`), identical public API | `cargo clippy --locked -D warnings` + `cargo test --workspace` |
| **Dashboard Summary Columns (`1080px`)** | Stacked vertically (`twoCol` threshold `380.dp` failed `379.4dp` inner width) | Side-by-side compact pair (`maxWidth >= 300.dp && fontScale < 1.6f`), stacks smoothly at `>= 1.6x` | [`before/02_dashboard_1x.png`](./screenshots/before/02_dashboard_1x.png) -> [`after/02_dashboard_1x_dark.png`](./screenshots/after/02_dashboard_1x_dark.png) |
| **Bottom Navigation (`2.0x` Font Scale)** | Clipped `"Ringk..."`, `"Trans..."`, `"Angga..."` | Unclipped `"Beranda"`, `"Catatan"`, `"Anggaran"`, `"Laporan"` at both `1.0x` and `2.0x` | [`after/05_dashboard_2x_dark.png`](./screenshots/after/05_dashboard_2x_dark.png) |
| **QuickEntry Sheet Expansion & Footer** | Partial half-sheet clipped `"Bayar U..."`, hid `"Simpan Transaksi"`, collided date field with 3-button nav bar | `skipPartiallyExpanded = true`, sticky footer with `navigationBarsPadding().imePadding()`, 3-way SegmentedButton + `FlowRow`, `CurrencyAmountField` (`1.500.000`), validation error keeps sheet open | [`before/03_quick_entry_1x.png`](./screenshots/before/03_quick_entry_1x.png) -> [`after/03_quick_entry_1x_dark.png`](./screenshots/after/03_quick_entry_1x_dark.png) |
| **Onboarding Privacy Copy** | Promoted inaccurate `"100% Offline • SQLite Terenkripsi Lokal"` chip | Removed technical chip; Settings & Onboarding disclose sandboxed SQLite + AEAD ChaCha20-Poly1305 + Keystore accurately | [`before/01_onboarding_1x.png`](./screenshots/before/01_onboarding_1x.png) -> [`after/01_onboarding_1x.png`](./screenshots/after/01_onboarding_1x.png) |
| **Cold Launch Time (`SM-G988B`)** | `997 ms` initial cold start | `994, 964, 989 ms` (median **`989 ms`**) | `adb -s RRCN3008VYE shell am start -W` |
| **Native `.so` Size (`arm64-v8a` / `x86_64`)** | `5,014,648` B baseline (`arm64-v8a`) | `5,067,024` B (`arm64-v8a`, `4.83 MiB`) / `5,151,808` B (`x86_64`, `4.91 MiB`) | `Get-ChildItem app/src/main/jniLibs` |
| **APK Size (`app-debug.apk`)** | `66,145,072` B baseline | `66,145,072` B (`63.08 MiB`, unchanged Zip granularity / aligned bundle) | `Get-Item app-debug.apk` |
| **Android JVM Unit Tests** | `3` tests (`1` platform, `2` app) | **`10` passed, `0` failed, `0` skipped** (`5` designsystem, `1` platform, `4` app) | Gradle test XML results |

---

## 2. Visual Verification Artifacts (`screenshots/after/`)
1. [`after/01_onboarding_1x.png`](./screenshots/after/01_onboarding_1x.png) — Clean `"Mulai mencatat"`, mode cards, sticky `"Mulai"` CTA clear of 3-button nav.
2. [`after/02_dashboard_1x_dark.png`](./screenshots/after/02_dashboard_1x_dark.png) — Side-by-side Income/Expense, localized `"Desember 2026"`, compact empty state clear of `+` FAB, crisp bottom nav.
3. [`after/03_quick_entry_1x_dark.png`](./screenshots/after/03_quick_entry_1x_dark.png) — Full-expanded bottom sheet, `FlowRow` wallet/category chips, sticky `"Batal"` + `"Simpan Transaksi"` above 3-button nav.
4. [`after/04_dashboard_1x_light.png`](./screenshots/after/04_dashboard_1x_light.png) — Minimalist Fintech Light theme (`#F7F8F5` bg, `#215C46` primary, `#FFFFFF` cards).
5. [`after/05_dashboard_2x_dark.png`](./screenshots/after/05_dashboard_2x_dark.png) — `font_scale = 2.0` accessibility check: vertical card stack, unclipped `"Beranda | Catatan | Anggaran | Laporan"`, compact empty state clear of FAB text overlap.
6. [`after/06_quick_entry_2x_dark.png`](./screenshots/after/06_quick_entry_2x_dark.png) — `font_scale = 2.0` QuickEntry check: centered wrapped `"Simpan\nTransaksi"` CTA visible above 3-button nav.
