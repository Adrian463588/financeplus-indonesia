# Sprint 00 — Discovery and foundation
Status: Proposed | Owner: engineering lead | Timebox: 2 weeks estimate

## Objective and scope
Validate Iced native UI/Windows UIA, SQLite exact amounts, OCR/Rust PDF strategy, packaging, references and rule registry. Create constitution, ADRs, repository and design tokens.

## Entry criteria
Approved baseline PRD and source register; no previous sprint.

## Stories and delivery tasks
- As the responsible user, I can complete the sprint workflow using real persisted data, with actionable error states. Derive role-specific stories from PRD and record Given/When/Then before coding.
- BSA maps requirements and rules to concrete acceptance cases; reviewer approves regulated assumptions.
- Engineer implements a vertical slice in Rust, with authorization, typed errors, persistence and UI integration; no fake backend.
- QA verifies happy path, invalid input, permission, interruption/retry and regression; UX checks actual screens against DESIGN.md.

## Tools and skills
Iced, rusqlite, ocrs, Spec Kit, REA, Impeccable. Use AGENTS.md and existing SDD workflow; pin versions after verification.

## Exit gate
Actual Windows prototype with one accessible form and real DB round-trip; OCR benchmark and license matrix; no production dummy data.

## Evidence and checklist
- [ ] Approved spec/tasks and traceability IDs.
- [ ] Actual unit/integration/UI acceptance results and failure logs.
- [ ] Security/privacy/license review; relevant domain signoff.
- [ ] Screenshots, docs and migration/rollback evidence as applicable.
- [ ] PO review; unresolved blockers listed; no completion claim without evidence.
