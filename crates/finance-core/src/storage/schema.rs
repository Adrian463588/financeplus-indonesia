use crate::crypto::{decrypt_with_key, encrypt_with_key, generate_signing_keypair, sha256_hex};
use crate::domain::{
    AccountKind, AccountSubtype, CoreError, CoreResult, JournalDraft, JournalStatus,
    ReferenceAccount, WorkspaceMode, validate_balanced_lines, validate_date, validate_note,
};
use chrono::Utc;
use rusqlite::{Connection, OptionalExtension, Transaction, TransactionBehavior, params};
use std::time::Duration;
use uuid::Uuid;

const ENC_SIGNING_PREFIX: &str = "enc:";
const SCHEMA_V1: &str = r#"
CREATE TABLE IF NOT EXISTS workspace (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    mode TEXT NOT NULL CHECK(mode IN ('personal','business')),
    currency TEXT NOT NULL,
    timezone TEXT NOT NULL,
    entity_id TEXT,
    created_at_utc TEXT NOT NULL
) STRICT;

CREATE TABLE IF NOT EXISTS settings (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    key TEXT NOT NULL,
    value TEXT NOT NULL,
    PRIMARY KEY (workspace_id, key)
) STRICT;

CREATE TABLE IF NOT EXISTS account (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    code TEXT NOT NULL,
    name TEXT NOT NULL,
    kind TEXT NOT NULL CHECK(kind IN ('asset','liability','equity','revenue','expense')),
    subtype TEXT NOT NULL CHECK(subtype IN ('cash','bank','ewallet','credit_card','receivable','payable','general')),
    active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0,1)),
    UNIQUE(workspace_id, code)
) STRICT;

CREATE TABLE IF NOT EXISTS evidence (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    sha256 TEXT NOT NULL,
    mime TEXT NOT NULL,
    size_bytes INTEGER NOT NULL,
    encrypted_path TEXT NOT NULL,
    ocr_raw_text TEXT NOT NULL,
    vendor TEXT NOT NULL DEFAULT '',
    reference_no TEXT NOT NULL DEFAULT '',
    doc_date TEXT NOT NULL DEFAULT '',
    total_minor INTEGER,
    confidence TEXT NOT NULL CHECK(confidence IN ('high','low','unknown')),
    reviewed INTEGER NOT NULL DEFAULT 0 CHECK(reviewed IN (0,1)),
    UNIQUE(workspace_id, sha256)
) STRICT;

CREATE TABLE IF NOT EXISTS journal (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    local_date TEXT NOT NULL,
    timezone TEXT NOT NULL,
    occurred_at_utc TEXT NOT NULL,
    note TEXT NOT NULL,
    status TEXT NOT NULL CHECK(status IN ('draft','posted','reversed')),
    revision INTEGER NOT NULL DEFAULT 1,
    source_event_id TEXT NOT NULL,
    evidence_id TEXT REFERENCES evidence(id),
    reversal_of TEXT REFERENCES journal(id),
    UNIQUE(workspace_id, source_event_id)
) STRICT;

CREATE TABLE IF NOT EXISTS posting (
    journal_id TEXT NOT NULL REFERENCES journal(id),
    line_no INTEGER NOT NULL,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    account_code TEXT NOT NULL,
    debit_minor INTEGER NOT NULL,
    credit_minor INTEGER NOT NULL,
    CHECK((debit_minor > 0 AND credit_minor = 0) OR (credit_minor > 0 AND debit_minor = 0)),
    PRIMARY KEY (journal_id, line_no)
) STRICT;

CREATE INDEX IF NOT EXISTS idx_journal_ws_date ON journal(workspace_id, local_date);
CREATE INDEX IF NOT EXISTS idx_posting_ws_acc ON posting(workspace_id, account_code);

CREATE TRIGGER IF NOT EXISTS trg_journal_immutable_update
BEFORE UPDATE ON journal
WHEN OLD.status = 'posted' AND (
    NEW.local_date <> OLD.local_date OR
    NEW.note <> OLD.note OR
    NEW.workspace_id <> OLD.workspace_id OR
    NEW.source_event_id <> OLD.source_event_id OR
    NEW.status = 'draft'
)
BEGIN
    SELECT RAISE(ABORT, 'Jurnal terposting bersifat permanen');
END;

CREATE TRIGGER IF NOT EXISTS trg_journal_immutable_delete
BEFORE DELETE ON journal
WHEN OLD.status IN ('posted','reversed')
BEGIN
    SELECT RAISE(ABORT, 'Jurnal terposting tidak dapat dihapus');
