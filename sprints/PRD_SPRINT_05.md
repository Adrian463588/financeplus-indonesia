# Sprint 05 — MVP tax and hardening
Status: Proposed | Owner: engineering lead | Timebox: 2 weeks estimate

## Objective and scope
Implement only independently reviewed PPN and eligible final PPh scenarios; rule trace, evidence chain, backup and restore.

## Entry criteria
Previous dependency gate passed or documented exception approved by PO; feature spec and test fixtures ready.

## Stories and delivery tasks
- As the responsible user, I can complete the sprint workflow using real persisted data, with actionable error states. Derive role-specific stories from PRD and record Given/When/Then before coding.
- BSA maps requirements and rules to concrete acceptance cases; reviewer approves regulated assumptions.
- Engineer implements a vertical slice in Rust, with authorization, typed errors, persistence and UI integration; no fake backend.
- QA verifies happy path, invalid input, permission, interruption/retry and regression; UX checks actual screens against DESIGN.md.

## Tools and skills
serde, rust_decimal, cargo-audit, OpenSpec. Use AGENTS.md and existing SDD workflow; pin versions after verification.

## Exit gate
T10/15/16; missing reviewer blocks tax production readiness; MVP install offline and complete P0 flow.

## Evidence and checklist
- [ ] Approved spec/tasks and traceability IDs.
- [ ] Actual unit/integration/UI acceptance results and failure logs.
- [ ] Security/privacy/license review; relevant domain signoff.
- [ ] Screenshots, docs and migration/rollback evidence as applicable.
- [ ] PO review; unresolved blockers listed; no completion claim without evidence.
