export type RolloverPolicy = "reset" | "carry_positive" | "carry_signed" | "sweep_to_wealth";
export type DebtStrategy = "avalanche" | "snowball";

export interface ParetoInputItem {
  key: string;
  label: string;
  amount_minor: number;
}

export interface ParetoEntry {
  key: string;
  label: string;
  amount_minor: number;
  share_bps: number;
  cumulative_bps: number;
  is_vital_few: boolean;
}

export interface ParetoAnalysis {
  total_minor: number;
  vital_few_count: number;
  total_categories: number;
  pcr_bps: number;
  vital_few_share_bps: number;
  entries: ParetoEntry[];
  trim_15_monthly_saving_minor: number;
  trim_20_monthly_saving_minor: number;
}

export function computeParetoAnalysis(items: ParetoInputItem[]): ParetoAnalysis {
  const filtered = items
    .filter((i) => i.amount_minor > 0)
    .slice()
    .sort((a, b) => (b.amount_minor - a.amount_minor) || (a.key < b.key ? -1 : a.key > b.key ? 1 : 0));

  const total = filtered.reduce((acc, i) => acc + Math.trunc(i.amount_minor), 0);
  if (total <= 0 || filtered.length === 0) {
    return {
      total_minor: 0,
      vital_few_count: 0,
      total_categories: 0,
      pcr_bps: 0,
      vital_few_share_bps: 0,
      entries: [],
      trim_15_monthly_saving_minor: 0,
      trim_20_monthly_saving_minor: 0,
    };
  }

  let cum = 0n;
  const totalBig = BigInt(total);
  let cutoffReached = false;
  let vitalCount = 0;
  let vitalSum = 0n;
  let vitalShareBps = 0;
  const entries: ParetoEntry[] = [];

  for (const item of filtered) {
    const amt = BigInt(Math.trunc(item.amount_minor));
    cum += amt;
    const shareBps = Number((amt * 10000n) / totalBig);
    const cumulativeBps = Number((cum * 10000n) / totalBig);
    const isVital = !cutoffReached;
    if (isVital) {
      vitalCount += 1;
      vitalSum += amt;
      vitalShareBps = cumulativeBps;
      if (cumulativeBps >= 8000) cutoffReached = true;
    }
    entries.push({
      key: item.key,
      label: item.label,
      amount_minor: Math.trunc(item.amount_minor),
      share_bps: shareBps,
      cumulative_bps: cumulativeBps,
      is_vital_few: isVital,
    });
  }

  const pcrBps = Number((BigInt(vitalCount) * 10000n) / BigInt(entries.length));
  return {
    total_minor: total,
    vital_few_count: vitalCount,
    total_categories: entries.length,
    pcr_bps: pcrBps,
    vital_few_share_bps: vitalShareBps,
    entries,
    trim_15_monthly_saving_minor: Number((vitalSum * 15n) / 100n),
    trim_20_monthly_saving_minor: Number((vitalSum * 20n) / 100n),
  };
}

export function computeEnvelopeRollover(
  policy: RolloverPolicy,
  baseBudgetMinor: number,
  prevBudgetMinor: number,
  prevSpentMinor: number,
) {
  const base = Math.max(0, Math.trunc(baseBudgetMinor));
  const unspent = Math.trunc(prevBudgetMinor) - Math.trunc(prevSpentMinor);
  if (policy === "reset") {
    return { effective_budget_minor: base, carry_minor: 0, sweep_to_wealth_minor: 0 };
  }
  if (policy === "carry_positive") {
    const carry = Math.max(0, unspent);
    return { effective_budget_minor: base + carry, carry_minor: carry, sweep_to_wealth_minor: 0 };
  }
  if (policy === "carry_signed") {
    return { effective_budget_minor: Math.max(0, base + unspent), carry_minor: unspent, sweep_to_wealth_minor: 0 };
  }
  return { effective_budget_minor: base, carry_minor: 0, sweep_to_wealth_minor: Math.max(0, unspent) };
}

