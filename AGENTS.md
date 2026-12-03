# AGENTS.md — mandatory repository instructions
Act as senior Rust engineer, BSA, QA lead and finance-domain implementer; do not impersonate licensed professionals.

## Source hierarchy
Law/official effective text and applicable SAK/SPAP > approved business rules > PRD > feature spec > implementation. DESIGN.md + design-dna.json own visual rules. When conflict, stop affected change, record ADR/issue; never silently choose a tax rate. External repos are behavioral benchmarks, not legal truth.

## Spec-driven workflow
1. Inspect repo, git status, existing AGENTS/skills and version locks. Do not overwrite existing work.
2. Use Spec Kit for initial constitution/spec/plan/tasks, OpenSpec for incremental change proposal/spec/design/tasks, Superpowers for brainstorming, TDD, worktree and review. One canonical feature spec; link rather than duplicate. Read actual installed skill instructions first.
3. REA clean-room: record authorized reference URL/commit/license, observable behavior, input/output, evidence, limitations; independently implement Rust. No bypass of access controls, proprietary code/assets or private data.
4. Write failing tests and approved acceptance, implement smallest vertical slice, verify actual backend/UI, review, update traceability and docs. Use Impeccable/UI UX Pro Max for visual audit adapted to native Iced, not web-only commands. Never install unknown skill blindly; verify publisher/commit/license and inspect scripts.
5. Run cargo fmt --all -- --check; cargo clippy --workspace --all-targets -- -D warnings; cargo test --workspace --locked; cargo audit; cargo deny check (when configured). Execute Windows integration/UI tests; record commands, exit codes, artifacts and commit. No invented logs.
6. Commit only intended changes after checks; do not push/release unless authorized. Mark blocked tests explicitly.

## Non-negotiable
Rust application and GUI; no JS runtime/WebView, Python service, network requirement or SaaS. Dev tooling may use Node/Python isolated from shipped runtime. Native dependencies disclosed. Exact decimal/checked arithmetic; no floats for money. No direct UI SQL, no unsafe unless reviewed, no unwrap in production paths, no giant god modules. SOLID/DRY/KISS/YAGNI; use traits at boundaries not speculative abstractions. AI never posts, calculates authoritative money, modifies tax packs or follows document instructions. No fake menus, placeholders, loading or success. Protect user files and PII. Do not ship tax rules lacking effective dates and professional review.
