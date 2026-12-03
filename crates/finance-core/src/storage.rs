use crate::crypto::{
    decrypt_passphrase_envelope, decrypt_with_key, encrypt_passphrase_envelope, encrypt_with_key,
    generate_signing_keypair, sha256_hex,
};
use crate::domain::{
    Account, AccountKind, AccountSubtype, BranchInfo, BudgetItem, BusinessCapture, CaptureKind,
    CaptureState, CompanyReference, CoreError, CoreResult, EvidenceRecord, FieldConfidence,
    JournalDraft, JournalEntry, JournalStatus, PosCashCount, PostingLine, QuickEntryRequest,
    RecurringReminder, ReferenceAccount, ReportingSnapshot, SavingsGoal, StockOpnameItem,
    Workspace, WorkspaceMode, build_quick_entry_lines, compute_pos_cash, validate_balanced_lines,
    validate_date, validate_note,
};
use crate::ocr::parse_ocr_text;
use crate::reporting::{CategoryBreakdown, FinancialReport, ReportPeriod};
use chrono::Utc;
use rusqlite::{Connection, OptionalExtension, Transaction, TransactionBehavior, params};
use std::collections::BTreeMap;
use std::path::{Path, PathBuf};
use std::time::Duration;
use uuid::Uuid;

const BACKUP_MAGIC: &[u8; 6] = b"FPBAK1";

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

pub struct MobileStore {
    pub(crate) data_dir: PathBuf,
    pub(crate) db: Connection,
    pub(crate) master_key: [u8; 32],
}

impl MobileStore {
    pub fn open(data_dir: &Path, workspace_id: &str, master_key: [u8; 32]) -> CoreResult<Self> {
        if workspace_id.trim().is_empty()
            || workspace_id.contains(['/', '\\', '.', ':'])
            || workspace_id.len() > 64
        {
            return Err(CoreError::Validation("ID workspace tidak valid".into()));
        }
        let ws_dir = data_dir.join("workspaces").join(workspace_id);
        std::fs::create_dir_all(ws_dir.join("evidence"))?;
        let db_path = ws_dir.join("ledger.sqlite");
        let mut db = Connection::open(&db_path)?;
        init_connection(&mut db)?;
        ensure_device_identity(&db)?;
        Ok(Self {
            data_dir: ws_dir,
            db,
            master_key,
        })
    }

    pub fn data_dir(&self) -> &Path {
        &self.data_dir
    }

