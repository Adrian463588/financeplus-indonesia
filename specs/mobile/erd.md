# Logical Entity-Relationship Diagram — FinancePlus Mobile

```mermaid
erDiagram
    WORKSPACE ||--o{ ACCOUNT : owns
    WORKSPACE ||--o{ JOURNAL : owns
    WORKSPACE ||--o{ EVIDENCE : owns
    WORKSPACE ||--o{ BUDGET : owns
    WORKSPACE ||--o{ SAVINGS_GOAL : owns
    WORKSPACE ||--o{ RECURRING_REMINDER : owns
    WORKSPACE ||--o{ BUSINESS_CAPTURE : owns
    WORKSPACE ||--o{ POS_CASH_COUNT : owns
    WORKSPACE ||--o{ STOCK_OPNAME : owns
    WORKSPACE ||--o{ REPORTING_SNAPSHOT : owns
    WORKSPACE ||--o{ IMPORT_RECEIPT : owns

    JOURNAL ||--|{ POSTING : contains
    ACCOUNT ||--o{ POSTING : references
    JOURNAL |o--o| JOURNAL : reversal_of
    EVIDENCE |o--o| JOURNAL : supports
    BUSINESS_CAPTURE |o--o| EVIDENCE : attaches

    WORKSPACE {
        text id PK
        text name
        text mode "personal|business"
        text currency "IDR"
        text timezone "Asia/Jakarta"
        text entity_id
        text created_at_utc
    }
    ACCOUNT {
        text id PK
        text workspace_id FK
        text code
        text name
        text kind "asset|liability|equity|revenue|expense"
        text subtype "cash|bank|ewallet|credit_card|receivable|payable|general"
        integer active
    }
    JOURNAL {
        text id PK
        text workspace_id FK
        text local_date
        text timezone
        text occurred_at_utc
        text note
        text status "draft|posted|reversed"
        integer revision
        text source_event_id UK
        text evidence_id FK
        text reversal_of FK
    }
    POSTING {
        text journal_id PK,FK
        integer line_no PK
        text account_id FK
        integer debit_minor
        integer credit_minor
    }
    EVIDENCE {
        text id PK
        text workspace_id FK
        text sha256 UK
        text mime
        integer size_bytes
        text encrypted_path
        text ocr_raw_text
        text vendor
        text reference_no
        text doc_date
        integer total_minor
        text confidence "high|low|unknown"
        integer reviewed
    }
    BUSINESS_CAPTURE {
        text id PK
        text workspace_id FK
        text event_id UK
        integer revision
        text kind "expense|revenue|reimbursement|invoice_draft"
        text branch_id
        text cost_center
        text counterparty
        text local_date
        integer amount_minor
        text account_code
        text payment_account_code
        text state "draft|reviewed|queued|exported|staged|posted|rejected|conflict"
        text rejection_reason
        text desktop_journal_id
        text evidence_id FK
    }
    POS_CASH_COUNT {
        text id PK
        text workspace_id FK
        text branch_id
        text local_date
        integer opening_float_minor
        integer cash_sales_minor
        integer cash_refunds_minor
        integer other_in_minor
        integer other_out_minor
        integer physical_count_minor
        integer variance_minor
        text state
    }
    REPORTING_SNAPSHOT {
        text id PK
        text workspace_id FK
        text entity_id
        text branch_id
        text fiscal_period
        text as_of_utc
        integer ledger_revision
        integer cash_minor
        integer revenue_minor
        integer expense_minor
        integer profit_minor
        integer pending_count_at_export
    }
    IMPORT_RECEIPT {
        text workspace_id PK,FK
        text event_id PK
        integer revision PK
        text package_id
        text payload_hash
        text outcome "accepted|staged|posted|rejected|conflict"
        text desktop_journal_id
        text reason
        text processed_at_utc
    }
```

## Key Integrity Rules
- Every table carries `workspace_id` with foreign key enforcement (`PRAGMA foreign_keys = ON`).
- SQLite `STRICT` tables; triggers forbid `UPDATE` or `DELETE` on `posting` rows belonging to `posted` journals and forbid mutating `posted` journal amounts/dates.
- All monetary columns are `INTEGER` minor units (`i64`).