export function computeRingFencedSafeToSpend(
  netIncomeMinor: number,
  efLockMinor: number,
  investLockMinor: number,
  fixedReservesMinor: number,
  variableSpentMtdMinor: number,
  remainingDays: number,
) {
  const locked = Math.max(0, Math.trunc(efLockMinor))
    + Math.max(0, Math.trunc(investLockMinor))
    + Math.max(0, Math.trunc(fixedReservesMinor));
  const free = Math.max(0, Math.max(0, Math.trunc(netIncomeMinor)) - locked);
  const remVar = Math.max(0, free - Math.max(0, Math.trunc(variableSpentMtdMinor)));
  const days = Math.max(1, Math.trunc(remainingDays));
  return {
    free_to_spend_minor: free,
    remaining_variable_minor: remVar,
    daily_safe_to_spend_minor: Math.trunc(remVar / days),
  };
}

export function allocateSalaryHamilton(totalIncomeMinor: number, percents: number[]): number[] {
  const total = BigInt(Math.max(0, Math.trunc(totalIncomeMinor)));
  const sumPct = percents.reduce((a, b) => a + b, 0);
  if (sumPct !== 100) {
    throw new Error(`Total persentase harus 100%, dapat ${sumPct}%`);
  }
  const rows = percents.map((pct, idx) => {
    const num = total * BigInt(pct);
    return {
      idx,
      floor: num / 100n,
      rem: num % 100n,
    };
  });
  let leftover = Number(total - rows.reduce((a, r) => a + r.floor, 0n));
  const order = rows.slice().sort((a, b) => (b.rem > a.rem ? 1 : b.rem < a.rem ? -1 : a.idx - b.idx));
  for (let i = 0; i < leftover; i++) {
    order[i].floor += 1n;
  }
  return rows.map((r) => Number(r.floor));
}

export function computeOpportunityCostFvMinor(
  principalMinor: number,
  annualRateBps: number,
  years: number,
): number {
  if (principalMinor <= 0 || years <= 0) return Math.max(0, Math.trunc(principalMinor));
  const r = Math.max(0, annualRateBps) / 10000;
  return Math.floor(principalMinor * Math.pow(1 + r, years));
}

export interface DebtInput {
  id: string;
  name: string;
  principal_minor: number;
  annual_rate_bps: number;
  min_payment_minor: number;
}

export function simulateDebtPayoff(debts: DebtInput[], extraMonthlyMinor: number, strategy: DebtStrategy) {
  const items = debts
    .filter((d) => d.principal_minor > 0)
    .map((d) => ({
      id: d.id,
      balance: Math.trunc(d.principal_minor),
      rateBps: Math.max(0, Math.trunc(d.annual_rate_bps)),
      minPay: Math.max(0, Math.trunc(d.min_payment_minor)),
      paidOff: false,
    }));

  if (items.length === 0) {
    return { strategy, months_to_payoff: 0, total_interest_minor: 0, total_paid_minor: 0, payoff_order: [] as string[], completed: true };
  }
  const baseBudget = items.reduce((a, s) => a + s.minPay, Math.max(0, Math.trunc(extraMonthlyMinor)));
  let totalInterest = 0;
  let totalPaid = 0;
  const payoffOrder: string[] = [];
  let months = 0;

  while (months < 600 && items.some((s) => s.balance > 0)) {
    months += 1;
    for (const s of items) {
      if (s.balance > 0 && s.rateBps > 0) {
        const interest = Number((BigInt(s.balance) * BigInt(s.rateBps)) / 120000n);
        s.balance += interest;
        totalInterest += interest;
      }
    }
    let rem = baseBudget;
    for (const s of items) {
      if (s.balance <= 0) continue;
      const due = Math.min(s.minPay, s.balance, rem);
      s.balance -= due;
      rem -= due;
      totalPaid += due;
    }
    const idxs = items
      .map((_, i) => i)
      .filter((i) => items[i].balance > 0)
      .sort((a, b) => {
        if (strategy === "avalanche") {
          return (items[b].rateBps - items[a].rateBps)
            || (items[a].balance - items[b].balance)
            || (items[a].id < items[b].id ? -1 : items[a].id > items[b].id ? 1 : 0);
        }
        return (items[a].balance - items[b].balance)
          || (items[b].rateBps - items[a].rateBps)
          || (items[a].id < items[b].id ? -1 : items[a].id > items[b].id ? 1 : 0);
      });
    for (const idx of idxs) {
      if (rem <= 0) break;
      const pay = Math.min(items[idx].balance, rem);
      items[idx].balance -= pay;
      rem -= pay;
      totalPaid += pay;
    }
    for (const s of items) {
      if (!s.paidOff && s.balance === 0) {
        s.paidOff = true;
        payoffOrder.push(s.id);
      }
    }
  }
  return {
    strategy,
    months_to_payoff: months,
    total_interest_minor: totalInterest,
    total_paid_minor: totalPaid,
    payoff_order: payoffOrder,
    completed: items.every((s) => s.balance === 0),
  };
}

