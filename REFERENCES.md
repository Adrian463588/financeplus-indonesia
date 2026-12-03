# Reference register — retrieved 3 Dec 2026
Reference behavior is not legal authority. Before implementation record commit SHA, license SPDX, screenshots/test evidence, limitations, adoption decision. Repository docs were searched, not cloned/built. Stars are observed snapshots where directly supported, not a ranking of quality.

| Source | Evidence/use | Caveat |
|---|---|---|
| [ERPNext](https://github.com/frappe/erpnext) | ~41.8k stars observed; ERP business flow, GL, AR/AP, inventory | Python, benchmark only |
| [GnuCash](https://github.com/Gnucash/gnucash) | double-entry, reconciliation | not Rust; license review |
| [Akunta](https://github.com/crediblemark-official/akunta) | offline Indonesian UMKM, Tauri/React/Rust/SQLite | not full Rust, no verified tax compliance |
| [LedgerCraft](https://github.com/TheRingmaster1/ledgercraft) | Rust desktop, invoicing and reports | pre-alpha, not production reference |
| [Rustledger](https://github.com/rustledger/rustledger) | 407 stars observed, validation and agent CLI | GPL-3.0; clean-room benchmark unless compatible license |
| [Franken Accounting](https://github.com/Dicklesworthstone/franken_accounting) | append-only, bitemporal, forensic, MCP design | README claims, no actual verification |
| [ocrs](https://github.com/robertknight/ocrs) | local Rust OCR with RTen | Indonesian invoice benchmark required |
| [Iced](https://github.com/iced-rs/iced) | Rust UI | spike UIA, grid, DPI |
| [DJP Coretax](https://www.pajak.go.id/id/kenali-coretax/spt-tahunan/template-xml) | official templates | format-specific validation |

## Skills and development tooling
- [Impeccable](https://github.com/pbakaus/impeccable): design critique, polish, anti-slop; observed skill doc v4.8.2, not guaranteed latest.
- [UI/UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill): design reasoning, accessibility, layout; native Rust not guaranteed supported. User's “test skill” interpreted as UI/UX Pro Max and visual testing; no unverified package installed.
- [Superpowers](https://github.com/obra/superpowers): TDD, worktree, review; [Spec Kit](https://github.com/github/spec-kit): initial constitution/spec; [OpenSpec](https://github.com/Fission-AI/OpenSpec): incremental changes. Inspect pinned upstream instructions before use.
- [REA candidate](https://github.com/morluto/rea): referenced by public REA skill documentation; upstream ownership/version not independently confirmed; verify before installation. Do not follow random forks or install scripts blindly.
- [Google DESIGN.md](https://github.com/google-labs-code/design.md), [Material 3](https://m3.material.io/), [WCAG 2.2](https://www.w3.org/TR/WCAG22/): design contracts and accessibility targets, not native certification.
- Rust tooling: cargo-nextest, proptest, criterion, cargo-fuzz, cargo-audit, cargo-deny, Windows UI Automation, GitHub Actions Windows runner, WiX. Confirm actual version/license and compatibility during Sprint 0.

## Evidence worksheet
Reference URL | commit/tag | license | scenario | input/output | screenshot/test path | limitations | decision (adopt/benchmark/reject) | owner. For proprietary products only use authorized public documentation and permitted behavior; no code or assets copied. For legal sources see COMPLIANCE.md. No popularity leaderboard claimed for skills.
