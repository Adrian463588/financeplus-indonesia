# Sprint 07 — Expanded tax and Coretax
Status: Proposed | Owner: engineering lead | Timebox: 2 weeks estimate

## Objective and scope
Prioritize PPh21/23/4(2)/body and fiscal reconciliation; add remaining tax types only with approved scope; versioned XML draft templates and external receipt.

## Entry criteria
Previous dependency gate passed or documented exception approved by PO; feature spec and test fixtures ready.

## Stories and delivery tasks
- As the responsible user, I can complete the sprint workflow using real persisted data, with actionable error states. Derive role-specific stories from PRD and record Given/When/Then before coding.
- BSA maps requirements and rules to concrete acceptance cases; reviewer approves regulated assumptions.
- Engineer implements a vertical slice in Rust, with authorization, typed errors, persistence and UI integration; no fake backend.
- QA verifies happy path, invalid input, permission, interruption/retry and regression; UX checks actual screens against DESIGN.md.

## Tools and skills
quick-xml, serde, official DJP templates. Use AGENTS.md and existing SDD workflow; pin versions after verification.

## Exit gate
T10–11; separate rule for each applicability/date; unsupported types disabled or hidden; no fake filing.

## Evidence and checklist
- [ ] Approved spec/tasks and traceability IDs.
- [ ] Actual unit/integration/UI acceptance results and failure logs.
- [ ] Security/privacy/license review; relevant domain signoff.
- [ ] Screenshots, docs and migration/rollback evidence as applicable.
- [ ] PO review; unresolved blockers listed; no completion claim without evidence.