END;

CREATE TRIGGER IF NOT EXISTS trg_posting_immutable_update
BEFORE UPDATE ON posting
WHEN (SELECT status FROM journal WHERE id = OLD.journal_id) IN ('posted','reversed')
BEGIN
    SELECT RAISE(ABORT, 'Baris jurnal terposting bersifat permanen');
END;

CREATE TRIGGER IF NOT EXISTS trg_posting_immutable_delete
BEFORE DELETE ON posting
WHEN (SELECT status FROM journal WHERE id = OLD.journal_id) IN ('posted','reversed')
BEGIN
    SELECT RAISE(ABORT, 'Baris jurnal terposting tidak dapat dihapus');
END;

CREATE TABLE IF NOT EXISTS budget (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    category_code TEXT NOT NULL,
    month_ym TEXT NOT NULL,
    limit_minor INTEGER NOT NULL CHECK(limit_minor > 0),
    UNIQUE(workspace_id, category_code, month_ym)
) STRICT;

CREATE TABLE IF NOT EXISTS savings_goal (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    name TEXT NOT NULL,
    target_minor INTEGER NOT NULL CHECK(target_minor > 0),
    current_minor INTEGER NOT NULL DEFAULT 0 CHECK(current_minor >= 0),
    target_date TEXT
) STRICT;

CREATE TABLE IF NOT EXISTS recurring_reminder (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    title TEXT NOT NULL,
    kind TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
    wallet_code TEXT NOT NULL,
    category_code TEXT NOT NULL,
    next_due_date TEXT NOT NULL,
    cadence_days INTEGER NOT NULL CHECK(cadence_days > 0),
    active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0,1))
) STRICT;

CREATE TABLE IF NOT EXISTS business_branch (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    branch_id TEXT NOT NULL,
    name TEXT NOT NULL,
    PRIMARY KEY (workspace_id, branch_id)
) STRICT;

CREATE TABLE IF NOT EXISTS business_capture (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    event_id TEXT NOT NULL,
    revision INTEGER NOT NULL DEFAULT 1,
    kind TEXT NOT NULL CHECK(kind IN ('expense','revenue','reimbursement','invoice_draft')),
    branch_id TEXT NOT NULL,
    cost_center TEXT NOT NULL DEFAULT '',
    counterparty TEXT NOT NULL DEFAULT '',
    local_date TEXT NOT NULL,
    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
    account_code TEXT NOT NULL,
    payment_account_code TEXT NOT NULL,
    note TEXT NOT NULL,
    state TEXT NOT NULL CHECK(state IN ('draft','reviewed','queued','exported','staged','posted','rejected','conflict')),
    rejection_reason TEXT,
    desktop_journal_id TEXT,
    evidence_id TEXT REFERENCES evidence(id),
    UNIQUE(workspace_id, event_id)
) STRICT;

CREATE TABLE IF NOT EXISTS pos_cash_count (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    event_id TEXT NOT NULL,
    branch_id TEXT NOT NULL,
    local_date TEXT NOT NULL,
    opening_float_minor INTEGER NOT NULL,
    cash_sales_minor INTEGER NOT NULL,
    cash_refunds_minor INTEGER NOT NULL,
    other_in_minor INTEGER NOT NULL,
    other_out_minor INTEGER NOT NULL,
    expected_cash_minor INTEGER NOT NULL,
    physical_count_minor INTEGER NOT NULL,
    variance_minor INTEGER NOT NULL,
    note TEXT NOT NULL,
    state TEXT NOT NULL CHECK(state IN ('draft','reviewed','queued','exported','staged','posted','rejected','conflict')),
    UNIQUE(workspace_id, event_id)
) STRICT;

CREATE TABLE IF NOT EXISTS stock_opname (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    event_id TEXT NOT NULL,
    branch_id TEXT NOT NULL,
    warehouse TEXT NOT NULL,
    local_date TEXT NOT NULL,
    sku TEXT NOT NULL,
    item_name TEXT NOT NULL,
    counted_qty_milli INTEGER NOT NULL CHECK(counted_qty_milli >= 0),
    note TEXT NOT NULL,
    state TEXT NOT NULL CHECK(state IN ('draft','reviewed','queued','exported','staged','posted','rejected','conflict')),
    UNIQUE(workspace_id, event_id)
) STRICT;

