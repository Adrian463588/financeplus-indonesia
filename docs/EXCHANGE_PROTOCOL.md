# Finance Plus Exchange & Backup Protocol (`v1`–`v4`)

## 1. `.fplus` Signed Exchange Container (`crates/finance-core/src/exchange.rs`)
- **Magic Header:** `FPLUS1`
- **Encryption:** `Argon2id` (16 MiB, 2 iterations, 16-byte random salt) + `ChaCha20-Poly1305` AEAD (12-byte random nonce, AAD = magic || salt)
- **Authenticity:** Ed25519 signature over canonical manifest JSON + per-file SHA-256 verification + ZIP bomb guard (max 100 MB compressed, 250 MB expanded, 1,000 entries)

### Schema Versions (Strictly Backward-Compatible)
- **`v1`:** Business captures, POS cash counts, stock opname, ACK receipts, reference COA, reporting snapshots, personal ledger journals.
- **`v2` (M09–M12):** Adds `personal_finance.json` (`salary_plan`, `category_maps`, `recurring_bills`, `recap_snapshot`).
- **`v3` (M13–M16):** Adds `receipts`, `receipt_line_items`, `correction_rules` (with `#[serde(default)]`).
- **`v4` (M17–M20 / W14–W16):** Adds `envelope_configs` (`rollover_policy`, `reserve_locked`, `fixed_reserve_minor`), `debts` (debts + loans receivable), `holdings` (investment holdings + physical gold `gold_weight_mg`), `fx_rates` (`rate_to_idr_micro`), `nested_categories` (`account_code -> parent_code`).
- Importers MUST accept `schema_version` in `{1, 2, 3, 4}` without breaking older packages.

## 2. Encrypted Local Backups
- **Rust / Android (`.fplusbak`, `crates/finance-core/src/storage/backup.rs`):** Magic `FPBAK1`, `Argon2id` + `ChaCha20-Poly1305` AEAD, full SQLite snapshot (`PRAGMA integrity_check(1)` verified before swap), SHA-256 verified evidence blobs re-encrypted under target device master key.
- **Web Expense Studio (`.fpbackup`, `web/public/app.js`):** Format `fpbackup-v1`, WebCrypto `PBKDF2-SHA256` (100,000 iterations, random 16-byte salt) + `AES-256-GCM` (random 12-byte IV) + SHA-256 integrity digest.

## 3. Shared Golden Math Contract (`docs/golden-math-vectors.json`)
Both `crates/finance-core` (`enrichment_m17_m20.rs`) and `web/src/finance-engine.ts` (`web/tests/golden-parity.test.ts`) pass identical vectors with **0 minor-unit drift** across:
- Pareto 80/20 Vital Few cutoff & PCR
- Envelope Roll-Over (`reset`, `carry_positive`, `carry_signed`, `sweep_to_wealth`)
- Ring-Fenced Safe-to-Spend
- Hamilton Largest-Remainder Salary Allocation
- Opportunity Cost Nudge (`floor(P * (1 + r)^N)`)
- Debt Avalanche vs. Snowball payoff schedules
- Inflation-Adjusted Future Value (10/20/30 yr)
- Investment Rebalancing Drift (`|drift_bps| > 500`)
- Deterministic Seeded Monte Carlo (`Mulberry32` PRNG + transcendental-free sum-of-6 normal; verified identical output `p10=55876433`, `p50=60556574`, `p90=64838321`, `prob_bps=9370`)
- Voice Quick-Entry Indonesian/English parser
