# Delivery roadmap
Estimate: 12 sprints × 2 weeks = 24 weeks planning baseline for small team, not delivery guarantee; solo developer may need substantially longer. Scope gate over date. P0 pilot after Sprint 5, portfolio release after Sprint 11 only if gates pass. Dependencies sequential unless independent work is proven. P2 backlog after release.

| Sprint | Outcome | Requirements |
|---|---|---|
| 00 | discovery, UI/DB/OCR spike, regulatory register | foundation |
| 01 | entity, COA, ledger and authorization | FR-01/03/16 |
| 02 | evidence intake, OCR, review and posting | FR-02 |
| 03 | AR/AP and bank reconciliation | FR-04/05 |
| 04 | reports and dashboard | FR-06/07 |
| 05 | P0 tax and MVP hardening | FR-08/09/16 |
| 06 | inventory and fixed assets | FR-10/11 |
| 07 | expanded tax, fiscal and Coretax | FR-08/15 |
| 08 | payroll and FP&A | FR-12/13 |
| 09 | audit workbench and forensics | FR-09 |
| 10 | optional local AI and compliance updates | FR-14/15 |
| 11 | release hardening, manuals, demo | all released |

## Mobile & Reference Enrichment Continuation (`v0.4.0`–`v0.6.0-dev`)

| Phase / Sprint | Platform | Outcome | Verification |
| :--- | :--- | :--- | :--- |
| M09–M12 (`v0.4.0`) | Rust + Android | Salary allocation (Hamilton), Emergency Fund waterfall, Compose `Canvas` charts, `.fplus` v2 | Verified & released |
| M13–M16 (`v0.5.0`) | Rust + Android | Indonesian multimodal AI receipt recognition, 38 golden fixtures, mixed-basket split, SQLite v3, `.fplus` v3 | Verified & released (`af80266`) |
| Phase 0 | Research / Docs | Clean-room audit of 18 reference repos (`R01–R18`) in `docs/REFERENCE_ANALYSIS_LEDGER.md` + `docs/golden-math-vectors.json` | 15 reachable, 1 search-only, 2 unavailable (disclosed) |
| M17–M20 | Rust + Android | Pareto 80/20 analyzer & combo chart, Envelope roll-over & reserves, Opportunity Cost nudge, Debt Avalanche vs. Snowball, FX micro-rates, nested categories, 90d forecast, FV & Seeded Monte Carlo, Investment/Gold rebalancing, Voice Quick-Entry, Home Screen Widgets, QIF export/import, SQLite v4, `.fplus` v4 | Rust + Node TS parity verified; Android build in verification |
| W14–W16 | Web (`web/`, isolated) | Offline-first zero-dependency Web Financial Expense Studio: Pareto Studio, Envelope Matrix, 90d/MC/FV/Debt/Rebalance Lab, CSV/QIF Import Wizard, WebCrypto AES-256-GCM `.fpbackup`, `.fplus` v2/v3/v4 JSON portability, print PDF report | Golden parity passed (`0` minor-unit drift) |

RACI: PO accountable scope/UAT; BSA responsible specs; Rust lead responsible architecture; QA responsible independent evidence; accounting/tax/audit reviewers accountable relevant domain approval; UX responsible visual review. One person may fill multiple engineering roles in portfolio but must disclose lack of independent review. Risk register: R1 tax changes (versioned packs), R2 OCR errors (mandatory review), R3 native accessibility (spike), R4 corruption (restore), R5 scope creep (prioritize), R6 license (SBOM/clean room), R7 local AI memory (optional CPU mode), R8 lack professional reviewer (educational-only). Review each sprint; owner and status recorded.
