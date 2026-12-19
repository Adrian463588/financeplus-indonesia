mod enrichment_types;
pub use enrichment_types::*;

use finance_core::{
    domain::{
        Account, AccountKind, AccountSubtype, BranchInfo, BudgetItem, BusinessCapture, CaptureKind,
        CaptureState, CoreError, EvidenceRecord, FieldConfidence, JournalEntry, OcrSuggestion,
        PosCashCount, PostingLine, QuickEntryKind, QuickEntryRequest, RecurringReminder,
        ReportingSnapshot, SavingsGoal, SplitAllocation, StockOpnameItem, Workspace, WorkspaceMode,
        format_idr,
    },
    exchange::{
        MobileImportSummary, PackageKind, PersonalSyncSummary, export_business_captures_fplus,
        export_personal_ledger_fplus, export_personal_sync_v2_fplus, export_personal_sync_v3_fplus,
        export_personal_sync_v4_fplus, import_fplus_into_mobile, import_personal_sync_v2_fplus,
    },
    ocr::parse_ocr_text,
    personal_finance::{
        AllocationBucket, BucketInput, BucketPacingItem, BucketType, BurnRateStatus,
        CategoryBucketMapping, DailySpendPoint, EmergencyFundStatus, LivingCostSummary,
        MonthlyRecap, MonthlyTrendPoint, PaydayCycleRange, PersonalAnalytics, RecurringBillStatus,
        RecurringBillView, SalaryPlan, SalaryPreset, ShareSlice, SyncState,
        allocate_salary_hamilton, export_monthly_recap_csv as core_export_recap_csv,
        export_monthly_recap_json as core_export_recap_json, preset_buckets,
    },
    receipt_ai::{
        AiInsightCard, AiInsightKind, AiInsightSeverity, BucketSplitTotal, DuplicateMatch,
        ExtractedReceiptDto, FeeBreakdown, FieldConfidenceScores, MerchantCorrectionRule,
        ReceiptImpactPreview, ReceiptLineItemDraft, ReceiptLineItemRecord, ReceiptMathStatus,
        ReceiptQueueItem, ReceiptQueueStatus, ReceiptRecord, ReceiptServiceType, ReceiptSource,
        ReceiptTxType, hamming_distance_hex, parse_indonesian_receipt, redact_pii_indonesian,
        validate_receipt_math,
    },
    reporting::{
        CategoryBreakdown, FinancialReport, PeriodKind, ReportPeriod, export_ledger_postings_csv,
        export_report_csv,
    },
    storage::MobileStore,
    wealth_enrichment::{
        compute_future_value_projection, compute_opportunity_cost_fv_minor,
        parse_voice_expense_text, run_seeded_monte_carlo,
    },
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
            PackageKind::PersonalFinanceSync => "personal_finance_sync",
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

    #[allow(clippy::too_many_arguments)]
    pub fn save_salary_plan(
        &self,
        net_income_minor: i64,
        side_income_minor: i64,
        preset: FfiSalaryPreset,
        custom_buckets: Vec<FfiBucketInput>,
        payday_day: u32,
        ef_multiplier_months: u32,
        auto_cascade_ef: bool,
    ) -> Result<FfiSalaryPlan, FfiError> {
        let mut guard = self.lock_store()?;
        let core_custom: Vec<BucketInput> = custom_buckets.into_iter().map(Into::into).collect();
        Ok(guard
            .save_salary_plan(
                &self.workspace_id,
                net_income_minor,
                side_income_minor,
                preset.into(),
                &core_custom,
                payday_day,
                ef_multiplier_months,
                auto_cascade_ef,
                0,
            )?
            .into())
    }

    pub fn get_salary_plan(&self) -> Result<Option<FfiSalaryPlan>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard.get_salary_plan(&self.workspace_id)?.map(Into::into))
    }

    pub fn set_category_bucket(
        &self,
        account_code: String,
        bucket_type: FfiBucketType,
    ) -> Result<(), FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .set_category_bucket(&self.workspace_id, &account_code, bucket_type.into(), 0)
            .map_err(Into::into)
    }

    pub fn list_category_buckets(&self) -> Result<Vec<FfiCategoryBucketMap>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_category_buckets(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn set_journal_bucket_override(
        &self,
        journal_id: String,
        bucket_type: FfiBucketType,
    ) -> Result<(), FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .set_journal_bucket_override(&self.workspace_id, &journal_id, bucket_type.into())
            .map_err(Into::into)
    }

    pub fn execute_payday_split(
        &self,
        local_date: String,
        source_wallet_code: String,
    ) -> Result<Vec<FfiJournalEntry>, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .execute_payday_split(&self.workspace_id, &local_date, &source_wallet_code)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn list_recurring_bills(
        &self,
        anchor_date: String,
    ) -> Result<Vec<FfiRecurringBillView>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_recurring_bills_for_cycle(&self.workspace_id, &anchor_date)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn pay_recurring_bill(
        &self,
        reminder_id: String,
        paid_date: String,
    ) -> Result<FfiJournalEntry, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .pay_recurring_bill(&self.workspace_id, &reminder_id, &paid_date)?
            .into())
    }

    pub fn get_personal_analytics(
        &self,
        anchor_date: String,
    ) -> Result<FfiPersonalAnalytics, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .get_personal_analytics(&self.workspace_id, &anchor_date)?
            .into())
    }

    pub fn get_monthly_recap(
        &self,
        anchor_date: String,
        trend_months: u32,
    ) -> Result<FfiMonthlyRecap, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .get_monthly_recap(
                &self.workspace_id,
                &anchor_date,
                usize::try_from(trend_months).unwrap_or(6),
            )?
            .into())
    }

    pub fn export_monthly_recap_csv(
        &self,
        anchor_date: String,
        trend_months: u32,
    ) -> Result<String, FfiError> {
        let guard = self.lock_store()?;
        let recap = guard.get_monthly_recap(
            &self.workspace_id,
            &anchor_date,
            usize::try_from(trend_months).unwrap_or(6),
        )?;
        core_export_recap_csv(&recap).map_err(Into::into)
    }

    pub fn export_monthly_recap_json(
        &self,
        anchor_date: String,
        trend_months: u32,
    ) -> Result<String, FfiError> {
        let guard = self.lock_store()?;
        let recap = guard.get_monthly_recap(
            &self.workspace_id,
            &anchor_date,
            usize::try_from(trend_months).unwrap_or(6),
        )?;
        core_export_recap_json(&recap).map_err(Into::into)
    }

    pub fn export_personal_sync_v2_fplus(
        &self,
        passphrase: String,
        anchor_date: String,
    ) -> Result<Vec<u8>, FfiError> {
        let guard = self.lock_store()?;
        export_personal_sync_v2_fplus(&guard, &self.workspace_id, &passphrase, &anchor_date)
            .map_err(Into::into)
    }

    pub fn import_personal_sync_v2_fplus(
        &self,
        passphrase: String,
        package_bytes: Vec<u8>,
    ) -> Result<FfiPersonalSyncSummary, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(import_personal_sync_v2_fplus(
            &mut guard,
            &self.workspace_id,
            &package_bytes,
            &passphrase,
        )?
        .into())
    }

    pub fn export_personal_sync_v3_fplus(
        &self,
        passphrase: String,
        anchor_date: String,
    ) -> Result<Vec<u8>, FfiError> {
        let guard = self.lock_store()?;
        export_personal_sync_v3_fplus(&guard, &self.workspace_id, &passphrase, &anchor_date)
            .map_err(Into::into)
    }

    pub fn export_personal_sync_v4_fplus(
        &self,
        passphrase: String,
        anchor_date: String,
    ) -> Result<Vec<u8>, FfiError> {
        let guard = self.lock_store()?;
        export_personal_sync_v4_fplus(&guard, &self.workspace_id, &passphrase, &anchor_date)
            .map_err(Into::into)
    }

    pub fn get_pareto_analysis(
        &self,
        start_date: String,
        end_date: String,
    ) -> Result<FfiParetoAnalysis, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .get_pareto_analysis(&self.workspace_id, &start_date, &end_date)?
            .into())
    }

    pub fn list_envelope_configs(&self) -> Result<Vec<FfiEnvelopeConfig>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_envelope_configs(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn upsert_envelope_config(
        &self,
        category_code: String,
        rollover_policy: FfiRolloverPolicy,
        reserve_locked: bool,
        fixed_reserve_minor: i64,
    ) -> Result<FfiEnvelopeConfig, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_envelope_config(
                &self.workspace_id,
                &category_code,
                rollover_policy.into(),
                reserve_locked,
                fixed_reserve_minor,
            )?
            .into())
    }

    pub fn list_fx_rates(&self) -> Result<Vec<FfiFxRateSnapshot>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_fx_rates(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn upsert_fx_rate(
        &self,
        currency_code: String,
        rate_to_idr_micro: i64,
        as_of_date: String,
    ) -> Result<FfiFxRateSnapshot, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_fx_rate(
                &self.workspace_id,
                &currency_code,
                rate_to_idr_micro,
                &as_of_date,
            )?
            .into())
    }

    pub fn list_debts(&self) -> Result<Vec<FfiDebtAccount>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_debts(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn upsert_debt(
        &self,
        id: Option<String>,
        name: String,
        is_receivable: bool,
        principal_minor: i64,
        annual_rate_bps: i64,
        min_payment_minor: i64,
        due_day: u32,
    ) -> Result<FfiDebtAccount, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_debt(
                &self.workspace_id,
                id.as_deref(),
                &name,
                is_receivable,
                principal_minor,
                annual_rate_bps,
                min_payment_minor,
                due_day,
            )?
            .into())
    }

    pub fn delete_debt(&self, id: String) -> Result<(), FfiError> {
        let mut guard = self.lock_store()?;
        guard.delete_debt(&self.workspace_id, &id)?;
        Ok(())
    }

    pub fn compare_debt_payoff(
        &self,
        extra_monthly_minor: i64,
    ) -> Result<FfiDebtStrategyComparison, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .compare_workspace_debts(&self.workspace_id, extra_monthly_minor)?
            .into())
    }

    pub fn list_holdings(&self) -> Result<Vec<FfiInvestmentHolding>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_holdings(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn upsert_holding(
        &self,
        id: Option<String>,
        asset_class: String,
        label: String,
        value_minor: i64,
        target_weight_bps: i64,
        gold_weight_mg: i64,
    ) -> Result<FfiInvestmentHolding, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_holding(
                &self.workspace_id,
                id.as_deref(),
                &asset_class,
                &label,
                value_minor,
                target_weight_bps,
                gold_weight_mg,
            )?
            .into())
    }

    pub fn delete_holding(&self, id: String) -> Result<(), FfiError> {
        let mut guard = self.lock_store()?;
        guard.delete_holding(&self.workspace_id, &id)?;
        Ok(())
    }

    pub fn compute_rebalancing(
        &self,
        next_contribution_minor: i64,
    ) -> Result<FfiRebalanceReport, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .compute_workspace_rebalancing(&self.workspace_id, next_contribution_minor)?
            .into())
    }

    pub fn get_cashflow_forecast_90d(
        &self,
        start_date: String,
        min_buffer_minor: i64,
    ) -> Result<FfiCashflowForecast90d, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .get_workspace_cashflow_forecast_90d(&self.workspace_id, &start_date, min_buffer_minor)?
            .into())
    }

    pub fn export_qif(&self) -> Result<String, FfiError> {
        let guard = self.lock_store()?;
        guard
            .export_workspace_qif(&self.workspace_id)
            .map_err(Into::into)
    }

    pub fn import_qif(&self, qif_content: String) -> Result<u32, FfiError> {
        let mut guard = self.lock_store()?;
        let count = guard.import_workspace_qif(&self.workspace_id, &qif_content)?;
        Ok(u32::try_from(count).unwrap_or(0))
    }

    pub fn enqueue_and_parse_receipt(
        &self,
        evidence_id: Option<String>,
        raw_ocr_text: String,
        phash_hex: String,
        source: FfiReceiptSource,
        fallback_date: String,
    ) -> Result<FfiReceiptQueueItem, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .enqueue_and_parse_receipt(
                &self.workspace_id,
                evidence_id.as_deref(),
                &raw_ocr_text,
                &phash_hex,
                source.into(),
                &fallback_date,
            )?
            .into())
    }

    pub fn list_receipt_queue(&self) -> Result<Vec<FfiReceiptQueueItem>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_receipt_queue(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn delete_receipt_queue_item(&self, queue_id: String) -> Result<bool, FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .delete_queue_item(&self.workspace_id, &queue_id)
            .map_err(Into::into)
    }

    pub fn check_receipt_duplicate(
        &self,
        order_id: String,
        phash_hex: String,
        merchant: String,
        grand_total_minor: i64,
        occurred_date: String,
        occurred_time: Option<String>,
    ) -> Result<Option<FfiDuplicateMatch>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .check_receipt_duplicate(
                &self.workspace_id,
                &order_id,
                &phash_hex,
                &merchant,
                grand_total_minor,
                &occurred_date,
                occurred_time.as_deref(),
            )?
            .map(Into::into))
    }

    pub fn preview_receipt_impact(
        &self,
        draft: FfiExtractedReceipt,
        anchor_date: String,
        split_mixed_basket: bool,
    ) -> Result<FfiReceiptImpactPreview, FfiError> {
        let guard = self.lock_store()?;
        let core_draft: ExtractedReceiptDto = draft.into();
        Ok(guard
            .preview_receipt_impact(
                &self.workspace_id,
                &core_draft,
                &anchor_date,
                split_mixed_basket,
            )?
            .into())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn confirm_receipt_expense(
        &self,
        queue_id: Option<String>,
        evidence_id: Option<String>,
        phash_hex: String,
        draft: FfiExtractedReceipt,
        payment_wallet_code: String,
        split_mixed_basket: bool,
        learn_rule: bool,
        user_note: String,
    ) -> Result<FfiReceiptRecord, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .confirm_receipt_expense(
                &self.workspace_id,
                queue_id.as_deref(),
                evidence_id.as_deref(),
                &phash_hex,
                draft.into(),
                &payment_wallet_code,
                split_mixed_basket,
                learn_rule,
                &user_note,
            )?
            .into())
    }

    pub fn list_receipts(
        &self,
        start_date: Option<String>,
        end_date: Option<String>,
    ) -> Result<Vec<FfiReceiptRecord>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_receipts(
                &self.workspace_id,
                start_date.as_deref(),
                end_date.as_deref(),
            )?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn list_receipt_line_items(
        &self,
        receipt_id: String,
    ) -> Result<Vec<FfiReceiptLineItemRecord>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_receipt_line_items(&self.workspace_id, &receipt_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn list_merchant_rules(&self) -> Result<Vec<FfiMerchantCorrectionRule>, FfiError> {
        let guard = self.lock_store()?;
        Ok(guard
            .list_merchant_rules(&self.workspace_id)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn upsert_merchant_rule(
        &self,
        merchant_pattern: String,
        item_keyword: String,
        target_category_code: String,
        target_bucket: FfiBucketType,
    ) -> Result<FfiMerchantCorrectionRule, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .upsert_merchant_rule(
                &self.workspace_id,
                &merchant_pattern,
                &item_keyword,
                &target_category_code,
                target_bucket.into(),
                0,
            )?
            .into())
    }

    pub fn delete_merchant_rule(&self, rule_id: String) -> Result<bool, FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .delete_merchant_rule(&self.workspace_id, &rule_id)
            .map_err(Into::into)
    }

    pub fn compute_and_save_ai_insights(
        &self,
        anchor_date: String,
    ) -> Result<Vec<FfiAiInsightCard>, FfiError> {
        let mut guard = self.lock_store()?;
        Ok(guard
            .compute_and_save_ai_insights(&self.workspace_id, &anchor_date)?
            .into_iter()
            .map(Into::into)
            .collect())
    }

    pub fn enforce_receipt_image_retention(
        &self,
        max_age_days: i64,
        now_epoch_ms: i64,
    ) -> Result<u32, FfiError> {
        let mut guard = self.lock_store()?;
        guard
            .enforce_receipt_image_retention(&self.workspace_id, max_age_days, now_epoch_ms)
            .map_err(Into::into)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiBucketType {
    Needs,
    Wants,
    EmergencyFund,
    Investment,
    Giving,
}

impl From<BucketType> for FfiBucketType {
    fn from(v: BucketType) -> Self {
        match v {
            BucketType::Needs => Self::Needs,
            BucketType::Wants => Self::Wants,
            BucketType::EmergencyFund => Self::EmergencyFund,
            BucketType::Investment => Self::Investment,
            BucketType::Giving => Self::Giving,
        }
    }
}

impl From<FfiBucketType> for BucketType {
    fn from(v: FfiBucketType) -> Self {
        match v {
            FfiBucketType::Needs => Self::Needs,
            FfiBucketType::Wants => Self::Wants,
            FfiBucketType::EmergencyFund => Self::EmergencyFund,
            FfiBucketType::Investment => Self::Investment,
            FfiBucketType::Giving => Self::Giving,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiSalaryPreset {
    Pareto80_20,
    Classic50_30_20,
    WealthBuilder50_20_20_10,
    Starter70_20_10,
    Custom,
}

impl From<SalaryPreset> for FfiSalaryPreset {
    fn from(v: SalaryPreset) -> Self {
        match v {
            SalaryPreset::Pareto80_20 => Self::Pareto80_20,
            SalaryPreset::Classic50_30_20 => Self::Classic50_30_20,
            SalaryPreset::WealthBuilder50_20_20_10 => Self::WealthBuilder50_20_20_10,
            SalaryPreset::Starter70_20_10 => Self::Starter70_20_10,
            SalaryPreset::Custom => Self::Custom,
        }
    }
}

impl From<FfiSalaryPreset> for SalaryPreset {
    fn from(v: FfiSalaryPreset) -> Self {
        match v {
            FfiSalaryPreset::Pareto80_20 => Self::Pareto80_20,
            FfiSalaryPreset::Classic50_30_20 => Self::Classic50_30_20,
            FfiSalaryPreset::WealthBuilder50_20_20_10 => Self::WealthBuilder50_20_20_10,
            FfiSalaryPreset::Starter70_20_10 => Self::Starter70_20_10,
            FfiSalaryPreset::Custom => Self::Custom,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiBurnRateStatus {
    OnTrack,
    OnPace,
    Overspending,
}

impl From<BurnRateStatus> for FfiBurnRateStatus {
    fn from(v: BurnRateStatus) -> Self {
        match v {
            BurnRateStatus::OnTrack => Self::OnTrack,
            BurnRateStatus::OnPace => Self::OnPace,
            BurnRateStatus::Overspending => Self::Overspending,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiBillStatus {
    Paid,
    Upcoming,
    Overdue,
}

impl From<RecurringBillStatus> for FfiBillStatus {
    fn from(v: RecurringBillStatus) -> Self {
        match v {
            RecurringBillStatus::Paid => Self::Paid,
            RecurringBillStatus::Upcoming => Self::Upcoming,
            RecurringBillStatus::Overdue => Self::Overdue,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiSyncState {
    Pending,
    Synced,
    Conflict,
}

impl From<SyncState> for FfiSyncState {
    fn from(v: SyncState) -> Self {
        match v {
            SyncState::Pending => Self::Pending,
            SyncState::Synced => Self::Synced,
            SyncState::Conflict => Self::Conflict,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBucketInput {
    pub bucket_type: FfiBucketType,
    pub label: String,
    pub percent: u8,
}

impl From<FfiBucketInput> for BucketInput {
    fn from(v: FfiBucketInput) -> Self {
        Self::new(v.bucket_type.into(), v.label, v.percent)
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiAllocationBucket {
    pub id: String,
    pub bucket_type: FfiBucketType,
    pub label: String,
    pub percent: u8,
    pub allocated_minor: i64,
    pub sort_order: i64,
    pub sync_state: FfiSyncState,
}

impl From<AllocationBucket> for FfiAllocationBucket {
    fn from(v: AllocationBucket) -> Self {
        Self {
            id: v.id,
            bucket_type: v.bucket_type.into(),
            label: v.label,
            percent: v.percent,
            allocated_minor: v.allocated_minor,
            sort_order: v.sort_order,
            sync_state: v.sync_state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiSalaryPlan {
    pub id: String,
    pub workspace_id: String,
    pub net_income_minor: i64,
    pub side_income_minor: i64,
    pub total_income_minor: i64,
    pub preset: FfiSalaryPreset,
    pub payday_day: u32,
    pub ef_multiplier_months: u32,
    pub auto_cascade_ef: bool,
    pub buckets: Vec<FfiAllocationBucket>,
    pub updated_at_epoch_ms: i64,
    pub sync_state: FfiSyncState,
}

impl From<SalaryPlan> for FfiSalaryPlan {
    fn from(v: SalaryPlan) -> Self {
        Self {
            id: v.id,
            workspace_id: v.workspace_id,
            net_income_minor: v.net_income_minor,
            side_income_minor: v.side_income_minor,
            total_income_minor: v.total_income_minor,
            preset: v.preset.into(),
            payday_day: v.payday_day,
            ef_multiplier_months: v.ef_multiplier_months,
            auto_cascade_ef: v.auto_cascade_ef,
            buckets: v.buckets.into_iter().map(Into::into).collect(),
            updated_at_epoch_ms: v.updated_at_epoch_ms,
            sync_state: v.sync_state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCategoryBucketMap {
    pub workspace_id: String,
    pub account_code: String,
    pub account_name: String,
    pub bucket_type: FfiBucketType,
    pub sync_state: FfiSyncState,
}

impl From<CategoryBucketMapping> for FfiCategoryBucketMap {
    fn from(v: CategoryBucketMapping) -> Self {
        Self {
            workspace_id: v.workspace_id,
            account_code: v.account_code,
            account_name: v.account_name,
            bucket_type: v.bucket_type.into(),
            sync_state: v.sync_state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiEmergencyFundStatus {
    pub baseline_needs_minor: i64,
    pub used_rolling_average: bool,
    pub multiplier_months: u32,
    pub target_minor: i64,
    pub current_minor: i64,
    pub remaining_minor: i64,
    pub progress_bps: Option<i64>,
    pub months_covered_tenths: Option<i64>,
    pub estimated_months_to_full: Option<i64>,
    pub is_funded: bool,
    pub recommend_cascade_to_investment: bool,
}

impl From<EmergencyFundStatus> for FfiEmergencyFundStatus {
    fn from(v: EmergencyFundStatus) -> Self {
        Self {
            baseline_needs_minor: v.baseline_needs_minor,
            used_rolling_average: v.used_rolling_average,
            multiplier_months: v.multiplier_months,
            target_minor: v.target_minor,
            current_minor: v.current_minor,
            remaining_minor: v.remaining_minor,
            progress_bps: v.progress_bps,
            months_covered_tenths: v.months_covered_tenths,
            estimated_months_to_full: v.estimated_months_to_full,
            is_funded: v.is_funded,
            recommend_cascade_to_investment: v.recommend_cascade_to_investment,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiPaydayCycle {
    pub cycle_label: String,
    pub start_date: String,
    pub end_date: String,
    pub payday_day: u32,
    pub total_days: i64,
    pub elapsed_days: i64,
    pub remaining_days: i64,
}

impl From<PaydayCycleRange> for FfiPaydayCycle {
    fn from(v: PaydayCycleRange) -> Self {
        Self {
            cycle_label: v.cycle_label,
            start_date: v.start_date,
            end_date: v.end_date,
            payday_day: v.payday_day,
            total_days: v.total_days,
            elapsed_days: v.elapsed_days,
            remaining_days: v.remaining_days,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiLivingCostSummary {
    pub net_income_minor: i64,
    pub living_budget_minor: i64,
    pub needs_budget_minor: i64,
    pub wants_budget_minor: i64,
    pub emergency_budget_minor: i64,
    pub investment_budget_minor: i64,
    pub needs_spent_minor: i64,
    pub wants_spent_minor: i64,
    pub giving_spent_minor: i64,
    pub living_cost_minor: i64,
    pub emergency_contributed_minor: i64,
    pub investment_contributed_minor: i64,
    pub daily_baseline_allowance_minor: i64,
    pub daily_safe_to_spend_minor: i64,
    pub burn_rate_bps: Option<i64>,
    pub burn_rate_status: FfiBurnRateStatus,
    pub net_surplus_minor: i64,
    pub net_savings_rate_bps: Option<i64>,
}

impl From<LivingCostSummary> for FfiLivingCostSummary {
    fn from(v: LivingCostSummary) -> Self {
        Self {
            net_income_minor: v.net_income_minor,
            living_budget_minor: v.living_budget_minor,
            needs_budget_minor: v.needs_budget_minor,
            wants_budget_minor: v.wants_budget_minor,
            emergency_budget_minor: v.emergency_budget_minor,
            investment_budget_minor: v.investment_budget_minor,
            needs_spent_minor: v.needs_spent_minor,
            wants_spent_minor: v.wants_spent_minor,
            giving_spent_minor: v.giving_spent_minor,
            living_cost_minor: v.living_cost_minor,
            emergency_contributed_minor: v.emergency_contributed_minor,
            investment_contributed_minor: v.investment_contributed_minor,
            daily_baseline_allowance_minor: v.daily_baseline_allowance_minor,
            daily_safe_to_spend_minor: v.daily_safe_to_spend_minor,
            burn_rate_bps: v.burn_rate_bps,
            burn_rate_status: v.burn_rate_status.into(),
            net_surplus_minor: v.net_surplus_minor,
            net_savings_rate_bps: v.net_savings_rate_bps,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiDailySpendPoint {
    pub date: String,
    pub day_index: i64,
    pub living_spent_minor: i64,
    pub allowance_minor: i64,
    pub tx_count: i64,
}

impl From<DailySpendPoint> for FfiDailySpendPoint {
    fn from(v: DailySpendPoint) -> Self {
        Self {
            date: v.date,
            day_index: v.day_index,
            living_spent_minor: v.living_spent_minor,
            allowance_minor: v.allowance_minor,
            tx_count: v.tx_count,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiShareSlice {
    pub key: String,
    pub label: String,
    pub amount_minor: i64,
    pub share_of_spend_bps: i64,
    pub share_of_income_bps: Option<i64>,
}

impl From<ShareSlice> for FfiShareSlice {
    fn from(v: ShareSlice) -> Self {
        Self {
            key: v.key,
            label: v.label,
            amount_minor: v.amount_minor,
            share_of_spend_bps: v.share_of_spend_bps,
            share_of_income_bps: v.share_of_income_bps,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBucketPacingItem {
    pub bucket_type: FfiBucketType,
    pub label: String,
    pub budget_minor: i64,
    pub spent_minor: i64,
    pub utilization_bps: Option<i64>,
    pub overage_minor: i64,
    pub is_over_budget: bool,
}

impl From<BucketPacingItem> for FfiBucketPacingItem {
    fn from(v: BucketPacingItem) -> Self {
        Self {
            bucket_type: v.bucket_type.into(),
            label: v.label,
            budget_minor: v.budget_minor,
            spent_minor: v.spent_minor,
            utilization_bps: v.utilization_bps,
            overage_minor: v.overage_minor,
            is_over_budget: v.is_over_budget,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRecurringBillView {
    pub reminder_id: String,
    pub title: String,
    pub amount_minor: i64,
    pub wallet_code: String,
    pub category_code: String,
    pub due_date: String,
    pub window_start_day: i64,
    pub window_end_day: i64,
    pub status: FfiBillStatus,
}

impl From<RecurringBillView> for FfiRecurringBillView {
    fn from(v: RecurringBillView) -> Self {
        Self {
            reminder_id: v.reminder_id,
            title: v.title,
            amount_minor: v.amount_minor,
            wallet_code: v.wallet_code,
            category_code: v.category_code,
            due_date: v.due_date,
            window_start_day: v.window_start_day,
            window_end_day: v.window_end_day,
            status: v.status.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiPersonalAnalytics {
    pub workspace_id: String,
    pub cycle: FfiPaydayCycle,
    pub plan: Option<FfiSalaryPlan>,
    pub summary: FfiLivingCostSummary,
    pub emergency_fund: FfiEmergencyFundStatus,
    pub payday_split_executed: bool,
    pub daily_series: Vec<FfiDailySpendPoint>,
    pub category_slices: Vec<FfiShareSlice>,
    pub bucket_slices: Vec<FfiShareSlice>,
    pub bucket_pacing: Vec<FfiBucketPacingItem>,
    pub recurring_bills: Vec<FfiRecurringBillView>,
}

impl From<PersonalAnalytics> for FfiPersonalAnalytics {
    fn from(v: PersonalAnalytics) -> Self {
        Self {
            workspace_id: v.workspace_id,
            cycle: v.cycle.into(),
            plan: v.plan.map(Into::into),
            summary: v.summary.into(),
            emergency_fund: v.emergency_fund.into(),
            payday_split_executed: v.payday_split_executed,
            daily_series: v.daily_series.into_iter().map(Into::into).collect(),
            category_slices: v.category_slices.into_iter().map(Into::into).collect(),
            bucket_slices: v.bucket_slices.into_iter().map(Into::into).collect(),
            bucket_pacing: v.bucket_pacing.into_iter().map(Into::into).collect(),
            recurring_bills: v.recurring_bills.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiMonthlyTrendPoint {
    pub cycle_label: String,
    pub income_minor: i64,
    pub living_cost_minor: i64,
    pub saved_invested_minor: i64,
}

impl From<MonthlyTrendPoint> for FfiMonthlyTrendPoint {
    fn from(v: MonthlyTrendPoint) -> Self {
        Self {
            cycle_label: v.cycle_label,
            income_minor: v.income_minor,
            living_cost_minor: v.living_cost_minor,
            saved_invested_minor: v.saved_invested_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiMonthlyRecap {
    pub workspace_id: String,
    pub workspace_name: String,
    pub currency: String,
    pub cycle: FfiPaydayCycle,
    pub net_income_minor: i64,
    pub baseline_needs_minor: i64,
    pub wants_and_giving_minor: i64,
    pub total_living_cost_minor: i64,
    pub daily_average_spend_minor: i64,
    pub highest_spend_date: Option<String>,
    pub highest_spend_minor: i64,
    pub emergency_allocated_minor: i64,
    pub emergency_actual_minor: i64,
    pub investment_allocated_minor: i64,
    pub investment_actual_minor: i64,
    pub net_surplus_minor: i64,
    pub net_savings_rate_bps: Option<i64>,
    pub trends: Vec<FfiMonthlyTrendPoint>,
}

impl From<MonthlyRecap> for FfiMonthlyRecap {
    fn from(v: MonthlyRecap) -> Self {
        Self {
            workspace_id: v.workspace_id,
            workspace_name: v.workspace_name,
            currency: v.currency,
            cycle: v.cycle.into(),
            net_income_minor: v.net_income_minor,
            baseline_needs_minor: v.baseline_needs_minor,
            wants_and_giving_minor: v.wants_and_giving_minor,
            total_living_cost_minor: v.total_living_cost_minor,
            daily_average_spend_minor: v.daily_average_spend_minor,
            highest_spend_date: v.highest_spend_date,
            highest_spend_minor: v.highest_spend_minor,
            emergency_allocated_minor: v.emergency_allocated_minor,
            emergency_actual_minor: v.emergency_actual_minor,
            investment_allocated_minor: v.investment_allocated_minor,
            investment_actual_minor: v.investment_actual_minor,
            net_surplus_minor: v.net_surplus_minor,
            net_savings_rate_bps: v.net_savings_rate_bps,
            trends: v.trends.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiPersonalSyncSummary {
    pub package_id: String,
    pub salary_plan_updated: bool,
    pub category_maps_applied: u64,
    pub bills_applied: u64,
    pub receipts_applied: u64,
    pub rules_applied: u64,
    pub duplicate_skipped: u64,
    pub conflicts: u64,
}

impl From<PersonalSyncSummary> for FfiPersonalSyncSummary {
    fn from(v: PersonalSyncSummary) -> Self {
        Self {
            package_id: v.package_id,
            salary_plan_updated: v.salary_plan_updated,
            category_maps_applied: u64::try_from(v.category_maps_applied).unwrap_or(0),
            bills_applied: u64::try_from(v.bills_applied).unwrap_or(0),
            receipts_applied: u64::try_from(v.receipts_applied).unwrap_or(0),
            rules_applied: u64::try_from(v.rules_applied).unwrap_or(0),
            duplicate_skipped: u64::try_from(v.duplicate_skipped).unwrap_or(0),
            conflicts: u64::try_from(v.conflicts).unwrap_or(0),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiReceiptServiceType {
    RideHailing,
    PublicTransit,
    FoodDelivery,
    Dining,
    Grocery,
    Utility,
    Other,
}

impl From<ReceiptServiceType> for FfiReceiptServiceType {
    fn from(v: ReceiptServiceType) -> Self {
        match v {
            ReceiptServiceType::RideHailing => Self::RideHailing,
            ReceiptServiceType::PublicTransit => Self::PublicTransit,
            ReceiptServiceType::FoodDelivery => Self::FoodDelivery,
            ReceiptServiceType::Dining => Self::Dining,
            ReceiptServiceType::Grocery => Self::Grocery,
            ReceiptServiceType::Utility => Self::Utility,
            ReceiptServiceType::Other => Self::Other,
        }
    }
}

impl From<FfiReceiptServiceType> for ReceiptServiceType {
    fn from(v: FfiReceiptServiceType) -> Self {
        match v {
            FfiReceiptServiceType::RideHailing => Self::RideHailing,
            FfiReceiptServiceType::PublicTransit => Self::PublicTransit,
            FfiReceiptServiceType::FoodDelivery => Self::FoodDelivery,
            FfiReceiptServiceType::Dining => Self::Dining,
            FfiReceiptServiceType::Grocery => Self::Grocery,
            FfiReceiptServiceType::Utility => Self::Utility,
            FfiReceiptServiceType::Other => Self::Other,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiReceiptTxType {
    Expense,
    WalletTopup,
    Refund,
}

impl From<ReceiptTxType> for FfiReceiptTxType {
    fn from(v: ReceiptTxType) -> Self {
        match v {
            ReceiptTxType::Expense => Self::Expense,
            ReceiptTxType::WalletTopup => Self::WalletTopup,
            ReceiptTxType::Refund => Self::Refund,
        }
    }
}

impl From<FfiReceiptTxType> for ReceiptTxType {
    fn from(v: FfiReceiptTxType) -> Self {
        match v {
            FfiReceiptTxType::Expense => Self::Expense,
            FfiReceiptTxType::WalletTopup => Self::WalletTopup,
            FfiReceiptTxType::Refund => Self::Refund,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiReceiptSource {
    Manual,
    AiOnDevice,
    AiCloudHybrid,
    OsShare,
}

impl From<ReceiptSource> for FfiReceiptSource {
    fn from(v: ReceiptSource) -> Self {
        match v {
            ReceiptSource::Manual => Self::Manual,
            ReceiptSource::AiOnDevice => Self::AiOnDevice,
            ReceiptSource::AiCloudHybrid => Self::AiCloudHybrid,
            ReceiptSource::OsShare => Self::OsShare,
        }
    }
}

impl From<FfiReceiptSource> for ReceiptSource {
    fn from(v: FfiReceiptSource) -> Self {
        match v {
            FfiReceiptSource::Manual => Self::Manual,
            FfiReceiptSource::AiOnDevice => Self::AiOnDevice,
            FfiReceiptSource::AiCloudHybrid => Self::AiCloudHybrid,
            FfiReceiptSource::OsShare => Self::OsShare,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiReceiptMathStatus {
    MathVerified,
    RoundingAdjusted,
    NeedsReview,
}

impl From<ReceiptMathStatus> for FfiReceiptMathStatus {
    fn from(v: ReceiptMathStatus) -> Self {
        match v {
            ReceiptMathStatus::MathVerified => Self::MathVerified,
            ReceiptMathStatus::RoundingAdjusted => Self::RoundingAdjusted,
            ReceiptMathStatus::NeedsReview => Self::NeedsReview,
        }
    }
}

impl From<FfiReceiptMathStatus> for ReceiptMathStatus {
    fn from(v: FfiReceiptMathStatus) -> Self {
        match v {
            FfiReceiptMathStatus::MathVerified => Self::MathVerified,
            FfiReceiptMathStatus::RoundingAdjusted => Self::RoundingAdjusted,
            FfiReceiptMathStatus::NeedsReview => Self::NeedsReview,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiReceiptQueueStatus {
    Pending,
    Extracting,
    ReadyForReview,
    Confirmed,
    Failed,
}

impl From<ReceiptQueueStatus> for FfiReceiptQueueStatus {
    fn from(v: ReceiptQueueStatus) -> Self {
        match v {
            ReceiptQueueStatus::Pending => Self::Pending,
            ReceiptQueueStatus::Extracting => Self::Extracting,
            ReceiptQueueStatus::ReadyForReview => Self::ReadyForReview,
            ReceiptQueueStatus::Confirmed => Self::Confirmed,
            ReceiptQueueStatus::Failed => Self::Failed,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiAiInsightKind {
    DeliveryFeeLeakage,
    CommuteOptimization,
    EmergencyFundDrift,
    AllocationHealth,
}

impl From<AiInsightKind> for FfiAiInsightKind {
    fn from(v: AiInsightKind) -> Self {
        match v {
            AiInsightKind::DeliveryFeeLeakage => Self::DeliveryFeeLeakage,
            AiInsightKind::CommuteOptimization => Self::CommuteOptimization,
            AiInsightKind::EmergencyFundDrift => Self::EmergencyFundDrift,
            AiInsightKind::AllocationHealth => Self::AllocationHealth,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum FfiAiInsightSeverity {
    Good,
    Info,
    Warning,
}

impl From<AiInsightSeverity> for FfiAiInsightSeverity {
    fn from(v: AiInsightSeverity) -> Self {
        match v {
            AiInsightSeverity::Good => Self::Good,
            AiInsightSeverity::Info => Self::Info,
            AiInsightSeverity::Warning => Self::Warning,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReceiptLineItemDraft {
    pub name: String,
    pub qty_milli: i64,
    pub unit_price_minor: i64,
    pub discount_minor: i64,
    pub line_total_minor: i64,
    pub bucket_type: FfiBucketType,
    pub account_code: String,
}

impl From<ReceiptLineItemDraft> for FfiReceiptLineItemDraft {
    fn from(v: ReceiptLineItemDraft) -> Self {
        Self {
            name: v.name,
            qty_milli: v.qty_milli,
            unit_price_minor: v.unit_price_minor,
            discount_minor: v.discount_minor,
            line_total_minor: v.line_total_minor,
            bucket_type: v.bucket_type.into(),
            account_code: v.account_code,
        }
    }
}

impl From<FfiReceiptLineItemDraft> for ReceiptLineItemDraft {
    fn from(v: FfiReceiptLineItemDraft) -> Self {
        Self {
            name: v.name,
            qty_milli: v.qty_milli,
            unit_price_minor: v.unit_price_minor,
            discount_minor: v.discount_minor,
            line_total_minor: v.line_total_minor,
            bucket_type: v.bucket_type.into(),
            account_code: v.account_code,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiFeeBreakdown {
    pub subtotal_minor: i64,
    pub tax_minor: i64,
    pub service_fee_minor: i64,
    pub delivery_fee_minor: i64,
    pub platform_fee_minor: i64,
    pub tip_minor: i64,
    pub discount_minor: i64,
    pub rounding_minor: i64,
}

impl From<FeeBreakdown> for FfiFeeBreakdown {
    fn from(v: FeeBreakdown) -> Self {
        Self {
            subtotal_minor: v.subtotal_minor,
            tax_minor: v.tax_minor,
            service_fee_minor: v.service_fee_minor,
            delivery_fee_minor: v.delivery_fee_minor,
            platform_fee_minor: v.platform_fee_minor,
            tip_minor: v.tip_minor,
            discount_minor: v.discount_minor,
            rounding_minor: v.rounding_minor,
        }
    }
}

impl From<FfiFeeBreakdown> for FeeBreakdown {
    fn from(v: FfiFeeBreakdown) -> Self {
        Self {
            subtotal_minor: v.subtotal_minor,
            tax_minor: v.tax_minor,
            service_fee_minor: v.service_fee_minor,
            delivery_fee_minor: v.delivery_fee_minor,
            platform_fee_minor: v.platform_fee_minor,
            tip_minor: v.tip_minor,
            discount_minor: v.discount_minor,
            rounding_minor: v.rounding_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiFieldConfidenceScores {
    pub total_bps: u32,
    pub merchant_bps: u32,
    pub date_bps: u32,
    pub items_bps: u32,
    pub overall_bps: u32,
}

impl From<FieldConfidenceScores> for FfiFieldConfidenceScores {
    fn from(v: FieldConfidenceScores) -> Self {
        Self {
            total_bps: v.total_bps,
            merchant_bps: v.merchant_bps,
            date_bps: v.date_bps,
            items_bps: v.items_bps,
            overall_bps: v.overall_bps,
        }
    }
}

impl From<FfiFieldConfidenceScores> for FieldConfidenceScores {
    fn from(v: FfiFieldConfidenceScores) -> Self {
        Self::compute(v.total_bps, v.merchant_bps, v.date_bps, v.items_bps)
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiExtractedReceipt {
    pub service_type: FfiReceiptServiceType,
    pub tx_type: FfiReceiptTxType,
    pub merchant: String,
    pub order_id: String,
    pub occurred_date: String,
    pub occurred_time: Option<String>,
    pub payment_method: String,
    pub route_summary: String,
    pub line_items: Vec<FfiReceiptLineItemDraft>,
    pub fees: FfiFeeBreakdown,
    pub grand_total_minor: i64,
    pub confidence: FfiFieldConfidenceScores,
    pub math_status: FfiReceiptMathStatus,
    pub math_delta_minor: i64,
    pub source: FfiReceiptSource,
    pub raw_text_redacted: String,
    pub detected_pii_count: u32,
    pub default_category_code: String,
    pub default_bucket: FfiBucketType,
    pub is_edc_slip_only: bool,
}

impl From<ExtractedReceiptDto> for FfiExtractedReceipt {
    fn from(v: ExtractedReceiptDto) -> Self {
        Self {
            service_type: v.service_type.into(),
            tx_type: v.tx_type.into(),
            merchant: v.merchant,
            order_id: v.order_id,
            occurred_date: v.occurred_date,
            occurred_time: v.occurred_time,
            payment_method: v.payment_method,
            route_summary: v.route_summary,
            line_items: v.line_items.into_iter().map(Into::into).collect(),
            fees: v.fees.into(),
            grand_total_minor: v.grand_total_minor,
            confidence: v.confidence.into(),
            math_status: v.math_status.into(),
            math_delta_minor: v.math_delta_minor,
            source: v.source.into(),
            raw_text_redacted: v.raw_text_redacted,
            detected_pii_count: v.detected_pii_count,
            default_category_code: v.default_category_code,
            default_bucket: v.default_bucket.into(),
            is_edc_slip_only: v.is_edc_slip_only,
        }
    }
}

impl From<FfiExtractedReceipt> for ExtractedReceiptDto {
    fn from(v: FfiExtractedReceipt) -> Self {
        Self {
            service_type: v.service_type.into(),
            tx_type: v.tx_type.into(),
            merchant: v.merchant,
            order_id: v.order_id,
            occurred_date: v.occurred_date,
            occurred_time: v.occurred_time,
            payment_method: v.payment_method,
            route_summary: v.route_summary,
            line_items: v.line_items.into_iter().map(Into::into).collect(),
            fees: v.fees.into(),
            grand_total_minor: v.grand_total_minor,
            confidence: v.confidence.into(),
            math_status: v.math_status.into(),
            math_delta_minor: v.math_delta_minor,
            source: v.source.into(),
            raw_text_redacted: v.raw_text_redacted,
            detected_pii_count: v.detected_pii_count,
            default_category_code: v.default_category_code,
            default_bucket: v.default_bucket.into(),
            is_edc_slip_only: v.is_edc_slip_only,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiMerchantCorrectionRule {
    pub id: String,
    pub workspace_id: String,
    pub merchant_pattern: String,
    pub item_keyword: String,
    pub target_category_code: String,
    pub target_bucket: FfiBucketType,
    pub hit_count: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: FfiSyncState,
}

impl From<MerchantCorrectionRule> for FfiMerchantCorrectionRule {
    fn from(v: MerchantCorrectionRule) -> Self {
        Self {
            id: v.id,
            workspace_id: v.workspace_id,
            merchant_pattern: v.merchant_pattern,
            item_keyword: v.item_keyword,
            target_category_code: v.target_category_code,
            target_bucket: v.target_bucket.into(),
            hit_count: v.hit_count,
            updated_at_epoch_ms: v.updated_at_epoch_ms,
            sync_state: v.sync_state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiDuplicateMatch {
    pub receipt_id: String,
    pub match_reason: String,
    pub merchant: String,
    pub grand_total_minor: i64,
    pub occurred_date: String,
}

impl From<DuplicateMatch> for FfiDuplicateMatch {
    fn from(v: DuplicateMatch) -> Self {
        Self {
            receipt_id: v.receipt_id,
            match_reason: v.match_reason,
            merchant: v.merchant,
            grand_total_minor: v.grand_total_minor,
            occurred_date: v.occurred_date,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiBucketSplitTotal {
    pub bucket_type: FfiBucketType,
    pub account_code: String,
    pub amount_minor: i64,
    pub item_count: u64,
}

impl From<BucketSplitTotal> for FfiBucketSplitTotal {
    fn from(v: BucketSplitTotal) -> Self {
        Self {
            bucket_type: v.bucket_type.into(),
            account_code: v.account_code,
            amount_minor: v.amount_minor,
            item_count: u64::try_from(v.item_count).unwrap_or(0),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReceiptImpactPreview {
    pub target_bucket: FfiBucketType,
    pub before_utilization_bps: Option<i64>,
    pub after_utilization_bps: Option<i64>,
    pub before_safe_to_spend_minor: i64,
    pub after_safe_to_spend_minor: i64,
    pub before_bri_bps: Option<i64>,
    pub after_bri_bps: Option<i64>,
    pub pushes_over_pace: bool,
    pub excluded_as_transfer: bool,
    pub split_totals: Vec<FfiBucketSplitTotal>,
}

impl From<ReceiptImpactPreview> for FfiReceiptImpactPreview {
    fn from(v: ReceiptImpactPreview) -> Self {
        Self {
            target_bucket: v.target_bucket.into(),
            before_utilization_bps: v.before_utilization_bps,
            after_utilization_bps: v.after_utilization_bps,
            before_safe_to_spend_minor: v.before_safe_to_spend_minor,
            after_safe_to_spend_minor: v.after_safe_to_spend_minor,
            before_bri_bps: v.before_bri_bps,
            after_bri_bps: v.after_bri_bps,
            pushes_over_pace: v.pushes_over_pace,
            excluded_as_transfer: v.excluded_as_transfer,
            split_totals: v.split_totals.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReceiptRecord {
    pub id: String,
    pub workspace_id: String,
    pub evidence_id: Option<String>,
    pub order_id: String,
    pub phash_hex: String,
    pub merchant: String,
    pub service_type: FfiReceiptServiceType,
    pub tx_type: FfiReceiptTxType,
    pub source: FfiReceiptSource,
    pub occurred_date: String,
    pub occurred_time: Option<String>,
    pub payment_method: String,
    pub route_summary: String,
    pub fees: FfiFeeBreakdown,
    pub grand_total_minor: i64,
    pub math_status: FfiReceiptMathStatus,
    pub math_delta_minor: i64,
    pub confidence_bps: u32,
    pub raw_text_redacted: String,
    pub journal_id: Option<String>,
    pub created_at_epoch_ms: i64,
    pub sync_state: FfiSyncState,
}

impl From<ReceiptRecord> for FfiReceiptRecord {
    fn from(v: ReceiptRecord) -> Self {
        Self {
            id: v.id,
            workspace_id: v.workspace_id,
            evidence_id: v.evidence_id,
            order_id: v.order_id,
            phash_hex: v.phash_hex,
            merchant: v.merchant,
            service_type: v.service_type.into(),
            tx_type: v.tx_type.into(),
            source: v.source.into(),
            occurred_date: v.occurred_date,
            occurred_time: v.occurred_time,
            payment_method: v.payment_method,
            route_summary: v.route_summary,
            fees: v.fees.into(),
            grand_total_minor: v.grand_total_minor,
            math_status: v.math_status.into(),
            math_delta_minor: v.math_delta_minor,
            confidence_bps: v.confidence_bps,
            raw_text_redacted: v.raw_text_redacted,
            journal_id: v.journal_id,
            created_at_epoch_ms: v.created_at_epoch_ms,
            sync_state: v.sync_state.into(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReceiptLineItemRecord {
    pub id: String,
    pub receipt_id: String,
    pub line_no: i64,
    pub name: String,
    pub qty_milli: i64,
    pub unit_price_minor: i64,
    pub discount_minor: i64,
    pub line_total_minor: i64,
    pub bucket_type: FfiBucketType,
    pub account_code: String,
    pub child_journal_id: Option<String>,
}

impl From<ReceiptLineItemRecord> for FfiReceiptLineItemRecord {
    fn from(v: ReceiptLineItemRecord) -> Self {
        Self {
            id: v.id,
            receipt_id: v.receipt_id,
            line_no: v.line_no,
            name: v.name,
            qty_milli: v.qty_milli,
            unit_price_minor: v.unit_price_minor,
            discount_minor: v.discount_minor,
            line_total_minor: v.line_total_minor,
            bucket_type: v.bucket_type.into(),
            account_code: v.account_code,
            child_journal_id: v.child_journal_id,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiReceiptQueueItem {
    pub id: String,
    pub workspace_id: String,
    pub evidence_id: Option<String>,
    pub source: FfiReceiptSource,
    pub status: FfiReceiptQueueStatus,
    pub phash_hex: String,
    pub extracted: Option<FfiExtractedReceipt>,
    pub error_message: String,
    pub created_at_epoch_ms: i64,
}

impl From<ReceiptQueueItem> for FfiReceiptQueueItem {
    fn from(v: ReceiptQueueItem) -> Self {
        Self {
            id: v.id,
            workspace_id: v.workspace_id,
            evidence_id: v.evidence_id,
            source: v.source.into(),
            status: v.status.into(),
            phash_hex: v.phash_hex,
            extracted: v.extracted.map(Into::into),
            error_message: v.error_message,
            created_at_epoch_ms: v.created_at_epoch_ms,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiAiInsightCard {
    pub id: String,
    pub cycle_label: String,
    pub kind: FfiAiInsightKind,
    pub severity: FfiAiInsightSeverity,
    pub title: String,
    pub summary: String,
    pub primary_metric_label: String,
    pub primary_metric_minor: i64,
    pub facts_json: String,
}

impl From<AiInsightCard> for FfiAiInsightCard {
    fn from(v: AiInsightCard) -> Self {
        Self {
            id: v.id,
            cycle_label: v.cycle_label,
            kind: v.kind.into(),
            severity: v.severity.into(),
            title: v.title,
            summary: v.summary,
            primary_metric_label: v.primary_metric_label,
            primary_metric_minor: v.primary_metric_minor,
            facts_json: v.facts_json,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRedactionResult {
    pub redacted_text: String,
    pub redacted_count: u32,
}

#[uniffi::export]
pub fn preview_indonesian_receipt(
    raw_ocr_text: String,
    source: FfiReceiptSource,
    fallback_date: String,
) -> FfiExtractedReceipt {
    parse_indonesian_receipt(&raw_ocr_text, source.into(), &fallback_date, &[]).into()
}

#[uniffi::export]
pub fn validate_receipt_draft_math(draft: FfiExtractedReceipt) -> FfiExtractedReceipt {
    let mut core: ExtractedReceiptDto = draft.into();
    validate_receipt_math(&mut core);
    core.into()
}

#[uniffi::export]
pub fn redact_pii_preview(raw_text: String) -> FfiRedactionResult {
    let (redacted_text, redacted_count) = redact_pii_indonesian(&raw_text);
    FfiRedactionResult {
        redacted_text,
        redacted_count,
    }
}

#[uniffi::export]
pub fn compute_phash_hamming(hash_a: String, hash_b: String) -> Option<u32> {
    hamming_distance_hex(&hash_a, &hash_b)
}

#[uniffi::export]
pub fn preview_salary_split(
    total_income_minor: i64,
    preset: FfiSalaryPreset,
    custom_buckets: Vec<FfiBucketInput>,
    cascade_ef_to_investment: bool,
) -> Result<Vec<FfiAllocationBucket>, FfiError> {
    let core_preset: SalaryPreset = preset.into();
    let inputs: Vec<BucketInput> = if core_preset == SalaryPreset::Custom {
        custom_buckets.into_iter().map(Into::into).collect()
    } else {
        preset_buckets(core_preset, cascade_ef_to_investment)
    };
    Ok(allocate_salary_hamilton(total_income_minor, &inputs)?
        .into_iter()
        .map(Into::into)
        .collect())
}

#[uniffi::export]
pub fn parse_voice_expense(transcript: String) -> Result<FfiVoiceExpenseDraft, FfiError> {
    Ok(parse_voice_expense_text(&transcript)?.into())
}

#[uniffi::export]
pub fn preview_opportunity_cost_fv(principal_minor: i64, annual_rate_bps: i64, years: u32) -> i64 {
    compute_opportunity_cost_fv_minor(principal_minor, annual_rate_bps, years)
}

#[uniffi::export]
pub fn preview_future_value(
    initial_minor: i64,
    monthly_contrib_minor: i64,
    annual_return_bps: i64,
    inflation_bps: i64,
    years: u32,
) -> FfiFutureValueProjection {
    compute_future_value_projection(
        initial_minor,
        monthly_contrib_minor,
        annual_return_bps,
        inflation_bps,
        years,
    )
    .into()
}

#[uniffi::export]
#[allow(clippy::too_many_arguments)]
pub fn preview_monte_carlo(
    seed: u32,
    initial_minor: i64,
    monthly_income_minor: i64,
    monthly_expense_mean_minor: i64,
    monthly_expense_std_minor: i64,
    annual_return_bps: i64,
    annual_return_vol_bps: i64,
    months: u32,
    goal_minor: i64,
    runs: u32,
) -> FfiMonteCarloResult {
    run_seeded_monte_carlo(
        seed,
        initial_minor,
        monthly_income_minor,
        monthly_expense_mean_minor,
        monthly_expense_std_minor,
        annual_return_bps,
        annual_return_vol_bps,
        months,
        goal_minor,
        runs,
    )
    .into()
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
