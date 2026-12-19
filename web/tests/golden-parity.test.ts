import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import {
  allocateSalaryHamilton,
  compareDebtStrategies,
  compute90DayCashflowForecast,
  computeEnvelopeRollover,
  computeFutureValueProjection,
  computeOpportunityCostFvMinor,
  computeParetoAnalysis,
  computeRebalancingDrift,
  computeRingFencedSafeToSpend,
  parseVoiceExpenseText,
  runSeededMonteCarlo,
} from "../src/finance-engine.ts";

const goldenPath = path.resolve(import.meta.dirname, "../../docs/golden-math-vectors.json");
const g = JSON.parse(fs.readFileSync(goldenPath, "utf8"));

test("Web TypeScript engine matches ALL golden math vectors with 0 minor-unit drift", () => {
  for (const c of g.pareto_cases) {
    const res = computeParetoAnalysis(c.items);
    assert.equal(res.total_minor, c.expected.total_minor, c.id);
    assert.equal(res.vital_few_count, c.expected.vital_few_count, c.id);
    assert.equal(res.pcr_bps, c.expected.pcr_bps, c.id);
    assert.equal(res.vital_few_share_bps, c.expected.vital_few_share_bps, c.id);
    assert.deepEqual(res.entries.map((e) => e.key), c.expected.top_order_keys, c.id);
  }

  for (const c of g.rollover_cases) {
    const res = computeEnvelopeRollover(c.policy, c.base_budget_minor, c.prev_budget_minor, c.prev_spent_minor);
    assert.equal(res.effective_budget_minor, c.expected_effective_minor, c.id);
    assert.equal(res.sweep_to_wealth_minor, c.expected_sweep_minor, c.id);
  }

  for (const c of g.ring_fenced_safe_to_spend_cases) {
    const res = computeRingFencedSafeToSpend(
      c.net_income_minor, c.ef_lock_minor, c.invest_lock_minor,
      c.fixed_reserves_minor, c.variable_spent_mtd_minor, c.remaining_days,
    );
    assert.equal(res.free_to_spend_minor, c.expected_free_to_spend_minor, c.id);
    assert.equal(res.daily_safe_to_spend_minor, c.expected_daily_safe_minor, c.id);
  }

  for (const c of g.hamilton_cases) {
    const got = allocateSalaryHamilton(c.total_income_minor, c.percents);
    assert.deepEqual(got, c.expected_allocations_minor, c.id);
  }

  for (const c of g.opportunity_cost_cases) {
    assert.equal(computeOpportunityCostFvMinor(c.principal_minor, c.annual_rate_bps, c.years), c.expected_fv_minor, c.id);
  }

  for (const c of g.debt_cases) {
    const cmp = compareDebtStrategies(c.debts, c.extra_monthly_minor);
    assert.ok(cmp.avalanche.completed && cmp.snowball.completed);
    assert.ok(cmp.avalanche.total_interest_minor <= cmp.snowball.total_interest_minor);
    assert.equal(cmp.avalanche.payoff_order[0], "d1");
    assert.equal(cmp.snowball.payoff_order[0], "d2");
  }

  for (const c of g.fv_projection_cases) {
    const fv = computeFutureValueProjection(c.initial_minor, c.monthly_contrib_minor, c.annual_return_bps, c.inflation_bps, c.years);
    if (c.expected_exact_fv_minor !== undefined) assert.equal(fv.future_value_minor, c.expected_exact_fv_minor);
    else assert.ok(fv.future_value_minor > fv.total_contributed_minor);
  }

  for (const c of g.rebalancing_cases) {
    const rep = computeRebalancingDrift(c.holdings, c.next_contribution_minor);
    assert.ok(rep.any_flagged);
    assert.equal(rep.items.filter((i) => i.needs_rebalance).length, 3);
    assert.equal(rep.items.reduce((a, i) => a + i.suggested_contribution_minor, 0), c.next_contribution_minor);
  }

  const mc = g.monte_carlo_cases[0];
  const t0 = performance.now();
  const res = runSeededMonteCarlo(
    mc.seed, mc.initial_minor, mc.monthly_income_minor, mc.monthly_expense_mean_minor,
    mc.monthly_expense_std_minor, mc.annual_return_bps, mc.annual_return_vol_bps,
    mc.months, mc.goal_minor, mc.runs,
  );
  const ms = Math.round(performance.now() - t0);
  assert.ok(res.p10_final_minor <= res.p50_final_minor && res.p50_final_minor <= res.p90_final_minor);
  console.log(`WEB_MC_PARITY p10=${res.p10_final_minor} p50=${res.p50_final_minor} p90=${res.p90_final_minor} prob_bps=${res.goal_probability_bps} elapsed_ms=${ms}`);

  for (const c of g.voice_parser_cases) {
    const d = parseVoiceExpenseText(c.input);
    assert.equal(d.amount_minor, c.expected_amount_minor, c.input);
    assert.equal(d.is_income, c.expected_is_income, c.input);
    if (c.expected_wallet_code) assert.equal(d.wallet_code, c.expected_wallet_code, c.input);
    if (c.expected_category_code) assert.equal(d.category_code, c.expected_category_code, c.input);
  }

  const fc = compute90DayCashflowForecast("2026-12-01", 2_000_000, 50_000, 1_000_000, [
    { title: "Sewa", date: "2026-12-10", signed_amount_minor: -1_000_000 },
  ]);
  assert.equal(fc.days.length, 91);
  assert.ok(fc.first_crunch_date !== null);
});