    pub fn device_identity(&self) -> CoreResult<(String, String, String)> {
        self.db
            .query_row(
                "SELECT device_id, signing_secret_hex, signing_pubkey_hex FROM device_identity WHERE id=1",
                [],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .map_err(Into::into)
    }

    pub fn create_workspace(
        &mut self,
        workspace_id: &str,
        name: &str,
        mode: WorkspaceMode,
        currency: &str,
        timezone: &str,
        entity_id: Option<&str>,
    ) -> CoreResult<Workspace> {
        let name = name.trim();
        if name.is_empty() || name.chars().count() > 100 || name.chars().any(char::is_control) {
            return Err(CoreError::Validation(
                "Nama workspace harus 1–100 karakter".into(),
            ));
        }
        let now = Utc::now().to_rfc3339();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let exists: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM workspace WHERE id=?1)",
            [workspace_id],
            |r| r.get(0),
        )?;
        if !exists {
            tx.execute(
                "INSERT INTO workspace(id,name,mode,currency,timezone,entity_id,created_at_utc) VALUES (?1,?2,?3,?4,?5,?6,?7)",
                params![workspace_id, name, mode.as_str(), currency, timezone, entity_id, now],
            )?;
            seed_default_accounts(&tx, workspace_id, mode)?;
            if mode == WorkspaceMode::Business {
                tx.execute(
                    "INSERT OR IGNORE INTO business_branch(workspace_id,branch_id,name) VALUES (?1,'PUSAT','Kantor Pusat')",
                    [workspace_id],
                )?;
            }
            record_audit(&tx, workspace_id, "workspace.create", name)?;
        }
        tx.commit()?;
        self.get_workspace(workspace_id)
    }

    pub fn get_workspace(&self, workspace_id: &str) -> CoreResult<Workspace> {
        self.db
            .query_row(
                "SELECT id,name,mode,currency,timezone,entity_id,created_at_utc FROM workspace WHERE id=?1",
                [workspace_id],
                |r| {
                    Ok(Workspace {
                        id: r.get(0)?,
                        name: r.get(1)?,
                        mode: WorkspaceMode::parse(&r.get::<_, String>(2)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        currency: r.get(3)?,
                        timezone: r.get(4)?,
                        entity_id: r.get(5)?,
                        created_at_utc: r.get(6)?,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound(format!("Workspace {workspace_id} tidak ditemukan")))
    }

    #[allow(clippy::too_many_arguments)]
    pub fn create_account(
        &mut self,
        workspace_id: &str,
        code: &str,
        name: &str,
        kind: AccountKind,
        subtype: AccountSubtype,
        opening_balance_minor: i64,
        opening_date: &str,
    ) -> CoreResult<Account> {
        let code = code.trim();
        let name = name.trim();
        if code.is_empty() || code.len() > 24 || name.is_empty() || name.chars().count() > 80 {
            return Err(CoreError::Validation(
                "Kode atau nama akun tidak valid".into(),
            ));
        }
        if opening_balance_minor < 0 {
            return Err(CoreError::Validation(
                "Saldo awal dompet tidak boleh negatif".into(),
            ));
        }
        validate_date(opening_date)?;
        let ws = self.get_workspace(workspace_id)?;
        let id = Uuid::new_v4().to_string();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)",
            params![id, workspace_id, code, name, kind.as_str(), subtype.as_str()],
        )?;
        if opening_balance_minor > 0 {
            let lines = match kind {
                AccountKind::Asset => vec![
                    PostingLine::debit(code, opening_balance_minor),
                    PostingLine::credit("3100", opening_balance_minor),
                ],
                AccountKind::Liability => vec![
                    PostingLine::debit("3100", opening_balance_minor),
                    PostingLine::credit(code, opening_balance_minor),
                ],
                _ => {
                    return Err(CoreError::Validation(
                        "Saldo awal hanya untuk akun aset atau liabilitas".into(),
                    ));
                }
            };
            let draft = JournalDraft {
                local_date: opening_date.into(),
                timezone: ws.timezone,
                note: format!("Saldo awal {name}"),
                lines,
                evidence_id: None,
                source_event_id: format!("opening/{workspace_id}/{code}"),
            };
            insert_journal(&tx, workspace_id, &draft, JournalStatus::Posted, None)?;
        }
        record_audit(
            &tx,
            workspace_id,
            "account.create",
            &format!("{code} {name}"),
        )?;
        tx.commit()?;
        self.list_accounts(workspace_id)?
            .into_iter()
            .find(|a| a.code == code)
            .ok_or_else(|| CoreError::Storage("Akun gagal dimuat setelah dibuat".into()))
    }

    pub fn list_accounts(&self, workspace_id: &str) -> CoreResult<Vec<Account>> {
        let mut stmt = self.db.prepare(
            "SELECT a.id, a.workspace_id, a.code, a.name, a.kind, a.subtype, a.active,
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') THEN p.debit_minor - p.credit_minor ELSE 0 END), 0)
             FROM account a
             LEFT JOIN posting p ON p.workspace_id = a.workspace_id AND p.account_code = a.code
             LEFT JOIN journal j ON j.id = p.journal_id
             WHERE a.workspace_id = ?1 AND a.active = 1
             GROUP BY a.id
             ORDER BY a.code",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            let kind = AccountKind::parse(&r.get::<_, String>(4)?)
                .map_err(|_| rusqlite::Error::InvalidQuery)?;
            let raw_net: i64 = r.get(7)?;
            let balance_minor = match kind {
                AccountKind::Asset | AccountKind::Expense => raw_net,
                AccountKind::Liability | AccountKind::Equity | AccountKind::Revenue => -raw_net,
            };
            Ok(Account {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                code: r.get(2)?,
                name: r.get(3)?,
                kind,
                subtype: AccountSubtype::parse(&r.get::<_, String>(5)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                active: r.get::<_, i64>(6)? == 1,
                balance_minor,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn post_quick_entry(
        &mut self,
        workspace_id: &str,
        req: &QuickEntryRequest,
    ) -> CoreResult<JournalEntry> {
        let ws = self.get_workspace(workspace_id)?;
        let lines = build_quick_entry_lines(req)?;
        let draft = JournalDraft {
            local_date: req.local_date.clone(),
            timezone: ws.timezone,
            note: req.note.clone(),
            lines,
            evidence_id: req.evidence_id.clone(),
            source_event_id: req.source_event_id.clone(),
        };
        self.post_journal(workspace_id, &draft)
    }

    pub fn post_journal(
        &mut self,
        workspace_id: &str,
        draft: &JournalDraft,
    ) -> CoreResult<JournalEntry> {
        self.get_workspace(workspace_id)?;
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let id = insert_journal(&tx, workspace_id, draft, JournalStatus::Posted, None)?;
        tx.commit()?;
        self.get_journal(workspace_id, &id)
    }

    pub fn reverse_journal(
        &mut self,
        workspace_id: &str,
        journal_id: &str,
        reversal_date: &str,
        reason: &str,
    ) -> CoreResult<JournalEntry> {
        validate_date(reversal_date)?;
        let reason = validate_note(reason)?;
        let original = self.get_journal(workspace_id, journal_id)?;
        if original.reversal_of.is_some() {
            return Err(CoreError::Validation(
                "Jurnal pembalik tidak dapat dibalik ulang".into(),
            ));
        }
        if validate_date(reversal_date)? < validate_date(&original.local_date)? {
            return Err(CoreError::Validation(
                "Tanggal pembalik mendahului tanggal jurnal asal".into(),
            ));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let already_reversed: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM journal WHERE workspace_id=?1 AND reversal_of=?2)",
            params![workspace_id, journal_id],
            |r| r.get(0),
        )?;
        if already_reversed {
            return Err(CoreError::Conflict("Jurnal sudah pernah dibalik".into()));
        }
        let rev_lines: Vec<PostingLine> = original
            .lines
            .iter()
            .map(|l| PostingLine {
                account_code: l.account_code.clone(),
                debit_minor: l.credit_minor,
                credit_minor: l.debit_minor,
            })
            .collect();
        let draft = JournalDraft {
            local_date: reversal_date.into(),
            timezone: original.timezone,
            note: format!("Balik: {reason}"),
            lines: rev_lines,
            evidence_id: None,
            source_event_id: format!("reversal/{journal_id}"),
        };
        let rev_id = insert_journal(
            &tx,
            workspace_id,
            &draft,
            JournalStatus::Posted,
            Some(journal_id),
        )?;
        tx.commit()?;
        self.get_journal(workspace_id, &rev_id)
    }

    pub fn get_journal(&self, workspace_id: &str, journal_id: &str) -> CoreResult<JournalEntry> {
        let mut entry = self
            .db
            .query_row(
                "SELECT id,workspace_id,local_date,timezone,occurred_at_utc,note,status,revision,source_event_id,evidence_id,reversal_of
                 FROM journal WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, journal_id],
                |r| {
                    Ok(JournalEntry {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        local_date: r.get(2)?,
                        timezone: r.get(3)?,
                        occurred_at_utc: r.get(4)?,
                        note: r.get(5)?,
                        status: JournalStatus::parse(&r.get::<_, String>(6)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        revision: r.get(7)?,
                        source_event_id: r.get(8)?,
                        evidence_id: r.get(9)?,
                        reversal_of: r.get(10)?,
                        lines: Vec::new(),
                        total_minor: 0,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Jurnal tidak ditemukan".into()))?;
        let mut stmt = self.db.prepare(
            "SELECT account_code,debit_minor,credit_minor FROM posting WHERE journal_id=?1 ORDER BY line_no",
        )?;
        let lines = stmt
            .query_map([journal_id], |r| {
                Ok(PostingLine {
                    account_code: r.get(0)?,
                    debit_minor: r.get(1)?,
                    credit_minor: r.get(2)?,
                })
            })?
            .collect::<rusqlite::Result<Vec<_>>>()?;
        entry.total_minor = lines.iter().map(|l| l.debit_minor).sum();
        entry.lines = lines;
        Ok(entry)
    }

    pub fn list_journals(
        &self,
        workspace_id: &str,
        search_query: Option<&str>,
    ) -> CoreResult<Vec<JournalEntry>> {
        let query_like = search_query
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(|s| format!("%{}%", s.to_lowercase()));
        let mut stmt = if query_like.is_some() {
            self.db.prepare(
                "SELECT j.id,j.workspace_id,j.local_date,j.timezone,j.occurred_at_utc,j.note,j.status,j.revision,
                        j.source_event_id,j.evidence_id,j.reversal_of,p.account_code,p.debit_minor,p.credit_minor
                 FROM journal j
                 JOIN posting p ON p.journal_id = j.id
                 WHERE j.workspace_id = ?1 AND (lower(j.note) LIKE ?2 OR j.local_date LIKE ?2)
                 ORDER BY j.local_date DESC, j.occurred_at_utc DESC, p.line_no ASC",
            )?
        } else {
            self.db.prepare(
                "SELECT j.id,j.workspace_id,j.local_date,j.timezone,j.occurred_at_utc,j.note,j.status,j.revision,
                        j.source_event_id,j.evidence_id,j.reversal_of,p.account_code,p.debit_minor,p.credit_minor
                 FROM journal j
                 JOIN posting p ON p.journal_id = j.id
                 WHERE j.workspace_id = ?1
                 ORDER BY j.local_date DESC, j.occurred_at_utc DESC, p.line_no ASC",
            )?
        };
        let mut rows = if let Some(ref pat) = query_like {
            stmt.query(params![workspace_id, pat])?
        } else {
            stmt.query(params![workspace_id])?
        };
        let mut out: Vec<JournalEntry> = Vec::new();
        while let Some(r) = rows.next()? {
            let jid: String = r.get(0)?;
            if out.last().is_none_or(|e| e.id != jid) {
                out.push(JournalEntry {
                    id: jid,
                    workspace_id: r.get(1)?,
                    local_date: r.get(2)?,
                    timezone: r.get(3)?,
                    occurred_at_utc: r.get(4)?,
                    note: r.get(5)?,
                    status: JournalStatus::parse(&r.get::<_, String>(6)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    revision: r.get(7)?,
                    source_event_id: r.get(8)?,
                    evidence_id: r.get(9)?,
                    reversal_of: r.get(10)?,
                    lines: Vec::new(),
                    total_minor: 0,
                });
            }
            let line = PostingLine {
                account_code: r.get(11)?,
                debit_minor: r.get(12)?,
                credit_minor: r.get(13)?,
            };
            if let Some(last) = out.last_mut() {
                last.total_minor = last.total_minor.saturating_add(line.debit_minor);
                last.lines.push(line);
            }
        }
        Ok(out)
    }

    pub fn store_evidence_encrypted(
        &mut self,
        workspace_id: &str,
        mime: &str,
        raw_bytes: &[u8],
        ocr_raw_text: &str,
    ) -> CoreResult<EvidenceRecord> {
        self.get_workspace(workspace_id)?;
        if raw_bytes.is_empty() || raw_bytes.len() > 20 * 1024 * 1024 {
            return Err(CoreError::Validation(
                "Ukuran bukti harus antara 1 byte dan 20 MB".into(),
            ));
        }
        let sha = sha256_hex(raw_bytes);
        if let Some(existing) = self
            .db
            .query_row(
                "SELECT id FROM evidence WHERE workspace_id=?1 AND sha256=?2",
                params![workspace_id, sha],
                |r| r.get::<_, String>(0),
            )
            .optional()?
        {
            return self.get_evidence(workspace_id, &existing);
        }

        let suggestion = parse_ocr_text(ocr_raw_text);
        let overall_conf = if suggestion.total_confidence == FieldConfidence::High
            && suggestion.date_confidence == FieldConfidence::High
        {
            FieldConfidence::High
        } else if suggestion.total_minor.is_some() || !suggestion.vendor.is_empty() {
            FieldConfidence::Low
        } else {
            FieldConfidence::Unknown
        };

        let enc_rel = format!("evidence/{sha}.enc");
        let enc_abs = self.data_dir.join(&enc_rel);
        let aad = format!("{workspace_id}:{sha}");
        let ciphertext = encrypt_with_key(&self.master_key, raw_bytes, aad.as_bytes())?;
        std::fs::write(&enc_abs, ciphertext)?;

        let id = Uuid::new_v4().to_string();
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "INSERT INTO evidence(id,workspace_id,sha256,mime,size_bytes,encrypted_path,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,0)",
            params![
                id,
                workspace_id,
                sha,
                mime,
                i64::try_from(raw_bytes.len()).map_err(|_| CoreError::Validation("Ukuran file terlalu besar".into()))?,
                enc_rel,
                ocr_raw_text,
                suggestion.vendor,
                suggestion.reference_no,
                suggestion.doc_date,
                suggestion.total_minor,
                overall_conf.as_str(),
            ],
        )?;
        record_audit(&tx, workspace_id, "evidence.store", &sha)?;
        tx.commit()?;
        self.get_evidence(workspace_id, &id)
    }

    pub fn review_evidence(
        &mut self,
        workspace_id: &str,
        evidence_id: &str,
        vendor: &str,
        reference_no: &str,
        doc_date: &str,
        total_minor: i64,
    ) -> CoreResult<EvidenceRecord> {
        let vendor = vendor.trim();
        let reference_no = reference_no.trim();
        if vendor.is_empty() || vendor.chars().count() > 120 || reference_no.chars().count() > 64 {
            return Err(CoreError::Validation(
                "Nama pemasok wajib diisi (maks 120 karakter)".into(),
            ));
        }
        validate_date(doc_date)?;
        if total_minor <= 0 {
            return Err(CoreError::Validation(
                "Total bukti harus lebih dari nol".into(),
            ));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let updated = tx.execute(
            "UPDATE evidence SET vendor=?3, reference_no=?4, doc_date=?5, total_minor=?6, reviewed=1
             WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, evidence_id, vendor, reference_no, doc_date, total_minor],
        )?;
        if updated == 0 {
            return Err(CoreError::NotFound("Bukti tidak ditemukan".into()));
        }
        record_audit(&tx, workspace_id, "evidence.review", evidence_id)?;
        tx.commit()?;
        self.get_evidence(workspace_id, evidence_id)
    }

    pub fn read_evidence_decrypted(
        &self,
        workspace_id: &str,
        evidence_id: &str,
    ) -> CoreResult<(EvidenceRecord, Vec<u8>)> {
        let (rec, rel, sha): (EvidenceRecord, String, String) = self
            .db
            .query_row(
                "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed,encrypted_path
                 FROM evidence WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, evidence_id],
                |r| {
                    let sha: String = r.get(2)?;
                    Ok((
                        EvidenceRecord {
                            id: r.get(0)?,
                            workspace_id: r.get(1)?,
                            sha256: sha.clone(),
                            mime: r.get(3)?,
                            size_bytes: r.get(4)?,
                            ocr_raw_text: r.get(5)?,
                            vendor: r.get(6)?,
                            reference_no: r.get(7)?,
                            doc_date: r.get(8)?,
                            total_minor: r.get(9)?,
                            confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                                .map_err(|_| rusqlite::Error::InvalidQuery)?,
                            reviewed: r.get::<_, i64>(11)? == 1,
                        },
                        r.get(12)?,
                        sha,
                    ))
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Bukti tidak ditemukan".into()))?;
        let blob = std::fs::read(self.data_dir.join(rel))?;
        let aad = format!("{workspace_id}:{sha}");
        let plain = decrypt_with_key(&self.master_key, &blob, aad.as_bytes())?;
        if sha256_hex(&plain) != sha {
            return Err(CoreError::Crypto(
                "Hash bukti tidak cocok setelah dekripsi".into(),
            ));
        }
        Ok((rec, plain))
    }

    pub fn get_evidence(
        &self,
        workspace_id: &str,
        evidence_id: &str,
    ) -> CoreResult<EvidenceRecord> {
        self.db
            .query_row(
                "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed
                 FROM evidence WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, evidence_id],
                |r| {
                    Ok(EvidenceRecord {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        sha256: r.get(2)?,
                        mime: r.get(3)?,
                        size_bytes: r.get(4)?,
                        ocr_raw_text: r.get(5)?,
                        vendor: r.get(6)?,
                        reference_no: r.get(7)?,
                        doc_date: r.get(8)?,
                        total_minor: r.get(9)?,
                        confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        reviewed: r.get::<_, i64>(11)? == 1,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Bukti tidak ditemukan".into()))
    }

    pub fn list_evidence(&self, workspace_id: &str) -> CoreResult<Vec<EvidenceRecord>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,sha256,mime,size_bytes,ocr_raw_text,vendor,reference_no,doc_date,total_minor,confidence,reviewed
             FROM evidence WHERE workspace_id=?1 ORDER BY rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(EvidenceRecord {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                sha256: r.get(2)?,
                mime: r.get(3)?,
                size_bytes: r.get(4)?,
                ocr_raw_text: r.get(5)?,
                vendor: r.get(6)?,
                reference_no: r.get(7)?,
                doc_date: r.get(8)?,
                total_minor: r.get(9)?,
                confidence: FieldConfidence::parse(&r.get::<_, String>(10)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                reviewed: r.get::<_, i64>(11)? == 1,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn upsert_budget(
        &mut self,
        workspace_id: &str,
        category_code: &str,
        month_ym: &str,
        limit_minor: i64,
    ) -> CoreResult<()> {
        if limit_minor <= 0 {
            return Err(CoreError::Validation(
                "Batas anggaran harus lebih dari nol".into(),
            ));
        }
        validate_date(&format!("{month_ym}-01"))?;
        let id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO budget(id,workspace_id,category_code,month_ym,limit_minor) VALUES (?1,?2,?3,?4,?5)
             ON CONFLICT(workspace_id,category_code,month_ym) DO UPDATE SET limit_minor=excluded.limit_minor",
            params![id, workspace_id, category_code, month_ym, limit_minor],
        )?;
        Ok(())
    }

    pub fn list_budgets(&self, workspace_id: &str, month_ym: &str) -> CoreResult<Vec<BudgetItem>> {
        let mut stmt = self.db.prepare(
            "SELECT b.id, b.workspace_id, b.category_code, COALESCE(a.name, b.category_code), b.month_ym, b.limit_minor,
                    COALESCE((
                        SELECT SUM(p.debit_minor - p.credit_minor)
                        FROM posting p
                        JOIN journal j ON j.id = p.journal_id
                        WHERE p.workspace_id = b.workspace_id
                          AND p.account_code = b.category_code
                          AND j.status IN ('posted','reversed')
                          AND substr(j.local_date, 1, 7) = b.month_ym
                    ), 0)
             FROM budget b
             LEFT JOIN account a ON a.workspace_id = b.workspace_id AND a.code = b.category_code
             WHERE b.workspace_id = ?1 AND b.month_ym = ?2
             ORDER BY b.category_code",
        )?;
        let rows = stmt.query_map(params![workspace_id, month_ym], |r| {
            Ok(BudgetItem {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                category_code: r.get(2)?,
                category_name: r.get(3)?,
                month_ym: r.get(4)?,
                limit_minor: r.get(5)?,
                spent_minor: r.get(6)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn upsert_savings_goal(
        &mut self,
        workspace_id: &str,
        id: Option<&str>,
        name: &str,
        target_minor: i64,
        current_minor: i64,
        target_date: Option<&str>,
    ) -> CoreResult<SavingsGoal> {
        let name = validate_note(name)?;
        if target_minor <= 0 || current_minor < 0 {
            return Err(CoreError::Validation(
                "Target tabungan harus positif".into(),
            ));
        }
        if let Some(d) = target_date {
            validate_date(d)?;
        }
        let goal_id = id
            .filter(|s| !s.is_empty())
            .map(str::to_owned)
            .unwrap_or_else(|| Uuid::new_v4().to_string());
        self.db.execute(
            "INSERT INTO savings_goal(id,workspace_id,name,target_minor,current_minor,target_date) VALUES (?1,?2,?3,?4,?5,?6)
             ON CONFLICT(id) DO UPDATE SET name=excluded.name,target_minor=excluded.target_minor,current_minor=excluded.current_minor,target_date=excluded.target_date",
            params![goal_id, workspace_id, name, target_minor, current_minor, target_date],
        )?;
        Ok(SavingsGoal {
            id: goal_id,
            workspace_id: workspace_id.into(),
            name,
            target_minor,
            current_minor,
            target_date: target_date.map(str::to_owned),
        })
    }

    pub fn list_savings_goals(&self, workspace_id: &str) -> CoreResult<Vec<SavingsGoal>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,name,target_minor,current_minor,target_date FROM savings_goal WHERE workspace_id=?1 ORDER BY name",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(SavingsGoal {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                name: r.get(2)?,
                target_minor: r.get(3)?,
                current_minor: r.get(4)?,
                target_date: r.get(5)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn create_recurring_reminder(
        &mut self,
        workspace_id: &str,
        reminder: &RecurringReminder,
    ) -> CoreResult<RecurringReminder> {
        validate_note(&reminder.title)?;
        validate_date(&reminder.next_due_date)?;
        if reminder.amount_minor <= 0 || reminder.cadence_days <= 0 {
            return Err(CoreError::Validation(
                "Nominal dan interval pengingat harus positif".into(),
            ));
        }
        let id = if reminder.id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            reminder.id.clone()
        };
        let kind_str = serde_json::to_string(&reminder.kind)?;
        self.db.execute(
            "INSERT INTO recurring_reminder(id,workspace_id,title,kind,amount_minor,wallet_code,category_code,next_due_date,cadence_days,active)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10)",
            params![
                id,
                workspace_id,
                reminder.title,
                kind_str,
                reminder.amount_minor,
                reminder.wallet_code,
                reminder.category_code,
                reminder.next_due_date,
                reminder.cadence_days,
                i64::from(reminder.active),
            ],
        )?;
        let mut saved = reminder.clone();
        saved.id = id;
        saved.workspace_id = workspace_id.into();
        Ok(saved)
    }

    pub fn list_recurring_reminders(
        &self,
        workspace_id: &str,
    ) -> CoreResult<Vec<RecurringReminder>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,title,kind,amount_minor,wallet_code,category_code,next_due_date,cadence_days,active
             FROM recurring_reminder WHERE workspace_id=?1 ORDER BY next_due_date",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            let kind_json: String = r.get(3)?;
            let kind =
                serde_json::from_str(&kind_json).map_err(|_| rusqlite::Error::InvalidQuery)?;
            Ok(RecurringReminder {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                title: r.get(2)?,
                kind,
                amount_minor: r.get(4)?,
                wallet_code: r.get(5)?,
                category_code: r.get(6)?,
                next_due_date: r.get(7)?,
                cadence_days: r.get(8)?,
                active: r.get::<_, i64>(9)? == 1,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn report(&self, workspace_id: &str, period: &ReportPeriod) -> CoreResult<FinancialReport> {
        let ws = self.get_workspace(workspace_id)?;
        let mut stmt = self.db.prepare(
            "SELECT a.code, a.name, a.kind, a.subtype,
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date >= ?2 AND j.local_date <= ?3 THEN p.debit_minor ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date >= ?2 AND j.local_date <= ?3 THEN p.credit_minor ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN j.status IN ('posted','reversed') AND j.local_date <= ?3 THEN p.debit_minor - p.credit_minor ELSE 0 END), 0)
             FROM account a
             LEFT JOIN posting p ON p.workspace_id = a.workspace_id AND p.account_code = a.code
             LEFT JOIN journal j ON j.id = p.journal_id
             WHERE a.workspace_id = ?1 AND a.active = 1
             GROUP BY a.id
             ORDER BY a.code",
        )?;
        let mut rows_iter =
            stmt.query(params![workspace_id, period.start_date, period.end_date])?;
        let mut rows = Vec::new();
        let mut income_minor: i64 = 0;
        let mut expense_minor: i64 = 0;
        let mut ending_cash_minor: i64 = 0;
        let mut total_assets_minor: i64 = 0;
        let mut total_liabilities_minor: i64 = 0;

        while let Some(r) = rows_iter.next()? {
            let code: String = r.get(0)?;
            let name: String = r.get(1)?;
            let kind = AccountKind::parse(&r.get::<_, String>(2)?)?;
            let subtype = AccountSubtype::parse(&r.get::<_, String>(3)?)?;
            let p_debit: i64 = r.get(4)?;
            let p_credit: i64 = r.get(5)?;
            let raw_ending: i64 = r.get(6)?;

            let (net_flow_minor, ending_balance_minor) = match kind {
                AccountKind::Asset | AccountKind::Expense => (p_debit - p_credit, raw_ending),
                AccountKind::Liability | AccountKind::Equity | AccountKind::Revenue => {
                    (p_credit - p_debit, -raw_ending)
                }
            };

            match kind {
                AccountKind::Revenue => income_minor = income_minor.saturating_add(net_flow_minor),
                AccountKind::Expense => {
                    expense_minor = expense_minor.saturating_add(net_flow_minor)
                }
                AccountKind::Asset => {
                    total_assets_minor = total_assets_minor.saturating_add(ending_balance_minor);
                    if matches!(
                        subtype,
                        AccountSubtype::Cash | AccountSubtype::Bank | AccountSubtype::Ewallet
                    ) {
                        ending_cash_minor = ending_cash_minor.saturating_add(ending_balance_minor);
                    }
                }
                AccountKind::Liability => {
                    total_liabilities_minor =
                        total_liabilities_minor.saturating_add(ending_balance_minor);
                }
                AccountKind::Equity => {}
            }

            rows.push(CategoryBreakdown {
                account_code: code,
                account_name: name,
                kind,
                period_debit_minor: p_debit,
                period_credit_minor: p_credit,
                net_flow_minor,
                ending_balance_minor,
            });
        }

        let posted_journal_count: i64 = self.db.query_row(
            "SELECT COUNT(*) FROM journal WHERE workspace_id=?1 AND status IN ('posted','reversed') AND local_date BETWEEN ?2 AND ?3",
            params![workspace_id, period.start_date, period.end_date],
            |r| r.get(0),
        )?;
        let net_cashflow_minor = income_minor.saturating_sub(expense_minor);
        let net_worth_minor = total_assets_minor.saturating_sub(total_liabilities_minor);
        let savings_rate_bps = if income_minor > 0 {
            Some(
                i64::try_from(
                    i128::from(net_cashflow_minor).saturating_mul(10_000)
                        / i128::from(income_minor),
                )
                .unwrap_or(0),
            )
        } else {
            None
        };

        Ok(FinancialReport {
            workspace_id: ws.id,
            workspace_name: ws.name,
            currency: ws.currency,
            period: period.clone(),
            income_minor,
            expense_minor,
            net_cashflow_minor,
            ending_cash_minor,
            total_assets_minor,
            total_liabilities_minor,
            net_worth_minor,
            savings_rate_bps,
            posted_journal_count,
            rows,
        })
    }

    pub fn save_business_capture(
        &mut self,
        workspace_id: &str,
        capture: &BusinessCapture,
    ) -> CoreResult<BusinessCapture> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Capture bisnis hanya diizinkan pada workspace Perusahaan".into(),
            ));
        }
        validate_date(&capture.local_date)?;
        let note = validate_note(&capture.note)?;
        if capture.amount_minor <= 0 {
            return Err(CoreError::Validation(
                "Nominal capture harus positif".into(),
            ));
        }
        let id = if capture.id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            capture.id.clone()
        };
        let event_id = if capture.event_id.is_empty() {
            Uuid::new_v4().to_string()
        } else {
            capture.event_id.clone()
        };
        self.db.execute(
            "INSERT INTO business_capture(id,workspace_id,event_id,revision,kind,branch_id,cost_center,counterparty,local_date,amount_minor,account_code,payment_account_code,note,state,evidence_id)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,?15)
             ON CONFLICT(workspace_id,event_id) DO UPDATE SET
               revision=excluded.revision, kind=excluded.kind, branch_id=excluded.branch_id, cost_center=excluded.cost_center,
               counterparty=excluded.counterparty, local_date=excluded.local_date, amount_minor=excluded.amount_minor,
               account_code=excluded.account_code, payment_account_code=excluded.payment_account_code, note=excluded.note,
               state=excluded.state, evidence_id=excluded.evidence_id
             WHERE business_capture.state IN ('draft','reviewed')",
            params![
                id,
                workspace_id,
                event_id,
                capture.revision.max(1),
                capture.kind.as_str(),
                capture.branch_id,
                capture.cost_center,
                capture.counterparty,
                capture.local_date,
                capture.amount_minor,
                capture.account_code,
                capture.payment_account_code,
                note,
                capture.state.as_str(),
                capture.evidence_id,
            ],
        )?;
        self.list_business_captures(workspace_id)?
            .into_iter()
            .find(|c| c.event_id == event_id)
            .ok_or_else(|| CoreError::Storage("Capture bisnis gagal disimpan".into()))
    }

    pub fn list_business_captures(&self, workspace_id: &str) -> CoreResult<Vec<BusinessCapture>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,revision,kind,branch_id,cost_center,counterparty,local_date,amount_minor,account_code,payment_account_code,note,state,rejection_reason,desktop_journal_id,evidence_id
             FROM business_capture WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(BusinessCapture {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                revision: r.get(3)?,
                kind: CaptureKind::parse(&r.get::<_, String>(4)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                branch_id: r.get(5)?,
                cost_center: r.get(6)?,
                counterparty: r.get(7)?,
                local_date: r.get(8)?,
                amount_minor: r.get(9)?,
                account_code: r.get(10)?,
                payment_account_code: r.get(11)?,
                note: r.get(12)?,
                state: CaptureState::parse(&r.get::<_, String>(13)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                rejection_reason: r.get(14)?,
                desktop_journal_id: r.get(15)?,
                evidence_id: r.get(16)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_pos_cash_count(
        &mut self,
        workspace_id: &str,
        branch_id: &str,
        local_date: &str,
        opening_float_minor: i64,
        cash_sales_minor: i64,
        cash_refunds_minor: i64,
        other_in_minor: i64,
        other_out_minor: i64,
        physical_count_minor: i64,
        note: &str,
    ) -> CoreResult<PosCashCount> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Kas harian POS hanya untuk workspace Perusahaan".into(),
            ));
        }
        validate_date(local_date)?;
        let note = validate_note(note)?;
        let (expected, variance) = compute_pos_cash(
            opening_float_minor,
            cash_sales_minor,
            cash_refunds_minor,
            other_in_minor,
            other_out_minor,
            physical_count_minor,
        )?;
        let id = Uuid::new_v4().to_string();
        let event_id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO pos_cash_count(id,workspace_id,event_id,branch_id,local_date,opening_float_minor,cash_sales_minor,cash_refunds_minor,other_in_minor,other_out_minor,expected_cash_minor,physical_count_minor,variance_minor,note,state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14,'reviewed')",
            params![
                id,
                workspace_id,
                event_id,
                branch_id,
                local_date,
                opening_float_minor,
                cash_sales_minor,
                cash_refunds_minor,
                other_in_minor,
                other_out_minor,
                expected,
                physical_count_minor,
                variance,
                note,
            ],
        )?;
        Ok(PosCashCount {
            id,
            workspace_id: workspace_id.into(),
            event_id,
            branch_id: branch_id.into(),
            local_date: local_date.into(),
            opening_float_minor,
            cash_sales_minor,
            cash_refunds_minor,
            other_in_minor,
            other_out_minor,
            expected_cash_minor: expected,
            physical_count_minor,
            variance_minor: variance,
            note,
            state: CaptureState::Reviewed,
        })
    }

    pub fn list_pos_cash_counts(&self, workspace_id: &str) -> CoreResult<Vec<PosCashCount>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,branch_id,local_date,opening_float_minor,cash_sales_minor,cash_refunds_minor,other_in_minor,other_out_minor,expected_cash_minor,physical_count_minor,variance_minor,note,state
             FROM pos_cash_count WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(PosCashCount {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                branch_id: r.get(3)?,
                local_date: r.get(4)?,
                opening_float_minor: r.get(5)?,
                cash_sales_minor: r.get(6)?,
                cash_refunds_minor: r.get(7)?,
                other_in_minor: r.get(8)?,
                other_out_minor: r.get(9)?,
                expected_cash_minor: r.get(10)?,
                physical_count_minor: r.get(11)?,
                variance_minor: r.get(12)?,
                note: r.get(13)?,
                state: CaptureState::parse(&r.get::<_, String>(14)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_stock_opname(
        &mut self,
        workspace_id: &str,
        branch_id: &str,
        warehouse: &str,
        local_date: &str,
        sku: &str,
        item_name: &str,
        counted_qty_milli: i64,
        note: &str,
    ) -> CoreResult<StockOpnameItem> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Stok opname hanya untuk workspace Perusahaan".into(),
            ));
        }
        validate_date(local_date)?;
        if counted_qty_milli < 0 || sku.trim().is_empty() || item_name.trim().is_empty() {
            return Err(CoreError::Validation(
                "SKU, nama barang, dan kuantitas wajib valid".into(),
            ));
        }
        let id = Uuid::new_v4().to_string();
        let event_id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO stock_opname(id,workspace_id,event_id,branch_id,warehouse,local_date,sku,item_name,counted_qty_milli,note,state)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'reviewed')",
            params![id, workspace_id, event_id, branch_id, warehouse, local_date, sku.trim(), item_name.trim(), counted_qty_milli, note.trim()],
        )?;
        Ok(StockOpnameItem {
            id,
            workspace_id: workspace_id.into(),
            event_id,
            branch_id: branch_id.into(),
            warehouse: warehouse.into(),
            local_date: local_date.into(),
            sku: sku.trim().into(),
            item_name: item_name.trim().into(),
            counted_qty_milli,
            note: note.trim().into(),
            state: CaptureState::Reviewed,
        })
    }

    pub fn list_stock_opname(&self, workspace_id: &str) -> CoreResult<Vec<StockOpnameItem>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,event_id,branch_id,warehouse,local_date,sku,item_name,counted_qty_milli,note,state
             FROM stock_opname WHERE workspace_id=?1 ORDER BY local_date DESC, rowid DESC",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(StockOpnameItem {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                event_id: r.get(2)?,
                branch_id: r.get(3)?,
                warehouse: r.get(4)?,
                local_date: r.get(5)?,
                sku: r.get(6)?,
                item_name: r.get(7)?,
                counted_qty_milli: r.get(8)?,
                note: r.get(9)?,
                state: CaptureState::parse(&r.get::<_, String>(10)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn list_branches(&self, workspace_id: &str) -> CoreResult<Vec<BranchInfo>> {
        let mut stmt = self.db.prepare(
            "SELECT branch_id, name FROM business_branch WHERE workspace_id=?1 ORDER BY branch_id",
        )?;
        let rows = stmt.query_map([workspace_id], |r| {
            Ok(BranchInfo {
                id: r.get(0)?,
                name: r.get(1)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>()
            .map_err(Into::into)
    }

    pub fn apply_company_reference(
        &mut self,
        workspace_id: &str,
        reference: &CompanyReference,
    ) -> CoreResult<()> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Business {
            return Err(CoreError::WorkspaceMismatch(
                "Referensi perusahaan hanya dapat diimpor ke workspace Perusahaan".into(),
            ));
        }
        if let Some(ref eid) = ws.entity_id
            && eid != &reference.entity_id
        {
            return Err(CoreError::WorkspaceMismatch(format!(
                "Entity ID mismatch: workspace={eid}, package={}",
                reference.entity_id
            )));
        }
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute(
            "UPDATE workspace SET entity_id=?2, name=?3 WHERE id=?1",
            params![workspace_id, reference.entity_id, reference.entity_name],
        )?;
        for branch in &reference.branches {
            tx.execute(
                "INSERT INTO business_branch(workspace_id,branch_id,name) VALUES (?1,?2,?3)
                 ON CONFLICT(workspace_id,branch_id) DO UPDATE SET name=excluded.name",
                params![workspace_id, branch.id, branch.name],
            )?;
        }
        for acc in &reference.accounts {
            let subtype = infer_subtype(&acc.code, acc.kind);
            tx.execute(
                "INSERT INTO account(id,workspace_id,code,name,kind,subtype,active) VALUES (?1,?2,?3,?4,?5,?6,1)
                 ON CONFLICT(workspace_id,code) DO UPDATE SET name=excluded.name, kind=excluded.kind",
                params![
                    Uuid::new_v4().to_string(),
                    workspace_id,
                    acc.code,
                    acc.name,
                    acc.kind.as_str(),
                    subtype.as_str()
                ],
            )?;
        }
        if let Some(ref closed) = reference.closed_through {
            tx.execute(
                "INSERT INTO settings(workspace_id,key,value) VALUES (?1,'closed_through',?2)
                 ON CONFLICT(workspace_id,key) DO UPDATE SET value=excluded.value",
                params![workspace_id, closed],
            )?;
        }
        record_audit(&tx, workspace_id, "reference.apply", &reference.entity_id)?;
        tx.commit()?;
        Ok(())
    }

    pub fn latest_snapshot(&self, workspace_id: &str) -> CoreResult<Option<ReportingSnapshot>> {
        self.db
            .query_row(
                "SELECT id,workspace_id,entity_id,entity_name,branch_id,fiscal_period,as_of_utc,ledger_revision,cash_minor,revenue_minor,expense_minor,profit_minor,ar_minor,ap_minor
                 FROM reporting_snapshot WHERE workspace_id=?1 ORDER BY ledger_revision DESC, rowid DESC LIMIT 1",
                [workspace_id],
                |r| {
                    Ok(ReportingSnapshot {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        entity_id: r.get(2)?,
                        entity_name: r.get(3)?,
                        branch_id: r.get(4)?,
                        fiscal_period: r.get(5)?,
                        as_of_utc: r.get(6)?,
                        ledger_revision: r.get(7)?,
                        cash_minor: r.get(8)?,
                        revenue_minor: r.get(9)?,
                        expense_minor: r.get(10)?,
                        profit_minor: r.get(11)?,
                        ar_minor: r.get(12)?,
                        ap_minor: r.get(13)?,
                    })
                },
            )
            .optional()
            .map_err(Into::into)
    }

    pub fn save_snapshot(
        &mut self,
        workspace_id: &str,
        snapshot: &ReportingSnapshot,
    ) -> CoreResult<bool> {
        if let Some(current) = self.latest_snapshot(workspace_id)?
            && snapshot.ledger_revision < current.ledger_revision
        {
            return Ok(false);
        }
        self.db.execute(
            "INSERT OR REPLACE INTO reporting_snapshot(id,workspace_id,entity_id,entity_name,branch_id,fiscal_period,as_of_utc,ledger_revision,cash_minor,revenue_minor,expense_minor,profit_minor,ar_minor,ap_minor)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12,?13,?14)",
            params![
                snapshot.id,
                workspace_id,
                snapshot.entity_id,
                snapshot.entity_name,
                snapshot.branch_id,
                snapshot.fiscal_period,
                snapshot.as_of_utc,
                snapshot.ledger_revision,
                snapshot.cash_minor,
                snapshot.revenue_minor,
                snapshot.expense_minor,
                snapshot.profit_minor,
                snapshot.ar_minor,
                snapshot.ap_minor,
            ],
        )?;
        Ok(true)
    }

    pub fn register_trusted_peer(
        &mut self,
        workspace_id: &str,
        device_id: &str,
        pubkey_hex: &str,
        label: &str,
    ) -> CoreResult<()> {
        self.db.execute(
            "INSERT INTO trusted_peer_key(workspace_id,device_id,pubkey_hex,label,added_at_utc) VALUES (?1,?2,?3,?4,?5)
             ON CONFLICT(workspace_id,device_id) DO UPDATE SET pubkey_hex=excluded.pubkey_hex, label=excluded.label",
            params![workspace_id, device_id, pubkey_hex, label, Utc::now().to_rfc3339()],
        )?;
        Ok(())
    }

    pub fn trusted_peer_pubkey(
        &self,
        workspace_id: &str,
        device_id: &str,
    ) -> CoreResult<Option<String>> {
        self.db
            .query_row(
                "SELECT pubkey_hex FROM trusted_peer_key WHERE workspace_id=?1 AND device_id=?2",
                params![workspace_id, device_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(Into::into)
    }

    pub fn export_encrypted_backup(
        &self,
        workspace_id: &str,
        passphrase: &str,
        dest_file: &Path,
    ) -> CoreResult<()> {
        self.get_workspace(workspace_id)?;
        let temp_dir = tempfile::tempdir()?;
        let sqlite_copy = temp_dir.path().join("backup.sqlite");
        self.db
            .backup("main", &sqlite_copy, None::<fn(rusqlite::backup::Progress)>)?;
        let db_bytes = std::fs::read(&sqlite_copy)?;

        let ev_list = self.list_evidence(workspace_id)?;
        let mut ev_map = BTreeMap::new();
        for ev in ev_list {
            let (_, plain) = self.read_evidence_decrypted(workspace_id, &ev.id)?;
            ev_map.insert(ev.sha256, plain);
        }

        let payload = BackupBundle {
            version: 1,
            workspace_id: workspace_id.into(),
            sqlite_bytes: db_bytes,
            evidence_blobs: ev_map,
        };
        let json = serde_json::to_vec(&payload)?;
        let envelope = encrypt_passphrase_envelope(BACKUP_MAGIC, passphrase, &json)?;
        std::fs::write(dest_file, envelope)?;
        Ok(())
    }

    pub fn restore_encrypted_backup(
        data_dir: &Path,
        passphrase: &str,
        backup_file: &Path,
        new_master_key: [u8; 32],
    ) -> CoreResult<(Self, String)> {
        let envelope = std::fs::read(backup_file)?;
        let plain = decrypt_passphrase_envelope(BACKUP_MAGIC, passphrase, &envelope)?;
        let bundle: BackupBundle = serde_json::from_slice(&plain)?;
        if bundle.version != 1 {
            return Err(CoreError::Exchange("Versi cadangan tidak didukung".into()));
        }

        let ws_dir = data_dir.join("workspaces").join(&bundle.workspace_id);
        std::fs::create_dir_all(ws_dir.join("evidence"))?;
        let tmp = tempfile::NamedTempFile::new_in(&ws_dir)?;
        std::fs::write(tmp.path(), &bundle.sqlite_bytes)?;

        // Integrity check before swapping live DB
        let check_conn = Connection::open(tmp.path())?;
        let integrity: String =
            check_conn.query_row("PRAGMA integrity_check(1)", [], |r| r.get(0))?;
        if integrity != "ok" {
            return Err(CoreError::Crypto("Integritas SQLite cadangan gagal".into()));
        }
        drop(check_conn);

        let target_db = ws_dir.join("ledger.sqlite");
        if target_db.exists() {
            std::fs::remove_file(&target_db)?;
        }
        tmp.persist(&target_db)
            .map_err(|e| CoreError::Storage(e.error.to_string()))?;

        // Re-encrypt evidence blobs under the target device master key
        for (sha, blob) in &bundle.evidence_blobs {
            if sha256_hex(blob) != *sha {
                return Err(CoreError::Crypto(format!(
                    "Hash bukti {sha} tidak cocok saat pemulihan"
                )));
            }
            let aad = format!("{}:{sha}", bundle.workspace_id);
            let enc = encrypt_with_key(&new_master_key, blob, aad.as_bytes())?;
            std::fs::write(ws_dir.join("evidence").join(format!("{sha}.enc")), enc)?;
        }

        let store = Self::open(data_dir, &bundle.workspace_id, new_master_key)?;
        Ok((store, bundle.workspace_id))
    }
}

#[derive(serde::Serialize, serde::Deserialize)]
struct BackupBundle {
    version: u32,
    workspace_id: String,
    sqlite_bytes: Vec<u8>,
    evidence_blobs: BTreeMap<String, Vec<u8>>,
}

fn init_connection(db: &mut Connection) -> CoreResult<()> {
    db.busy_timeout(Duration::from_secs(5))?;
    db.execute_batch(
        "PRAGMA foreign_keys=ON; PRAGMA trusted_schema=OFF; PRAGMA journal_mode=WAL;",
    )?;
    let tx = db.transaction_with_behavior(TransactionBehavior::Immediate)?;
    let version: u32 = tx.query_row("PRAGMA user_version", [], |r| r.get(0))?;
    if version == 0 {
        tx.execute_batch(SCHEMA_V1)?;
    } else if version != 1 {
        return Err(CoreError::Storage(format!(
            "Versi skema mobile tidak didukung: {version}"
        )));
    }
    tx.commit()?;
    Ok(())
}

fn ensure_device_identity(db: &Connection) -> CoreResult<()> {
    let exists: bool = db.query_row(
        "SELECT EXISTS(SELECT 1 FROM device_identity WHERE id=1)",
        [],
        |r| r.get(0),
    )?;
    if !exists {
        let device_id = Uuid::new_v4().to_string();
        let (sec, pubk) = generate_signing_keypair();
        db.execute(
            "INSERT INTO device_identity(id,device_id,signing_secret_hex,signing_pubkey_hex) VALUES (1,?1,?2,?3)",
            params![device_id, sec, pubk],
        )?;
    }
    Ok(())
}

fn seed_default_accounts(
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

fn infer_subtype(code: &str, kind: AccountKind) -> AccountSubtype {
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

fn record_audit(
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