export function compareDebtStrategies(debts: DebtInput[], extraMonthlyMinor: number) {
  const avalanche = simulateDebtPayoff(debts, extraMonthlyMinor, "avalanche");
  const snowball = simulateDebtPayoff(debts, extraMonthlyMinor, "snowball");
  return {
    avalanche,
    snowball,
    interest_saved_avalanche_minor: snowball.total_interest_minor - avalanche.total_interest_minor,
    months_diff: snowball.months_to_payoff - avalanche.months_to_payoff,
  };
}

export function computeFutureValueProjection(
  initialMinor: number,
  monthlyContribMinor: number,
  annualReturnBps: number,
  inflationBps: number,
  years: number,
) {
  const init = Math.max(0, Math.trunc(initialMinor));
  const monthly = Math.max(0, Math.trunc(monthlyContribMinor));
  const n = Math.max(0, Math.trunc(years)) * 12;
  const totalContrib = init + monthly * n;
  const r = annualReturnBps / 10000;
  const inf = inflationBps / 10000;
  const rReal = (1 + r) / (1 + inf) - 1;
  let fv: number;
  if (n === 0) fv = init;
  else if (Math.abs(rReal) < 1e-12) fv = totalContrib;
  else {
    const m = rReal / 12;
    const factor = Math.pow(1 + m, n);
    fv = Math.floor(Math.max(0, init * factor + monthly * ((factor - 1) / m)));
  }
  return {
    years,
    real_annual_return_bps: Math.round(rReal * 10000),
    total_contributed_minor: totalContrib,
    future_value_minor: fv,
    investment_growth_minor: fv - totalContrib,
  };
}

export function computeRebalancingDrift(
  holdings: Array<{ asset_class: string; value_minor: number; target_weight_bps: number }>,
  nextContributionMinor: number,
) {
  const map = new Map<string, { val: number; target: number }>();
  for (const h of holdings) {
    const cur = map.get(h.asset_class) ?? { val: 0, target: 0 };
    cur.val += Math.max(0, Math.trunc(h.value_minor));
    cur.target += Math.max(0, Math.trunc(h.target_weight_bps));
    map.set(h.asset_class, cur);
  }
  const keys = Array.from(map.keys()).sort();
  const total = keys.reduce((a, k) => a + map.get(k)!.val, 0);
  if (total <= 0 || keys.length === 0) return { total_value_minor: 0, any_flagged: false, items: [] };

  const totalAfter = total + Math.max(0, Math.trunc(nextContributionMinor));
  const deficits: number[] = [];
  const items = keys.map((cls) => {
    const { val, target } = map.get(cls)!;
    const actualBps = Number((BigInt(val) * 10000n) / BigInt(total));
    const driftBps = actualBps - target;
    const targetAfter = Number((BigInt(totalAfter) * BigInt(target)) / 10000n);
    deficits.push(Math.max(0, targetAfter - val));
    return {
      asset_class: cls,
      value_minor: val,
      actual_weight_bps: actualBps,
      target_weight_bps: target,
      drift_bps: driftBps,
      needs_rebalance: Math.abs(driftBps) > 500,
      suggested_contribution_minor: 0,
    };
  });
  const sumDef = deficits.reduce((a, b) => a + b, 0);
  if (nextContributionMinor > 0 && sumDef > 0) {
    let allocSum = 0;
    let maxIdx = 0;
    for (let i = 0; i < items.length; i++) {
      const alloc = Number((BigInt(nextContributionMinor) * BigInt(deficits[i])) / BigInt(sumDef));
      items[i].suggested_contribution_minor = alloc;
      allocSum += alloc;
      if (deficits[i] > deficits[maxIdx]) maxIdx = i;
    }
    const rem = nextContributionMinor - allocSum;
    if (rem > 0) items[maxIdx].suggested_contribution_minor += rem;
  }
  return {
    total_value_minor: total,
    any_flagged: items.some((i) => i.needs_rebalance),
    items,
  };
}