CREATE TABLE IF NOT EXISTS reporting_snapshot (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    entity_id TEXT NOT NULL,
    entity_name TEXT NOT NULL,
    branch_id TEXT NOT NULL,
    fiscal_period TEXT NOT NULL,
    as_of_utc TEXT NOT NULL,
    ledger_revision INTEGER NOT NULL,
    cash_minor INTEGER NOT NULL,
    revenue_minor INTEGER NOT NULL,
    expense_minor INTEGER NOT NULL,
    profit_minor INTEGER NOT NULL,
    ar_minor INTEGER NOT NULL,
    ap_minor INTEGER NOT NULL
) STRICT;

CREATE TABLE IF NOT EXISTS import_receipt (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    event_id TEXT NOT NULL,
    revision INTEGER NOT NULL,
    package_id TEXT NOT NULL,
    payload_hash TEXT NOT NULL,
    outcome TEXT NOT NULL,
    desktop_journal_id TEXT,
    reason TEXT NOT NULL DEFAULT '',
    processed_at_utc TEXT NOT NULL,
    PRIMARY KEY (workspace_id, event_id, revision)
) STRICT;

CREATE TABLE IF NOT EXISTS trusted_peer_key (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    device_id TEXT NOT NULL,
    pubkey_hex TEXT NOT NULL,
    label TEXT NOT NULL,
    added_at_utc TEXT NOT NULL,
    PRIMARY KEY (workspace_id, device_id)
) STRICT;

CREATE TABLE IF NOT EXISTS device_identity (
    id INTEGER PRIMARY KEY CHECK(id = 1),
    device_id TEXT NOT NULL,
    signing_secret_hex TEXT NOT NULL,
    signing_pubkey_hex TEXT NOT NULL
) STRICT;

CREATE TABLE IF NOT EXISTS audit_event (
    seq INTEGER PRIMARY KEY,
    workspace_id TEXT NOT NULL,
    action TEXT NOT NULL,
    payload TEXT NOT NULL,
    occurred_at TEXT NOT NULL,
    previous_hash TEXT NOT NULL,
    hash TEXT NOT NULL UNIQUE
) STRICT;

PRAGMA user_version = 1;
"#;

const SCHEMA_V2_TABLES: &str = r#"
CREATE TABLE IF NOT EXISTS salary_plan (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    net_income_minor INTEGER NOT NULL CHECK(net_income_minor >= 0),
    side_income_minor INTEGER NOT NULL DEFAULT 0 CHECK(side_income_minor >= 0),
    preset TEXT NOT NULL CHECK(preset IN ('pareto_80_20','classic_50_30_20','wealth_builder_50_20_20_10','starter_70_20_10','custom')),
    payday_day INTEGER NOT NULL DEFAULT 1 CHECK(payday_day BETWEEN 1 AND 31),
    ef_multiplier_months INTEGER NOT NULL DEFAULT 6 CHECK(ef_multiplier_months BETWEEN 3 AND 24),
    auto_cascade_ef INTEGER NOT NULL DEFAULT 0 CHECK(auto_cascade_ef IN (0,1)),
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    UNIQUE(workspace_id)
) STRICT;

