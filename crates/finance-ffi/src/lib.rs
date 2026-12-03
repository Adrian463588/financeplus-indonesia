use finance_core::{
    domain::{
        Account, AccountKind, AccountSubtype, BranchInfo, BudgetItem, BusinessCapture, CaptureKind,
        CaptureState, CoreError, EvidenceRecord, FieldConfidence, JournalEntry, OcrSuggestion,
        PosCashCount, PostingLine, QuickEntryKind, QuickEntryRequest, RecurringReminder,
        ReportingSnapshot, SavingsGoal, SplitAllocation, StockOpnameItem, Workspace, WorkspaceMode,
        format_idr,
    },
    exchange::{
        MobileImportSummary, PackageKind, export_business_captures_fplus,
        export_personal_ledger_fplus, import_fplus_into_mobile,
    },
    ocr::parse_ocr_text,
    reporting::{
        CategoryBreakdown, FinancialReport, PeriodKind, ReportPeriod, export_ledger_postings_csv,
        export_report_csv,
    },
    storage::MobileStore,
};
use std::collections::BTreeMap;
use std::path::Path;
use std::sync::Mutex;

uniffi::setup_scaffolding!("finance_ffi");

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum FfiError {
    #[error("{msg}")]
    Validation { msg: String },
    #[error("{msg}")]
    Conflict { msg: String },
    #[error("{msg}")]
    NotFound { msg: String },
    #[error("{msg}")]
    PeriodLocked { msg: String },
    #[error("{msg}")]
    WorkspaceMismatch { msg: String },
    #[error("{msg}")]
    Crypto { msg: String },
    #[error("{msg}")]
    Storage { msg: String },
    #[error("{msg}")]
    Exchange { msg: String },
}

