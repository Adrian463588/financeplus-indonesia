# Multimodal AI Receipt Recognition & Intelligent Personal Finance (Sprints M13–M16)

- **PRD Source:** `finance-plus-multimodal-ai-receipt-recognition-intelligent-personal-finance-prd-sprints-m13-m16.md` (`PRD-FP-AI-M13-M16`)
- **Architecture Decision:** Continuation of `specs/mobile/ADR-001-mobile-architecture.md` per explicit owner confirmation — **shared Rust core (`crates/finance-core` + `rusqlite`) + UniFFI (`crates/finance-ffi`) + Native Android Jetpack Compose (`android/`)** with SQLite `v2 -> v3` additive migration and `.fplus` `v2 -> v3` backward-compatible sync.
- **Release Target:** `v0.5.0` (`versionCode = 6`, `versionName = "0.5.0"`)
- **Platform Note:** iOS (`VisionKit` / `CoreML` / Share Extension / Keychain) is `N/A — non-macOS host` in this repo; all domain parsers, validator, dedup, learning, insights, and sync contracts remain platform-agnostic inside `crates/finance-core`.

## FR-AI Traceability Matrix

| FR ID | Deliverable | Layer |
|---|---|---|
| `FR-AI-1.1` | CameraX capture + torch + multi-shot long-receipt vertical stitcher (up to 4) + gallery/PDF picker (up to 10) + `ACTION_SEND` / `ACTION_SEND_MULTIPLE` share receiver | `android/core/platform`, `android/app` |
| `FR-AI-1.2` | Persistent `receipt_ingestion_queue` (`pending`, `extracting`, `ready_for_review`, `confirmed`, `failed`) + dashboard queue banner | `crates/finance-core`, `android/app` |
| `FR-AI-1.3` | Compressed `<= 1600px` image preprocessing + encrypted `evidence` vault + retention purge (`30/90/365` days) preserving structured receipt rows | `ImagePreprocessHelper.kt`, `receipt_repo.rs` |
| `FR-AI-2.1` | Canonical `ExtractedReceiptDto` (`service_type`, `tx_type`, `order_id`, `line_items`, `fees`, `grand_total_minor`, `confidence`, `math_status`, `source`) | `receipt_ai.rs`, `crates/finance-ffi` |
| `FR-AI-2.2` | Deterministic Indonesian parsers (`Gojek`, `GoFood`, `ShopeeFood`, `JakLingko`, `MRT Jakarta`, `Dining/PB1`, `Hypermart/Grocery`, `GenericThermal`) + currency (`Rp`/`IDR`/`,00`/`,-`/`(...)`) & date (`Jan`–`Des`, `Mei`/`Agu`/`Okt`/`Des`, `WIB`/`WITA`/`WIT`) normalizers + >= 35 golden fixtures | `receipt_ai.rs`, `tests/receipt_ai_m13_m16.rs` |
| `FR-AI-2.3` | Duplicate guard (`order_id`, 64-bit `dHash`/`pHash` Hamming `<= 6`, `merchant + exact amount + ±15 min`) + Top-Up transfer classifier (`Top Up GoPay`, `Isi Saldo JakLingko`, `Top Up Kartu MRT`, etc. -> `wallet_topup`) | `receipt_ai.rs`, `receipt_repo.rs` |
| `FR-AI-3.1` | Split-view `ReceiptReviewSheet` (zoomable image preview + total highlight box, confidence badges, `MATH_VERIFIED`/`ROUNDING_ADJUSTED`/`NEEDS_REVIEW`, fee accordion, duplicate & top-up banners, live `BudgetImpactBanner`) | `ReceiptReviewSheet.kt`, `receipt_repo.rs` |
| `FR-AI-3.2` | Hypermart Mixed-Basket editor (`NEEDS`/`WANTS` toggle per item, bulk assign, locked sum == `grand_total_minor`, single-expense toggle, 1 parent `receipts` row -> N child journals without double-counting) | `ReceiptReviewSheet.kt`, `receipt_repo.rs` |
| `FR-AI-3.3` | Offline `merchant_correction_rules` active learning loop + Smart Rules management screen in Settings | `receipt_repo.rs`, `SettingsScreen.kt` |
| `FR-AI-4.1` | Grounded AI Financial Coach (`MonthlyFinancialFacts` -> Delivery Fee Leakage, Commute Optimization, Emergency Fund Drift, Payday Allocation Health) + "Lihat Angka Pasti" drill-down | `receipt_ai.rs`, `ReportsScreen.kt` |
| `FR-AI-4.2` | Privacy & AI Control Center (`On-Device Only` default OFF cloud fallback, PII redaction rules + preview, retention setting, Keystore-encrypted optional BYOK API key) | `KeystoreManager.kt`, `AppPreferences.kt`, `OptionalCloudLlmClient.kt`, `SettingsScreen.kt` |
| `FR-AI-4.3` | `.fplus` `v3` backward-compatible sync (`schema_version = 3`, accepts `1 || 2 || 3`, `#[serde(default)]` `receipts`/`receipt_line_items`/`correction_rules`, never exports BYOK keys) | `exchange.rs`, `src/mobile_exchange.rs` |

## Skills & Tools Ledger (`03_SKILLS_AND_TOOLS.md`)

- **Native Rust toolchain (`cargo`, `rustfmt`, `clippy`, `cargo-ndk`):** Used directly for exact `i64` integer math, `unsafe_code = "forbid"`, unit/golden tests, and Android 16 KB aligned `.so` builds.
- **Native Android toolchain (`gradlew.bat`, `lintDebug`, `adb` on `SM_G988B`):** Used for build, unit tests, lint, instrumentation tests, and real-device screenshot verification.
- **Secret scanning (`gitleaks.exe`):** Used on git history before release.
- **UI/UX standards (Material 3 + anti-AI-slop rules):** Applied natively in Compose (`minTouchTarget = 48dp`, Light/Dark, privacy masking, real Loading/Extracting/Error/Offline/Low-Confidence/Duplicate states).
- **Blocked/Unavailable:** `cargo-audit` blocked by local proxy CA (`UnknownIssuer`); iOS build/VisionKit `N/A — non-macOS host`.