CREATE TABLE IF NOT EXISTS allocation_bucket (
    id TEXT PRIMARY KEY,
    plan_id TEXT NOT NULL REFERENCES salary_plan(id) ON DELETE CASCADE,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    bucket_type TEXT NOT NULL CHECK(bucket_type IN ('needs','wants','emergency_fund','investment','giving')),
    label TEXT NOT NULL,
    percent INTEGER NOT NULL CHECK(percent BETWEEN 0 AND 100),
    allocated_minor INTEGER NOT NULL CHECK(allocated_minor >= 0),
    sort_order INTEGER NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE TABLE IF NOT EXISTS category_bucket_map (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    account_code TEXT NOT NULL,
    bucket_type TEXT NOT NULL CHECK(bucket_type IN ('needs','wants','emergency_fund','investment','giving')),
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    PRIMARY KEY (workspace_id, account_code)
) STRICT;

CREATE TABLE IF NOT EXISTS journal_bucket_meta (
    journal_id TEXT PRIMARY KEY REFERENCES journal(id) ON DELETE CASCADE,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    bucket_type TEXT NOT NULL CHECK(bucket_type IN ('needs','wants','emergency_fund','investment','giving')),
    cycle_year_month TEXT NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE TABLE IF NOT EXISTS recurring_bill_payment (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    reminder_id TEXT NOT NULL REFERENCES recurring_reminder(id) ON DELETE CASCADE,
    cycle_label TEXT NOT NULL,
    journal_id TEXT NOT NULL REFERENCES journal(id),
    paid_at_epoch_ms INTEGER NOT NULL,
    PRIMARY KEY (workspace_id, reminder_id, cycle_label)
) STRICT;

CREATE TABLE IF NOT EXISTS personal_sync_record (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    entity_kind TEXT NOT NULL,
    record_id TEXT NOT NULL,
    revision INTEGER NOT NULL DEFAULT 1,
    updated_at_epoch_ms INTEGER NOT NULL,
    payload_hash TEXT NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    PRIMARY KEY (workspace_id, entity_kind, record_id)
) STRICT;

CREATE INDEX IF NOT EXISTS idx_jbm_ws_cycle_bucket ON journal_bucket_meta(workspace_id, cycle_year_month, bucket_type);
CREATE INDEX IF NOT EXISTS idx_alloc_bucket_plan ON allocation_bucket(plan_id, sort_order);

PRAGMA user_version = 2;
"#;

const SCHEMA_V3_TABLES: &str = r#"
CREATE TABLE IF NOT EXISTS receipts (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    evidence_id TEXT REFERENCES evidence(id) ON DELETE SET NULL,
    order_id TEXT NOT NULL DEFAULT '',
    phash_hex TEXT NOT NULL DEFAULT '',
    merchant TEXT NOT NULL,
    merchant_norm TEXT NOT NULL,
    service_type TEXT NOT NULL CHECK(service_type IN ('ride_hailing','public_transit','food_delivery','dining','grocery','utility','other')),
    tx_type TEXT NOT NULL CHECK(tx_type IN ('expense','wallet_topup','refund')),
    source TEXT NOT NULL CHECK(source IN ('manual','ai_on_device','ai_cloud_hybrid','os_share')),
    occurred_date TEXT NOT NULL,
    occurred_time TEXT,
    occurred_epoch_ms INTEGER NOT NULL DEFAULT 0,
    payment_method TEXT NOT NULL DEFAULT '',
    route_summary TEXT NOT NULL DEFAULT '',
    subtotal_minor INTEGER NOT NULL DEFAULT 0,
    tax_minor INTEGER NOT NULL DEFAULT 0,
    service_fee_minor INTEGER NOT NULL DEFAULT 0,
    delivery_fee_minor INTEGER NOT NULL DEFAULT 0,
    platform_fee_minor INTEGER NOT NULL DEFAULT 0,
    tip_minor INTEGER NOT NULL DEFAULT 0,
    discount_minor INTEGER NOT NULL DEFAULT 0,
    rounding_minor INTEGER NOT NULL DEFAULT 0,
    grand_total_minor INTEGER NOT NULL,
    math_status TEXT NOT NULL CHECK(math_status IN ('math_verified','rounding_adjusted','needs_review')),
    math_delta_minor INTEGER NOT NULL DEFAULT 0,
    confidence_bps INTEGER NOT NULL DEFAULT 0,
    raw_text_redacted TEXT NOT NULL DEFAULT '',
    journal_id TEXT REFERENCES journal(id) ON DELETE SET NULL,
    created_at_epoch_ms INTEGER NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE TABLE IF NOT EXISTS receipt_line_items (
    id TEXT PRIMARY KEY,
    receipt_id TEXT NOT NULL REFERENCES receipts(id) ON DELETE CASCADE,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    line_no INTEGER NOT NULL,
    name TEXT NOT NULL,
    qty_milli INTEGER NOT NULL DEFAULT 1000,
    unit_price_minor INTEGER NOT NULL DEFAULT 0,
    discount_minor INTEGER NOT NULL DEFAULT 0,
    line_total_minor INTEGER NOT NULL,
    bucket_type TEXT NOT NULL CHECK(bucket_type IN ('needs','wants','emergency_fund','investment','giving')),
    account_code TEXT NOT NULL,
    child_journal_id TEXT REFERENCES journal(id) ON DELETE SET NULL
) STRICT;

CREATE TABLE IF NOT EXISTS receipt_ingestion_queue (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    evidence_id TEXT REFERENCES evidence(id) ON DELETE SET NULL,
    source TEXT NOT NULL CHECK(source IN ('manual','ai_on_device','ai_cloud_hybrid','os_share')),
    status TEXT NOT NULL CHECK(status IN ('pending','extracting','ready_for_review','confirmed','failed')),
    phash_hex TEXT NOT NULL DEFAULT '',
    extracted_json TEXT NOT NULL DEFAULT '',
    error_message TEXT NOT NULL DEFAULT '',
    created_at_epoch_ms INTEGER NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL
) STRICT;

CREATE TABLE IF NOT EXISTS merchant_correction_rules (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    merchant_pattern TEXT NOT NULL DEFAULT '',
    item_keyword TEXT NOT NULL DEFAULT '',
    target_category_code TEXT NOT NULL,
    target_bucket TEXT NOT NULL CHECK(target_bucket IN ('needs','wants','emergency_fund','investment','giving')),
    hit_count INTEGER NOT NULL DEFAULT 1,
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE TABLE IF NOT EXISTS ai_insight_snapshots (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    cycle_label TEXT NOT NULL,
    kind TEXT NOT NULL CHECK(kind IN ('delivery_fee_leakage','commute_optimization','emergency_fund_drift','allocation_health')),
    severity TEXT NOT NULL CHECK(severity IN ('good','info','warning')),
    title TEXT NOT NULL,
    summary TEXT NOT NULL,
    primary_metric_label TEXT NOT NULL,
    primary_metric_minor INTEGER NOT NULL,
    facts_json TEXT NOT NULL,
    created_at_epoch_ms INTEGER NOT NULL
) STRICT;

CREATE INDEX IF NOT EXISTS idx_receipts_ws_date ON receipts(workspace_id, occurred_date);
CREATE INDEX IF NOT EXISTS idx_receipts_ws_order ON receipts(workspace_id, order_id);
CREATE INDEX IF NOT EXISTS idx_rli_receipt ON receipt_line_items(receipt_id, line_no);
CREATE INDEX IF NOT EXISTS idx_riq_ws_status ON receipt_ingestion_queue(workspace_id, status);
CREATE INDEX IF NOT EXISTS idx_mcr_ws_pattern ON merchant_correction_rules(workspace_id, merchant_pattern);

PRAGMA user_version = 3;
"#;

const SCHEMA_V4_TABLES: &str = r#"
CREATE TABLE IF NOT EXISTS envelope_config (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    category_code TEXT NOT NULL,
    rollover_policy TEXT NOT NULL DEFAULT 'reset' CHECK(rollover_policy IN ('reset','carry_positive','carry_signed','sweep_to_wealth')),
    reserve_locked INTEGER NOT NULL DEFAULT 0 CHECK(reserve_locked IN (0,1)),
    fixed_reserve_minor INTEGER NOT NULL DEFAULT 0 CHECK(fixed_reserve_minor >= 0),
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    PRIMARY KEY (workspace_id, category_code)
) STRICT;

CREATE TABLE IF NOT EXISTS fx_rate_snapshot (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    currency_code TEXT NOT NULL,
    rate_to_idr_micro INTEGER NOT NULL CHECK(rate_to_idr_micro > 0),
    as_of_date TEXT NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    PRIMARY KEY (workspace_id, currency_code)
) STRICT;

CREATE TABLE IF NOT EXISTS nested_category_meta (
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    account_code TEXT NOT NULL,
    parent_code TEXT NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict')),
    PRIMARY KEY (workspace_id, account_code)
) STRICT;

CREATE TABLE IF NOT EXISTS debt_account (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    name TEXT NOT NULL,
    is_receivable INTEGER NOT NULL DEFAULT 0 CHECK(is_receivable IN (0,1)),
    principal_minor INTEGER NOT NULL CHECK(principal_minor >= 0),
    annual_rate_bps INTEGER NOT NULL DEFAULT 0 CHECK(annual_rate_bps >= 0),
    min_payment_minor INTEGER NOT NULL DEFAULT 0 CHECK(min_payment_minor >= 0),
    due_day INTEGER NOT NULL DEFAULT 1 CHECK(due_day BETWEEN 1 AND 31),
    active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0,1)),
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE TABLE IF NOT EXISTS investment_holding (
    id TEXT PRIMARY KEY,
    workspace_id TEXT NOT NULL REFERENCES workspace(id),
    asset_class TEXT NOT NULL,
    label TEXT NOT NULL,
    value_minor INTEGER NOT NULL CHECK(value_minor >= 0),
    target_weight_bps INTEGER NOT NULL DEFAULT 0 CHECK(target_weight_bps BETWEEN 0 AND 10000),
    gold_weight_mg INTEGER NOT NULL DEFAULT 0 CHECK(gold_weight_mg >= 0),
    updated_at_epoch_ms INTEGER NOT NULL,
    sync_state TEXT NOT NULL DEFAULT 'pending' CHECK(sync_state IN ('pending','synced','conflict'))
) STRICT;

CREATE INDEX IF NOT EXISTS idx_debt_ws_active ON debt_account(workspace_id, active);
CREATE INDEX IF NOT EXISTS idx_holding_ws_class ON investment_holding(workspace_id, asset_class);

PRAGMA user_version = 4;
"#;

pub(super) fn init_connection(db: &mut Connection) -> CoreResult<()> {
    db.busy_timeout(Duration::from_secs(5))?;
    db.execute_batch(
        "PRAGMA foreign_keys=ON; PRAGMA trusted_schema=OFF; PRAGMA journal_mode=WAL;",
    )?;
    let tx = db.transaction_with_behavior(TransactionBehavior::Immediate)?;
    let version: u32 = tx.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    if version == 0 {
        tx.execute_batch(SCHEMA_V1)?;
        tx.execute_batch(SCHEMA_V2_TABLES)?;
        tx.execute_batch(SCHEMA_V3_TABLES)?;
        tx.execute_batch(SCHEMA_V4_TABLES)?;
    } else if version == 1 {
        tx.execute_batch(SCHEMA_V2_TABLES)?;
        tx.execute_batch(SCHEMA_V3_TABLES)?;
        tx.execute_batch(SCHEMA_V4_TABLES)?;
    } else if version == 2 {
        tx.execute_batch(SCHEMA_V3_TABLES)?;
        tx.execute_batch(SCHEMA_V4_TABLES)?;
    } else if version == 3 {
        tx.execute_batch(SCHEMA_V4_TABLES)?;
    } else if version != 4 {
        return Err(CoreError::Storage(format!(
            "Versi skema mobile tidak didukung: {version}"
        )));
    }
    tx.commit()?;
    Ok(())
}

pub(super) fn wrap_signing_secret(
    master_key: &[u8; 32],
    device_id: &str,
    secret_hex: &str,
) -> CoreResult<String> {
    let aad = format!("device_identity:{device_id}");
    let blob = encrypt_with_key(master_key, secret_hex.as_bytes(), aad.as_bytes())?;
    Ok(format!("{ENC_SIGNING_PREFIX}{}", hex::encode(blob)))
}

pub(super) fn unwrap_signing_secret(
    master_key: &[u8; 32],
    device_id: &str,
    stored: &str,
) -> CoreResult<String> {
    let cipher_hex = stored.strip_prefix(ENC_SIGNING_PREFIX).ok_or_else(|| {
        CoreError::Crypto("Kunci privat perangkat belum terenkripsi pada penyimpanan".into())
    })?;
    let blob = hex::decode(cipher_hex)
        .map_err(|_| CoreError::Crypto("Format kunci perangkat terenkripsi tidak valid".into()))?;
    let aad = format!("device_identity:{device_id}");
    let plain = decrypt_with_key(master_key, &blob, aad.as_bytes())?;
    String::from_utf8(plain)
        .map_err(|_| CoreError::Crypto("Encoding kunci perangkat tidak valid".into()))
}

pub(super) fn ensure_device_identity(db: &Connection, master_key: &[u8; 32]) -> CoreResult<()> {
    let existing: Option<(String, String)> = db
        .query_row(
            "SELECT device_id, signing_secret_hex FROM device_identity WHERE id=1",
            [],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?;
    match existing {
        None => {
            let device_id = Uuid::new_v4().to_string();
            let (sec, pubk) = generate_signing_keypair();
            let wrapped = wrap_signing_secret(master_key, &device_id, &sec)?;
            db.execute(
                "INSERT INTO device_identity(id,device_id,signing_secret_hex,signing_pubkey_hex) VALUES (1,?1,?2,?3)",
                params![device_id, wrapped, pubk],
            )?;
        }
        Some((device_id, stored_sec)) if !stored_sec.starts_with(ENC_SIGNING_PREFIX) => {
            // Upgrade legacy plaintext key rows atomically on open using device master key
            let wrapped = wrap_signing_secret(master_key, &device_id, &stored_sec)?;
            db.execute(
                "UPDATE device_identity SET signing_secret_hex=?1 WHERE id=1",
                params![wrapped],
            )?;
        }
        Some(_) => {}
    }
    Ok(())
}

pub(super) fn seed_default_accounts(
    tx: &Transaction<'_>,
    workspace_id: &str,
    mode: WorkspaceMode,
) -> CoreResult<()> {
    let defaults: &[(&str, &str, AccountKind, AccountSubtype)] = match mode {
        WorkspaceMode::Personal => &[
            (
                "1110",
                "Dompet Tunai",
                AccountKind::Asset,
                AccountSubtype::Cash,
            ),
            (
                "1100",
                "Rekening Bank",
                AccountKind::Asset,
                AccountSubtype::Bank,
            ),
            (
                "1120",
                "Dompet Digital",
                AccountKind::Asset,
                AccountSubtype::Ewallet,
            ),
            (
                "2110",
                "Kartu Kredit",
                AccountKind::Liability,
                AccountSubtype::CreditCard,
            ),
            (
                "2100",
                "Utang Pribadi",
                AccountKind::Liability,
                AccountSubtype::Payable,
            ),
            (
                "1200",
                "Piutang Pribadi",
                AccountKind::Asset,
                AccountSubtype::Receivable,
            ),
            (
                "3100",
                "Saldo Awal & Ekuitas",
                AccountKind::Equity,
                AccountSubtype::General,
            ),
            (
                "4100",
                "Gaji & Pendapatan",
                AccountKind::Revenue,
                AccountSubtype::General,
            ),
            (
                "4200",
                "Pendapatan Lain",
                AccountKind::Revenue,
                AccountSubtype::General,
            ),
            (
                "6100",
                "Makan & Minum",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6110",
                "Transportasi",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6120",
                "Tagihan & Utilitas",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6130",
                "Belanja & Rumah Tangga",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6140",
                "Gaya Hidup & Hiburan",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6150",
                "Kesehatan & Asuransi",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6160",
                "Donasi & Pengembangan",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "1150",
                "Dana Darurat",
                AccountKind::Asset,
                AccountSubtype::Bank,
            ),
            (
                "1160",
                "Investasi",
                AccountKind::Asset,
                AccountSubtype::General,
            ),
        ],
        WorkspaceMode::Business => &[
            ("1100", "Bank", AccountKind::Asset, AccountSubtype::Bank),
            ("1110", "Kas", AccountKind::Asset, AccountSubtype::Cash),
            (
                "1200",
                "Piutang usaha",
                AccountKind::Asset,
                AccountSubtype::Receivable,
            ),
            (
                "1300",
                "Persediaan",
                AccountKind::Asset,
                AccountSubtype::General,
            ),
            (
                "2100",
                "Utang usaha",
                AccountKind::Liability,
                AccountSubtype::Payable,
            ),
            (
                "3100",
                "Modal",
                AccountKind::Equity,
                AccountSubtype::General,
            ),
            (
                "4100",
                "Pendapatan",
                AccountKind::Revenue,
                AccountSubtype::General,
            ),
            (
                "5100",
                "Harga pokok penjualan",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
            (
                "6100",
                "Beban operasional",
                AccountKind::Expense,
                AccountSubtype::General,
            ),
        ],
    };
    for (code, name, kind, subtype) in defaults {
        tx.execute(
            "INSERT OR IGNORE INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)",
            params![
                Uuid::new_v4().to_string(),
                workspace_id,
                code,
                name,
                kind.as_str(),
                subtype.as_str()
            ],
        )?;
    }
    Ok(())
}

pub(super) fn infer_subtype(code: &str, kind: AccountKind) -> AccountSubtype {
    match (code, kind) {
        ("1110", _) => AccountSubtype::Cash,
        ("1100", _) => AccountSubtype::Bank,
        ("1200", _) => AccountSubtype::Receivable,
        ("2100", _) => AccountSubtype::Payable,
        _ => AccountSubtype::General,
    }
}

pub(crate) fn insert_journal(
    tx: &Transaction<'_>,
    workspace_id: &str,
    draft: &JournalDraft,
    status: JournalStatus,
    reversal_of: Option<&str>,
) -> CoreResult<String> {
    validate_date(&draft.local_date)?;
    let note = validate_note(&draft.note)?;
    let total = validate_balanced_lines(&draft.lines)?;
    if draft.source_event_id.trim().is_empty() || draft.source_event_id.len() > 160 {
        return Err(CoreError::Validation("source_event_id tidak valid".into()));
    }

    if let Some(existing_id) = tx
        .query_row(
            "SELECT id FROM journal WHERE workspace_id=?1 AND source_event_id=?2",
            params![workspace_id, draft.source_event_id],
            |r| r.get::<_, String>(0),
        )
        .optional()?
    {
        return Ok(existing_id);
    }

    if let Some(locked) = tx
        .query_row(
            "SELECT value FROM settings WHERE workspace_id=?1 AND key='closed_through'",
            [workspace_id],
            |r| r.get::<_, String>(0),
        )
        .optional()?
        && draft.local_date.as_str() <= locked.as_str()
    {
        return Err(CoreError::PeriodLocked(format!(
            "Tanggal {} berada pada periode terkunci (<= {locked})",
            draft.local_date
        )));
    }

    for line in &draft.lines {
        let active: bool = tx
            .query_row(
                "SELECT active FROM account WHERE workspace_id=?1 AND code=?2",
                params![workspace_id, line.account_code],
                |r| r.get(0),
            )
            .optional()?
            .unwrap_or(false);
        if !active {
            return Err(CoreError::Validation(format!(
                "Akun {} tidak ditemukan atau tidak aktif di workspace {workspace_id}",
                line.account_code
            )));
        }
    }

    let id = Uuid::new_v4().to_string();
    let now = Utc::now().to_rfc3339();
    tx.execute(
        "INSERT INTO journal(id,workspace_id,local_date,timezone,occurred_at_utc,note,status,revision,source_event_id,evidence_id,reversal_of)
         VALUES (?1,?2,?3,?4,?5,?6,?7,1,?8,?9,?10)",
        params![
            id,
            workspace_id,
            draft.local_date,
            draft.timezone,
            now,
            note,
            status.as_str(),
            draft.source_event_id,
            draft.evidence_id,
            reversal_of
        ],
    )?;

    for (idx, line) in draft.lines.iter().enumerate() {
        tx.execute(
            "INSERT INTO posting(journal_id,line_no,workspace_id,account_code,debit_minor,credit_minor)
             VALUES (?1,?2,?3,?4,?5,?6)",
            params![
                id,
                i64::try_from(idx).map_err(|_| CoreError::Validation("Terlalu banyak baris".into()))?,
                workspace_id,
                line.account_code,
                line.debit_minor,
                line.credit_minor
            ],
        )?;
    }

    record_audit(
        tx,
        workspace_id,
        if reversal_of.is_some() {
            "jurnal.balik"
        } else {
            "jurnal.posting"
        },
        &format!("{id} | {} | {total}", draft.local_date),
    )?;
    Ok(id)
}

pub(super) fn record_audit(
    tx: &Transaction<'_>,
    workspace_id: &str,
    action: &str,
    payload: &str,
) -> CoreResult<()> {
    let (last, prev): (i64, String) = tx
        .query_row(
            "SELECT seq,hash FROM audit_event ORDER BY seq DESC LIMIT 1",
            [],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?
        .unwrap_or((0, String::new()));
    let seq = last + 1;
    let at = Utc::now().to_rfc3339();
    let hash =
        sha256_hex(format!("{seq}|{workspace_id}|{action}|{payload}|{at}|{prev}").as_bytes());
    tx.execute(
        "INSERT INTO audit_event(seq,workspace_id,action,payload,occurred_at,previous_hash,hash)
         VALUES (?1,?2,?3,?4,?5,?6,?7)",
        params![seq, workspace_id, action, payload, at, prev, hash],
    )?;
    Ok(())
}

pub fn default_reference_accounts() -> Vec<ReferenceAccount> {
    vec![
        ReferenceAccount {
            code: "1100".into(),
            name: "Bank".into(),
            kind: AccountKind::Asset,
        },
        ReferenceAccount {
            code: "1110".into(),
            name: "Kas".into(),
            kind: AccountKind::Asset,
        },
        ReferenceAccount {
            code: "1200".into(),
            name: "Piutang usaha".into(),
            kind: AccountKind::Asset,
        },
        ReferenceAccount {
            code: "1300".into(),
            name: "Persediaan".into(),
            kind: AccountKind::Asset,
        },
        ReferenceAccount {
            code: "2100".into(),
            name: "Utang usaha".into(),
            kind: AccountKind::Liability,
        },
        ReferenceAccount {
            code: "3100".into(),
            name: "Modal".into(),
            kind: AccountKind::Equity,
        },
        ReferenceAccount {
            code: "4100".into(),
            name: "Pendapatan".into(),
            kind: AccountKind::Revenue,
        },
        ReferenceAccount {
            code: "5100".into(),
            name: "Harga pokok penjualan".into(),
            kind: AccountKind::Expense,
        },
        ReferenceAccount {
            code: "6100".into(),
            name: "Beban operasional".into(),
            kind: AccountKind::Expense,
        },
    ]
}
