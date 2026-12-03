# Sprint 11 — Release and portfolio
Status: Proposed | Owner: engineering lead | Timebox: 2 weeks estimate

## Objective and scope
Full regression, DPI/Narrator, performance, security, offline installer, backup restoration, manual and demo, README release artifacts.

## Entry criteria
Previous dependency gate passed or documented exception approved by PO; feature spec and test fixtures ready.

## Stories and delivery tasks
- As the responsible user, I can complete the sprint workflow using real persisted data, with actionable error states. Derive role-specific stories from PRD and record Given/When/Then before coding.
- BSA maps requirements and rules to concrete acceptance cases; reviewer approves regulated assumptions.
- Engineer implements a vertical slice in Rust, with authorization, typed errors, persistence and UI integration; no fake backend.
- QA verifies happy path, invalid input, permission, interruption/retry and regression; UX checks actual screens against DESIGN.md.

## Tools and skills
WiX, cargo-nextest, cargo-deny, GitHub Actions, UIA. Use AGENTS.md and existing SDD workflow; pin versions after verification.

## Exit gate
T01–18 applicable pass; checksums/SBOM/known limits; professional review or educational label; no unauthorized push.

## Evidence and checklist
- [ ] Approved spec/tasks and traceability IDs.
- [ ] Actual unit/integration/UI acceptance results and failure logs.
- [ ] Security/privacy/license review; relevant domain signoff.
- [ ] Screenshots, docs and migration/rollback evidence as applicable.
- [ ] PO review; unresolved blockers listed; no completion claim without evidence.
