# Architecture — native Rust modular monolith
## ADR-001
Choose Iced (Rust view code, Elm-style message/update/view) instead of Slint DSL or Tauri WebView. UI has MVVM-like presentation separation; do not force two competing state architectures. Validate accessibility, table virtualization, IME and printing in Sprint 0; fallback egui only via ADR if Iced cannot meet gate. Rust-first is not a claim every OS library/dependency is Rust.

```mermaid
flowchart TD
 U[Iced UI] --> A[Application use cases / authorization]
 A --> L[Ledger domain]
 A --> D[Documents and OCR worker]
 A --> T[Tax rule evaluator]
 A --> R[Reports and analytics]
 A --> Q[Audit workbench]
 L --> P[Repository ports]
 T --> P
 R --> P
 Q --> P
 D --> P
 P --> S[(SQLite per company)]
 D --> F[Encrypted evidence store]
 A --> AI[Optional local AI read tools]
 AI --> R
 AI --> T
```
## Workspace
apps/desktop, apps/cli (maintenance/read-only demo), crates/domain (money, ledger, tax types), crates/application (commands/query/auth), crates/storage (rusqlite), crates/documents (OCR + evidence), crates/reporting (Typst/XLSX), crates/audit, crates/tax, crates/analytics, crates/ai (optional), crates/ui-kit, migrations/, rules/id/, fixtures/, tests/, docs/. Start with core crates only; split when ownership becomes clear.

## Stack decision
Iced/wgpu; rusqlite bundled SQLite (C dependency disclosed), rust_decimal checked arithmetic, serde, time or chrono, uuid, tracing redacted, thiserror, image, ocrs/RTen ONNX local inference, lopdf for text PDFs, pdf rendering adapter requires native backend review (PDFium is not Rust; optional explicit exception or reject scanned PDF until approved). Calamine, rust_xlsxwriter, csv, quick-xml, Typst (PDF), plotters or Iced canvas, proptest, criterion, windows-rs/UI Automation, WiX installer or equivalent. AI candidate Candle + local quantized model; Ollama/llama.cpp optional explicit non-Rust runtime exception, never mandatory. Pin all versions after spike. SQLite WAL, foreign keys, busy timeout, single writer queue, transactions with idempotency unique key, read snapshot. Do not introduce DuckDB/Polars until profiling proves need.

## Boundaries & consistency
UI dispatches typed commands with actor/company; application authorizes; domain validates; repository writes one transaction including posting, subledger and audit event. Queries use immutable read snapshot and as-of version; no independent dashboard totals. Money persisted as checked integer minor units for IDR posting (scale chosen in accounting ADR); calculation intermediates Decimal with explicit rounding. No SQLite REAL for money. Reports aggregate checked amounts; overflow is explicit error. Each rule evaluation snapshots rule hash, input and rounding trace. Documents stage before final atomic DB commit; crash recovery reconciles orphan blobs. Long OCR/report tasks run bounded worker pool, progress/cancel; never hold DB transaction while inference executes.

## Interfaces
ImportDocument(bytes, metadata) -> DocumentId; ReviewExtraction(id, corrected_fields, version) -> DraftId; PostJournal(draft, expected_version, idempotency_key) -> JournalId; ReverseJournal(id, reason, period) -> JournalId; CalculateTax(profile, transaction, as_of) -> CalculationTrace; Report(query, snapshot) -> Statement; AuditSample(snapshot, seed, method) -> Sample; ExportCoretax(calculation_ids, schema_version) -> DraftArtifact. Typed errors: validation, conflict, permission, locked period, unsupported rule, corrupt evidence, IO.