class Mulberry32 {
  private state: number;
  constructor(seed: number) {
    this.state = seed >>> 0;
  }
  nextU32(): number {
    this.state = (this.state + 0x6d2b79f5) >>> 0;
    let t = this.state;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= (t + Math.imul(t ^ (t >>> 7), t | 61)) >>> 0;
    return (t ^ (t >>> 14)) >>> 0;
  }
  nextF64(): number {
    return this.nextU32() / 4294967296;
  }
  nextApproxNormal(): number {
    let sum = 0;
    for (let i = 0; i < 6; i++) sum += this.nextF64();
    return (sum - 3) * Math.SQRT2;
  }
}

export function runSeededMonteCarlo(
  seed: number,
  initialMinor: number,
  monthlyIncomeMinor: number,
  monthlyExpenseMeanMinor: number,
  monthlyExpenseStdMinor: number,
  annualReturnBps: number,
  annualReturnVolBps: number,
  months: number,
  goalMinor: number,
  runs: number,
) {
  const runCount = Math.min(5000, Math.max(1, Math.trunc(runs)));
  const monthCount = Math.min(360, Math.max(1, Math.trunc(months)));
  const rng = new Mulberry32(seed);
  const muM = annualReturnBps / 10000 / 12;
  const sigmaM = Math.max(0, annualReturnVolBps) / 10000 / Math.sqrt(12);
  const expMean = Math.max(0, monthlyExpenseMeanMinor);
  const expStd = Math.max(0, monthlyExpenseStdMinor);
  const income = Math.max(0, monthlyIncomeMinor);

  const perMonth: number[][] = Array.from({ length: monthCount }, () => []);
  let goalHits = 0;
  for (let r = 0; r < runCount; r++) {
    let w = Math.max(0, initialMinor);
    for (let m = 0; m < monthCount; m++) {
      const zExp = rng.nextApproxNormal();
      const zRet = rng.nextApproxNormal();
      const exp = Math.max(0, expMean + expStd * zExp);
      const rM = Math.max(-0.5, muM + sigmaM * zRet);
      w = (w + income - exp) * (1 + rM);
      if (w < 0) w = 0;
      perMonth[m].push(Math.floor(w));
    }
    if (perMonth[monthCount - 1][r] >= goalMinor) goalHits += 1;
  }

  const p10Idx = Math.floor((runCount * 10) / 100);
  const p50Idx = Math.floor((runCount * 50) / 100);
  const p90Idx = Math.min(runCount - 1, Math.floor((runCount * 90) / 100));
  const bands = perMonth.map((vals, i) => {
    vals.sort((a, b) => a - b);
    return { month: i + 1, p10_minor: vals[p10Idx], p50_minor: vals[p50Idx], p90_minor: vals[p90Idx] };
  });
  const last = bands[bands.length - 1];
  return {
    seed,
    runs: runCount,
    months: monthCount,
    goal_minor: goalMinor,
    p10_final_minor: last.p10_minor,
    p50_final_minor: last.p50_minor,
    p90_final_minor: last.p90_minor,
    goal_probability_bps: Math.floor((goalHits * 10000) / runCount),
    bands,
  };
}

