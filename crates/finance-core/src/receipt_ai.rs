use crate::domain::{CoreError, CoreResult};
use crate::personal_finance::{BucketType, SyncState};
use chrono::{NaiveDate, NaiveTime};
use serde::{Deserialize, Serialize};

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReceiptServiceType {
    RideHailing,
    PublicTransit,
    FoodDelivery,
    Dining,
    Grocery,
    Utility,
    Other,
}

impl ReceiptServiceType {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::RideHailing => "ride_hailing",
            Self::PublicTransit => "public_transit",
            Self::FoodDelivery => "food_delivery",
            Self::Dining => "dining",
            Self::Grocery => "grocery",
            Self::Utility => "utility",
            Self::Other => "other",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "ride_hailing" => Ok(Self::RideHailing),
            "public_transit" => Ok(Self::PublicTransit),
            "food_delivery" => Ok(Self::FoodDelivery),
            "dining" => Ok(Self::Dining),
            "grocery" => Ok(Self::Grocery),
            "utility" => Ok(Self::Utility),
            "other" => Ok(Self::Other),
            _ => Err(CoreError::Validation(format!(
                "Tipe layanan struk tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReceiptTxType {
    Expense,
    WalletTopup,
    Refund,
}

impl ReceiptTxType {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Expense => "expense",
            Self::WalletTopup => "wallet_topup",
            Self::Refund => "refund",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "expense" => Ok(Self::Expense),
            "wallet_topup" => Ok(Self::WalletTopup),
            "refund" => Ok(Self::Refund),
            _ => Err(CoreError::Validation(format!(
                "Tipe transaksi struk tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReceiptSource {
    Manual,
    AiOnDevice,
    AiCloudHybrid,
    OsShare,
}

impl ReceiptSource {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Manual => "manual",
            Self::AiOnDevice => "ai_on_device",
            Self::AiCloudHybrid => "ai_cloud_hybrid",
            Self::OsShare => "os_share",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "manual" => Ok(Self::Manual),
            "ai_on_device" => Ok(Self::AiOnDevice),
            "ai_cloud_hybrid" => Ok(Self::AiCloudHybrid),
            "os_share" => Ok(Self::OsShare),
            _ => Err(CoreError::Validation(format!(
                "Sumber struk tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReceiptMathStatus {
    MathVerified,
    RoundingAdjusted,
    NeedsReview,
}

impl ReceiptMathStatus {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::MathVerified => "math_verified",
            Self::RoundingAdjusted => "rounding_adjusted",
            Self::NeedsReview => "needs_review",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "math_verified" => Ok(Self::MathVerified),
            "rounding_adjusted" => Ok(Self::RoundingAdjusted),
            "needs_review" => Ok(Self::NeedsReview),
            _ => Err(CoreError::Validation(format!(
                "Status validasi matematika struk tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ReceiptQueueStatus {
    Pending,
    Extracting,
    ReadyForReview,
    Confirmed,
    Failed,
}

impl ReceiptQueueStatus {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Pending => "pending",
            Self::Extracting => "extracting",
            Self::ReadyForReview => "ready_for_review",
            Self::Confirmed => "confirmed",
            Self::Failed => "failed",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "pending" => Ok(Self::Pending),
            "extracting" => Ok(Self::Extracting),
            "ready_for_review" => Ok(Self::ReadyForReview),
            "confirmed" => Ok(Self::Confirmed),
            "failed" => Ok(Self::Failed),
            _ => Err(CoreError::Validation(format!(
                "Status antrean struk tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AiInsightKind {
    DeliveryFeeLeakage,
    CommuteOptimization,
    EmergencyFundDrift,
    AllocationHealth,
}

impl AiInsightKind {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::DeliveryFeeLeakage => "delivery_fee_leakage",
            Self::CommuteOptimization => "commute_optimization",
            Self::EmergencyFundDrift => "emergency_fund_drift",
            Self::AllocationHealth => "allocation_health",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "delivery_fee_leakage" => Ok(Self::DeliveryFeeLeakage),
            "commute_optimization" => Ok(Self::CommuteOptimization),
            "emergency_fund_drift" => Ok(Self::EmergencyFundDrift),
            "allocation_health" => Ok(Self::AllocationHealth),
            _ => Err(CoreError::Validation(format!(
                "Jenis insight tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AiInsightSeverity {
    Good,
    Info,
    Warning,
}

impl AiInsightSeverity {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Good => "good",
            Self::Info => "info",
            Self::Warning => "warning",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "good" => Ok(Self::Good),
            "info" => Ok(Self::Info),
            "warning" => Ok(Self::Warning),
            _ => Err(CoreError::Validation(format!(
                "Level insight tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReceiptLineItemDraft {
    pub name: String,
    pub qty_milli: i64,
    pub unit_price_minor: i64,
    pub discount_minor: i64,
    pub line_total_minor: i64,
    pub bucket_type: BucketType,
    pub account_code: String,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct FeeBreakdown {
    pub subtotal_minor: i64,
    pub tax_minor: i64,
    pub service_fee_minor: i64,
    pub delivery_fee_minor: i64,
    pub platform_fee_minor: i64,
    pub tip_minor: i64,
    pub discount_minor: i64,
    pub rounding_minor: i64,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct FieldConfidenceScores {
    pub total_bps: u32,
    pub merchant_bps: u32,
    pub date_bps: u32,
    pub items_bps: u32,
    pub overall_bps: u32,
}

impl FieldConfidenceScores {
    pub fn compute(total_bps: u32, merchant_bps: u32, date_bps: u32, items_bps: u32) -> Self {
        let t = total_bps.min(10_000);
        let m = merchant_bps.min(10_000);
        let d = date_bps.min(10_000);
        let i = items_bps.min(10_000);
        let overall_bps = (40 * t + 25 * m + 15 * d + 20 * i) / 100;
        Self {
            total_bps: t,
            merchant_bps: m,
            date_bps: d,
            items_bps: i,
            overall_bps,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ExtractedReceiptDto {
    pub service_type: ReceiptServiceType,
    pub tx_type: ReceiptTxType,
    pub merchant: String,
    pub order_id: String,
    pub occurred_date: String,
    pub occurred_time: Option<String>,
    pub payment_method: String,
    pub route_summary: String,
    pub line_items: Vec<ReceiptLineItemDraft>,
    pub fees: FeeBreakdown,
    pub grand_total_minor: i64,
    pub confidence: FieldConfidenceScores,
    pub math_status: ReceiptMathStatus,
    pub math_delta_minor: i64,
    pub source: ReceiptSource,
    pub raw_text_redacted: String,
    pub detected_pii_count: u32,
    pub default_category_code: String,
    pub default_bucket: BucketType,
    pub is_edc_slip_only: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MerchantCorrectionRule {
    pub id: String,
    pub workspace_id: String,
    pub merchant_pattern: String,
    pub item_keyword: String,
    pub target_category_code: String,
    pub target_bucket: BucketType,
    pub hit_count: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DuplicateMatch {
    pub receipt_id: String,
    pub match_reason: String,
    pub merchant: String,
    pub grand_total_minor: i64,
    pub occurred_date: String,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BucketSplitTotal {
    pub bucket_type: BucketType,
    pub account_code: String,
    pub amount_minor: i64,
    pub item_count: usize,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReceiptImpactPreview {
    pub target_bucket: BucketType,
    pub before_utilization_bps: Option<i64>,
    pub after_utilization_bps: Option<i64>,
    pub before_safe_to_spend_minor: i64,
    pub after_safe_to_spend_minor: i64,
    pub before_bri_bps: Option<i64>,
    pub after_bri_bps: Option<i64>,
    pub pushes_over_pace: bool,
    pub excluded_as_transfer: bool,
    pub split_totals: Vec<BucketSplitTotal>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReceiptRecord {
    pub id: String,
    pub workspace_id: String,
    pub evidence_id: Option<String>,
    pub order_id: String,
    pub phash_hex: String,
    pub merchant: String,
    pub merchant_norm: String,
    pub service_type: ReceiptServiceType,
    pub tx_type: ReceiptTxType,
    pub source: ReceiptSource,
    pub occurred_date: String,
    pub occurred_time: Option<String>,
    pub occurred_epoch_ms: i64,
    pub payment_method: String,
    pub route_summary: String,
    pub fees: FeeBreakdown,
    pub grand_total_minor: i64,
    pub math_status: ReceiptMathStatus,
    pub math_delta_minor: i64,
    pub confidence_bps: u32,
    pub raw_text_redacted: String,
    pub journal_id: Option<String>,
    pub created_at_epoch_ms: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReceiptLineItemRecord {
    pub id: String,
    pub receipt_id: String,
    pub workspace_id: String,
    pub line_no: i64,
    pub name: String,
    pub qty_milli: i64,
    pub unit_price_minor: i64,
    pub discount_minor: i64,
    pub line_total_minor: i64,
    pub bucket_type: BucketType,
    pub account_code: String,
    pub child_journal_id: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ReceiptQueueItem {
    pub id: String,
    pub workspace_id: String,
    pub evidence_id: Option<String>,
    pub source: ReceiptSource,
    pub status: ReceiptQueueStatus,
    pub phash_hex: String,
    pub extracted: Option<ExtractedReceiptDto>,
    pub error_message: String,
    pub created_at_epoch_ms: i64,
    pub updated_at_epoch_ms: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MonthlyFinancialFacts {
    pub cycle_label: String,
    pub net_income_minor: i64,
    pub living_cost_minor: i64,
    pub needs_spend_minor: i64,
    pub wants_spend_minor: i64,
    pub delivery_fee_total_minor: i64,
    pub delivery_order_count: u32,
    pub ride_hailing_spend_minor: i64,
    pub ride_hailing_count: u32,
    pub public_transit_spend_minor: i64,
    pub public_transit_count: u32,
    pub planned_ef_needs_baseline_minor: i64,
    pub rolling_ef_needs_avg_minor: i64,
    pub ef_multiplier_months: u32,
    pub burn_rate_index_bps: Option<i64>,
    pub total_receipts_count: u32,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct AiInsightCard {
    pub id: String,
    pub cycle_label: String,
    pub kind: AiInsightKind,
    pub severity: AiInsightSeverity,
    pub title: String,
    pub summary: String,
    pub primary_metric_label: String,
    pub primary_metric_minor: i64,
    pub facts_json: String,
}

pub fn normalize_merchant_key(merchant: &str) -> String {
    merchant
        .chars()
        .filter(|c| c.is_alphanumeric() || c.is_whitespace())
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .to_ascii_lowercase()
}

pub fn normalize_idr_amount(raw: &str) -> Option<i64> {
    let mut s = raw.trim();
    if s.is_empty() {
        return None;
    }
    let mut negative = false;
    if s.starts_with('(') && s.ends_with(')') && s.len() >= 3 {
        negative = true;
        s = s[1..s.len() - 1].trim();
    }
    if let Some(rest) = s.strip_prefix('-').or_else(|| s.strip_prefix('\u{2212}')) {
        negative = true;
        s = rest.trim();
    }
    if let Some(rest) = s.strip_prefix('+') {
        s = rest.trim();
    }
    let lower = s.to_ascii_lowercase();
    let mut body = lower.as_str();
    for prefix in ["rp.", "rp", "idr"] {
        if let Some(rest) = body.strip_prefix(prefix) {
            body = rest.trim();
            break;
        }
    }
    if let Some(rest) = body
        .strip_prefix('-')
        .or_else(|| body.strip_prefix('\u{2212}'))
    {
        negative = true;
        body = rest.trim();
    }
    let body = body.trim_end_matches([',', '-', '.', ':']);
    let body = body
        .strip_suffix(",00")
        .or_else(|| body.strip_suffix(".00"))
        .unwrap_or(body);
    let body = body.trim_matches([':', ' ']);
    if body.is_empty()
        || !body
            .chars()
            .all(|c| c.is_ascii_digit() || c == '.' || c == ',')
    {
        return None;
    }
    let digits: String = body.chars().filter(char::is_ascii_digit).collect();
    if digits.is_empty() || digits.len() > 14 {
        return None;
    }
    let val = digits.parse::<i64>().ok()?;
    if negative {
        val.checked_neg()
    } else {
        Some(val)
    }
}

fn id_month_number(tok: &str) -> Option<u32> {
    match tok.to_ascii_lowercase().trim_end_matches('.') {
        "jan" | "januari" | "january" => Some(1),
        "feb" | "februari" | "february" => Some(2),
        "mar" | "maret" | "march" => Some(3),
        "apr" | "april" => Some(4),
        "mei" | "may" => Some(5),
        "jun" | "juni" | "june" => Some(6),
        "jul" | "juli" | "july" => Some(7),
        "agu" | "agt" | "agustus" | "aug" | "august" => Some(8),
        "sep" | "sept" | "september" => Some(9),
        "okt" | "oktober" | "oct" | "october" => Some(10),
        "nov" | "nop" | "november" => Some(11),
        "des" | "desember" | "dec" | "december" => Some(12),
        _ => None,
    }
}

pub fn normalize_id_date(raw: &str) -> Option<(String, Option<String>)> {
    let time = extract_time_token(raw);
    for token in raw.split(|c: char| c.is_whitespace() || c == ',' || c == ';') {
        let cleaned = token.trim_matches(|c: char| !c.is_alphanumeric() && c != '-' && c != '/');
        for fmt in [
            "%Y-%m-%d", "%d/%m/%Y", "%d-%m-%Y", "%Y/%m/%d", "%d-%m-%y", "%d/%m/%y",
        ] {
            if let Ok(d) = NaiveDate::parse_from_str(cleaned, fmt)
                && (2000..=2100).contains(&chrono::Datelike::year(&d))
            {
                return Some((d.format("%Y-%m-%d").to_string(), time));
            }
        }
    }
    let words: Vec<&str> = raw
        .split(|c: char| c.is_whitespace() || c == ',' || c == '-' || c == '/')
        .filter(|w| !w.is_empty())
        .collect();
    for win in words.windows(3) {
        if let (Ok(day), Some(month), Ok(year_raw)) = (
            win[0].parse::<u32>(),
            id_month_number(win[1]),
            win[2].parse::<i32>(),
        ) {
            let year = if (0..=99).contains(&year_raw) {
                2000 + year_raw
            } else {
                year_raw
            };
            if (2000..=2100).contains(&year)
                && let Some(d) = NaiveDate::from_ymd_opt(year, month, day)
            {
                return Some((d.format("%Y-%m-%d").to_string(), time));
            }
        }
    }
    None
}

fn extract_time_token(raw: &str) -> Option<String> {
    for tok in raw.split_whitespace() {
        let cleaned = tok.trim_matches(|c: char| !c.is_ascii_digit() && c != ':' && c != '.');
        let normalized = cleaned.replace('.', ":");
        let parts: Vec<&str> = normalized.split(':').collect();
        if (parts.len() == 2 || parts.len() == 3)
            && parts[0].len() == 2
            && parts[1].len() == 2
            && let (Ok(h), Ok(m)) = (parts[0].parse::<u32>(), parts[1].parse::<u32>())
            && let Some(t) = NaiveTime::from_hms_opt(h, m, 0)
        {
            return Some(t.format("%H:%M").to_string());
        }
    }
    None
}

pub fn redact_pii_indonesian(raw: &str) -> (String, u32) {
    let mut count = 0u32;
    let mut out_lines = Vec::new();
    for line in raw.lines() {
        let lower = line.to_ascii_lowercase();
        if (lower.starts_with("alamat")
            || lower.starts_with("address")
            || lower.starts_with("antar ke")
            || lower.starts_with("lokasi antar")
            || lower.starts_with("kirim ke"))
            && let Some((k, _)) = line.split_once(':')
        {
            out_lines.push(format!("{k}: [ALAMAT_DISAMARKAN]"));
            count = count.saturating_add(1);
            continue;
        }
        let mut tokens = Vec::new();
        for tok in line.split_whitespace() {
            let digits: String = tok.chars().filter(char::is_ascii_digit).collect();
            let stripped = tok.trim_matches(|c: char| c == ',' || c == ';' || c == '(' || c == ')');
            if stripped.contains('@') && stripped.contains('.') && stripped.len() >= 5 {
                tokens.push("[EMAIL]".to_owned());
                count = count.saturating_add(1);
            } else if (stripped.starts_with("+628")
                || stripped.starts_with("628")
                || stripped.starts_with("08"))
                && (10..=15).contains(&digits.len())
            {
                tokens.push("[NO_HP]".to_owned());
                count = count.saturating_add(1);
            } else if (13..=19).contains(&digits.len())
                && stripped
                    .chars()
                    .all(|c| c.is_ascii_digit() || c == '-' || c == '*')
            {
                tokens.push("[KARTU]".to_owned());
                count = count.saturating_add(1);
            } else {
                tokens.push(tok.to_owned());
            }
        }
        let joined = tokens.join(" ");
        if joined.to_ascii_lowercase().contains("xxxx")
            && joined.chars().filter(char::is_ascii_digit).count() == 4
        {
            out_lines.push("[KARTU_DISAMARKAN]".to_owned());
            count = count.saturating_add(1);
        } else {
            out_lines.push(joined);
        }
    }
    (out_lines.join("\n"), count)
}

pub fn classify_topup_or_transfer(merchant: &str, raw: &str) -> bool {
    let hay = format!("{merchant}\n{raw}").to_ascii_lowercase();
    const TOPUP_KEYWORDS: &[&str] = &[
        "top up gopay",
        "topup gopay",
        "isi saldo gopay",
        "isi saldo jaklingko",
        "top up jaklingko",
        "top up kartu mrt",
        "topup kartu mrt",
        "isi saldo mrt",
        "isi saldo e-money",
        "top up e-money",
        "isi saldo emoney",
        "top up flazz",
        "isi saldo flazz",
        "top up brizzi",
        "top up tapcash",
        "top up ovo",
        "top up dana",
        "top up shopeepay",
        "isi saldo shopeepay",
        "isi saldo ovo",
        "isi saldo dana",
    ];
    if TOPUP_KEYWORDS.iter().any(|k| hay.contains(k)) {
        return true;
    }
    let has_isi_saldo = hay.contains("isi saldo") || hay.contains("top up saldo");
    let has_trip = hay.contains("rute")
        || hay.contains("stasiun asal")
        || hay.contains("perjalanan")
        || hay.contains("trip fare");
    has_isi_saldo && !has_trip
}

pub fn hamming_distance_hex(a: &str, b: &str) -> Option<u32> {
    if a.len() != 16 || b.len() != 16 {
        return None;
    }
    let va = u64::from_str_radix(a, 16).ok()?;
    let vb = u64::from_str_radix(b, 16).ok()?;
    Some((va ^ vb).count_ones())
}

pub fn is_duplicate_receipt(
    order_id: &str,
    phash_hex: &str,
    merchant: &str,
    grand_total_minor: i64,
    occurred_epoch_ms: i64,
    existing: &ReceiptRecord,
) -> Option<String> {
    if !order_id.trim().is_empty()
        && !existing.order_id.trim().is_empty()
        && order_id
            .trim()
            .eq_ignore_ascii_case(existing.order_id.trim())
    {
        return Some(format!("ID pesanan sama: {}", existing.order_id));
    }
    if let Some(dist) = hamming_distance_hex(phash_hex, &existing.phash_hex)
        && dist <= 6
    {
        return Some(format!("Gambar serupa (jarak hash {dist})"));
    }
    let norm = normalize_merchant_key(merchant);
    let fifteen_min_ms = 15 * 60 * 1000i64;
    if !norm.is_empty()
        && norm == existing.merchant_norm
        && grand_total_minor > 0
        && grand_total_minor == existing.grand_total_minor
        && occurred_epoch_ms > 0
        && existing.occurred_epoch_ms > 0
        && (occurred_epoch_ms - existing.occurred_epoch_ms).abs() <= fifteen_min_ms
    {
        return Some("Merchant, nominal, dan waktu (±15 menit) sama".into());
    }
    None
}

pub fn classify_item_bucket(
    item_name: &str,
    rules: &[MerchantCorrectionRule],
) -> (BucketType, String) {
    let lower = item_name.to_ascii_lowercase();
    for rule in rules {
        if !rule.item_keyword.trim().is_empty()
            && lower.contains(&rule.item_keyword.to_ascii_lowercase())
        {
            return (rule.target_bucket, rule.target_category_code.clone());
        }
    }
    const WANTS_KEYWORDS: &[&str] = &[
        "es krim",
        "ice cream",
        "snack",
        "keripik",
        "chips",
        "cokelat",
        "chocolate",
        "permen",
        "candy",
        "soda",
        "cola",
        "kopi susu",
        "boba",
        "mainan",
        "toy",
        "parfum",
        "kosmetik",
        "makeup",
        "dessert",
        "kue",
        "cake",
        "biskuit",
        "biscuit",
        "impor",
        "imported",
        "wine",
        "beer",
        "chitato",
        "oreo",
        "pocky",
        "silverqueen",
        "magnum",
        "starbucks",
        "mixue",
    ];
    if WANTS_KEYWORDS.iter().any(|k| lower.contains(k)) {
        return (BucketType::Wants, "6140".into());
    }
    (BucketType::Needs, "6130".into())
}

pub fn validate_receipt_math(draft: &mut ExtractedReceiptDto) {
    let items_sum: i64 = draft
        .line_items
        .iter()
        .fold(0i64, |acc, item| acc.saturating_add(item.line_total_minor));
    let base = if draft.fees.subtotal_minor > 0 {
        draft.fees.subtotal_minor
    } else {
        items_sum
    };
    let computed = base
        .saturating_add(draft.fees.tax_minor)
        .saturating_add(draft.fees.service_fee_minor)
        .saturating_add(draft.fees.delivery_fee_minor)
        .saturating_add(draft.fees.platform_fee_minor)
        .saturating_add(draft.fees.tip_minor)
        .saturating_sub(draft.fees.discount_minor)
        .saturating_add(draft.fees.rounding_minor);

    if draft.grand_total_minor <= 0 && computed > 0 {
        draft.grand_total_minor = computed;
    }
    let delta = if computed == 0 && draft.grand_total_minor > 0 {
        // Quick-total receipt without line items or subtotal breakdown
        if draft.is_edc_slip_only {
            draft.math_status = ReceiptMathStatus::NeedsReview;
            draft.math_delta_minor = 0;
            return;
        }
        0
    } else {
        draft.grand_total_minor.saturating_sub(computed).abs()
    };

    draft.math_delta_minor = delta;
    draft.math_status = if draft.grand_total_minor <= 0 || draft.is_edc_slip_only {
        ReceiptMathStatus::NeedsReview
    } else if delta == 0 {
        ReceiptMathStatus::MathVerified
    } else if delta <= 500 {
        ReceiptMathStatus::RoundingAdjusted
    } else {
        ReceiptMathStatus::NeedsReview
    };

    // If line items exist and sum differs from base subtotal, flag review
    if !draft.line_items.is_empty() && draft.fees.subtotal_minor > 0 {
        let item_diff = items_sum.saturating_sub(draft.fees.subtotal_minor).abs();
        if item_diff > 500 {
            draft.math_status = ReceiptMathStatus::NeedsReview;
            draft.math_delta_minor = draft.math_delta_minor.max(item_diff);
        }
    }
}

fn extract_trailing_amount(line: &str) -> Option<i64> {
    if let Some((_, right)) = line.rsplit_once(':')
        && let Some(v) = normalize_idr_amount(right)
    {
        return Some(v);
    }
    let tokens: Vec<&str> = line.split_whitespace().collect();
    if tokens.is_empty() {
        return None;
    }
    // Check last 2 tokens combined (e.g. "Rp 45.000") then last token ("45.000")
    if tokens.len() >= 2 {
        let last_two = format!("{} {}", tokens[tokens.len() - 2], tokens[tokens.len() - 1]);
        if let Some(v) = normalize_idr_amount(&last_two) {
            return Some(v);
        }
    }
    normalize_idr_amount(tokens[tokens.len() - 1])
}

fn extract_order_id(raw: &str) -> String {
    for line in raw.lines() {
        let lower = line.to_ascii_lowercase();
        let is_id_line = lower.contains("order id")
            || lower.contains("booking id")
            || lower.contains("no. pesanan")
            || lower.contains("no pesanan")
            || lower.contains("id pesanan")
            || lower.contains("kode booking")
            || lower.contains("kode transaksi")
            || lower.contains("id transaksi")
            || lower.contains("ref:")
            || lower.contains("struk:");
        if is_id_line && let Some((_, right)) = line.split_once(':') {
            let id = right.split_whitespace().next().unwrap_or("");
            if !id.is_empty() && id.len() <= 64 {
                return id.to_owned();
            }
        }
        for tok in line.split_whitespace() {
            let clean = tok.trim_matches(|c: char| !c.is_alphanumeric() && c != '-');
            if (clean.starts_with("RB-")
                || clean.starts_with("GK-")
                || clean.starts_with("F-")
                || clean.starts_with("SPF-")
                || clean.starts_with("JL-")
                || clean.starts_with("MRT-"))
                && clean.len() >= 6
            {
                return clean.to_owned();
            }
        }
    }
    String::new()
}

fn extract_payment_method(raw: &str) -> String {
    let lower = raw.to_ascii_lowercase();
    for (kw, label) in [
        ("gopay later", "GoPay Later"),
        ("gopay coins", "GoPay"),
        ("gopay", "GoPay"),
        ("shopeepay", "ShopeePay"),
        ("ovo", "OVO"),
        ("dana", "DANA"),
        ("qris", "QRIS"),
        ("jaklingko", "JakLingko"),
        ("flazz", "Flazz"),
        ("e-money", "e-Money"),
        ("brizzi", "BRIZZI"),
        ("bca", "BCA"),
        ("mandiri", "Mandiri"),
        ("bni", "BNI"),
        ("bri", "BRI"),
        ("tunai", "Tunai"),
        ("cash", "Tunai"),
    ] {
        if lower.contains(kw) {
            return label.into();
        }
    }
    String::new()
}

fn detect_service_type(raw: &str) -> (ReceiptServiceType, &'static str, BucketType) {
    let lower = raw.to_ascii_lowercase();
    if lower.contains("gofood") || lower.contains("shopeefood") || lower.contains("grabfood") {
        return (ReceiptServiceType::FoodDelivery, "6140", BucketType::Wants);
    }
    if lower.contains("goride")
        || lower.contains("gocar")
        || lower.contains("gotransit")
        || lower.contains("gobluebird")
        || lower.contains("grabcar")
        || lower.contains("grabbike")
        || lower.contains("bluebird")
    {
        return (ReceiptServiceType::RideHailing, "6110", BucketType::Needs);
    }
    if lower.contains("jaklingko")
        || lower.contains("mrt jakarta")
        || lower.contains("mrt-j")
        || lower.contains("transjakarta")
        || lower.contains("krl")
        || lower.contains("commuter line")
        || lower.contains("lrt jabodebek")
    {
        return (ReceiptServiceType::PublicTransit, "6110", BucketType::Needs);
    }
    if lower.contains("hypermart")
        || lower.contains("super indo")
        || lower.contains("superindo")
        || lower.contains("indomaret")
        || lower.contains("alfamart")
        || lower.contains("alfamidi")
        || lower.contains("transmart")
        || lower.contains("lotte mart")
        || lower.contains("lottemart")
        || lower.contains("ranch market")
    {
        return (ReceiptServiceType::Grocery, "6130", BucketType::Needs);
    }
    if lower.contains("pln")
        || lower.contains("pdam")
        || lower.contains("indihome")
        || lower.contains("biznet")
    {
        return (ReceiptServiceType::Utility, "6120", BucketType::Needs);
    }
    if lower.contains("pb1")
        || lower.contains("pb 1")
        || lower.contains("pajak restoran")
        || lower.contains("service charge")
        || lower.contains("coffee")
        || lower.contains("kopi")
        || lower.contains("cafe")
        || lower.contains("restoran")
        || lower.contains("resto")
        || lower.contains("warung")
        || lower.contains("makan")
    {
        let is_warung =
            lower.contains("warung") || lower.contains("kantin") || lower.contains("warteg");
        return (
            ReceiptServiceType::Dining,
            if is_warung { "6100" } else { "6140" },
            if is_warung {
                BucketType::Needs
            } else {
                BucketType::Wants
            },
        );
    }
    (ReceiptServiceType::Other, "6100", BucketType::Needs)
}

fn parse_grocery_line_items(
    lines: &[&str],
    rules: &[MerchantCorrectionRule],
) -> Vec<ReceiptLineItemDraft> {
    let mut items: Vec<ReceiptLineItemDraft> = Vec::new();
    for (idx, line) in lines.iter().enumerate() {
        let lower = line.to_ascii_lowercase();
        if lower.contains("total")
            || lower.contains("subtotal")
            || lower.contains("ppn")
            || lower.contains("pb1")
            || lower.contains("pb 1")
            || lower.contains("pajak")
            || lower.contains("tax")
            || lower.contains("ongkir")
            || lower.contains("ongkos")
            || lower.contains("biaya")
            || lower.contains("service")
            || lower.contains("voucher")
            || lower.contains("promo")
            || lower.contains("koin")
            || lower.contains("coins")
            || lower.contains("potongan")
            || lower.contains("refund")
            || lower.contains("order id")
            || lower.contains("no. pesanan")
            || lower.contains("no pesanan")
            || lower.contains("tunai")
            || lower.contains("cash")
            || lower.contains("kembali")
            || lower.contains("change")
            || lower.contains("member")
            || lower.contains("hicard")
            || lower.contains("pembulatan")
            || lower.contains("npwp")
            || lower.contains("jl.")
            || lower.contains("telp")
            || lower.contains("kasir")
            || lower.contains("tanggal")
            || lower.contains("tgl")
            || lower.contains(':')
        {
            continue;
        }
        // Discount line attached to previous item: e.g. "DISC -5.000" or "HEMAT (3.000)"
        if (lower.starts_with("disc") || lower.starts_with("diskon") || lower.starts_with("hemat"))
            && let Some(amt) = extract_trailing_amount(line)
        {
            let disc = amt.abs();
            if let Some(prev) = items.last_mut() {
                prev.discount_minor = prev.discount_minor.saturating_add(disc);
                prev.line_total_minor = prev.line_total_minor.saturating_sub(disc).max(0);
            }
            continue;
        }
        // Structured item: "Nama Barang | 2 x 15.000 | 30.000" or "Beras 5kg  2 x 70.000  140.000" or "Telur 1kg  32.000"
        if let Some((left, amt_opt)) = split_item_and_amount(line)
            && let Some(line_total) = amt_opt
            && line_total > 0
            && line_total < 50_000_000
            && left.chars().any(char::is_alphabetic)
            && !left.ends_with(':')
        {
            let (name, qty_milli, unit_price) = parse_qty_unit(&left, line_total);
            if name.len() >= 2 && idx < 200 {
                let (bucket, acc) = classify_item_bucket(&name, rules);
                items.push(ReceiptLineItemDraft {
                    name,
                    qty_milli,
                    unit_price_minor: unit_price,
                    discount_minor: 0,
                    line_total_minor: line_total,
                    bucket_type: bucket,
                    account_code: acc,
                });
            }
        }
    }
    items
}

fn split_item_and_amount(line: &str) -> Option<(String, Option<i64>)> {
    if line.contains('|') {
        let parts: Vec<&str> = line.split('|').map(str::trim).collect();
        if parts.len() >= 2 {
            return Some((
                parts[0].to_owned(),
                normalize_idr_amount(parts[parts.len() - 1]),
            ));
        }
    }
    let tokens: Vec<&str> = line.split_whitespace().collect();
    if tokens.len() < 2 {
        return None;
    }
    if tokens.len() >= 3
        && matches!(
            tokens[tokens.len() - 2].to_ascii_lowercase().as_str(),
            "rp" | "-rp" | "rp." | "-rp." | "idr" | "-idr"
        )
    {
        let name = tokens[..tokens.len() - 2].join(" ");
        let amt = normalize_idr_amount(&format!(
            "{} {}",
            tokens[tokens.len() - 2],
            tokens[tokens.len() - 1]
        ));
        return Some((name, amt));
    }
    let amt = normalize_idr_amount(tokens[tokens.len() - 1]);
    amt?;
    let name = tokens[..tokens.len() - 1].join(" ");
    Some((name, amt))
}

fn parse_qty_unit(left: &str, line_total: i64) -> (String, i64, i64) {
    let tokens: Vec<&str> = left.split_whitespace().collect();
    // Look for pattern "... <qty> x <unit>"
    if tokens.len() >= 4
        && (tokens[tokens.len() - 2].eq_ignore_ascii_case("x") || tokens[tokens.len() - 2] == "×")
        && let (Ok(qty), Some(unit)) = (
            tokens[tokens.len() - 3]
                .replace(',', ".")
                .parse::<i64>()
                .map_err(|_| ()),
            normalize_idr_amount(tokens[tokens.len() - 1]),
        )
        && qty > 0
        && qty <= 1_000
    {
        let name = tokens[..tokens.len() - 3].join(" ");
        return (name, qty * 1000, unit);
    }
    (left.trim().chars().take(80).collect(), 1000, line_total)
}

fn parse_fee_fields(
    lines: &[&str],
    fees: &mut FeeBreakdown,
    grand_total: &mut i64,
    total_conf: &mut u32,
) {
    for line in lines {
        let lower = line.to_ascii_lowercase();
        let Some(amt) = extract_trailing_amount(line) else {
            continue;
        };
        if lower.contains("kembali")
            || lower.contains("change")
            || lower.contains("bayar tunai")
            || (lower.starts_with("tunai") && !lower.contains("total"))
            || (lower.starts_with("cash") && !lower.contains("total"))
        {
            continue;
        }
        if lower.contains("total bayar")
            || lower.contains("grand total")
            || lower.contains("total tagihan")
            || lower.contains("total pembayaran")
            || lower.contains("jumlah bayar")
            || lower.starts_with("total:")
            || lower.starts_with("total ")
        {
            if !lower.contains("subtotal") && !lower.contains("sub total") && amt > 0 {
                *grand_total = amt;
                *total_conf = 9_500;
            }
        } else if lower.contains("subtotal")
            || lower.contains("sub total")
            || lower.contains("harga makanan")
            || lower.contains("tarif dasar")
            || lower.contains("ongkos perjalanan")
        {
            fees.subtotal_minor = fees.subtotal_minor.saturating_add(amt.abs());
        } else if lower.contains("ongkir")
            || lower.contains("ongkos kirim")
            || lower.contains("biaya kirim")
            || lower.contains("delivery")
        {
            fees.delivery_fee_minor = fees.delivery_fee_minor.saturating_add(amt.abs());
        } else if lower.contains("biaya layanan")
            || lower.contains("service charge")
            || lower.contains("service fee")
            || lower.contains("biaya jasa")
        {
            fees.service_fee_minor = fees.service_fee_minor.saturating_add(amt.abs());
        } else if lower.contains("biaya aplikasi")
            || lower.contains("biaya platform")
            || lower.contains("biaya penanganan")
            || lower.contains("biaya kemasan")
            || lower.contains("platform fee")
            || lower.contains("handling fee")
            || lower.contains("tol")
            || lower.contains("parkir")
        {
            fees.platform_fee_minor = fees.platform_fee_minor.saturating_add(amt.abs());
        } else if lower.contains("pb1")
            || lower.contains("pb 1")
            || lower.contains("ppn")
            || lower.contains("pajak")
            || lower.contains("tax")
        {
            fees.tax_minor = fees.tax_minor.saturating_add(amt.abs());
        } else if lower.contains("tip") {
            fees.tip_minor = fees.tip_minor.saturating_add(amt.abs());
        } else if lower.contains("pembulatan") || lower.contains("rounding") {
            fees.rounding_minor = fees.rounding_minor.saturating_add(amt);
        } else if lower.contains("diskon")
            || lower.contains("voucher")
            || lower.contains("promo")
            || lower.contains("koin")
            || lower.contains("coins")
            || lower.contains("hicard")
            || lower.contains("hemat")
            || lower.contains("potongan")
        {
            fees.discount_minor = fees.discount_minor.saturating_add(amt.abs());
        }
    }
}

pub fn parse_indonesian_receipt(
    raw: &str,
    source: ReceiptSource,
    fallback_date: &str,
    rules: &[MerchantCorrectionRule],
) -> ExtractedReceiptDto {
    let (raw_text_redacted, detected_pii_count) = redact_pii_indonesian(raw);
    let lines: Vec<&str> = raw_text_redacted
        .lines()
        .map(str::trim)
        .filter(|l| !l.is_empty())
        .collect();

    let (mut service_type, mut cat_code_owned, mut default_bucket) = {
        let (st, cat, b) = detect_service_type(&raw_text_redacted);
        (st, cat.to_owned(), b)
    };

    let mut merchant = String::new();
    let mut merchant_conf = 4_000u32;
    let mut occurred_date = fallback_date.to_owned();
    let mut occurred_time: Option<String> = None;
    let mut date_conf = 4_000u32;
    let mut route_summary = String::new();
    let mut fees = FeeBreakdown::default();
    let mut grand_total_minor = 0i64;
    let mut total_conf = 3_000u32;

    for line in &lines {
        if let Some((k, v)) = line.split_once(':') {
            let key = k.trim().to_ascii_lowercase();
            let val = v.trim();
            if val.is_empty() {
                continue;
            }
            if matches!(
                key.as_str(),
                "merchant" | "toko" | "resto" | "restoran" | "pemasok" | "vendor" | "supplier"
            ) && merchant.is_empty()
            {
                merchant = val.chars().take(120).collect();
                merchant_conf = 9_200;
            } else if matches!(key.as_str(), "rute" | "route" | "perjalanan")
                && route_summary.is_empty()
            {
                route_summary = val.chars().take(120).collect();
            } else if matches!(key.as_str(), "tanggal" | "tgl" | "date" | "waktu")
                && date_conf < 9_000
                && let Some((d, t)) = normalize_id_date(val)
            {
                occurred_date = d;
                if t.is_some() {
                    occurred_time = t;
                }
                date_conf = 9_200;
            }
        }
        if date_conf < 8_000
            && let Some((d, t)) = normalize_id_date(line)
        {
            occurred_date = d;
            occurred_time = t;
            date_conf = 8_000;
        }
        if route_summary.is_empty()
            && (line.contains(" - ") || line.contains(" → ") || line.contains(" -> "))
            && service_type == ReceiptServiceType::PublicTransit
        {
            route_summary = line.chars().take(120).collect();
        }
    }

    if merchant.is_empty() {
        merchant = match service_type {
            ReceiptServiceType::RideHailing => {
                let lower = raw_text_redacted.to_ascii_lowercase();
                if lower.contains("goride") {
                    "GoRide"
                } else if lower.contains("gocar") {
                    "GoCar"
                } else if lower.contains("gotransit") {
                    "GoTransit"
                } else if lower.contains("gobluebird") {
                    "GoBluebird"
                } else {
                    "Transportasi Online"
                }
                .into()
            }
            ReceiptServiceType::PublicTransit => {
                let lower = raw_text_redacted.to_ascii_lowercase();
                if lower.contains("mrt") {
                    "MRT Jakarta"
                } else if lower.contains("jaklingko") {
                    "JakLingko"
                } else {
                    "Transportasi Umum"
                }
                .into()
            }
            ReceiptServiceType::FoodDelivery => {
                let lower = raw_text_redacted.to_ascii_lowercase();
                if lower.contains("shopeefood") {
                    "ShopeeFood"
                } else if lower.contains("gofood") {
                    "GoFood"
                } else {
                    "Pesan Antar Makanan"
                }
                .into()
            }
            _ => lines
                .iter()
                .find(|l| {
                    let lo = l.to_ascii_lowercase();
                    !lo.starts_with("npwp")
                        && !lo.starts_with("telp")
                        && !lo.starts_with("jl.")
                        && !lo.starts_with("tanggal")
                        && l.chars().any(char::is_alphabetic)
                })
                .map(|s| s.chars().take(80).collect())
                .unwrap_or_else(|| "Merchant".into()),
        };
        if merchant != "Merchant" {
            merchant_conf = 8_200;
        }
    }

    let order_id = extract_order_id(&raw_text_redacted);
    let payment_method = extract_payment_method(&raw_text_redacted);
    let is_topup = classify_topup_or_transfer(&merchant, &raw_text_redacted);
    let is_refund = raw_text_redacted.to_ascii_lowercase().contains("refund")
        || raw_text_redacted
            .to_ascii_lowercase()
            .contains("pengembalian dana");
    let tx_type = if is_topup {
        ReceiptTxType::WalletTopup
    } else if is_refund {
        ReceiptTxType::Refund
    } else {
        ReceiptTxType::Expense
    };

    let lower_all = raw_text_redacted.to_ascii_lowercase();
    let is_edc_slip_only = (lower_all.contains("approval code") || lower_all.contains("edc"))
        && !lower_all.contains("subtotal")
        && !lower_all.contains("pb1")
        && !lower_all.contains("qty");

    parse_fee_fields(&lines, &mut fees, &mut grand_total_minor, &mut total_conf);

    // Public transit single-fare fallback
    if service_type == ReceiptServiceType::PublicTransit && grand_total_minor == 0 {
        for line in &lines {
            let lo = line.to_ascii_lowercase();
            if (lo.contains("tarif") || lo.contains("fare") || lo.contains("biaya"))
                && let Some(amt) = extract_trailing_amount(line)
                && amt > 0
            {
                grand_total_minor = amt;
                fees.subtotal_minor = amt;
                total_conf = 8_800;
                break;
            }
        }
    }

    // Parse line items primarily for Grocery / FoodDelivery / Dining
    let line_items = if matches!(
        service_type,
        ReceiptServiceType::Grocery | ReceiptServiceType::FoodDelivery | ReceiptServiceType::Dining
    ) {
        parse_grocery_line_items(&lines, rules)
    } else {
        Vec::new()
    };

    if grand_total_minor == 0 {
        // Fallback: largest positive IDR amount on non-phone/NPWP lines
        let max_amt = lines
            .iter()
            .filter(|l| {
                let lo = l.to_ascii_lowercase();
                !lo.contains("npwp") && !lo.contains("telp") && !lo.contains("kembali")
            })
            .filter_map(|l| extract_trailing_amount(l))
            .filter(|&v| (500..100_000_000).contains(&v))
            .max()
            .unwrap_or(0);
        if max_amt > 0 {
            grand_total_minor = max_amt;
            total_conf = 5_500;
        }
    }

    // Apply active learning MerchantCorrectionRules with highest priority
    let merchant_norm = normalize_merchant_key(&merchant);
    for rule in rules {
        if !rule.merchant_pattern.trim().is_empty()
            && merchant_norm.contains(&normalize_merchant_key(&rule.merchant_pattern))
        {
            cat_code_owned = rule.target_category_code.clone();
            default_bucket = rule.target_bucket;
            break;
        }
    }
    if tx_type == ReceiptTxType::WalletTopup {
        service_type = if merchant_norm.contains("mrt") || merchant_norm.contains("jaklingko") {
            ReceiptServiceType::PublicTransit
        } else {
            ReceiptServiceType::Other
        };
        cat_code_owned = "1120".into();
    }

    let items_conf = if !line_items.is_empty() {
        9_000
    } else if fees.subtotal_minor > 0 {
        8_500
    } else if is_edc_slip_only {
        3_000
    } else {
        7_000
    };
    let mut draft = ExtractedReceiptDto {
        service_type,
        tx_type,
        merchant,
        order_id,
        occurred_date,
        occurred_time,
        payment_method,
        route_summary,
        line_items,
        fees,
        grand_total_minor,
        confidence: FieldConfidenceScores::compute(
            total_conf,
            merchant_conf,
            date_conf,
            items_conf,
        ),
        math_status: ReceiptMathStatus::NeedsReview,
        math_delta_minor: 0,
        source,
        raw_text_redacted,
        detected_pii_count,
        default_category_code: cat_code_owned,
        default_bucket,
        is_edc_slip_only,
    };
    validate_receipt_math(&mut draft);
    draft
}

pub fn build_grounded_ai_insights(facts: &MonthlyFinancialFacts) -> Vec<AiInsightCard> {
    let mut cards = Vec::new();
    let facts_json = serde_json::to_string(facts).unwrap_or_else(|_| "{}".into());

    if facts.delivery_fee_total_minor > 0 {
        let severity = if facts.delivery_fee_total_minor >= 150_000 {
            AiInsightSeverity::Warning
        } else {
            AiInsightSeverity::Info
        };
        cards.push(AiInsightCard {
            id: format!("delivery-{}", facts.cycle_label),
            cycle_label: facts.cycle_label.clone(),
            kind: AiInsightKind::DeliveryFeeLeakage,
            severity,
            title: "Kebocoran Biaya Antar & Aplikasi".into(),
            summary: format!(
                "{} pesanan pesan antar pada siklus ini menghabiskan Rp {} khusus ongkir, biaya layanan, dan platform.",
                facts.delivery_order_count,
                format_thousands(facts.delivery_fee_total_minor)
            ),
            primary_metric_label: "Total biaya antar".into(),
            primary_metric_minor: facts.delivery_fee_total_minor,
            facts_json: facts_json.clone(),
        });
    }

    if facts.ride_hailing_spend_minor > 0
        && facts.ride_hailing_spend_minor > facts.public_transit_spend_minor
    {
        let gap = facts
            .ride_hailing_spend_minor
            .saturating_sub(facts.public_transit_spend_minor);
        cards.push(AiInsightCard {
            id: format!("commute-{}", facts.cycle_label),
            cycle_label: facts.cycle_label.clone(),
            kind: AiInsightKind::CommuteOptimization,
            severity: if gap >= 100_000 {
                AiInsightSeverity::Warning
            } else {
                AiInsightSeverity::Info
            },
            title: "Peluang Hemat Komuter".into(),
            summary: format!(
                "Ojek/taksi online ({}x: Rp {}) lebih tinggi Rp {} dari transportasi umum ({}x: Rp {}).",
                facts.ride_hailing_count,
                format_thousands(facts.ride_hailing_spend_minor),
                format_thousands(gap),
                facts.public_transit_count,
                format_thousands(facts.public_transit_spend_minor)
            ),
            primary_metric_label: "Selisih ride-hailing".into(),
            primary_metric_minor: gap,
            facts_json: facts_json.clone(),
        });
    }

    if facts.planned_ef_needs_baseline_minor > 0 && facts.rolling_ef_needs_avg_minor > 0 {
        let drift = facts
            .rolling_ef_needs_avg_minor
            .saturating_sub(facts.planned_ef_needs_baseline_minor);
        let pct_drift =
            (i128::from(drift.abs()) * 100) / i128::from(facts.planned_ef_needs_baseline_minor);
        if drift > 0 && pct_drift >= 10 {
            let new_target = facts
                .rolling_ef_needs_avg_minor
                .saturating_mul(i64::from(facts.ef_multiplier_months));
            cards.push(AiInsightCard {
                id: format!("ef-drift-{}", facts.cycle_label),
                cycle_label: facts.cycle_label.clone(),
                kind: AiInsightKind::EmergencyFundDrift,
                severity: AiInsightSeverity::Warning,
                title: "Penyesuaian Target Dana Darurat".into(),
                summary: format!(
                    "Rata-rata kebutuhan pokok naik {}% (Rp {}) dari rencana awal. Pertimbangkan target dana darurat baru Rp {} ({} bulan).",
                    pct_drift,
                    format_thousands(drift),
                    format_thousands(new_target),
                    facts.ef_multiplier_months
                ),
                primary_metric_label: "Target dana darurat baru".into(),
                primary_metric_minor: new_target,
                facts_json: facts_json.clone(),
            });
        }
    }

    if let Some(bri) = facts.burn_rate_index_bps {
        let (severity, title, summary) = if bri <= 9_500 {
            (
                AiInsightSeverity::Good,
                "Alokasi Gaji Terkendali".into(),
                format!(
                    "Laju belanja berada di bawah jadwal (BRI {} bps). Pertahankan disiplin hingga akhir siklus.",
                    bri
                ),
            )
        } else if bri <= 10_500 {
            (
                AiInsightSeverity::Info,
                "Laju Belanja Sesuai Jadwal".into(),
                format!(
                    "Pengeluaran biaya hidup sejalan dengan progres hari (BRI {} bps). Jaga batas harian Anda.",
                    bri
                ),
            )
        } else {
            (
                AiInsightSeverity::Warning,
                "Laju Belanja Melebihi Rencana".into(),
                format!(
                    "Biaya hidup melaju lebih cepat dari jadwal siklus (BRI {} bps). Rem pos keinginan hingga akhir bulan.",
                    bri
                ),
            )
        };
        if cards.len() < 3 {
            cards.push(AiInsightCard {
                id: format!("alloc-{}", facts.cycle_label),
                cycle_label: facts.cycle_label.clone(),
                kind: AiInsightKind::AllocationHealth,
                severity,
                title,
                summary,
                primary_metric_label: "Biaya hidup siklus ini".into(),
                primary_metric_minor: facts.living_cost_minor,
                facts_json,
            });
        }
    }

    cards.truncate(3);
    cards
}

fn format_thousands(val: i64) -> String {
    let s = val.unsigned_abs().to_string();
    let mut out = String::new();
    for (idx, ch) in s.chars().rev().enumerate() {
        if idx > 0 && idx % 3 == 0 {
            out.push('.');
        }
        out.push(ch);
    }
    let rev: String = out.chars().rev().collect();
    if val < 0 { format!("-{rev}") } else { rev }
}
