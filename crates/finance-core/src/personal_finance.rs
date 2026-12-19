use crate::domain::{CoreError, CoreResult, validate_date};
use crate::reporting::sanitize_csv_cell;
use chrono::{Datelike, Days, Months, NaiveDate};
use serde::{Deserialize, Serialize};

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Money {
    pub minor_units: i64,
    pub currency_code: String,
}

impl Money {
    pub fn new(minor_units: i64, currency_code: impl Into<String>) -> Self {
        Self {
            minor_units,
            currency_code: currency_code.into(),
        }
    }

    pub fn checked_add(&self, other: &Self) -> CoreResult<Self> {
        if self.currency_code != other.currency_code {
            return Err(CoreError::Validation(format!(
                "Mata uang berbeda: {} vs {}",
                self.currency_code, other.currency_code
            )));
        }
        let total = self
            .minor_units
            .checked_add(other.minor_units)
            .ok_or_else(|| CoreError::Validation("Penjumlahan nominal overflow".into()))?;
        Ok(Self::new(total, self.currency_code.clone()))
    }

    pub fn checked_sub(&self, other: &Self) -> CoreResult<Self> {
        if self.currency_code != other.currency_code {
            return Err(CoreError::Validation(format!(
                "Mata uang berbeda: {} vs {}",
                self.currency_code, other.currency_code
            )));
        }
        let diff = self
            .minor_units
            .checked_sub(other.minor_units)
            .ok_or_else(|| CoreError::Validation("Pengurangan nominal overflow".into()))?;
        Ok(Self::new(diff, self.currency_code.clone()))
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BucketType {
    Needs,
    Wants,
    EmergencyFund,
    Investment,
    Giving,
}

impl BucketType {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Needs => "needs",
            Self::Wants => "wants",
            Self::EmergencyFund => "emergency_fund",
            Self::Investment => "investment",
            Self::Giving => "giving",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "needs" => Ok(Self::Needs),
            "wants" => Ok(Self::Wants),
            "emergency_fund" => Ok(Self::EmergencyFund),
            "investment" => Ok(Self::Investment),
            "giving" => Ok(Self::Giving),
            _ => Err(CoreError::Validation(format!(
                "Jenis alokasi tidak dikenal: {s}"
            ))),
        }
    }

