use serde::{Deserialize, Serialize};
use thiserror::Error;

#[derive(Debug, Error)]
pub enum CoreError {
    #[error("Validasi gagal: {0}")]
    Validation(String),
    #[error("Konflik data: {0}")]
    Conflict(String),
    #[error("Tidak ditemukan: {0}")]
    NotFound(String),
    #[error("Periode terkunci: {0}")]
    PeriodLocked(String),
    #[error("Workspace tidak cocok: {0}")]
    WorkspaceMismatch(String),
    #[error("Kriptografi atau integritas gagal: {0}")]
    Crypto(String),
    #[error("Penyimpanan gagal: {0}")]
    Storage(String),
    #[error("Pertukaran berkas gagal: {0}")]
    Exchange(String),
}

impl From<rusqlite::Error> for CoreError {
    fn from(err: rusqlite::Error) -> Self {
        Self::Storage(err.to_string())
    }
}

impl From<std::io::Error> for CoreError {
    fn from(err: std::io::Error) -> Self {
        Self::Storage(err.to_string())
    }
}

impl From<serde_json::Error> for CoreError {
    fn from(err: serde_json::Error) -> Self {
        Self::Exchange(err.to_string())
    }
}

pub type CoreResult<T> = Result<T, CoreError>;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum WorkspaceMode {
    Personal,
    Business,
}

