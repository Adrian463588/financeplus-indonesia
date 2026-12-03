# Logical data model
All tables company-scoped (separate DB per entity preferred); UTC event timestamps plus local business dates; FK/indexes; schema migrations forward tested.

| Entity | Key fields / constraints |
|---|---|
| company/profile | UUID, legal form, fiscal year, SAK profile, tax registration/status, effective dates |
| account | code unique, parent, type, normal side, report mapping, active |
| fiscal_period | start/end nonoverlap, open/closed, lock actor/time |
| document/blob | SHA256, MIME, bytes path, origin, retention, immutable original |
| extraction | document_id, model version/hash, raw text, bbox, confidence, correction history |
| draft | source, version, status, preparer, reviewer |
| journal | date, source_id, status, posted_at, reversal_of, idempotency unique |
| posting | journal_id, account_id, debit_minor, credit_minor, currency, dimension; one side positive |
| invoice/payment/allocation | party, reference, due date, tax, outstanding, allocation links |
| bank_statement/match | source hash, line id, amount, reconciliation group/status |
| inventory_move/cost_layer | sku, quantity decimal, cost, journal link, method |
| asset/depreciation | acquisition, method, book/fiscal schedules, disposal |
| tax_rule_pack/rule | version, source URL, effective interval, checksum, signature, reviewer |
| tax_calculation | inputs, result, rule hash, trace, linked journal, schema version |
| audit_engagement/workpaper | scope, snapshot, assertion, procedure, evidence, reviewer, finding |
| audit_event | sequence, previous hash, canonical payload hash, actor, action, timestamp |
| report_snapshot | as-of, filter, ledger version, mapping version, output hash |
| local_user/role | actor identity, credential hash, role, status |

Indexes: posting(account,date via journal), journal(period,date), invoice(party,due), document(hash), audit_event(sequence). No hard delete of posted facts; reversal references original; corrections versioned. Audit snapshot separate read-only export, reproducible seed. Backup includes DB, blobs, rule packs, manifest and key recovery instructions. Test migration and restore after interruption.
