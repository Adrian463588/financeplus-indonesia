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

RACI: PO accountable scope/UAT; BSA responsible specs; Rust lead responsible architecture; QA responsible independent evidence; accounting/tax/audit reviewers accountable relevant domain approval; UX responsible visual review. One person may fill multiple engineering roles in portfolio but must disclose lack of independent review. Risk register: R1 tax changes (versioned packs), R2 OCR errors (mandatory review), R3 native accessibility (spike), R4 corruption (restore), R5 scope creep (prioritize), R6 license (SBOM/clean room), R7 local AI memory (optional CPU mode), R8 lack professional reviewer (educational-only). Review each sprint; owner and status recorded.