impl From<CoreError> for FfiError {
    fn from(err: CoreError) -> Self {
        let msg = err.to_string();
        match err {
            CoreError::Validation(_) => Self::Validation { msg },
            CoreError::Conflict(_) => Self::Conflict { msg },
            CoreError::NotFound(_) => Self::NotFound { msg },
            CoreError::PeriodLocked(_) => Self::PeriodLocked { msg },
            CoreError::WorkspaceMismatch(_) => Self::WorkspaceMismatch { msg },
            CoreError::Crypto(_) => Self::Crypto { msg },
            CoreError::Storage(_) => Self::Storage { msg },
            CoreError::Exchange(_) => Self::Exchange { msg },
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiWorkspaceMode {
    Personal,
    Business,
}

impl From<WorkspaceMode> for FfiWorkspaceMode {
    fn from(m: WorkspaceMode) -> Self {
        match m {
            WorkspaceMode::Personal => Self::Personal,
            WorkspaceMode::Business => Self::Business,
        }
    }
}

impl From<FfiWorkspaceMode> for WorkspaceMode {
    fn from(m: FfiWorkspaceMode) -> Self {
        match m {
            FfiWorkspaceMode::Personal => Self::Personal,
            FfiWorkspaceMode::Business => Self::Business,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiAccountKind {
    Asset,
    Liability,
    Equity,
    Revenue,
    Expense,
}

impl From<AccountKind> for FfiAccountKind {
    fn from(k: AccountKind) -> Self {
        match k {
            AccountKind::Asset => Self::Asset,
            AccountKind::Liability => Self::Liability,
            AccountKind::Equity => Self::Equity,
            AccountKind::Revenue => Self::Revenue,
            AccountKind::Expense => Self::Expense,
        }
    }
}

impl From<FfiAccountKind> for AccountKind {
    fn from(k: FfiAccountKind) -> Self {
        match k {
            FfiAccountKind::Asset => Self::Asset,
            FfiAccountKind::Liability => Self::Liability,
            FfiAccountKind::Equity => Self::Equity,
            FfiAccountKind::Revenue => Self::Revenue,
            FfiAccountKind::Expense => Self::Expense,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiAccountSubtype {
    Cash,
    Bank,
    Ewallet,
    CreditCard,
    Receivable,
    Payable,
    General,
}

impl From<AccountSubtype> for FfiAccountSubtype {
    fn from(s: AccountSubtype) -> Self {
        match s {
            AccountSubtype::Cash => Self::Cash,
            AccountSubtype::Bank => Self::Bank,
            AccountSubtype::Ewallet => Self::Ewallet,
            AccountSubtype::CreditCard => Self::CreditCard,
            AccountSubtype::Receivable => Self::Receivable,
            AccountSubtype::Payable => Self::Payable,
            AccountSubtype::General => Self::General,
        }
    }
}

impl From<FfiAccountSubtype> for AccountSubtype {
    fn from(s: FfiAccountSubtype) -> Self {
        match s {
            FfiAccountSubtype::Cash => Self::Cash,
            FfiAccountSubtype::Bank => Self::Bank,
            FfiAccountSubtype::Ewallet => Self::Ewallet,
            FfiAccountSubtype::CreditCard => Self::CreditCard,
            FfiAccountSubtype::Receivable => Self::Receivable,
            FfiAccountSubtype::Payable => Self::Payable,
            FfiAccountSubtype::General => Self::General,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiQuickEntryKind {
    Expense,
    Income,
    Transfer,
    Refund,
    DebtRepayment,
}

impl From<FfiQuickEntryKind> for QuickEntryKind {
    fn from(k: FfiQuickEntryKind) -> Self {
        match k {
            FfiQuickEntryKind::Expense => Self::Expense,
            FfiQuickEntryKind::Income => Self::Income,
            FfiQuickEntryKind::Transfer => Self::Transfer,
            FfiQuickEntryKind::Refund => Self::Refund,
            FfiQuickEntryKind::DebtRepayment => Self::DebtRepayment,
        }
    }
}

impl From<QuickEntryKind> for FfiQuickEntryKind {
    fn from(k: QuickEntryKind) -> Self {
        match k {
            QuickEntryKind::Expense => Self::Expense,
            QuickEntryKind::Income => Self::Income,
            QuickEntryKind::Transfer => Self::Transfer,
            QuickEntryKind::Refund => Self::Refund,
            QuickEntryKind::DebtRepayment => Self::DebtRepayment,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiFieldConfidence {
    High,
    Low,
    Unknown,
}

impl From<FieldConfidence> for FfiFieldConfidence {
    fn from(c: FieldConfidence) -> Self {
        match c {
            FieldConfidence::High => Self::High,
            FieldConfidence::Low => Self::Low,
            FieldConfidence::Unknown => Self::Unknown,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiCaptureKind {
    Expense,
    Revenue,
    Reimbursement,
    InvoiceDraft,
}

impl From<FfiCaptureKind> for CaptureKind {
    fn from(k: FfiCaptureKind) -> Self {
        match k {
            FfiCaptureKind::Expense => Self::Expense,
            FfiCaptureKind::Revenue => Self::Revenue,
            FfiCaptureKind::Reimbursement => Self::Reimbursement,
            FfiCaptureKind::InvoiceDraft => Self::InvoiceDraft,
        }
    }
}

impl From<CaptureKind> for FfiCaptureKind {
    fn from(k: CaptureKind) -> Self {
        match k {
            CaptureKind::Expense => Self::Expense,
            CaptureKind::Revenue => Self::Revenue,
            CaptureKind::Reimbursement => Self::Reimbursement,
            CaptureKind::InvoiceDraft => Self::InvoiceDraft,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiCaptureState {
    Draft,
    Reviewed,
    Queued,
    Exported,
    Staged,
    Posted,
    Rejected,
    Conflict,
}

impl From<CaptureState> for FfiCaptureState {
    fn from(s: CaptureState) -> Self {
        match s {
            CaptureState::Draft => Self::Draft,
            CaptureState::Reviewed => Self::Reviewed,
            CaptureState::Queued => Self::Queued,
            CaptureState::Exported => Self::Exported,
            CaptureState::Staged => Self::Staged,
            CaptureState::Posted => Self::Posted,
            CaptureState::Rejected => Self::Rejected,
            CaptureState::Conflict => Self::Conflict,
        }
    }
}

impl From<FfiCaptureState> for CaptureState {
    fn from(s: FfiCaptureState) -> Self {
        match s {
            FfiCaptureState::Draft => Self::Draft,
            FfiCaptureState::Reviewed => Self::Reviewed,
            FfiCaptureState::Queued => Self::Queued,
            FfiCaptureState::Exported => Self::Exported,
            FfiCaptureState::Staged => Self::Staged,
            FfiCaptureState::Posted => Self::Posted,
            FfiCaptureState::Rejected => Self::Rejected,
            FfiCaptureState::Conflict => Self::Conflict,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiPeriodKind {
    Daily,
    Weekly,
    Monthly,
    Quarterly,
    Yearly,
    Custom,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiWorkspace {
    pub id: String,
    pub name: String,
    pub mode: FfiWorkspaceMode,
    pub currency: String,
    pub timezone: String,
    pub entity_id: Option<String>,
    pub created_at_utc: String,
}

impl From<Workspace> for FfiWorkspace {
    fn from(w: Workspace) -> Self {
        Self {
            id: w.id,
            name: w.name,
            mode: w.mode.into(),
            currency: w.currency,
            timezone: w.timezone,
            entity_id: w.entity_id,
            created_at_utc: w.created_at_utc,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiAccount {
    pub id: String,
    pub workspace_id: String,
    pub code: String,
    pub name: String,
    pub kind: FfiAccountKind,
    pub subtype: FfiAccountSubtype,
    pub active: bool,
    pub balance_minor: i64,
}

impl From<Account> for FfiAccount {
    fn from(a: Account) -> Self {
        Self {
            id: a.id,
            workspace_id: a.workspace_id,
            code: a.code,
            name: a.name,
            kind: a.kind.into(),
            subtype: a.subtype.into(),
            active: a.active,
            balance_minor: a.balance_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiPostingLine {
    pub account_code: String,
    pub debit_minor: i64,
    pub credit_minor: i64,
}

impl From<PostingLine> for FfiPostingLine {
    fn from(l: PostingLine) -> Self {
        Self {
            account_code: l.account_code,
            debit_minor: l.debit_minor,
            credit_minor: l.credit_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiJournalEntry {
    pub id: String,
    pub workspace_id: String,
    pub local_date: String,
    pub timezone: String,
    pub occurred_at_utc: String,
    pub note: String,
    pub status: String,
    pub revision: i64,
    pub source_event_id: String,
    pub evidence_id: Option<String>,
    pub reversal_of: Option<String>,
    pub lines: Vec<FfiPostingLine>,
    pub total_minor: i64,
}

impl From<JournalEntry> for FfiJournalEntry {
    fn from(j: JournalEntry) -> Self {
        Self {
            id: j.id,
            workspace_id: j.workspace_id,
            local_date: j.local_date,
            timezone: j.timezone,
            occurred_at_utc: j.occurred_at_utc,
            note: j.note,
            status: j.status.as_str().into(),
            revision: j.revision,
            source_event_id: j.source_event_id,
            evidence_id: j.evidence_id,
            reversal_of: j.reversal_of,
            lines: j.lines.into_iter().map(Into::into).collect(),
            total_minor: j.total_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiSplitAllocation {
    pub category_code: String,
    pub amount_minor: i64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiQuickEntryRequest {
    pub kind: FfiQuickEntryKind,
    pub local_date: String,
    pub note: String,
    pub wallet_code: String,
    pub target_wallet_code: Option<String>,
    pub category_code: Option<String>,
    pub splits: Vec<FfiSplitAllocation>,
    pub total_minor: i64,
    pub evidence_id: Option<String>,
    pub source_event_id: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiOcrSuggestion {
    pub vendor: String,
    pub vendor_confidence: FfiFieldConfidence,
    pub reference_no: String,
    pub reference_confidence: FfiFieldConfidence,
    pub doc_date: String,
    pub date_confidence: FfiFieldConfidence,
    pub total_minor: Option<i64>,
    pub total_confidence: FfiFieldConfidence,
}

impl From<OcrSuggestion> for FfiOcrSuggestion {
    fn from(s: OcrSuggestion) -> Self {
        Self {
            vendor: s.vendor,
            vendor_confidence: s.vendor_confidence.into(),
            reference_no: s.reference_no,
            reference_confidence: s.reference_confidence.into(),
            doc_date: s.doc_date,
            date_confidence: s.date_confidence.into(),
            total_minor: s.total_minor,
            total_confidence: s.total_confidence.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiEvidenceRecord {
    pub id: String,
    pub workspace_id: String,
    pub sha256: String,
    pub mime: String,
    pub size_bytes: i64,
    pub ocr_raw_text: String,
    pub vendor: String,
    pub reference_no: String,
    pub doc_date: String,
    pub total_minor: Option<i64>,
    pub confidence: FfiFieldConfidence,
    pub reviewed: bool,
}

impl From<EvidenceRecord> for FfiEvidenceRecord {
    fn from(e: EvidenceRecord) -> Self {
        Self {
            id: e.id,
            workspace_id: e.workspace_id,
            sha256: e.sha256,
            mime: e.mime,
            size_bytes: e.size_bytes,
            ocr_raw_text: e.ocr_raw_text,
            vendor: e.vendor,
            reference_no: e.reference_no,
            doc_date: e.doc_date,
            total_minor: e.total_minor,
            confidence: e.confidence.into(),
            reviewed: e.reviewed,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBudgetItem {
    pub id: String,
    pub workspace_id: String,
    pub category_code: String,
    pub category_name: String,
    pub month_ym: String,
    pub limit_minor: i64,
    pub spent_minor: i64,
}

impl From<BudgetItem> for FfiBudgetItem {
    fn from(b: BudgetItem) -> Self {
        Self {
            id: b.id,
            workspace_id: b.workspace_id,
            category_code: b.category_code,
            category_name: b.category_name,
            month_ym: b.month_ym,
            limit_minor: b.limit_minor,
            spent_minor: b.spent_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiSavingsGoal {
    pub id: String,
    pub workspace_id: String,
    pub name: String,
    pub target_minor: i64,
    pub current_minor: i64,
    pub target_date: Option<String>,
}

impl From<SavingsGoal> for FfiSavingsGoal {
    fn from(g: SavingsGoal) -> Self {
        Self {
            id: g.id,
            workspace_id: g.workspace_id,
            name: g.name,
            target_minor: g.target_minor,
            current_minor: g.current_minor,
            target_date: g.target_date,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRecurringReminder {
    pub id: String,
    pub workspace_id: String,
    pub title: String,
    pub kind: FfiQuickEntryKind,
    pub amount_minor: i64,
    pub wallet_code: String,
    pub category_code: String,
    pub next_due_date: String,
    pub cadence_days: i64,
    pub active: bool,
}

impl From<RecurringReminder> for FfiRecurringReminder {
    fn from(r: RecurringReminder) -> Self {
        Self {
            id: r.id,
            workspace_id: r.workspace_id,
            title: r.title,
            kind: r.kind.into(),
            amount_minor: r.amount_minor,
            wallet_code: r.wallet_code,
            category_code: r.category_code,
            next_due_date: r.next_due_date,
            cadence_days: r.cadence_days,
            active: r.active,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCategoryBreakdown {
    pub account_code: String,
    pub account_name: String,
    pub kind: FfiAccountKind,
    pub period_debit_minor: i64,
    pub period_credit_minor: i64,
    pub net_flow_minor: i64,
    pub ending_balance_minor: i64,
}

impl From<CategoryBreakdown> for FfiCategoryBreakdown {
    fn from(c: CategoryBreakdown) -> Self {
        Self {
            account_code: c.account_code,
            account_name: c.account_name,
            kind: c.kind.into(),
            period_debit_minor: c.period_debit_minor,
            period_credit_minor: c.period_credit_minor,
            net_flow_minor: c.net_flow_minor,
            ending_balance_minor: c.ending_balance_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiFinancialReport {
    pub workspace_id: String,
    pub workspace_name: String,
    pub currency: String,
    pub period_label: String,
    pub start_date: String,
    pub end_date: String,
    pub income_minor: i64,
    pub expense_minor: i64,
    pub net_cashflow_minor: i64,
    pub ending_cash_minor: i64,
    pub total_assets_minor: i64,
    pub total_liabilities_minor: i64,
    pub net_worth_minor: i64,
    pub savings_rate_bps: Option<i64>,
    pub posted_journal_count: i64,
    pub rows: Vec<FfiCategoryBreakdown>,
}

impl From<FinancialReport> for FfiFinancialReport {
    fn from(r: FinancialReport) -> Self {
        Self {
            workspace_id: r.workspace_id,
            workspace_name: r.workspace_name,
            currency: r.currency,
            period_label: r.period.label,
            start_date: r.period.start_date,
            end_date: r.period.end_date,
            income_minor: r.income_minor,
            expense_minor: r.expense_minor,
            net_cashflow_minor: r.net_cashflow_minor,
            ending_cash_minor: r.ending_cash_minor,
            total_assets_minor: r.total_assets_minor,
            total_liabilities_minor: r.total_liabilities_minor,
            net_worth_minor: r.net_worth_minor,
            savings_rate_bps: r.savings_rate_bps,
            posted_journal_count: r.posted_journal_count,
            rows: r.rows.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBranchInfo {
    pub id: String,
    pub name: String,
}

impl From<BranchInfo> for FfiBranchInfo {
    fn from(b: BranchInfo) -> Self {
        Self {
            id: b.id,
            name: b.name,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBusinessCapture {
    pub id: String,
    pub workspace_id: String,
    pub event_id: String,
    pub revision: i64,
    pub kind: FfiCaptureKind,
    pub branch_id: String,
    pub cost_center: String,
    pub counterparty: String,
    pub local_date: String,
    pub amount_minor: i64,
    pub account_code: String,
    pub payment_account_code: String,
    pub note: String,
    pub state: FfiCaptureState,
    pub rejection_reason: Option<String>,
    pub desktop_journal_id: Option<String>,
    pub evidence_id: Option<String>,
}

impl From<BusinessCapture> for FfiBusinessCapture {
    fn from(c: BusinessCapture) -> Self {
        Self {
            id: c.id,
            workspace_id: c.workspace_id,
            event_id: c.event_id,
            revision: c.revision,
            kind: c.kind.into(),
            branch_id: c.branch_id,
            cost_center: c.cost_center,
            counterparty: c.counterparty,
            local_date: c.local_date,
            amount_minor: c.amount_minor,
            account_code: c.account_code,
            payment_account_code: c.payment_account_code,
            note: c.note,
            state: c.state.into(),
            rejection_reason: c.rejection_reason,
            desktop_journal_id: c.desktop_journal_id,
            evidence_id: c.evidence_id,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiPosCashCount {
    pub id: String,
    pub workspace_id: String,
    pub event_id: String,
    pub branch_id: String,
    pub local_date: String,
    pub opening_float_minor: i64,
    pub cash_sales_minor: i64,
    pub cash_refunds_minor: i64,
    pub other_in_minor: i64,
    pub other_out_minor: i64,
    pub expected_cash_minor: i64,
    pub physical_count_minor: i64,
    pub variance_minor: i64,
    pub note: String,
    pub state: FfiCaptureState,
}

impl From<PosCashCount> for FfiPosCashCount {
    fn from(p: PosCashCount) -> Self {
        Self {
            id: p.id,
            workspace_id: p.workspace_id,
            event_id: p.event_id,
            branch_id: p.branch_id,
            local_date: p.local_date,
            opening_float_minor: p.opening_float_minor,
            cash_sales_minor: p.cash_sales_minor,
            cash_refunds_minor: p.cash_refunds_minor,
            other_in_minor: p.other_in_minor,
            other_out_minor: p.other_out_minor,
            expected_cash_minor: p.expected_cash_minor,
            physical_count_minor: p.physical_count_minor,
            variance_minor: p.variance_minor,
            note: p.note,
            state: p.state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiStockOpnameItem {
    pub id: String,
    pub workspace_id: String,
    pub event_id: String,
    pub branch_id: String,
    pub warehouse: String,
    pub local_date: String,
    pub sku: String,
    pub item_name: String,
    pub counted_qty_milli: i64,
    pub note: String,
    pub state: FfiCaptureState,
}

impl From<StockOpnameItem> for FfiStockOpnameItem {
    fn from(s: StockOpnameItem) -> Self {
        Self {
            id: s.id,
            workspace_id: s.workspace_id,
            event_id: s.event_id,
            branch_id: s.branch_id,
            warehouse: s.warehouse,
            local_date: s.local_date,
            sku: s.sku,
            item_name: s.item_name,
            counted_qty_milli: s.counted_qty_milli,
            note: s.note,
            state: s.state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReportingSnapshot {
    pub id: String,
    pub workspace_id: String,
    pub entity_id: String,
    pub entity_name: String,
    pub branch_id: String,
    pub fiscal_period: String,
    pub as_of_utc: String,
    pub ledger_revision: i64,
    pub cash_minor: i64,
    pub revenue_minor: i64,
    pub expense_minor: i64,
    pub profit_minor: i64,
    pub ar_minor: i64,
    pub ap_minor: i64,
}

impl From<ReportingSnapshot> for FfiReportingSnapshot {
    fn from(s: ReportingSnapshot) -> Self {
        Self {
            id: s.id,
            workspace_id: s.workspace_id,
            entity_id: s.entity_id,
            entity_name: s.entity_name,
            branch_id: s.branch_id,
            fiscal_period: s.fiscal_period,
            as_of_utc: s.as_of_utc,
            ledger_revision: s.ledger_revision,
            cash_minor: s.cash_minor,
            revenue_minor: s.revenue_minor,
            expense_minor: s.expense_minor,
            profit_minor: s.profit_minor,
            ar_minor: s.ar_minor,
            ap_minor: s.ap_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiImportSummary {
    pub package_id: String,
    pub kind: String,
    pub acks_applied: u64,
    pub duplicate_skipped: u64,
    pub conflicts: u64,
    pub snapshot_updated: bool,
    pub reference_applied: bool,
}

impl From<MobileImportSummary> for FfiImportSummary {
    fn from(s: MobileImportSummary) -> Self {
        let kind = match s.kind {
            PackageKind::Reference => "reference",
            PackageKind::Capture => "capture",
            PackageKind::PersonalLedger => "personal_ledger",
            PackageKind::Ack => "ack",
            PackageKind::Snapshot => "snapshot",
        };
        Self {
            package_id: s.package_id,
            kind: kind.into(),
            acks_applied: u64::try_from(s.acks_applied).unwrap_or(0),
            duplicate_skipped: u64::try_from(s.duplicate_skipped).unwrap_or(0),
            conflicts: u64::try_from(s.conflicts).unwrap_or(0),
            snapshot_updated: s.snapshot_updated,
            reference_applied: s.reference_applied,
        }
    }
}

#[derive(uniffi::Object)]
pub struct FinanceEngine {
    workspace_id: String,
    store: Mutex<MobileStore>,
}

fn parse_master_key_hex(hex_str: &str) -> Result<[u8; 32], FfiError> {
    let mut out = [0_u8; 32];
    let trimmed = hex_str.trim();
    if trimmed.len() != 64 {
        return Err(FfiError::Crypto {
            msg: "Master key harus berupa 64 karakter hex (256-bit)".into(),
        });
    }
    let (chunks, _) = trimmed.as_bytes().as_chunks::<2>();
    for (i, chunk) in chunks.iter().enumerate() {
        let s = std::str::from_utf8(chunk).map_err(|_| FfiError::Crypto {
            msg: "Format hex master key tidak valid".into(),
        })?;
        out[i] = u8::from_str_radix(s, 16).map_err(|_| FfiError::Crypto {
            msg: "Karakter hex master key tidak valid".into(),
        })?;
    }
    Ok(out)
}

#[uniffi::export]
pub fn format_rupiah(minor: i64) -> String {
    format_idr(minor)
}

#[uniffi::export]
pub fn parse_ocr_text_preview(raw_text: String) -> FfiOcrSuggestion {
    parse_ocr_text(&raw_text).into()
}

#[uniffi::export]
pub fn restore_encrypted_backup(
    data_dir: String,
    passphrase: String,
    backup_path: String,
    master_key_hex: String,
) -> Result<String, FfiError> {
    let key = parse_master_key_hex(&master_key_hex)?;
    let (_, ws_id) = MobileStore::restore_encrypted_backup(
        Path::new(&data_dir),
        &passphrase,
        Path::new(&backup_path),
        key,
    )?;
    Ok(ws_id)
}

#[uniffi::export]
impl FinanceEngine {
    #[uniffi::constructor]
    pub fn open(
        data_dir: String,
        workspace_id: String,
        master_key_hex: String,
    ) -> Result<Self, FfiError> {
        let key = parse_master_key_hex(&master_key_hex)?;
        let store = MobileStore::open(Path::new(&data_dir), &workspace_id, key)?;
        Ok(Self {
            workspace_id,
            store: Mutex::new(store),
        })
    }

    pub fn create_workspace(
        &self,
        name: String,
        mode: FfiWorkspaceMode,
        currency: String,
        timezone: String,
        entity_id: Option<String>,
    ) -> Result<FfiWorkspace, FfiError> {
        let mut guard = self.lock_store()?;
        let ws = guard.create_workspace(
            &self.workspace_id,
            &name,
            mode.into(),
            &currency,
            &timezone,
            entity_id.as_deref(),
        )?;
        Ok(ws.into())
    }

    pub fn get_workspace(&self) -> Result<FfiWorkspace, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard.get_workspace(&self.workspace_id)?.into())
    }

    pub fn create_account(
        &self,
        code: String,
        name: String,
        kind: FfiAccountKind,
        subtype: FfiAccountSubtype,
        opening_balance_minor: i64,
        opening_date: String,
    ) -> Result<FfiAccount, FfiError> {
        let mut guard = self.lock_store()?;
        let acc = guard.create_account(
            &self.workspace_id,
            &code,
            &name,
            kind.into(),
            subtype.into(),
            opening_balance_minor,
            &opening_date,
        )?;
        Ok(acc.into())
    }

    pub fn list_accounts(&self) -> Result<Vec<FfiAccount>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_accounts(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn post_quick_entry(&self, req: FfiQuickEntryRequest) -> Result<FfiJournalEntry, FfiError> {
        let mut guard = self.lock_store()?;
        let domain_req = QuickEntryRequest {
            kind: req.kind.into(),
            local_date: req.local_date,
            note: req.note,
            wallet_code: req.wallet_code,
            target_wallet_code: req.target_wallet_code,
            category_code: req.category_code,
            splits: req
                .splits
                .into_iter()
                .map(|s| SplitAllocation {
                    category_code: s.category_code,
                    amount_minor: s.amount_minor,
                })
                .collect(),
            total_minor: req.total_minor,
            evidence_id: req.evidence_id,
            source_event_id: req.source_event_id,
        };
        Ok(guard
            .post_quick_entry(&self.workspace_id, &domain_req)?
            .into())
    }

    pub fn reverse_journal(
        &self,
        journal_id: String,
        reversal_date: String,
        reason: String,
    ) -> Result<FfiJournalEntry, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .reverse_journal(&self.workspace_id, &journal_id, &reversal_date, &reason)?
            .into())
    }

    pub fn list_journals(
        &self,
        search_query: Option<String>,
    ) -> Result<Vec<FfiJournalEntry>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_journals(&self.workspace_id, search_query.as_deref())?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn store_evidence(
        &self,
        mime: String,
        raw_bytes: Vec<u8>,
        ocr_raw_text: String,
    ) -> Result<FfiEvidenceRecord, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .store_evidence_encrypted(&self.workspace_id, &mime, &raw_bytes, &ocr_raw_text)?
            .into())
    }

    pub fn review_evidence(
        &self,
        evidence_id: String,
        vendor: String,
        reference_no: String,
        doc_date: String,
        total_minor: i64,
    ) -> Result<FfiEvidenceRecord, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .review_evidence(
                &self.workspace_id,
                &evidence_id,
                &vendor,
                &reference_no,
                &doc_date,
                total_minor,
            )?
            .into())
    }

    pub fn list_evidence(&self) -> Result<Vec<FfiEvidenceRecord>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_evidence(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn upsert_budget(
        &self,
        category_code: String,
        month_ym: String,
        limit_minor: i64,
    ) -> Result<(), FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .upsert_budget(&self.workspace_id, &category_code, &month_ym, limit_minor)
            .map_err(Into::into)
    }

    pub fn list_budgets(&self, month_ym: String) -> Result<Vec<FfiBudgetItem>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_budgets(&self.workspace_id, &month_ym)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn upsert_savings_goal(
        &self,
        id: Option<String>,
        name: String,
        target_minor: i64,
        current_minor: i64,
        target_date: Option<String>,
    ) -> Result<FfiSavingsGoal, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_savings_goal(
                &self.workspace_id,
                id.as_deref(),
                &name,
                target_minor,
                current_minor,
                target_date.as_deref(),
            )?
            .into())
    }

    pub fn list_savings_goals(&self) -> Result<Vec<FfiSavingsGoal>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_savings_goals(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn create_recurring_reminder(
        &self,
        title: String,
        kind: FfiQuickEntryKind,
        amount_minor: i64,
        wallet_code: String,
        category_code: String,
        next_due_date: String,
        cadence_days: i64,
    ) -> Result<FfiRecurringReminder, FfiError> {
        let mut guard = self.lock_store()?;
        let req = RecurringReminder {
            id: String::new(),
            workspace_id: self.workspace_id.clone(),
            title,
            kind: kind.into(),
            amount_minor,
            wallet_code,
            category_code,
            next_due_date,
            cadence_days,
            active: true,
        };
        Ok(guard
            .create_recurring_reminder(&self.workspace_id, &req)?
            .into())
    }

    pub fn list_recurring_reminders(&self) -> Result<Vec<FfiRecurringReminder>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_recurring_reminders(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn get_report(
        &self,
        kind: FfiPeriodKind,
        start_date: String,
        end_date: String,
    ) -> Result<FfiFinancialReport, FfiError> {
        let guard = self.lock_store()?;
        let period = build_period(kind, &start_date, &end_date)?;
        Ok(guard.report(&self.workspace_id, &period)?.into())
    }

    pub fn export_report_csv(
        &self,
        kind: FfiPeriodKind,
        start_date: String,
        end_date: String,
    ) -> Result<String, FfiError> {
        let guard = self.lock_store()?;
        let period = build_period(kind, &start_date, &end_date)?;
        let report = guard.report(&self.workspace_id, &period)?;
        export_report_csv(&report).map_err(Into::into)
    }

    pub fn export_ledger_csv(&self) -> Result<String, FfiError> {
        let guard = self.lock_store()?;
        let ws = guard.get_workspace(&self.workspace_id)?;
        let journals = guard.list_journals(&self.workspace_id, None)?;
        let mut hashes = BTreeMap::new();
        for ev in guard.list_evidence(&self.workspace_id)? {
            hashes.insert(ev.id, ev.sha256);
        }
        export_ledger_postings_csv(&self.workspace_id, &ws.currency, &journals, &hashes)
            .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn save_business_capture(
        &self,
        event_id: String,
        kind: FfiCaptureKind,
        branch_id: String,
        cost_center: String,
        counterparty: String,
        local_date: String,
        amount_minor: i64,
        account_code: String,
        payment_account_code: String,
        note: String,
        state: FfiCaptureState,
        evidence_id: Option<String>,
    ) -> Result<FfiBusinessCapture, FfiError> {
        let mut guard = self.lock_store()?;
        let cap = BusinessCapture {
            id: String::new(),
            workspace_id: self.workspace_id.clone(),
            event_id,
            revision: 1,
            kind: kind.into(),
            branch_id,
            cost_center,
            counterparty,
            local_date,
            amount_minor,
            account_code,
            payment_account_code,
            note,
            state: state.into(),
            rejection_reason: None,
            desktop_journal_id: None,
            evidence_id,
        };
        Ok(guard
            .save_business_capture(&self.workspace_id, &cap)?
            .into())
    }

    pub fn list_business_captures(&self) -> Result<Vec<FfiBusinessCapture>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_business_captures(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn list_branches(&self) -> Result<Vec<FfiBranchInfo>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_branches(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_pos_cash_count(
        &self,
        branch_id: String,
        local_date: String,
        opening_float_minor: i64,
        cash_sales_minor: i64,
        cash_refunds_minor: i64,
        other_in_minor: i64,
        other_out_minor: i64,
        physical_count_minor: i64,
        note: String,
    ) -> Result<FfiPosCashCount, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .record_pos_cash_count(
                &self.workspace_id,
                &branch_id,
                &local_date,
                opening_float_minor,
                cash_sales_minor,
                cash_refunds_minor,
                other_in_minor,
                other_out_minor,
                physical_count_minor,
                &note,
            )?
            .into())
    }

    pub fn list_pos_cash_counts(&self) -> Result<Vec<FfiPosCashCount>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_pos_cash_counts(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn record_stock_opname(
        &self,
        branch_id: String,
        warehouse: String,
        local_date: String,
        sku: String,
        item_name: String,
        counted_qty_milli: i64,
        note: String,
    ) -> Result<FfiStockOpnameItem, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .record_stock_opname(
                &self.workspace_id,
                &branch_id,
                &warehouse,
                &local_date,
                &sku,
                &item_name,
                counted_qty_milli,
                &note,
            )?
            .into())
    }

    pub fn list_stock_opname(&self) -> Result<Vec<FfiStockOpnameItem>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_stock_opname(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn latest_snapshot(&self) -> Result<Option<FfiReportingSnapshot>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard.latest_snapshot(&self.workspace_id)?.map(Into::into))
    }

    pub fn export_business_fplus(&self, passphrase: String) -> Result<Vec<u8>, FfiError> {
        let mut guard = self.lock_store()?;
        export_business_captures_fplus(&mut guard, &self.workspace_id, &passphrase)
            .map_err(Into::into)
    }

    pub fn export_personal_fplus(&self, passphrase: String) -> Result<Vec<u8>, FfiError> {
        let guard = self.lock_store()?;
        export_personal_ledger_fplus(&guard, &self.workspace_id, &passphrase).map_err(Into::into)
    }

    pub fn import_fplus(
        &self,
        passphrase: String,
        package_bytes: Vec<u8>,
    ) -> Result<FfiImportSummary, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(
            import_fplus_into_mobile(&mut guard, &self.workspace_id, &package_bytes, &passphrase)?
                .into(),
        )
    }

    pub fn export_encrypted_backup(
        &self,
        passphrase: String,
        dest_path: String,
    ) -> Result<(), FfiError> {
        let guard = self.lock_store()?;
        guard
            .export_encrypted_backup(&self.workspace_id, &passphrase, Path::new(&dest_path))
            .map_err(Into::into)
    }
}

impl FinanceEngine {
    fn lock_store(&self) -> Result<std::sync::MutexGuard<'_, MobileStore>, FfiError> {
        self.store.lock().map_err(|_| FfiError::Storage {
            msg: "Kunci internal database terganggu".into(),
        })
    }
}

fn build_period(
    kind: FfiPeriodKind,
    start_date: &str,
    end_date: &str,
) -> Result<ReportPeriod, FfiError> {
    match kind {
        FfiPeriodKind::Daily => ReportPeriod::day(start_date).map_err(Into::into),
        FfiPeriodKind::Weekly => ReportPeriod::week_containing(start_date).map_err(Into::into),
        FfiPeriodKind::Monthly => {
            let parts: Vec<&str> = start_date.split('-').collect();
            if parts.len() < 2 {
                return Err(FfiError::Validation {
                    msg: "Gunakan tanggal YYYY-MM-DD untuk periode bulanan".into(),
                });
            }
            let year: i32 = parts[0].parse().map_err(|_| FfiError::Validation {
                msg: "Tahun tidak valid".into(),
            })?;
            let month: u32 = parts[1].parse().map_err(|_| FfiError::Validation {
                msg: "Bulan tidak valid".into(),
            })?;
            ReportPeriod::month(year, month).map_err(Into::into)
        }
        FfiPeriodKind::Quarterly => {
            let parts: Vec<&str> = start_date.split('-').collect();
            if parts.len() < 2 {
                return Err(FfiError::Validation {
                    msg: "Gunakan tanggal YYYY-MM-DD untuk kuartal".into(),
                });
            }
            let year: i32 = parts[0].parse().map_err(|_| FfiError::Validation {
                msg: "Tahun tidak valid".into(),
            })?;
            let month: u32 = parts[1].parse().map_err(|_| FfiError::Validation {
                msg: "Bulan tidak valid".into(),
            })?;
            let q = ((month - 1) / 3) + 1;
            ReportPeriod::quarter(year, q).map_err(Into::into)
        }
        FfiPeriodKind::Yearly => {
            let year_str = start_date.split('-').next().unwrap_or("");
            let year: i32 = year_str.parse().map_err(|_| FfiError::Validation {
                msg: "Tahun tidak valid".into(),
            })?;
            ReportPeriod::year(year).map_err(Into::into)
        }
        FfiPeriodKind::Custom => ReportPeriod::custom(start_date, end_date).map_err(Into::into),
    }
}

#[allow(dead_code)]
fn _keep_period_kind_used(_: PeriodKind) {}
