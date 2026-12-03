# QA strategy and release acceptance
All results initially NOT RUN. Test levels: unit domain, property-based ledger, integration SQLite/exports, native UI automation Windows, independent accounting reconciliation, security/fuzz, accessibility/manual, performance and clean VM acceptance. No fake E2E. Test data synthetic and clearly labelled in dedicated demo entity.

| Test | Scenario / expected | Requirement |
|---|---|---|
| T01 | balanced opening, reject imbalance/overflow/zero line | FR-01/03 |
| T02 | duplicate idempotency and concurrent submission produce one posting | FR-03 |
| T03 | locked period rejects; reverse in open period; old snapshot unchanged | FR-03 |
| T04 | OCR printed invoices, low confidence and rotated scan, invalid input, cancel/retry; verify before posting | FR-02 |
| T05 | same file hash/fuzzy duplicate, rollback after disk-full; no orphan journal | FR-02/16 |
| T06 | partial AR/AP payments, credit note and aging match GL | FR-04 |
| T07 | bank import repeat, many-to-many, mismatch, fees draft | FR-05 |
| T08 | golden fixture BR, balance sheet equation, export re-read | FR-06/07 |
| T09 | month/quarter/year filter, period boundary, zero comparison, balances vs flows | FR-07 |
| T10 | tax effective date boundary, transitional eligibility, non-PKP/PKP, exemptions, rounding, missing rule blocked | FR-08 |
| T11 | official XML template version, escaping, invalid field reject; actual external import only authorized test environment | FR-15 |
| T12 | audit deterministic sample, snapshot isolation, tamper detection, reviewer separation | FR-09 |
| T13 | inventory FIFO/average, returns, depreciation book/fiscal, payroll true-up golden cases | FR-10/11/12 |
| T14 | AI model absent, prompt injection, malicious doc, tool authorization and source trace | FR-14 |
| T15 | cross-company access denied, restore with recovery key, crash/migration, no network | FR-16 |
| T16 | UI keyboard/Narrator, DPI, contrast, no fake states, chart accessible table | all |
| T17 | benchmark target PRD on actual hardware; log p50/p95 and dataset sizes | NFR |
| T18 | cashflow direct/indirect agree when applicable, budget variance and forecast separate | FR-13 |

## Gate
Required P0 test pass for MVP; P1 tests per released module. Critical/high security issues or unreviewed active tax rules block release. Evidence directory per sprint: test command, commit, environment, exit code, screenshots, redacted logs, export hashes, defect list, traceability ID. All test failures tracked, no silent skip. Reviewer signoff for scope + rule version. Windows offline install test with network disabled and no development tools; open/import/post/report/backup/restore/restart/uninstall while preserving user data per consent. Record installer checksum, SBOM, release notes, known limits and PDF user guide.
