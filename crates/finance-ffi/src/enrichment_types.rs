use crate::FfiBucketType;
use finance_core::personal_finance::SyncState;
use finance_core::wealth_enrichment::{
    CashflowForecast90d, CashflowForecastDay, DebtAccount, DebtPayoffStrategy, DebtPayoffSummary,
    DebtStrategyComparison, EnvelopeConfig, FutureValueProjection, FxRateSnapshot,
    InvestmentHolding, MonteCarloBand, MonteCarloResult, ParetoAnalysis, ParetoEntry,
    RebalanceDriftItem, RebalanceReport, RolloverPolicy, VoiceExpenseDraft,
};

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiRolloverPolicy {
    Reset,
    CarryPositive,
    CarrySigned,
    SweepToWealth,
}

impl From<FfiRolloverPolicy> for RolloverPolicy {
    fn from(v: FfiRolloverPolicy) -> Self {
        match v {
            FfiRolloverPolicy::Reset => Self::Reset,
            FfiRolloverPolicy::CarryPositive => Self::CarryPositive,
            FfiRolloverPolicy::CarrySigned => Self::CarrySigned,
            FfiRolloverPolicy::SweepToWealth => Self::SweepToWealth,
        }
    }
}

impl From<RolloverPolicy> for FfiRolloverPolicy {
    fn from(v: RolloverPolicy) -> Self {
        match v {
            RolloverPolicy::Reset => Self::Reset,
            RolloverPolicy::CarryPositive => Self::CarryPositive,
            RolloverPolicy::CarrySigned => Self::CarrySigned,
            RolloverPolicy::SweepToWealth => Self::SweepToWealth,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiParetoEntry {
    pub key: String,
    pub label: String,
    pub amount_minor: i64,
    pub share_bps: i64,
    pub cumulative_bps: i64,
    pub is_vital_few: bool,
}

impl From<ParetoEntry> for FfiParetoEntry {
    fn from(v: ParetoEntry) -> Self {
        Self {
            key: v.key,
            label: v.label,
            amount_minor: v.amount_minor,
            share_bps: v.share_bps,
            cumulative_bps: v.cumulative_bps,
            is_vital_few: v.is_vital_few,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiParetoAnalysis {
    pub total_minor: i64,
    pub vital_few_count: u32,
    pub total_categories: u32,
    pub pcr_bps: i64,
    pub vital_few_share_bps: i64,
    pub entries: Vec<FfiParetoEntry>,
    pub trim_15_monthly_saving_minor: i64,
    pub trim_20_monthly_saving_minor: i64,
}

impl From<ParetoAnalysis> for FfiParetoAnalysis {
    fn from(v: ParetoAnalysis) -> Self {
        Self {
            total_minor: v.total_minor,
            vital_few_count: u32::try_from(v.vital_few_count).unwrap_or(0),
            total_categories: u32::try_from(v.total_categories).unwrap_or(0),
            pcr_bps: v.pcr_bps,
            vital_few_share_bps: v.vital_few_share_bps,
            entries: v.entries.into_iter().map(Into::into).collect(),
            trim_15_monthly_saving_minor: v.trim_15_monthly_saving_minor,
            trim_20_monthly_saving_minor: v.trim_20_monthly_saving_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiEnvelopeConfig {
    pub category_code: String,
    pub rollover_policy: FfiRolloverPolicy,
    pub reserve_locked: bool,
    pub fixed_reserve_minor: i64,
    pub sync_state: String,
}

impl From<EnvelopeConfig> for FfiEnvelopeConfig {
    fn from(v: EnvelopeConfig) -> Self {
        Self {
            category_code: v.category_code,
            rollover_policy: v.rollover_policy.into(),
            reserve_locked: v.reserve_locked,
            fixed_reserve_minor: v.fixed_reserve_minor,
            sync_state: sync_label(v.sync_state),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiFxRateSnapshot {
    pub currency_code: String,
    pub rate_to_idr_micro: i64,
    pub as_of_date: String,
}

impl From<FxRateSnapshot> for FfiFxRateSnapshot {
    fn from(v: FxRateSnapshot) -> Self {
        Self {
            currency_code: v.currency_code,
            rate_to_idr_micro: v.rate_to_idr_micro,
            as_of_date: v.as_of_date,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiDebtAccount {
    pub id: String,
    pub name: String,
    pub is_receivable: bool,
    pub principal_minor: i64,
    pub annual_rate_bps: i64,
    pub min_payment_minor: i64,
    pub due_day: u32,
}

impl From<DebtAccount> for FfiDebtAccount {
    fn from(v: DebtAccount) -> Self {
        Self {
            id: v.id,
            name: v.name,
            is_receivable: v.is_receivable,
            principal_minor: v.principal_minor,
            annual_rate_bps: v.annual_rate_bps,
            min_payment_minor: v.min_payment_minor,
            due_day: v.due_day,
        }
    }
}

#[derive(Clone, Copy, Debug, uniffi::Enum)]
pub enum FfiDebtPayoffStrategy {
    Avalanche,
    Snowball,
}

impl From<DebtPayoffStrategy> for FfiDebtPayoffStrategy {
    fn from(v: DebtPayoffStrategy) -> Self {
        match v {
            DebtPayoffStrategy::Avalanche => Self::Avalanche,
            DebtPayoffStrategy::Snowball => Self::Snowball,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiDebtPayoffSummary {
    pub strategy: FfiDebtPayoffStrategy,
    pub months_to_payoff: u32,
    pub total_interest_minor: i64,
    pub total_paid_minor: i64,
    pub payoff_order: Vec<String>,
    pub completed: bool,
}

impl From<DebtPayoffSummary> for FfiDebtPayoffSummary {
    fn from(v: DebtPayoffSummary) -> Self {
        Self {
            strategy: v.strategy.into(),
            months_to_payoff: v.months_to_payoff,
            total_interest_minor: v.total_interest_minor,
            total_paid_minor: v.total_paid_minor,
            payoff_order: v.payoff_order,
            completed: v.completed,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiDebtStrategyComparison {
    pub avalanche: FfiDebtPayoffSummary,
    pub snowball: FfiDebtPayoffSummary,
    pub interest_saved_avalanche_minor: i64,
    pub months_diff: i64,
}

impl From<DebtStrategyComparison> for FfiDebtStrategyComparison {
    fn from(v: DebtStrategyComparison) -> Self {
        Self {
            avalanche: v.avalanche.into(),
            snowball: v.snowball.into(),
            interest_saved_avalanche_minor: v.interest_saved_avalanche_minor,
            months_diff: v.months_diff,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiInvestmentHolding {
    pub id: String,
    pub asset_class: String,
    pub label: String,
    pub value_minor: i64,
    pub target_weight_bps: i64,
    pub gold_weight_mg: i64,
}

impl From<InvestmentHolding> for FfiInvestmentHolding {
    fn from(v: InvestmentHolding) -> Self {
        Self {
            id: v.id,
            asset_class: v.asset_class,
            label: v.label,
            value_minor: v.value_minor,
            target_weight_bps: v.target_weight_bps,
            gold_weight_mg: v.gold_weight_mg,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRebalanceDriftItem {
    pub asset_class: String,
    pub value_minor: i64,
    pub actual_weight_bps: i64,
    pub target_weight_bps: i64,
    pub drift_bps: i64,
    pub needs_rebalance: bool,
    pub suggested_contribution_minor: i64,
}

impl From<RebalanceDriftItem> for FfiRebalanceDriftItem {
    fn from(v: RebalanceDriftItem) -> Self {
        Self {
            asset_class: v.asset_class,
            value_minor: v.value_minor,
            actual_weight_bps: v.actual_weight_bps,
            target_weight_bps: v.target_weight_bps,
            drift_bps: v.drift_bps,
            needs_rebalance: v.needs_rebalance,
            suggested_contribution_minor: v.suggested_contribution_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiRebalanceReport {
    pub total_value_minor: i64,
    pub any_flagged: bool,
    pub items: Vec<FfiRebalanceDriftItem>,
}

impl From<RebalanceReport> for FfiRebalanceReport {
    fn from(v: RebalanceReport) -> Self {
        Self {
            total_value_minor: v.total_value_minor,
            any_flagged: v.any_flagged,
            items: v.items.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCashflowForecastDay {
    pub day_index: u32,
    pub date: String,
    pub balance_minor: i64,
    pub is_crunch: bool,
}

impl From<CashflowForecastDay> for FfiCashflowForecastDay {
    fn from(v: CashflowForecastDay) -> Self {
        Self {
            day_index: v.day_index,
            date: v.date,
            balance_minor: v.balance_minor,
            is_crunch: v.is_crunch,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiCashflowForecast90d {
    pub start_balance_minor: i64,
    pub min_buffer_minor: i64,
    pub ending_balance_minor: i64,
    pub lowest_balance_minor: i64,
    pub first_crunch_date: Option<String>,
    pub crunch_days_count: u32,
    pub days: Vec<FfiCashflowForecastDay>,
}

impl From<CashflowForecast90d> for FfiCashflowForecast90d {
    fn from(v: CashflowForecast90d) -> Self {
        Self {
            start_balance_minor: v.start_balance_minor,
            min_buffer_minor: v.min_buffer_minor,
            ending_balance_minor: v.ending_balance_minor,
            lowest_balance_minor: v.lowest_balance_minor,
            first_crunch_date: v.first_crunch_date,
            crunch_days_count: u32::try_from(v.crunch_days_count).unwrap_or(0),
            days: v.days.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiFutureValueProjection {
    pub years: u32,
    pub real_annual_return_bps: i64,
    pub total_contributed_minor: i64,
    pub future_value_minor: i64,
    pub investment_growth_minor: i64,
}

impl From<FutureValueProjection> for FfiFutureValueProjection {
    fn from(v: FutureValueProjection) -> Self {
        Self {
            years: v.years,
            real_annual_return_bps: v.real_annual_return_bps,
            total_contributed_minor: v.total_contributed_minor,
            future_value_minor: v.future_value_minor,
            investment_growth_minor: v.investment_growth_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiMonteCarloBand {
    pub month: u32,
    pub p10_minor: i64,
    pub p50_minor: i64,
    pub p90_minor: i64,
}

impl From<MonteCarloBand> for FfiMonteCarloBand {
    fn from(v: MonteCarloBand) -> Self {
        Self {
            month: v.month,
            p10_minor: v.p10_minor,
            p50_minor: v.p50_minor,
            p90_minor: v.p90_minor,
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiMonteCarloResult {
    pub seed: u32,
    pub runs: u32,
    pub months: u32,
    pub goal_minor: i64,
    pub p10_final_minor: i64,
    pub p50_final_minor: i64,
    pub p90_final_minor: i64,
    pub goal_probability_bps: i64,
    pub bands: Vec<FfiMonteCarloBand>,
}

impl From<MonteCarloResult> for FfiMonteCarloResult {
    fn from(v: MonteCarloResult) -> Self {
        Self {
            seed: v.seed,
            runs: v.runs,
            months: v.months,
            goal_minor: v.goal_minor,
            p10_final_minor: v.p10_final_minor,
            p50_final_minor: v.p50_final_minor,
            p90_final_minor: v.p90_final_minor,
            goal_probability_bps: v.goal_probability_bps,
            bands: v.bands.into_iter().map(Into::into).collect(),
        }
    }
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FfiVoiceExpenseDraft {
    pub amount_minor: i64,
    pub is_income: bool,
    pub wallet_code: String,
    pub category_code: String,
    pub bucket_type: FfiBucketType,
    pub note: String,
}

impl From<VoiceExpenseDraft> for FfiVoiceExpenseDraft {
    fn from(v: VoiceExpenseDraft) -> Self {
        Self {
            amount_minor: v.amount_minor,
            is_income: v.is_income,
            wallet_code: v.wallet_code,
            category_code: v.category_code,
            bucket_type: v.bucket_type.into(),
            note: v.note,
        }
    }
}

fn sync_label(s: SyncState) -> String {
    s.as_str().to_owned()
}