export function compute90DayCashflowForecast(
  startDateIso: string,
  startBalanceMinor: number,
  avgDailyVariableMinor: number,
  minBufferMinor: number,
  scheduled: Array<{ title: string; date: string; signed_amount_minor: number }>,
) {
  const byDate = new Map<string, number>();
  for (const ev of scheduled) {
    byDate.set(ev.date, (byDate.get(ev.date) ?? 0) + Math.trunc(ev.signed_amount_minor));
  }
  const baseMs = Date.parse(`${startDateIso}T00:00:00Z`);
  let bal = Math.trunc(startBalanceMinor);
  let lowest = bal;
  let firstCrunch: string | null = null;
  let crunchCount = 0;
  const days = [];
  for (let d = 0; d <= 90; d++) {
    const ds = new Date(baseMs + d * 86400000).toISOString().slice(0, 10);
    if (d > 0) bal = bal + (byDate.get(ds) ?? 0) - Math.max(0, Math.trunc(avgDailyVariableMinor));
    const isCrunch = bal < minBufferMinor;
    if (isCrunch) {
      crunchCount += 1;
      if (firstCrunch === null) firstCrunch = ds;
    }
    if (bal < lowest) lowest = bal;
    days.push({ day_index: d, date: ds, balance_minor: bal, is_crunch: isCrunch });
  }
  return {
    start_balance_minor: startBalanceMinor,
    min_buffer_minor: minBufferMinor,
    ending_balance_minor: bal,
    lowest_balance_minor: lowest,
    first_crunch_date: firstCrunch,
    crunch_days_count: crunchCount,
    days,
  };
}

export function parseVoiceExpenseText(input: string) {
  const trimmed = input.trim();
  if (!trimmed) throw new Error("Transkrip suara kosong");
  const lower = trimmed.toLowerCase();
  const isIncome = ["gaji", "bonus", "terima", "masuk", "pendapatan", "salary", "income", "refund"].some((k) => lower.includes(k));
  const tokens = lower.split(/\s+/);
  let amount = 0;
  for (let i = 0; i < tokens.length; i++) {
    const tok = tokens[i].replace(/^rp/, "").replace(/^[^a-z0-9,.]+|[^a-z0-9,.]+$/g, "");
    const next = (tokens[i + 1] ?? "").replace(/[^a-z]/g, "");
    let num = "";
    let mult = 1;
    if (tok.endsWith("juta")) { num = tok.slice(0, -4); mult = 1000000; }
    else if (tok.endsWith("jt")) { num = tok.slice(0, -2); mult = 1000000; }
    else if (tok.endsWith("ribu")) { num = tok.slice(0, -4); mult = 1000; }
    else if (tok.endsWith("rb")) { num = tok.slice(0, -2); mult = 1000; }
    else if (tok.endsWith("k")) { num = tok.slice(0, -1); mult = 1000; }
    else if (tok.endsWith("m")) { num = tok.slice(0, -1); mult = 1000000; }
    else {
      num = tok;
      if (["juta", "jt", "million"].includes(next)) mult = 1000000;
      else if (["ribu", "rb", "thousand"].includes(next)) mult = 1000;
    }
    if (num && /^[0-9,.]+$/.test(num)) {
      if (mult > 1) {
        const parsed = Number.parseFloat(num.replace(",", "."));
        if (Number.isFinite(parsed) && parsed > 0) { amount = Math.round(parsed * mult); break; }
      } else {
        const digits = num.replace(/[^0-9]/g, "");
        if (digits.length >= 3) { amount = Number.parseInt(digits, 10); break; }
      }
    }
  }
  const wallet = ["gopay", "ovo", "dana", "shopeepay", "linkaja", "qris", "ewallet"].some((k) => lower.includes(k))
    ? "1120"
    : ["tunai", "cash", "dompet"].some((k) => lower.includes(k))
      ? "1110"
      : "1100";
  const category = isIncome ? "4100"
    : ["mrt", "krl", "jaklingko", "gojek", "goride", "gocar", "grab", "bensin", "tol"].some((k) => lower.includes(k)) ? "6110"
    : ["listrik", "air", "wifi", "internet", "sewa", "kost", "tagihan"].some((k) => lower.includes(k)) ? "6120"
    : ["beras", "telur", "belanja", "alfamart", "indomaret", "hypermart"].some((k) => lower.includes(k)) ? "6130"
    : ["kopi", "coffee", "boba", "hiburan", "game", "es krim"].some((k) => lower.includes(k)) ? "6140"
    : "6100";
  return { amount_minor: amount, is_income: isIncome, wallet_code: wallet, category_code: category, note: trimmed.slice(0, 120) };
}
