# Reference Adoption Matrix & License Audit

Snapshot captured via `gh api` on `2026-12-03`. All implementations in FinancePlus Mobile are clean-room written in Rust + Kotlin Jetpack Compose; GPL/AGPL and unlicensed repositories are **excluded from code reuse** and referenced only for high-level UX/domain concepts where lawful.

| Repository | SHA | Stars | License | Archived | Last Push | Stack | Clean-Room Adoption Decision & Rationale |
|---|---|---|---|---|---|---|---|
| `Adrian463588/financeplus-indonesia` | `4de3ed3` | - | Repo | No | 2026-12-03 | Rust | **Primary Anchor.** Preserved desktop `Ledger`, `migrations/001.sql`, immutable journal triggers, hash-chained `audit_event`, and `reporting` formulas (`i128`/integer minor units). |
| `android/nowinandroid` | `2982e63` | 22162 | Apache-2.0 | No | 2026-12-03 | Kotlin | **Adopted Pattern.** Modular Gradle (`:core:*`, `:app`), Version Catalog (`libs.versions.toml`), MVVM/UDF `StateFlow`, `collectAsStateWithLifecycle`. |
| `mozilla/uniffi-rs` | `74db9d7` | 5189 | MPL-2.0 | No | 2026-12-02 | Rust | **Adopted Tool.** Generates type-safe Kotlin bindings over `libfinance_ffi.so` via `uniffi = "0.28"`. |
| `bbqsrc/cargo-ndk` | `8cffdef` | 995 | Apache-2.0 | No | 2026-10-17 | Rust | **Adopted Tool.** Cross-compiles `arm64-v8a` and `x86_64` `.so` libraries with NDK 27/28 and 16 KB ELF page alignment. |
| `nkuppan/expensemanager` | `63fc680` | 175 | Apache-2.0 | No | 2026-12-02 | Kotlin | **Pattern Inspired.** Modular Compose feature layout, clean category/account flows. |
| `codinguser/gnucash-android` | `2ad44ad` | 1262 | Apache-2.0 | No | 2024-06-14 | Java | **Pattern Inspired.** Split-entry double-entry UX & account hierarchy modeling. |
| `nicktylah/gnucash-mobile` | `a15bf8a` | 78 | MIT | No | 2023-07-04 | Dart | **Pattern Inspired.** Mobile capture -> desktop CSV mapping ergonomics. |
| `actualbudget/actual` | `796e0bc` | 30622 | MIT | No | 2026-12-03 | TS | **Pattern Inspired.** Local-first offline durability and deterministic budget rollup design. |
| `xj16/pocketscan` | `1ebc4df` | 2 | MIT | No | 2026-07-07 | Kotlin | **Pattern Inspired.** CameraX + on-device ML Kit OCR receipt capture -> human review flow. |
| `Tolstoyj/BusinessExpTracker` | `d2befdb` | 0 | MIT | No | 2026-09-23 | Kotlin | **Pattern Inspired.** Invoice capture, business expense categorization, and CSV export. |
| `moneymanagerex/android-money-manager-ex` | `64b8faa` | 727 | GPL-3.0 | No | 2026-12-02 | Java | **Excluded (GPL-3.0).** Concept reference only: desktop companion workflow & offline file transfer warning against raw DB sharing. |
| `Ivy-Apps/ivy-wallet` | `eb08c93` | 3183 | GPL-3.0 | **Yes** | 2026-10-22 | Kotlin | **Excluded (GPL-3.0, Archived).** Concept reference only: fast <=3-tap quick entry UX. |
| `jameskokoska/Cashew` | `9cfbe50` | 4854 | GPL-3.0 | No | 2026-03-09 | Dart | **Excluded (GPL-3.0).** Concept reference only: budget progress bars & goal visualization. |
| `frappe/books` | `8a4ae66` | 5013 | AGPL-3.0 | **Yes** | 2026-10-02 | TS | **Excluded (AGPL-3.0, Archived).** Concept reference only: business journal & reporting separation. |
| `Mjiko/Saldo` | `5800649` | 1 | NONE | No | 2026-10-24 | Kotlin | **Excluded (No License).** Concept reference only: Indonesian IDR offline finance UX. |
| `mashanan/MySavings` | `ed9237c` | 0 | NONE | No | 2026-11-12 | Kotlin | **Excluded (No License).** Concept reference only: Compose + Indonesian receipt OCR flow. |
| `captainAyan/accountlite-android` | `973ab1d` | 10 | NONE | No | 2024-07-05 | Java | **Excluded (No License).** Concept reference only: ledger & trial balance views. |

## Skills & UI Guidance Attribution
- `android-jetpack-compose-expert`, `android-compose-anti-slop`, `impeccable`, `ui-ux-pro-max`, `design-taste-frontend`, `andrej-karpathy`, `ponytail`, `bmad-openspec-sdd`.
- Native Android M3 & `DESIGN.md` (`design-dna.json` Emerald/Lavender/Ocean tokens) remain authoritative over web-oriented design guidance.
