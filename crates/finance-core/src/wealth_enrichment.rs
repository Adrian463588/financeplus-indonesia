use crate::domain::{CoreError, CoreResult};
use crate::personal_finance::{BucketType, SyncState};
use chrono::{Days, NaiveDate};
use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum RolloverPolicy {
    Reset,
    CarryPositive,
    CarrySigned,
    SweepToWealth,
}

impl RolloverPolicy {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Reset => "reset",
            Self::CarryPositive => "carry_positive",
            Self::CarrySigned => "carry_signed",
            Self::SweepToWealth => "sweep_to_wealth",
        }
    }

    pub fn parse(s: &str) -> CoreResult<Self> {
        match s {
            "reset" => Ok(Self::Reset),
            "carry_positive" => Ok(Self::CarryPositive),
            "carry_signed" => Ok(Self::CarrySigned),
            "sweep_to_wealth" => Ok(Self::SweepToWealth),
            _ => Err(CoreError::Validation(format!(
                "Kebijakan roll-over tidak dikenal: {s}"
            ))),
        }
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RolloverResult {
    pub effective_budget_minor: i64,
    pub carry_minor: i64,
    pub sweep_to_wealth_minor: i64,
}

pub fn compute_envelope_rollover(
    policy: RolloverPolicy,
    base_budget_minor: i64,
    prev_budget_minor: i64,
    prev_spent_minor: i64,
) -> RolloverResult {
    let base = base_budget_minor.max(0);
    let unspent = prev_budget_minor.saturating_sub(prev_spent_minor);
    match policy {
        RolloverPolicy::Reset => RolloverResult {
            effective_budget_minor: base,
            carry_minor: 0,
            sweep_to_wealth_minor: 0,
        },
        RolloverPolicy::CarryPositive => {
            let carry = unspent.max(0);
            RolloverResult {
                effective_budget_minor: base.saturating_add(carry),
                carry_minor: carry,
                sweep_to_wealth_minor: 0,
            }
        }
        RolloverPolicy::CarrySigned => RolloverResult {
            effective_budget_minor: base.saturating_add(unspent).max(0),
            carry_minor: unspent,
            sweep_to_wealth_minor: 0,
        },
        RolloverPolicy::SweepToWealth => RolloverResult {
            effective_budget_minor: base,
            carry_minor: 0,
            sweep_to_wealth_minor: unspent.max(0),
        },
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RingFencedSafeToSpend {
    pub free_to_spend_minor: i64,
    pub remaining_variable_minor: i64,
    pub daily_safe_to_spend_minor: i64,
}

pub fn compute_ring_fenced_safe_to_spend(
    net_income_minor: i64,
    ef_lock_minor: i64,
    invest_lock_minor: i64,
    fixed_reserves_minor: i64,
    variable_spent_mtd_minor: i64,
    remaining_days: i64,
) -> RingFencedSafeToSpend {
    let locked = ef_lock_minor
        .max(0)
        .saturating_add(invest_lock_minor.max(0))
        .saturating_add(fixed_reserves_minor.max(0));
    let free = net_income_minor.max(0).saturating_sub(locked).max(0);
    let rem_var = free.saturating_sub(variable_spent_mtd_minor.max(0)).max(0);
    let days = remaining_days.max(1);
    RingFencedSafeToSpend {
        free_to_spend_minor: free,
        remaining_variable_minor: rem_var,
        daily_safe_to_spend_minor: rem_var / days,
    }
}

pub fn validate_zero_based_allocation(
    net_income_minor: i64,
    envelopes_minor: &[i64],
) -> CoreResult<i64> {
    let sum = envelopes_minor.iter().try_fold(0_i64, |acc, &v| {
        if v < 0 {
            return Err(CoreError::Validation(
                "Nominal amplop tidak boleh negatif".into(),
            ));
        }
        acc.checked_add(v)
            .ok_or_else(|| CoreError::Validation("Total amplop overflow".into()))
    })?;
    let unallocated = net_income_minor.saturating_sub(sum);
    Ok(unallocated)
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ParetoInputItem {
    pub key: String,
    pub label: String,
    pub amount_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ParetoEntry {
    pub key: String,
    pub label: String,
    pub amount_minor: i64,
    pub share_bps: i64,
    pub cumulative_bps: i64,
    pub is_vital_few: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ParetoAnalysis {
    pub total_minor: i64,
    pub vital_few_count: usize,
    pub total_categories: usize,
    pub pcr_bps: i64,
    pub vital_few_share_bps: i64,
    pub entries: Vec<ParetoEntry>,
    pub trim_15_monthly_saving_minor: i64,
    pub trim_20_monthly_saving_minor: i64,
}

pub fn compute_pareto_analysis(items: &[ParetoInputItem]) -> ParetoAnalysis {
    let mut filtered: Vec<ParetoInputItem> = items
        .iter()
        .filter(|i| i.amount_minor > 0)
        .cloned()
        .collect();
    filtered.sort_by(|a, b| {
        b.amount_minor
            .cmp(&a.amount_minor)
            .then_with(|| a.key.cmp(&b.key))
    });

    let total: i64 = filtered
        .iter()
        .fold(0_i64, |acc, i| acc.saturating_add(i.amount_minor));
    if total <= 0 || filtered.is_empty() {
        return ParetoAnalysis {
            total_minor: 0,
            vital_few_count: 0,
            total_categories: 0,
            pcr_bps: 0,
            vital_few_share_bps: 0,
            entries: Vec::new(),
            trim_15_monthly_saving_minor: 0,
            trim_20_monthly_saving_minor: 0,
        };
    }

    let mut cum = 0_i64;
    let mut cutoff_reached = false;
    let mut vital_count = 0_usize;
    let mut vital_sum = 0_i64;
    let mut vital_share_bps = 0_i64;
    let mut entries = Vec::with_capacity(filtered.len());

    for item in &filtered {
        cum = cum.saturating_add(item.amount_minor);
        let share_bps = (i128::from(item.amount_minor) * 10_000 / i128::from(total)) as i64;
        let cumulative_bps = (i128::from(cum) * 10_000 / i128::from(total)) as i64;
        let is_vital_few = !cutoff_reached;
        if is_vital_few {
            vital_count += 1;
            vital_sum = vital_sum.saturating_add(item.amount_minor);
            vital_share_bps = cumulative_bps;
            if cumulative_bps >= 8_000 {
                cutoff_reached = true;
            }
        }
        entries.push(ParetoEntry {
            key: item.key.clone(),
            label: item.label.clone(),
            amount_minor: item.amount_minor,
            share_bps,
            cumulative_bps,
            is_vital_few,
        });
    }

    let total_cats = entries.len();
    let pcr_bps = (i128::from(vital_count as i64) * 10_000 / i128::from(total_cats as i64)) as i64;
    let trim_15 = (i128::from(vital_sum) * 15 / 100) as i64;
    let trim_20 = (i128::from(vital_sum) * 20 / 100) as i64;

    ParetoAnalysis {
        total_minor: total,
        vital_few_count: vital_count,
        total_categories: total_cats,
        pcr_bps,
        vital_few_share_bps: vital_share_bps,
        entries,
        trim_15_monthly_saving_minor: trim_15,
        trim_20_monthly_saving_minor: trim_20,
    }
}

pub fn compute_opportunity_cost_fv_minor(
    principal_minor: i64,
    annual_rate_bps: i64,
    years: u32,
) -> i64 {
    if principal_minor <= 0 || years == 0 {
        return principal_minor.max(0);
    }
    let r = (annual_rate_bps.max(0) as f64) / 10_000.0;
    let factor = (1.0 + r).powi(years as i32);
    let fv = (principal_minor as f64) * factor;
    if !fv.is_finite() || fv >= (i64::MAX as f64) {
        return i64::MAX;
    }
    fv.floor() as i64
}

pub fn convert_currency_minor(amount_minor: i64, rate_to_base_micro: i64) -> CoreResult<i64> {
    if rate_to_base_micro <= 0 {
        return Err(CoreError::Validation(
            "Kurs FX harus lebih besar dari 0".into(),
        ));
    }
    let scaled = i128::from(amount_minor)
        .checked_mul(i128::from(rate_to_base_micro))
        .ok_or_else(|| CoreError::Validation("Konversi kurs overflow".into()))?;
    let rounded = if scaled >= 0 {
        (scaled + 500_000) / 1_000_000
    } else {
        (scaled - 500_000) / 1_000_000
    };
    i64::try_from(rounded).map_err(|_| CoreError::Validation("Hasil konversi kurs overflow".into()))
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct EnvelopeConfig {
    pub workspace_id: String,
    pub category_code: String,
    pub rollover_policy: RolloverPolicy,
    pub reserve_locked: bool,
    pub fixed_reserve_minor: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct FxRateSnapshot {
    pub workspace_id: String,
    pub currency_code: String,
    pub rate_to_idr_micro: i64,
    pub as_of_date: String,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct NestedCategoryMeta {
    pub workspace_id: String,
    pub account_code: String,
    pub parent_code: String,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DebtAccount {
    pub id: String,
    pub workspace_id: String,
    pub name: String,
    pub is_receivable: bool,
    pub principal_minor: i64,
    pub annual_rate_bps: i64,
    pub min_payment_minor: i64,
    pub due_day: u32,
    pub active: bool,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum DebtPayoffStrategy {
    Avalanche,
    Snowball,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DebtInput {
    pub id: String,
    pub name: String,
    pub principal_minor: i64,
    pub annual_rate_bps: i64,
    pub min_payment_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DebtPayoffSummary {
    pub strategy: DebtPayoffStrategy,
    pub months_to_payoff: u32,
    pub total_interest_minor: i64,
    pub total_paid_minor: i64,
    pub payoff_order: Vec<String>,
    pub completed: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct DebtStrategyComparison {
    pub avalanche: DebtPayoffSummary,
    pub snowball: DebtPayoffSummary,
    pub interest_saved_avalanche_minor: i64,
    pub months_diff: i64,
}

pub fn simulate_debt_payoff(
    debts: &[DebtInput],
    extra_monthly_minor: i64,
    strategy: DebtPayoffStrategy,
) -> DebtPayoffSummary {
    struct State {
        id: String,
        balance: i64,
        rate_bps: i64,
        min_pay: i64,
        paid_off: bool,
    }
    let mut items: Vec<State> = debts
        .iter()
        .filter(|d| d.principal_minor > 0)
        .map(|d| State {
            id: d.id.clone(),
            balance: d.principal_minor,
            rate_bps: d.annual_rate_bps.max(0),
            min_pay: d.min_payment_minor.max(0),
            paid_off: false,
        })
        .collect();

    if items.is_empty() {
        return DebtPayoffSummary {
            strategy,
            months_to_payoff: 0,
            total_interest_minor: 0,
            total_paid_minor: 0,
            payoff_order: Vec::new(),
            completed: true,
        };
    }

    let base_budget = items.iter().fold(extra_monthly_minor.max(0), |acc, s| {
        acc.saturating_add(s.min_pay)
    });
    let mut total_interest = 0_i64;
    let mut total_paid = 0_i64;
    let mut payoff_order = Vec::with_capacity(items.len());
    let mut months = 0_u32;

    while months < 600 && items.iter().any(|s| s.balance > 0) {
        months += 1;
        // 1. Accrue monthly integer interest
        for s in &mut items {
            if s.balance > 0 && s.rate_bps > 0 {
                let interest = (i128::from(s.balance) * i128::from(s.rate_bps) / 120_000) as i64;
                s.balance = s.balance.saturating_add(interest);
                total_interest = total_interest.saturating_add(interest);
            }
        }
        // 2. Pay minimum on every active debt from total monthly budget
        let mut remaining_budget = base_budget;
        for s in &mut items {
            if s.balance <= 0 {
                continue;
            }
            let due = s.min_pay.min(s.balance).min(remaining_budget);
            s.balance = s.balance.saturating_sub(due);
            remaining_budget = remaining_budget.saturating_sub(due);
            total_paid = total_paid.saturating_add(due);
        }
        // 3. Direct remaining extra + freed minimums using Avalanche or Snowball priority
        let mut indices: Vec<usize> = (0..items.len()).filter(|&i| items[i].balance > 0).collect();
        indices.sort_by(|&a, &b| match strategy {
            DebtPayoffStrategy::Avalanche => items[b]
                .rate_bps
                .cmp(&items[a].rate_bps)
                .then_with(|| items[a].balance.cmp(&items[b].balance))
                .then_with(|| items[a].id.cmp(&items[b].id)),
            DebtPayoffStrategy::Snowball => items[a]
                .balance
                .cmp(&items[b].balance)
                .then_with(|| items[b].rate_bps.cmp(&items[a].rate_bps))
                .then_with(|| items[a].id.cmp(&items[b].id)),
        });
        for idx in indices {
            if remaining_budget <= 0 {
                break;
            }
            let s = &mut items[idx];
            let pay = s.balance.min(remaining_budget);
            s.balance = s.balance.saturating_sub(pay);
            remaining_budget = remaining_budget.saturating_sub(pay);
            total_paid = total_paid.saturating_add(pay);
        }
        // 4. Record newly paid-off items
        for s in &mut items {
            if !s.paid_off && s.balance == 0 {
                s.paid_off = true;
                payoff_order.push(s.id.clone());
            }
        }
    }

    let completed = items.iter().all(|s| s.balance == 0);
    DebtPayoffSummary {
        strategy,
        months_to_payoff: months,
        total_interest_minor: total_interest,
        total_paid_minor: total_paid,
        payoff_order,
        completed,
    }
}

pub fn compare_debt_strategies(
    debts: &[DebtInput],
    extra_monthly_minor: i64,
) -> DebtStrategyComparison {
    let avalanche = simulate_debt_payoff(debts, extra_monthly_minor, DebtPayoffStrategy::Avalanche);
    let snowball = simulate_debt_payoff(debts, extra_monthly_minor, DebtPayoffStrategy::Snowball);
    let saved = snowball
        .total_interest_minor
        .saturating_sub(avalanche.total_interest_minor);
    let months_diff = i64::from(snowball.months_to_payoff) - i64::from(avalanche.months_to_payoff);
    DebtStrategyComparison {
        avalanche,
        snowball,
        interest_saved_avalanche_minor: saved,
        months_diff,
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct InvestmentHolding {
    pub id: String,
    pub workspace_id: String,
    pub asset_class: String,
    pub label: String,
    pub value_minor: i64,
    pub target_weight_bps: i64,
    pub gold_weight_mg: i64,
    pub updated_at_epoch_ms: i64,
    pub sync_state: SyncState,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RebalanceDriftItem {
    pub asset_class: String,
    pub value_minor: i64,
    pub actual_weight_bps: i64,
    pub target_weight_bps: i64,
    pub drift_bps: i64,
    pub needs_rebalance: bool,
    pub suggested_contribution_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct RebalanceReport {
    pub total_value_minor: i64,
    pub any_flagged: bool,
    pub items: Vec<RebalanceDriftItem>,
}

pub fn compute_rebalancing_drift(
    holdings: &[InvestmentHolding],
    next_contribution_minor: i64,
) -> RebalanceReport {
    let mut by_class: BTreeMap<String, (i64, i64)> = BTreeMap::new();
    for h in holdings {
        let entry = by_class.entry(h.asset_class.clone()).or_insert((0, 0));
        entry.0 = entry.0.saturating_add(h.value_minor.max(0));
        entry.1 = entry.1.saturating_add(h.target_weight_bps.max(0));
    }
    let total: i64 = by_class
        .values()
        .fold(0_i64, |acc, (v, _)| acc.saturating_add(*v));
    if total <= 0 || by_class.is_empty() {
        return RebalanceReport {
            total_value_minor: 0,
            any_flagged: false,
            items: Vec::new(),
        };
    }

    let total_with_contrib = total.saturating_add(next_contribution_minor.max(0));
    let mut deficits: Vec<(String, i64)> = Vec::new();
    let mut items = Vec::with_capacity(by_class.len());
    for (cls, (val, target_bps)) in &by_class {
        let actual_bps = (i128::from(*val) * 10_000 / i128::from(total)) as i64;
        let drift_bps = actual_bps - *target_bps;
        let target_val_after =
            (i128::from(total_with_contrib) * i128::from(*target_bps) / 10_000) as i64;
        let deficit = (target_val_after - *val).max(0);
        deficits.push((cls.clone(), deficit));
        items.push(RebalanceDriftItem {
            asset_class: cls.clone(),
            value_minor: *val,
            actual_weight_bps: actual_bps,
            target_weight_bps: *target_bps,
            drift_bps,
            needs_rebalance: drift_bps.abs() > 500,
            suggested_contribution_minor: 0,
        });
    }

    let total_deficit: i64 = deficits
        .iter()
        .fold(0_i64, |acc, (_, d)| acc.saturating_add(*d));
    if next_contribution_minor > 0 && total_deficit > 0 {
        let mut allocated = 0_i64;
        let mut max_idx = 0_usize;
        for (idx, item) in items.iter_mut().enumerate() {
            let def = deficits[idx].1;
            let alloc = (i128::from(next_contribution_minor) * i128::from(def)
                / i128::from(total_deficit)) as i64;
            item.suggested_contribution_minor = alloc;
            allocated = allocated.saturating_add(alloc);
            if def > deficits[max_idx].1 {
                max_idx = idx;
            }
        }
        let rem = next_contribution_minor.saturating_sub(allocated);
        if rem > 0 {
            items[max_idx].suggested_contribution_minor = items[max_idx]
                .suggested_contribution_minor
                .saturating_add(rem);
        }
    }

    let any_flagged = items.iter().any(|i| i.needs_rebalance);
    RebalanceReport {
        total_value_minor: total,
        any_flagged,
        items,
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct ScheduledCashflowEvent {
    pub title: String,
    pub date: String,
    pub signed_amount_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CashflowForecastDay {
    pub day_index: u32,
    pub date: String,
    pub balance_minor: i64,
    pub is_crunch: bool,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct CashflowForecast90d {
    pub start_balance_minor: i64,
    pub min_buffer_minor: i64,
    pub ending_balance_minor: i64,
    pub lowest_balance_minor: i64,
    pub first_crunch_date: Option<String>,
    pub crunch_days_count: usize,
    pub days: Vec<CashflowForecastDay>,
}

pub fn compute_90_day_cashflow_forecast(
    start_date: &str,
    start_balance_minor: i64,
    avg_daily_variable_expense_minor: i64,
    min_buffer_minor: i64,
    scheduled_events: &[ScheduledCashflowEvent],
) -> CoreResult<CashflowForecast90d> {
    let base = NaiveDate::parse_from_str(start_date.trim(), "%Y-%m-%d")
        .map_err(|_| CoreError::Validation(format!("Tanggal awal tidak valid: {start_date}")))?;
    let mut by_date: BTreeMap<String, i64> = BTreeMap::new();
    for ev in scheduled_events {
        let e = by_date.entry(ev.date.trim().to_owned()).or_insert(0);
        *e = e.saturating_add(ev.signed_amount_minor);
    }

    let daily_var = avg_daily_variable_expense_minor.max(0);
    let mut bal = start_balance_minor;
    let mut lowest = bal;
    let mut first_crunch = None;
    let mut crunch_count = 0_usize;
    let mut days = Vec::with_capacity(91);

    for d in 0..=90_u32 {
        let cur = base
            .checked_add_days(Days::new(u64::from(d)))
            .ok_or_else(|| CoreError::Validation("Tanggal proyeksi overflow".into()))?;
        let ds = cur.format("%Y-%m-%d").to_string();
        if d > 0 {
            let delta = by_date.get(&ds).copied().unwrap_or(0);
            bal = bal.saturating_add(delta).saturating_sub(daily_var);
        }
        let is_crunch = bal < min_buffer_minor;
        if is_crunch {
            crunch_count += 1;
            if first_crunch.is_none() {
                first_crunch = Some(ds.clone());
            }
        }
        if bal < lowest {
            lowest = bal;
        }
        days.push(CashflowForecastDay {
            day_index: d,
            date: ds,
            balance_minor: bal,
            is_crunch,
        });
    }

    Ok(CashflowForecast90d {
        start_balance_minor,
        min_buffer_minor,
        ending_balance_minor: bal,
        lowest_balance_minor: lowest,
        first_crunch_date: first_crunch,
        crunch_days_count: crunch_count,
        days,
    })
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct FutureValueProjection {
    pub years: u32,
    pub real_annual_return_bps: i64,
    pub total_contributed_minor: i64,
    pub future_value_minor: i64,
    pub investment_growth_minor: i64,
}

pub fn compute_future_value_projection(
    initial_minor: i64,
    monthly_contrib_minor: i64,
    annual_return_bps: i64,
    inflation_bps: i64,
    years: u32,
) -> FutureValueProjection {
    let init = initial_minor.max(0);
    let monthly = monthly_contrib_minor.max(0);
    let n = years.saturating_mul(12);
    let total_contrib = init.saturating_add(monthly.saturating_mul(i64::from(n)));

    let r = (annual_return_bps as f64) / 10_000.0;
    let inf = (inflation_bps as f64) / 10_000.0;
    let r_real = (1.0 + r) / (1.0 + inf) - 1.0;
    let real_bps = (r_real * 10_000.0).round() as i64;

    let fv = if n == 0 {
        init
    } else if r_real.abs() < 1e-12 {
        total_contrib
    } else {
        let m = r_real / 12.0;
        let factor = (1.0 + m).powi(n as i32);
        let raw = (init as f64) * factor + (monthly as f64) * ((factor - 1.0) / m);
        if !raw.is_finite() || raw >= (i64::MAX as f64) {
            i64::MAX
        } else {
            raw.max(0.0).floor() as i64
        }
    };

    FutureValueProjection {
        years,
        real_annual_return_bps: real_bps,
        total_contributed_minor: total_contrib,
        future_value_minor: fv,
        investment_growth_minor: fv.saturating_sub(total_contrib),
    }
}

/// Deterministic Mulberry32 PRNG matching Web TypeScript bit-for-bit.
struct Mulberry32 {
    state: u32,
}

impl Mulberry32 {
    fn new(seed: u32) -> Self {
        Self { state: seed }
    }

    fn next_u32(&mut self) -> u32 {
        self.state = self.state.wrapping_add(0x6D2B_79F5);
        let mut t = self.state;
        t = (t ^ (t >> 15)).wrapping_mul(t | 1);
        t ^= t.wrapping_add((t ^ (t >> 7)).wrapping_mul(t | 61));
        t ^ (t >> 14)
    }

    fn next_f64(&mut self) -> f64 {
        (self.next_u32() as f64) / 4_294_967_296.0
    }

    /// Transcendental-free approximate standard normal (mean 0, var 1) for exact cross-language parity.
    fn next_approx_normal(&mut self) -> f64 {
        let mut sum = 0.0;
        for _ in 0..6 {
            sum += self.next_f64();
        }
        (sum - 3.0) * std::f64::consts::SQRT_2
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MonteCarloBand {
    pub month: u32,
    pub p10_minor: i64,
    pub p50_minor: i64,
    pub p90_minor: i64,
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct MonteCarloResult {
    pub seed: u32,
    pub runs: u32,
    pub months: u32,
    pub goal_minor: i64,
    pub p10_final_minor: i64,
    pub p50_final_minor: i64,
    pub p90_final_minor: i64,
    pub goal_probability_bps: i64,
    pub bands: Vec<MonteCarloBand>,
}

#[allow(clippy::too_many_arguments)]
pub fn run_seeded_monte_carlo(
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
) -> MonteCarloResult {
    let run_count = runs.clamp(1, 5_000) as usize;
    let month_count = months.clamp(1, 360) as usize;
    let mut rng = Mulberry32::new(seed);
    let mu_m = (annual_return_bps as f64) / 10_000.0 / 12.0;
    let sigma_m = (annual_return_vol_bps.max(0) as f64) / 10_000.0 / (12.0_f64).sqrt();
    let exp_mean = monthly_expense_mean_minor.max(0) as f64;
    let exp_std = monthly_expense_std_minor.max(0) as f64;
    let income = monthly_income_minor.max(0) as f64;

    let mut per_month: Vec<Vec<i64>> = (0..month_count)
        .map(|_| Vec::with_capacity(run_count))
        .collect();
    let mut goal_hits = 0_usize;

    for _ in 0..run_count {
        let mut wealth = initial_minor.max(0) as f64;
        for bucket in &mut per_month {
            let z_exp = rng.next_approx_normal();
            let z_ret = rng.next_approx_normal();
            let exp = (exp_mean + exp_std * z_exp).max(0.0);
            let r_m = (mu_m + sigma_m * z_ret).max(-0.5);
            wealth = (wealth + income - exp) * (1.0 + r_m);
            if wealth < 0.0 {
                wealth = 0.0;
            }
            bucket.push(wealth.floor() as i64);
        }
        if let Some(&last) = per_month.last().and_then(|v| v.last())
            && last >= goal_minor
        {
            goal_hits += 1;
        }
    }

    let mut bands = Vec::with_capacity(month_count);
    let p10_idx = (run_count * 10) / 100;
    let p50_idx = (run_count * 50) / 100;
    let p90_idx = ((run_count * 90) / 100).min(run_count - 1);

    for (m_idx, mut vals) in per_month.into_iter().enumerate() {
        vals.sort_unstable();
        bands.push(MonteCarloBand {
            month: (m_idx + 1) as u32,
            p10_minor: vals[p10_idx],
            p50_minor: vals[p50_idx],
            p90_minor: vals[p90_idx],
        });
    }
    let last_band = bands.last().cloned().unwrap_or(MonteCarloBand {
        month: 0,
        p10_minor: initial_minor,
        p50_minor: initial_minor,
        p90_minor: initial_minor,
    });
    let prob_bps = (goal_hits as i64 * 10_000) / (run_count as i64);

    MonteCarloResult {
        seed,
        runs: run_count as u32,
        months: month_count as u32,
        goal_minor,
        p10_final_minor: last_band.p10_minor,
        p50_final_minor: last_band.p50_minor,
        p90_final_minor: last_band.p90_minor,
        goal_probability_bps: prob_bps,
        bands,
    }
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct VoiceExpenseDraft {
    pub amount_minor: i64,
    pub is_income: bool,
    pub wallet_code: String,
    pub category_code: String,
    pub bucket_type: BucketType,
    pub note: String,
}

pub fn parse_voice_expense_text(input: &str) -> CoreResult<VoiceExpenseDraft> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err(CoreError::Validation("Transkrip suara kosong".into()));
    }
    let lower = trimmed.to_ascii_lowercase();
    let is_income = [
        "gaji",
        "bonus",
        "terima",
        "masuk",
        "pendapatan",
        "salary",
        "income",
        "refund",
    ]
    .iter()
    .any(|kw| lower.contains(kw));

    let tokens: Vec<&str> = lower.split_whitespace().collect();
    let mut amount_minor = 0_i64;
    for (i, tok) in tokens.iter().enumerate() {
        let next = tokens.get(i + 1).copied().unwrap_or("");
        if let Some(val) = parse_spoken_amount(tok, next) {
            amount_minor = val;
            break;
        }
    }

    let wallet_code = if [
        "gopay",
        "ovo",
        "dana",
        "shopeepay",
        "linkaja",
        "qris",
        "ewallet",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        "1120"
    } else if ["tunai", "cash", "dompet"]
        .iter()
        .any(|k| lower.contains(k))
    {
        "1110"
    } else {
        "1100"
    }
    .to_owned();

    let (category_code, bucket_type) = if is_income {
        ("4100", BucketType::Needs)
    } else if [
        "mrt",
        "krl",
        "jaklingko",
        "ojek",
        "gojek",
        "goride",
        "gocar",
        "grab",
        "bensin",
        "bus",
        "tol",
        "parkir",
        "uber",
        "taxi",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        ("6110", BucketType::Needs)
    } else if [
        "listrik",
        "air",
        "internet",
        "wifi",
        "sewa",
        "kost",
        "kontrakan",
        "bpjs",
        "tagihan",
        "rent",
        "bill",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        ("6120", BucketType::Needs)
    } else if [
        "beras",
        "telur",
        "sayur",
        "alfamart",
        "indomaret",
        "hypermart",
        "belanja",
        "grocery",
        "sabun",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        ("6130", BucketType::Needs)
    } else if [
        "kopi",
        "coffee",
        "boba",
        "nonton",
        "bioskop",
        "game",
        "hiburan",
        "nongkrong",
        "es krim",
        "mall",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        ("6140", BucketType::Wants)
    } else if [
        "obat",
        "dokter",
        "rumah sakit",
        "klinik",
        "vitamin",
        "asuransi",
        "health",
    ]
    .iter()
    .any(|k| lower.contains(k))
    {
        ("6150", BucketType::Needs)
    } else if ["donasi", "zakat", "sedekah", "kursus", "buku", "charity"]
        .iter()
        .any(|k| lower.contains(k))
    {
        ("6160", BucketType::Giving)
    } else {
        ("6100", BucketType::Needs)
    };

    Ok(VoiceExpenseDraft {
        amount_minor,
        is_income,
        wallet_code,
        category_code: category_code.into(),
        bucket_type,
        note: trimmed.chars().take(120).collect(),
    })
}

fn parse_spoken_amount(tok: &str, next: &str) -> Option<i64> {
    let cleaned = tok
        .trim_start_matches("rp")
        .trim_matches(|c: char| !c.is_ascii_alphanumeric() && c != ',' && c != '.');
    if cleaned.is_empty() {
        return None;
    }
    let (num_part, suffix) = if let Some(s) = cleaned.strip_suffix("juta") {
        (s, 1_000_000_i64)
    } else if let Some(s) = cleaned.strip_suffix("jt") {
        (s, 1_000_000_i64)
    } else if let Some(s) = cleaned.strip_suffix("ribu") {
        (s, 1_000_i64)
    } else if let Some(s) = cleaned.strip_suffix("rb") {
        (s, 1_000_i64)
    } else if let Some(s) = cleaned.strip_suffix('k') {
        (s, 1_000_i64)
    } else if let Some(s) = cleaned.strip_suffix('m') {
        (s, 1_000_000_i64)
    } else {
        let next_clean = next.trim_matches(|c: char| !c.is_ascii_alphabetic());
        let mult = match next_clean {
            "juta" | "jt" | "million" => 1_000_000_i64,
            "ribu" | "rb" | "thousand" => 1_000_i64,
            _ => 1_i64,
        };
        (cleaned, mult)
    };

    if num_part.is_empty()
        || !num_part
            .chars()
            .all(|c| c.is_ascii_digit() || c == ',' || c == '.')
    {
        return None;
    }
    if suffix > 1 {
        let normalized = num_part.replace(',', ".");
        let v: f64 = normalized.parse().ok()?;
        if !v.is_finite() || v <= 0.0 {
            return None;
        }
        return Some((v * (suffix as f64)).round() as i64);
    }
    let digits: String = num_part.chars().filter(char::is_ascii_digit).collect();
    if digits.len() < 3 {
        return None;
    }
    digits.parse::<i64>().ok().filter(|&v| v > 0)
}

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct QifTransaction {
    pub date: String,
    pub amount_minor: i64,
    pub memo: String,
    pub payee: String,
    pub category: String,
}

pub fn export_qif(transactions: &[QifTransaction]) -> String {
    let mut out = String::from("!Type:Bank\n");
    for tx in transactions {
        out.push_str(&format!("D{}\n", tx.date));
        out.push_str(&format!("T{}\n", tx.amount_minor));
        if !tx.payee.is_empty() {
            out.push_str(&format!("P{}\n", tx.payee.replace('\n', " ")));
        }
        if !tx.memo.is_empty() {
            out.push_str(&format!("M{}\n", tx.memo.replace('\n', " ")));
        }
        if !tx.category.is_empty() {
            out.push_str(&format!("L{}\n", tx.category.replace('\n', " ")));
        }
        out.push_str("^\n");
    }
    out
}

pub fn parse_qif_import(content: &str) -> CoreResult<Vec<QifTransaction>> {
    let mut out = Vec::new();
    let mut date = String::new();
    let mut amount_minor = 0_i64;
    let mut has_amount = false;
    let mut memo = String::new();
    let mut payee = String::new();
    let mut category = String::new();

    for raw_line in content.lines() {
        let line = raw_line.trim();
        if line.is_empty() || line.starts_with('!') {
            continue;
        }
        if line == "^" {
            if !date.is_empty() && has_amount && amount_minor != 0 {
                out.push(QifTransaction {
                    date: date.clone(),
                    amount_minor,
                    memo: memo.clone(),
                    payee: payee.clone(),
                    category: category.clone(),
                });
            }
            date.clear();
            amount_minor = 0;
            has_amount = false;
            memo.clear();
            payee.clear();
            category.clear();
            continue;
        }
        let mut chars = line.chars();
        let code = chars.next().unwrap_or(' ');
        let rest = chars.as_str().trim();
        match code {
            'D' => date = normalize_qif_date(rest),
            'T' => {
                if let Some(v) = parse_qif_amount(rest) {
                    amount_minor = v;
                    has_amount = true;
                }
            }
            'M' => memo = rest.to_owned(),
            'P' => payee = rest.to_owned(),
            'L' => category = rest.to_owned(),
            _ => {}
        }
    }
    Ok(out)
}

fn normalize_qif_date(raw: &str) -> String {
    if raw.len() == 10 && raw.as_bytes()[4] == b'-' && raw.as_bytes()[7] == b'-' {
        return raw.to_owned();
    }
    let clean = raw.replace('\'', "/");
    let parts: Vec<&str> = clean.split(['/', '-']).collect();
    if parts.len() == 3
        && let (Ok(m), Ok(d), Ok(y)) = (
            parts[0].trim().parse::<u32>(),
            parts[1].trim().parse::<u32>(),
            parts[2].trim().parse::<i32>(),
        )
    {
        let full_y = if y < 100 { 2000 + y } else { y };
        if let Some(nd) = NaiveDate::from_ymd_opt(full_y, m, d) {
            return nd.format("%Y-%m-%d").to_string();
        }
    }
    raw.to_owned()
}

fn parse_qif_amount(raw: &str) -> Option<i64> {
    let neg = raw.starts_with('-');
    let no_sign = raw.trim_start_matches(['-', '+']);
    // Strip fractional cents if strictly ".00" or ",00"
    let int_part = if let Some(stripped) = no_sign
        .strip_suffix(".00")
        .or_else(|| no_sign.strip_suffix(",00"))
    {
        stripped
    } else {
        no_sign
    };
    let digits: String = int_part.chars().filter(char::is_ascii_digit).collect();
    let v = digits.parse::<i64>().ok()?;
    Some(if neg { -v } else { v })
}