impl WorkspaceMode {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Personal => "personal",
            Self::Business => "business",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "personal" => Ok(Self::Personal),
            "business" => Ok(Self::Business),
            _ => Err(CoreError::Validation(format!(
                "Mode workspace tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Workspace {
    pub id: String,
    pub name: String,
    pub mode: WorkspaceMode,
    pub currency: String,
    pub timezone: String,
    pub entity_id: Option<String>,
    pub created_at_utc: String,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AccountKind {
    Asset,
    Liability,
    Equity,
    Revenue,
    Expense,
}

impl AccountKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Asset => "asset",
            Self::Liability => "liability",
            Self::Equity => "equity",
            Self::Revenue => "revenue",
            Self::Expense => "expense",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "asset" => Ok(Self::Asset),
            "liability" => Ok(Self::Liability),
            "equity" => Ok(Self::Equity),
            "revenue" => Ok(Self::Revenue),
            "expense" => Ok(Self::Expense),
            _ => Err(CoreError::Validation(format!(
                "Jenis akun tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AccountSubtype {
    Cash,
    Bank,
    Ewallet,
    CreditCard,
    Receivable,
    Payable,
    General,
}

impl AccountSubtype {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Cash => "cash",
            Self::Bank => "bank",
            Self::Ewallet => "ewallet",
            Self::CreditCard => "credit_card",
            Self::Receivable => "receivable",
            Self::Payable => "payable",
            Self::General => "general",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "cash" => Ok(Self::Cash),
            "bank" => Ok(Self::Bank),
            "ewallet" => Ok(Self::Ewallet),
            "credit_card" => Ok(Self::CreditCard),
            "receivable" => Ok(Self::Receivable),
            "payable" => Ok(Self::Payable),
            "general" => Ok(Self::General),
            _ => Err(CoreError::Validation(format!(
                "Subtipe akun tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Account {
    pub id: String,
    pub workspace_id: String,
    pub code: String,
    pub name: String,
    pub kind: AccountKind,
    pub subtype: AccountSubtype,
    pub active: bool,
    pub balance_minor: i64,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum JournalStatus {
    Draft,
    Posted,
    Reversed,
}

impl JournalStatus {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Draft => "draft",
            Self::Posted => "posted",
            Self::Reversed => "reversed",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "draft" => Ok(Self::Draft),
            "posted" => Ok(Self::Posted),
            "reversed" => Ok(Self::Reversed),
            _ => Err(CoreError::Validation(format!(
                "Status jurnal tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PostingLine {
    pub account_code: String,
    pub debit_minor: i64,
    pub credit_minor: i64,
}

impl PostingLine {
    pub fn debit(account_code: impl Into<String>, amount_minor: i64) -> Self {
        Self {
            account_code: account_code.into(),
            debit_minor: amount_minor,
            credit_minor: 0,
        }
    }

    pub fn credit(account_code: impl Into<String>, amount_minor: i64) -> Self {
        Self {
            account_code: account_code.into(),
            debit_minor: 0,
            credit_minor: amount_minor,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct JournalDraft {
    pub local_date: String,
    pub timezone: String,
    pub note: String,
    pub lines: Vec<PostingLine>,
    pub evidence_id: Option<String>,
    pub source_event_id: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct JournalEntry {
    pub id: String,
    pub workspace_id: String,
    pub local_date: String,
    pub timezone: String,
    pub occurred_at_utc: String,
    pub note: String,
    pub status: JournalStatus,
    pub revision: i64,
    pub source_event_id: String,
    pub evidence_id: Option<String>,
    pub reversal_of: Option<String>,
    pub lines: Vec<PostingLine>,
    pub total_minor: i64,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum QuickEntryKind {
    Expense,
    Income,
    Transfer,
    Refund,
    DebtRepayment,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct SplitAllocation {
    pub category_code: String,
    pub amount_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct QuickEntryRequest {
    pub kind: QuickEntryKind,
    pub local_date: String,
    pub note: String,
    pub wallet_code: String,
    pub target_wallet_code: Option<String>,
    pub category_code: Option<String>,
    pub splits: Vec<SplitAllocation>,
    pub total_minor: i64,
    pub evidence_id: Option<String>,
    pub source_event_id: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BudgetItem {
    pub id: String,
    pub workspace_id: String,
    pub category_code: String,
    pub category_name: String,
    pub month_ym: String,
    pub limit_minor: i64,
    pub spent_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct SavingsGoal {
    pub id: String,
    pub workspace_id: String,
    pub name: String,
    pub target_minor: i64,
    pub current_minor: i64,
    pub target_date: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RecurringReminder {
    pub id: String,
    pub workspace_id: String,
    pub title: String,
    pub kind: QuickEntryKind,
    pub amount_minor: i64,
    pub wallet_code: String,
    pub category_code: String,
    pub next_due_date: String,
    pub cadence_days: i64,
    pub active: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum FieldConfidence {
    High,
    Low,
    Unknown,
}

impl FieldConfidence {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::High => "high",
            Self::Low => "low",
            Self::Unknown => "unknown",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "high" => Ok(Self::High),
            "low" => Ok(Self::Low),
            "unknown" => Ok(Self::Unknown),
            _ => Err(CoreError::Validation(format!(
                "Confidence tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct OcrSuggestion {
    pub vendor: String,
    pub vendor_confidence: FieldConfidence,
    pub reference_no: String,
    pub reference_confidence: FieldConfidence,
    pub doc_date: String,
    pub date_confidence: FieldConfidence,
    pub total_minor: Option<i64>,
    pub total_confidence: FieldConfidence,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct EvidenceRecord {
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
    pub confidence: FieldConfidence,
    pub reviewed: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum CaptureKind {
    Expense,
    Revenue,
    Reimbursement,
    InvoiceDraft,
}

impl CaptureKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Expense => "expense",
            Self::Revenue => "revenue",
            Self::Reimbursement => "reimbursement",
            Self::InvoiceDraft => "invoice_draft",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "expense" => Ok(Self::Expense),
            "revenue" => Ok(Self::Revenue),
            "reimbursement" => Ok(Self::Reimbursement),
            "invoice_draft" => Ok(Self::InvoiceDraft),
            _ => Err(CoreError::Validation(format!(
                "Jenis capture tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum CaptureState {
    Draft,
    Reviewed,
    Queued,
    Exported,
    Staged,
    Posted,
    Rejected,
    Conflict,
}

impl CaptureState {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Draft => "draft",
            Self::Reviewed => "reviewed",
            Self::Queued => "queued",
            Self::Exported => "exported",
            Self::Staged => "staged",
            Self::Posted => "posted",
            Self::Rejected => "rejected",
            Self::Conflict => "conflict",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "draft" => Ok(Self::Draft),
            "reviewed" => Ok(Self::Reviewed),
            "queued" => Ok(Self::Queued),
            "exported" => Ok(Self::Exported),
            "staged" => Ok(Self::Staged),
            "posted" => Ok(Self::Posted),
            "rejected" => Ok(Self::Rejected),
            "conflict" => Ok(Self::Conflict),
            _ => Err(CoreError::Validation(format!(
                "Status capture tidak valid: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BusinessCapture {
    pub id: String,
    pub workspace_id: String,
    pub event_id: String,
    pub revision: i64,
    pub kind: CaptureKind,
    pub branch_id: String,
    pub cost_center: String,
    pub counterparty: String,
    pub local_date: String,
    pub amount_minor: i64,
    pub account_code: String,
    pub payment_account_code: String,
    pub note: String,
    pub state: CaptureState,
    pub rejection_reason: Option<String>,
    pub desktop_journal_id: Option<String>,
    pub evidence_id: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PosCashCount {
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
    pub state: CaptureState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct StockOpnameItem {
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
    pub state: CaptureState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReportingSnapshot {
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

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CompanyReference {
    pub entity_id: String,
    pub entity_name: String,
    pub currency: String,
    pub branches: Vec<BranchInfo>,
    pub accounts: Vec<ReferenceAccount>,
    pub closed_through: Option<String>,
    pub mapping_version: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BranchInfo {
    pub id: String,
    pub name: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReferenceAccount {
    pub code: String,
    pub name: String,
    pub kind: AccountKind,
}

pub fn validate_date(input: &str) -> CoreResult<chrono::NaiveDate> {
    let parsed = chrono::NaiveDate::parse_from_str(input, "%Y-%m-%d")
        .map_err(|_| CoreError::Validation("Gunakan format tanggal YYYY-MM-DD".into()))?;
    if parsed.to_string() != input {
        return Err(CoreError::Validation(
            "Tanggal tidak valid (gunakan YYYY-MM-DD)".into(),
        ));
    }
    Ok(parsed)
}

pub fn validate_note(note: &str) -> CoreResult<String> {
    let trimmed = note.trim();
    if trimmed.is_empty() || trimmed.chars().count() > 240 || trimmed.chars().any(char::is_control)
    {
        return Err(CoreError::Validation(
            "Keterangan wajib diisi, maksimal 240 karakter tanpa kontrol".into(),
        ));
    }
    Ok(trimmed.to_owned())
}

pub fn validate_balanced_lines(lines: &[PostingLine]) -> CoreResult<i64> {
    if !(2..=100).contains(&lines.len()) {
        return Err(CoreError::Validation(
            "Jurnal harus memiliki 2 sampai 100 baris".into(),
        ));
    }
    let mut debit_total: i64 = 0;
    let mut credit_total: i64 = 0;
    for line in lines {
        let valid_side = (line.debit_minor > 0 && line.credit_minor == 0)
            || (line.credit_minor > 0 && line.debit_minor == 0);
        if !valid_side {
            return Err(CoreError::Validation(
                "Setiap baris harus bernilai positif pada tepat satu sisi debit atau kredit".into(),
            ));
        }
        debit_total = debit_total
            .checked_add(line.debit_minor)
            .ok_or_else(|| CoreError::Validation("Total debit melewati batas integer".into()))?;
        credit_total = credit_total
            .checked_add(line.credit_minor)
            .ok_or_else(|| CoreError::Validation("Total kredit melewati batas integer".into()))?;
    }
    if debit_total != credit_total || debit_total <= 0 {
        return Err(CoreError::Validation(format!(
            "Jurnal tidak seimbang: debit {debit_total} != kredit {credit_total}"
        )));
    }
    Ok(debit_total)
}

pub fn build_quick_entry_lines(req: &QuickEntryRequest) -> CoreResult<Vec<PostingLine>> {
    if req.total_minor <= 0 {
        return Err(CoreError::Validation(
            "Nominal transaksi harus lebih dari nol".into(),
        ));
    }
    match req.kind {
        QuickEntryKind::Expense => {
            if !req.splits.is_empty() {
                let mut split_sum: i64 = 0;
                let mut lines = Vec::with_capacity(req.splits.len() + 1);
                for split in &req.splits {
                    if split.amount_minor <= 0 {
                        return Err(CoreError::Validation(
                            "Nominal tiap kategori split harus positif".into(),
                        ));
                    }
                    split_sum = split_sum
                        .checked_add(split.amount_minor)
                        .ok_or_else(|| CoreError::Validation("Nominal split overflow".into()))?;
                    lines.push(PostingLine::debit(&split.category_code, split.amount_minor));
                }
                if split_sum != req.total_minor {
                    return Err(CoreError::Validation(format!(
                        "Jumlah split ({split_sum}) tidak sama dengan total ({})",
                        req.total_minor
                    )));
                }
                lines.push(PostingLine::credit(&req.wallet_code, req.total_minor));
                Ok(lines)
            } else {
                let category = req
                    .category_code
                    .as_deref()
                    .filter(|s| !s.trim().is_empty())
                    .ok_or_else(|| CoreError::Validation("Pilih kategori pengeluaran".into()))?;
                Ok(vec![
                    PostingLine::debit(category, req.total_minor),
                    PostingLine::credit(&req.wallet_code, req.total_minor),
                ])
            }
        }
        QuickEntryKind::Income => {
            let category = req
                .category_code
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .ok_or_else(|| CoreError::Validation("Pilih kategori pemasukan".into()))?;
            Ok(vec![
                PostingLine::debit(&req.wallet_code, req.total_minor),
                PostingLine::credit(category, req.total_minor),
            ])
        }
        QuickEntryKind::Transfer => {
            let target = req
                .target_wallet_code
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .ok_or_else(|| CoreError::Validation("Pilih dompet tujuan transfer".into()))?;
            if target == req.wallet_code {
                return Err(CoreError::Validation(
                    "Dompet asal dan tujuan transfer tidak boleh sama".into(),
                ));
            }
            Ok(vec![
                PostingLine::debit(target, req.total_minor),
                PostingLine::credit(&req.wallet_code, req.total_minor),
            ])
        }
        QuickEntryKind::Refund => {
            let category = req
                .category_code
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .ok_or_else(|| CoreError::Validation("Pilih kategori asal refund".into()))?;
            Ok(vec![
                PostingLine::debit(&req.wallet_code, req.total_minor),
                PostingLine::credit(category, req.total_minor),
            ])
        }
        QuickEntryKind::DebtRepayment => {
            let liability = req
                .target_wallet_code
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .ok_or_else(|| CoreError::Validation("Pilih akun utang / kartu kredit".into()))?;
            if liability == req.wallet_code {
                return Err(CoreError::Validation(
                    "Akun sumber dan akun utang tidak boleh sama".into(),
                ));
            }
            Ok(vec![
                PostingLine::debit(liability, req.total_minor),
                PostingLine::credit(&req.wallet_code, req.total_minor),
            ])
        }
    }
}

pub fn compute_pos_cash(
    opening_float_minor: i64,
    cash_sales_minor: i64,
    cash_refunds_minor: i64,
    other_in_minor: i64,
    other_out_minor: i64,
    physical_count_minor: i64,
) -> CoreResult<(i64, i64)> {
    for val in [
        opening_float_minor,
        cash_sales_minor,
        cash_refunds_minor,
        other_in_minor,
        other_out_minor,
        physical_count_minor,
    ] {
        if val < 0 {
            return Err(CoreError::Validation(
                "Komponen kas POS tidak boleh negatif".into(),
            ));
        }
    }
    let expected = opening_float_minor
        .checked_add(cash_sales_minor)
        .and_then(|v| v.checked_sub(cash_refunds_minor))
        .and_then(|v| v.checked_add(other_in_minor))
        .and_then(|v| v.checked_sub(other_out_minor))
        .ok_or_else(|| CoreError::Validation("Perhitungan kas POS overflow".into()))?;
    let variance = physical_count_minor
        .checked_sub(expected)
        .ok_or_else(|| CoreError::Validation("Perhitungan selisih kas overflow".into()))?;
    Ok((expected, variance))
}

pub fn format_idr(minor: i64) -> String {
    let abs_str = minor.unsigned_abs().to_string();
    let mut out = if minor < 0 {
        String::from("-Rp ")
    } else {
        String::from("Rp ")
    };
    for (i, ch) in abs_str.chars().enumerate() {
        if i > 0 && (abs_str.len() - i).is_multiple_of(3) {
            out.push('.');
        }
        out.push(ch);
    }
    out
}
