# Spec Kit / OpenSpec Canonical Specification — FinancePlus Mobile

- **Version:** 1.0 | **Date:** 2026-12-03 | **Baseline:** `financeplus-indonesia` (`4de3ed3`)
- **Methodology:** Spec Kit (`spec.md` -> `plan.md` -> `tasks.md`), OpenSpec brownfield desktop adapter, BMAD role sign-off, Superpowers TDD.

## Non-Negotiable Invariants
1. **Exact Money:** Integer minor units (`i64`) everywhere; zero floating-point arithmetic (`f32`/`f64`/`Float`/`Double`) for money.
2. **Balanced Double-Entry:** Every posted journal has >=2 lines, each line strictly `debit > 0 && credit == 0` or `credit > 0 && debit == 0`, and `sum(debit) == sum(credit) > 0`.
3. **Immutable Posted History:** Posted journals and postings cannot be edited or deleted; corrections use linked `reversal_of` journals.
4. **Workspace Isolation:** Personal (`Pribadi`) and Business (`Perusahaan`) workspaces use isolated IDs, isolated SQLite databases, and separate `.fplus` exports. Zero cross-workspace leakage.
5. **Human-Reviewed OCR:** Bundled ML Kit OCR text is parsed into candidate fields with explicit confidence (`High` / `Low` / `Unknown`); never auto-posts without explicit user confirmation.
6. **Authority & Idempotency:** Personal mobile owns its personal ledger; Desktop owns corporate COA, period locks, and official posting. `.fplus` exchange uses stable `event_id` + `revision` + `payload_hash` + Ed25519 signature + AEAD encryption; replay produces zero duplicate journals.
7. **Zero Seeded Production Data:** Fresh installs start empty in airplane mode; no mandatory login, no cloud sync claim, no fake metrics.

## BDD Scenarios (Given / When / Then)
- **MOB-01 (Onboarding & Isolation):** Given a fresh offline install, When user creates a Personal workspace with opening cash Rp1.000.000 and a Business workspace, Then two isolated SQLite stores exist, opening journal balances Dr Asset / Cr Equity, and neither workspace sees the other's entries.
- **MOB-02 (Quick Entry):** Given an existing Personal wallet, When user saves an expense of Rp45.000 on `2026-12-03`, Then Rust posts Dr Expense / Cr Asset atomically, updates wallet balance by -45.000, and persists across restart.
- **MOB-03 (Transfers & Split Categories):** Given Cash Rp500.000 and Bank Rp1.000.000, When user records a Rp200.000 transfer from Bank to Cash, Then Cash=700.000, Bank=800.000, net worth=1.500.000 unchanged, income=0, expense=0. Split lines must sum exactly to total.
- **MOB-04 (Receipt Capture & OCR Review):** Given a receipt image/PDF offline, When ML Kit extracts raw text and Rust parses vendor/date/total, Then user reviews/edits fields and explicitly confirms before saving evidence SHA-256 + journal link.
- **MOB-05 (Budgets, Goals, Reminders):** Given posted category expenses of Rp300.000 against Rp500.000 budget, When viewing Anggaran, Then remaining=Rp200.000 (60%). Reminders notify/list only and never auto-post money.
- **MOB-06 (Liabilities & Card Repayment):** Given a credit card purchase of Rp150.000 (Dr Expense Cr Liability) and repayment of Rp150.000 (Dr Liability Cr Bank), Then expense is counted once (Rp150.000) and liability returns to 0.
- **MOB-07 (Period Reports):** Given journals across boundary dates (`2026-01-31`, `2026-02-28`, leap day `2024-02-29`, Q1/Q2/Year), When querying daily/weekly/monthly/quarterly/yearly reports, Then flow totals match period postings, ending balances reflect cumulative history up to `end`, and zero-denominator ratios return `None` (`N/A`).
- **MOB-08..10 (Business Field Capture, POS & Snapshot):** Given a Business workspace with imported signed snapshot (Rp100.000.000 cash as-of `2026-11-30`), When user records a pending expense Rp250.000 and POS cash count (opening 500.000, sales 1.200.000, refunds 50.000, physical 1.640.000), Then variance is `-10.000` (never silently zeroed), snapshot KPIs remain strictly separate from pending capture count, and desktop ledger is unchanged until approved.
- **MOB-12..13 (`.fplus` Round-Trip & Replay):** Given mobile captures exported to encrypted/signed `.fplus`, When desktop stages, approves, posts, and returns signed ACK + snapshot, Then mobile updates capture status to `posted` and displays new snapshot. Re-importing the same package or same `event_id+revision+hash` under a new `package_id` produces 0 duplicate journals; altered hash raises `conflict`; wrong workspace or locked period rejects cleanly.
- **MOB-14 (Encryption & Backup/Restore):** Given a passphrase-encrypted `.fplusbak` backup, When restored to a fresh directory with correct passphrase, Then all balances, journals, and evidence hashes match; wrong passphrase fails explicitly with zero partial writes.
- **MOB-15 (UI/UX & Accessibility):** Material 3 Emerald/Lavender/Ocean + tuned Dark theme, >=48dp targets, TalkBack semantics, 200% font scaling without clipping, full `Loading/Content/Empty/Error` states.