    pub fn default_label(self) -> &'static str {
        match self {
            Self::Needs => "Kebutuhan Hidup",
            Self::Wants => "Keinginan & Gaya Hidup",
            Self::EmergencyFund => "Dana Darurat",
            Self::Investment => "Investasi",
            Self::Giving => "Donasi & Pengembangan",
        }
    }

    pub fn is_consumption(self) -> bool {
        matches!(self, Self::Needs | Self::Wants | Self::Giving)
    }

    pub fn is_wealth_transfer(self) -> bool {
        matches!(self, Self::EmergencyFund | Self::Investment)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SalaryPreset {
    Pareto80_20,
    Classic50_30_20,
    WealthBuilder50_20_20_10,
    Starter70_20_10,
    Custom,
}

impl SalaryPreset {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Pareto80_20 => "pareto_80_20",
            Self::Classic50_30_20 => "classic_50_30_20",
            Self::WealthBuilder50_20_20_10 => "wealth_builder_50_20_20_10",
            Self::Starter70_20_10 => "starter_70_20_10",
            Self::Custom => "custom",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "pareto_80_20" => Ok(Self::Pareto80_20),
            "classic_50_30_20" => Ok(Self::Classic50_30_20),
            "wealth_builder_50_20_20_10" => Ok(Self::WealthBuilder50_20_20_10),
            "starter_70_20_10" => Ok(Self::Starter70_20_10),
            "custom" => Ok(Self::Custom),
            _ => Err(CoreError::Validation(format!(
                "Preset gaji tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EmergencyRiskProfile {
    Single,
    Married,
    Freelancer,
}

impl EmergencyRiskProfile {
    pub fn months(self) -> u32 {
        match self {
            Self::Single => 6,
            Self::Married => 9,
            Self::Freelancer => 12,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SyncState {
    Pending,
    Synced,
    Conflict,
}

impl SyncState {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Pending => "pending",
            Self::Synced => "synced",
            Self::Conflict => "conflict",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "pending" => Ok(Self::Pending),
            "synced" => Ok(Self::Synced),
            "conflict" => Ok(Self::Conflict),
            _ => Err(CoreError::Validation(format!(
                "Status sinkron tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum BurnRateStatus {
    OnTrack,
    OnPace,
    Overspending,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RecurringBillStatus {
    Paid,
    Upcoming,
    Overdue,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BucketInput {
    pub bucket_type: BucketType,
    pub label: String,
    pub percent: u8,
}

impl BucketInput {
    pub fn new(bucket_type: BucketType, label: impl Into<String>, percent: u8) -> Self {
        Self {
            bucket_type,
            label: label.into(),
            percent,
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct AllocationBucket {
    pub id: String,
    pub bucket_type: BucketType,
    pub label: String,
    pub percent: u8,
    pub allocated_minor: i64,
    pub sort_order: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct SalaryPlan {
    pub id: String,
    pub workspace_id: String,
    pub net_income_minor: i64,
    pub side_income_minor: i64,
    pub total_income_minor: i64,
    pub preset: SalaryPreset,
    pub payday_day: u32,
    pub ef_multiplier_months: u32,
    pub auto_cascade_ef: bool,
    pub buckets: Vec<AllocationBucket>,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CategoryBucketMapping {
    pub workspace_id: String,
    pub account_code: String,
    pub account_name: String,
    pub bucket_type: BucketType,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct EmergencyFundStatus {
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

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PaydayCycleRange {
    pub cycle_label: String,
    pub start_date: String,
    pub end_date: String,
    pub payday_day: u32,
    pub total_days: i64,
    pub elapsed_days: i64,
    pub remaining_days: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct LivingCostSummary {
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
    pub burn_rate_status: BurnRateStatus,
    pub net_surplus_minor: i64,
    pub net_savings_rate_bps: Option<i64>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DailySpendPoint {
    pub date: String,
    pub day_index: i64,
    pub living_spent_minor: i64,
    pub allowance_minor: i64,
    pub tx_count: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ShareSlice {
    pub key: String,
    pub label: String,
    pub amount_minor: i64,
    pub share_of_spend_bps: i64,
    pub share_of_income_bps: Option<i64>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct BucketPacingItem {
    pub bucket_type: BucketType,
    pub label: String,
    pub budget_minor: i64,
    pub spent_minor: i64,
    pub utilization_bps: Option<i64>,
    pub overage_minor: i64,
    pub is_over_budget: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RecurringBillView {
    pub reminder_id: String,
    pub title: String,
    pub amount_minor: i64,
    pub wallet_code: String,
    pub category_code: String,
    pub due_date: String,
    pub window_start_day: i64,
    pub window_end_day: i64,
    pub status: RecurringBillStatus,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct PersonalAnalytics {
    pub workspace_id: String,
    pub cycle: PaydayCycleRange,
    pub plan: Option<SalaryPlan>,
    pub summary: LivingCostSummary,
    pub emergency_fund: EmergencyFundStatus,
    pub payday_split_executed: bool,
    pub daily_series: Vec<DailySpendPoint>,
    pub category_slices: Vec<ShareSlice>,
    pub bucket_slices: Vec<ShareSlice>,
    pub bucket_pacing: Vec<BucketPacingItem>,
    pub recurring_bills: Vec<RecurringBillView>,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MonthlyTrendPoint {
    pub cycle_label: String,
    pub income_minor: i64,
    pub living_cost_minor: i64,
    pub saved_invested_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MonthlyRecap {
    pub workspace_id: String,
    pub workspace_name: String,
    pub currency: String,
    pub cycle: PaydayCycleRange,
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
    pub trends: Vec<MonthlyTrendPoint>,
}

pub fn preset_buckets(preset: SalaryPreset, cascade_ef_to_investment: bool) -> Vec<BucketInput> {
    let mut items = match preset {
        SalaryPreset::Pareto80_20 => vec![
            BucketInput::new(BucketType::Needs, "Kebutuhan & Gaya Hidup", 80),
            BucketInput::new(BucketType::EmergencyFund, "Dana Darurat", 10),
            BucketInput::new(BucketType::Investment, "Investasi", 10),
        ],
        SalaryPreset::Classic50_30_20 => vec![
            BucketInput::new(BucketType::Needs, "Kebutuhan Hidup", 50),
            BucketInput::new(BucketType::Wants, "Keinginan", 30),
            BucketInput::new(BucketType::EmergencyFund, "Dana Darurat", 10),
            BucketInput::new(BucketType::Investment, "Investasi", 10),
        ],
        SalaryPreset::WealthBuilder50_20_20_10 | SalaryPreset::Custom => vec![
            BucketInput::new(BucketType::Needs, "Kebutuhan Harian", 50),
            BucketInput::new(BucketType::EmergencyFund, "Dana Darurat", 20),
            BucketInput::new(BucketType::Investment, "Investasi", 20),
            BucketInput::new(BucketType::Wants, "Gaya Hidup & Donasi", 10),
        ],
        SalaryPreset::Starter70_20_10 => vec![
            BucketInput::new(BucketType::Needs, "Kebutuhan Pokok", 55),
            BucketInput::new(BucketType::Wants, "Keinginan Ringan", 15),
            BucketInput::new(BucketType::EmergencyFund, "Dana Darurat", 10),
            BucketInput::new(BucketType::Investment, "Investasi", 10),
            BucketInput::new(BucketType::Giving, "Donasi & Akselerasi", 10),
        ],
    };

    if cascade_ef_to_investment {
        let mut redirected: u8 = 0;
        for b in &mut items {
            if b.bucket_type == BucketType::EmergencyFund {
                redirected = redirected.saturating_add(b.percent);
                b.percent = 0;
            }
        }
        if redirected > 0 {
            if let Some(inv) = items
                .iter_mut()
                .find(|b| b.bucket_type == BucketType::Investment)
            {
                inv.percent = inv.percent.saturating_add(redirected);
            } else {
                items.push(BucketInput::new(
                    BucketType::Investment,
                    "Investasi",
                    redirected,
                ));
            }
        }
    }
    items
}

pub fn validate_bucket_percentages(buckets: &[BucketInput]) -> CoreResult<()> {
    if buckets.is_empty() {
        return Err(CoreError::Validation(
            "Minimal satu pos alokasi gaji wajib diisi".into(),
        ));
    }
    let mut sum: u32 = 0;
    for b in buckets {
        if b.label.trim().is_empty() || b.label.chars().count() > 60 {
            return Err(CoreError::Validation(
                "Nama pos alokasi harus 1–60 karakter".into(),
            ));
        }
        if b.percent > 100 {
            return Err(CoreError::Validation(
                "Persentase alokasi harus antara 0% dan 100%".into(),
            ));
        }
        sum += u32::from(b.percent);
    }
    if sum != 100 {
        return Err(CoreError::Validation(format!(
            "Total persentase alokasi harus tepat 100% (saat ini {sum}%)"
        )));
    }
    Ok(())
}

/// Distributes `net_income_minor` using the Largest Remainder (Hamilton) Method.
/// Guarantees `sum(allocated_minor) == net_income_minor` with zero floating-point math.
pub fn allocate_salary_hamilton(
    net_income_minor: i64,
    buckets: &[BucketInput],
) -> CoreResult<Vec<AllocationBucket>> {
    if net_income_minor < 0 {
        return Err(CoreError::Validation(
            "Pendapatan bersih tidak boleh negatif".into(),
        ));
    }
    validate_bucket_percentages(buckets)?;

    let income = i128::from(net_income_minor);
    let mut floors: Vec<i128> = Vec::with_capacity(buckets.len());
    let mut remainders: Vec<(usize, i128)> = Vec::with_capacity(buckets.len());
    let mut floor_sum: i128 = 0;

    for (idx, b) in buckets.iter().enumerate() {
        let numerator = income
            .checked_mul(i128::from(b.percent))
            .ok_or_else(|| CoreError::Validation("Overflow kalkulasi alokasi gaji".into()))?;
        let q = numerator / 100;
        let r = numerator % 100;
        floors.push(q);
        remainders.push((idx, r));
        floor_sum += q;
    }

    let leftover = income - floor_sum;
    // Deterministic descending remainder sort, ties broken by lower bucket index
    remainders.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(&b.0)));

    let mut add_one = vec![0_i128; buckets.len()];
    let units = usize::try_from(leftover).unwrap_or(0).min(buckets.len());
    for (bucket_idx, _) in remainders.iter().take(units) {
        add_one[*bucket_idx] = 1;
    }

    let mut result = Vec::with_capacity(buckets.len());
    for (idx, b) in buckets.iter().enumerate() {
        let amt = i64::try_from(floors[idx] + add_one[idx])
            .map_err(|_| CoreError::Validation("Nominal alokasi melebihi batas i64".into()))?;
        result.push(AllocationBucket {
            id: String::new(),
            bucket_type: b.bucket_type,
            label: b.label.trim().to_owned(),
            percent: b.percent,
            allocated_minor: amt,
            sort_order: i64::try_from(idx).unwrap_or(0),
            updated_at_epoch_ms: 0,
            sync_state: SyncState::Pending,
        });
    }
    Ok(result)
}

pub fn compute_emergency_fund_status(
    rolling_needs_avg_minor: Option<i64>,
    planned_needs_minor: i64,
    multiplier_months: u32,
    current_ef_minor: i64,
    monthly_ef_alloc_minor: i64,
) -> EmergencyFundStatus {
    let mult = multiplier_months.clamp(3, 24);
    let (baseline, used_rolling) = match rolling_needs_avg_minor {
        Some(avg) if avg > 0 => (avg, true),
        _ => (planned_needs_minor.max(0), false),
    };
    let target =
        i64::try_from(i128::from(baseline).saturating_mul(i128::from(mult))).unwrap_or(i64::MAX);
    let current = current_ef_minor.max(0);
    let remaining = target.saturating_sub(current).max(0);
    let is_funded = target > 0 && current >= target;

    let progress_bps = if target > 0 {
        Some(
            i64::try_from(i128::from(current).saturating_mul(10_000) / i128::from(target))
                .unwrap_or(0),
        )
    } else {
        None
    };
    let months_covered_tenths = if baseline > 0 {
        Some(
            i64::try_from(i128::from(current).saturating_mul(10) / i128::from(baseline))
                .unwrap_or(0),
        )
    } else {
        None
    };
    let estimated_months_to_full = if is_funded {
        Some(0)
    } else if target > 0 && monthly_ef_alloc_minor > 0 {
        let num = i128::from(remaining);
        let den = i128::from(monthly_ef_alloc_minor);
        let ceil = (num + den - 1) / den;
        i64::try_from(ceil).ok()
    } else {
        None
    };

    EmergencyFundStatus {
        baseline_needs_minor: baseline,
        used_rolling_average: used_rolling,
        multiplier_months: mult,
        target_minor: target,
        current_minor: current,
        remaining_minor: remaining,
        progress_bps,
        months_covered_tenths,
        estimated_months_to_full,
        is_funded,
        recommend_cascade_to_investment: is_funded,
    }
}

fn days_in_month(year: i32, month: u32) -> u32 {
    let Some(first) = NaiveDate::from_ymd_opt(year, month, 1) else {
        return 30;
    };
    let Some(next) = first.checked_add_months(Months::new(1)) else {
        return 30;
    };
    next.signed_duration_since(first).num_days() as u32
}

fn clamped_ymd(year: i32, month: u32, target_day: u32) -> NaiveDate {
    let max_d = days_in_month(year, month);
    let d = target_day.clamp(1, max_d);
    NaiveDate::from_ymd_opt(year, month, d)
        .unwrap_or_else(|| NaiveDate::from_ymd_opt(2026, 1, 1).expect("valid fallback date"))
}

pub fn resolve_payday_cycle(anchor: NaiveDate, payday_day: u32) -> PaydayCycleRange {
    let day_cfg = payday_day.clamp(1, 31);
    if day_cfg == 1 {
        let start = NaiveDate::from_ymd_opt(anchor.year(), anchor.month(), 1).unwrap_or(anchor);
        let end = start
            .checked_add_months(Months::new(1))
            .and_then(|d| d.checked_sub_days(Days::new(1)))
            .unwrap_or(anchor);
        let total = end.signed_duration_since(start).num_days() + 1;
        let elapsed = (anchor.signed_duration_since(start).num_days() + 1).clamp(1, total);
        let remaining = (total - elapsed + 1).max(1);
        return PaydayCycleRange {
            cycle_label: format!("{:04}-{:02}", anchor.year(), anchor.month()),
            start_date: start.to_string(),
            end_date: end.to_string(),
            payday_day: day_cfg,
            total_days: total,
            elapsed_days: elapsed,
            remaining_days: remaining,
        };
    }

    let this_month_start = clamped_ymd(anchor.year(), anchor.month(), day_cfg);
    let (start, next_start) = if anchor >= this_month_start {
        let next_m = this_month_start
            .checked_add_months(Months::new(1))
            .unwrap_or(this_month_start);
        (
            this_month_start,
            clamped_ymd(next_m.year(), next_m.month(), day_cfg),
        )
    } else {
        let prev_m = NaiveDate::from_ymd_opt(anchor.year(), anchor.month(), 1)
            .and_then(|d| d.checked_sub_months(Months::new(1)))
            .unwrap_or(anchor);
        (
            clamped_ymd(prev_m.year(), prev_m.month(), day_cfg),
            this_month_start,
        )
    };
    let end = next_start.checked_sub_days(Days::new(1)).unwrap_or(anchor);
    let total = (end.signed_duration_since(start).num_days() + 1).max(1);
    let elapsed = (anchor.signed_duration_since(start).num_days() + 1).clamp(1, total);
    let remaining = (total - elapsed + 1).max(1);

    PaydayCycleRange {
        cycle_label: format!("{:04}-{:02}", end.year(), end.month()),
        start_date: start.to_string(),
        end_date: end.to_string(),
        payday_day: day_cfg,
        total_days: total,
        elapsed_days: elapsed,
        remaining_days: remaining,
    }
}

pub fn shift_cycle_anchor(anchor: NaiveDate, months_delta: i32) -> NaiveDate {
    if months_delta >= 0 {
        anchor
            .checked_add_months(Months::new(months_delta.unsigned_abs()))
            .unwrap_or(anchor)
    } else {
        anchor
            .checked_sub_months(Months::new(months_delta.unsigned_abs()))
            .unwrap_or(anchor)
    }
}

pub fn compute_living_cost_pacing(
    net_income_minor: i64,
    living_budget_minor: i64,
    living_spent_minor: i64,
    _wealth_transfers_minor: i64,
    elapsed_days: i64,
    total_days: i64,
) -> LivingCostSummary {
    let total_d = total_days.max(1);
    let elapsed_d = elapsed_days.clamp(1, total_d);
    let remaining_d = (total_d - elapsed_d + 1).max(1);

    let daily_baseline = if living_budget_minor > 0 {
        living_budget_minor / total_d
    } else {
        0
    };
    let remaining_budget = living_budget_minor.saturating_sub(living_spent_minor);
    let daily_safe_to_spend = if remaining_budget > 0 {
        remaining_budget / remaining_d
    } else {
        0
    };

    // BRI = (spent / budget) / (elapsed / total) = (spent * total * 10000) / (budget * elapsed)
    let burn_rate_bps = if living_budget_minor > 0 {
        let num = i128::from(living_spent_minor.max(0))
            .saturating_mul(i128::from(total_d))
            .saturating_mul(10_000);
        let den = i128::from(living_budget_minor).saturating_mul(i128::from(elapsed_d));
        i64::try_from(num / den).ok()
    } else {
        None
    };

    let burn_rate_status = match burn_rate_bps {
        Some(bps) if bps > 10_500 => BurnRateStatus::Overspending,
        Some(bps) if bps > 9_500 => BurnRateStatus::OnPace,
        _ => BurnRateStatus::OnTrack,
    };

    let net_surplus = net_income_minor.saturating_sub(living_spent_minor);
    let net_savings_rate_bps = if net_income_minor > 0 {
        let num = i128::from(net_surplus).saturating_mul(10_000);
        let den = i128::from(net_income_minor);
        i64::try_from(num / den).ok()
    } else {
        None
    };

    LivingCostSummary {
        net_income_minor,
        living_budget_minor,
        needs_budget_minor: 0,
        wants_budget_minor: 0,
        emergency_budget_minor: 0,
        investment_budget_minor: 0,
        needs_spent_minor: 0,
        wants_spent_minor: 0,
        giving_spent_minor: 0,
        living_cost_minor: living_spent_minor,
        emergency_contributed_minor: 0,
        investment_contributed_minor: 0,
        daily_baseline_allowance_minor: daily_baseline,
        daily_safe_to_spend_minor: daily_safe_to_spend,
        burn_rate_bps,
        burn_rate_status,
        net_surplus_minor: net_surplus,
        net_savings_rate_bps,
    }
}

pub fn default_bucket_for_account_code(code: &str) -> BucketType {
    match code {
        "1150" => BucketType::EmergencyFund,
        "1160" => BucketType::Investment,
        "6140" => BucketType::Wants,
        "6160" => BucketType::Giving,
        "6100" | "6110" | "6120" | "6130" | "6150" => BucketType::Needs,
        _ => BucketType::Needs,
    }
}

pub fn compute_bps(part: i64, whole: i64) -> Option<i64> {
    if whole <= 0 {
        return None;
    }
    i64::try_from(i128::from(part).saturating_mul(10_000) / i128::from(whole)).ok()
}

pub fn parse_anchor_date(anchor_date: &str) -> CoreResult<NaiveDate> {
    validate_date(anchor_date)
}

pub fn export_monthly_recap_csv(recap: &MonthlyRecap) -> CoreResult<String> {
    let mut wtr = csv::Writer::from_writer(Vec::new());
    wtr.write_record([
        &sanitize_csv_cell(&recap.workspace_name),
        &recap.cycle.cycle_label,
        &recap.currency,
    ])
    .map_err(|e| CoreError::Exchange(e.to_string()))?;
    for (k, v) in [
        ("Mulai periode", recap.cycle.start_date.clone()),
        ("Akhir periode", recap.cycle.end_date.clone()),
        ("Pendapatan bersih", recap.net_income_minor.to_string()),
        (
            "Kebutuhan pokok (Needs)",
            recap.baseline_needs_minor.to_string(),
        ),
        (
            "Keinginan & donasi",
            recap.wants_and_giving_minor.to_string(),
        ),
        (
            "Total biaya hidup",
            recap.total_living_cost_minor.to_string(),
        ),
        (
            "Rata-rata harian",
            recap.daily_average_spend_minor.to_string(),
        ),
        (
            "Hari belanja tertinggi",
            recap.highest_spend_date.clone().unwrap_or_default(),
        ),
        (
            "Nominal belanja tertinggi",
            recap.highest_spend_minor.to_string(),
        ),
        (
            "Target Dana Darurat",
            recap.emergency_allocated_minor.to_string(),
        ),
        (
            "Realisasi Dana Darurat",
            recap.emergency_actual_minor.to_string(),
        ),
        (
            "Target Investasi",
            recap.investment_allocated_minor.to_string(),
        ),
        (
            "Realisasi Investasi",
            recap.investment_actual_minor.to_string(),
        ),
        (
            "Surplus / Defisit bersih",
            recap.net_surplus_minor.to_string(),
        ),
        (
            "Rasio tabungan (bps)",
            recap
                .net_savings_rate_bps
                .map(|v| v.to_string())
                .unwrap_or_default(),
        ),
    ] {
        wtr.write_record([k, &sanitize_csv_cell(&v), ""])
            .map_err(|e| CoreError::Exchange(e.to_string()))?;
    }
    wtr.write_record(["Siklus", "Pendapatan", "Biaya Hidup & Tabungan"])
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    for t in &recap.trends {
        wtr.write_record([
            &sanitize_csv_cell(&t.cycle_label),
            &t.income_minor.to_string(),
            &format!("{} / {}", t.living_cost_minor, t.saved_invested_minor),
        ])
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    }
    let bytes = wtr
        .into_inner()
        .map_err(|e| CoreError::Exchange(e.to_string()))?;
    String::from_utf8(bytes).map_err(|e| CoreError::Exchange(e.to_string()))
}

pub fn export_monthly_recap_json(recap: &MonthlyRecap) -> CoreResult<String> {
    serde_json::to_string_pretty(recap).map_err(Into::into)
}
