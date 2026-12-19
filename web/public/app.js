import {
  compareDebtStrategies,
  compute90DayCashflowForecast,
  computeEnvelopeRollover,
  computeFutureValueProjection,
  computeOpportunityCostFvMinor,
  computeParetoAnalysis,
  computeRebalancingDrift,
  computeRingFencedSafeToSpend,
  runSeededMonteCarlo,
} from "/engine.js";

const CAT_META = {
  "6100": { label: "Makan Harian", parent: "Makan & Minum", bucket: "needs" },
  "6110": { label: "Transportasi", parent: "Mobilitas", bucket: "needs" },
  "6120": { label: "Sewa & Utilitas", parent: "Rumah Tangga", bucket: "needs" },
  "6130": { label: "Belanja Bulanan", parent: "Rumah Tangga", bucket: "needs" },
  "6140": { label: "Delivery & Kopi", parent: "Makan & Minum", bucket: "wants" },
  "6150": { label: "Kesehatan", parent: "Proteksi", bucket: "needs" },
  "6160": { label: "Donasi & Belajar", parent: "Pengembangan", bucket: "giving" },
  "1150": { label: "Dana Darurat", parent: "Transfer Kekayaan", bucket: "emergency_fund" },
  "1160": { label: "Investasi", parent: "Transfer Kekayaan", bucket: "investment" },
};

const state = {
  hide: false,
  dark: false,
  selectedCategory: "",
  netIncomeMinor: 12_000_000,
  efLockMinor: 2_400_000,
  investLockMinor: 2_400_000,
  fixedReservesMinor: 2_800_000,
  liquidCashMinor: 14_500_000,
  transactions: [
    { id: "t1", date: "2026-12-01", note: "Sewa & Internet Kost", category: "6120", account: "Rekening Bank", bucket: "needs", amountMinor: 2_800_000 },
    { id: "t2", date: "2026-12-03", note: "Hypermart Kebutuhan Bulanan", category: "6130", account: "Rekening Bank", bucket: "needs", amountMinor: 1_150_000 },
    { id: "t3", date: "2026-12-05", note: "Transfer Dana Darurat", category: "1150", account: "Rekening Bank", bucket: "emergency_fund", amountMinor: 2_400_000 },
    { id: "t4", date: "2026-12-05", note: "Transfer RDPU & SBN", category: "1160", account: "Rekening Bank", bucket: "investment", amountMinor: 2_400_000 },
    { id: "t5", date: "2026-12-08", note: "GoFood Makan Malam", category: "6140", account: "GoPay", bucket: "wants", amountMinor: 685_000 },
    { id: "t6", date: "2026-12-10", note: "Kopi Susu & Nongkrong", category: "6140", account: "GoPay", bucket: "wants", amountMinor: 520_000 },
    { id: "t7", date: "2026-12-12", note: "MRT & JakLingko", category: "6110", account: "Kartu Transit", bucket: "needs", amountMinor: 390_000 },
    { id: "t8", date: "2026-12-15", note: "Warteg & Makan Siang", category: "6100", account: "Dompet Tunai", bucket: "needs", amountMinor: 910_000 },
    { id: "t9", date: "2026-12-16", note: "Obat & Vitamin", category: "6150", account: "Rekening Bank", bucket: "needs", amountMinor: 210_000 },
    { id: "t10", date: "2026-12-18", note: "Donasi & Buku Teknis", category: "6160", account: "Rekening Bank", bucket: "giving", amountMinor: 350_000 },
  ],
  envelopes: [
    { category: "6120", label: "Sewa & Utilitas", base: 2_800_000, prevBudget: 2_800_000, prevSpent: 2_800_000, policy: "reset", locked: true },
    { category: "6130", label: "Belanja Bulanan", base: 1_500_000, prevBudget: 1_500_000, prevSpent: 1_200_000, policy: "carry_positive", locked: false },
    { category: "6100", label: "Makan Harian", base: 1_500_000, prevBudget: 1_500_000, prevSpent: 1_700_000, policy: "carry_signed", locked: false },
    { category: "6140", label: "Delivery & Kopi", base: 1_200_000, prevBudget: 1_200_000, prevSpent: 750_000, policy: "sweep_to_wealth", locked: false },
  ],
  debts: [
    { id: "d1", name: "Paylater", principal_minor: 3_000_000, annual_rate_bps: 2400, min_payment_minor: 300_000 },
    { id: "d2", name: "Pinjaman Teman / KTA", principal_minor: 1_500_000, annual_rate_bps: 1200, min_payment_minor: 250_000 },
  ],
  holdings: [
    { asset_class: "money_market", label: "RDPU", value_minor: 6_000_000, target_weight_bps: 3000 },
    { asset_class: "index_equity", label: "Reksa Dana Indeks", value_minor: 15_000_000, target_weight_bps: 5000 },
    { asset_class: "gold", label: "Emas Antam (2g)", value_minor: 3_000_000, target_weight_bps: 2000 },
  ],
  pendingImport: [],
};

const fmt = (minor) => {
  if (state.hide) return "Rp ••••••";
  const sign = minor < 0 ? "-" : "";
  const digits = Math.abs(Math.trunc(minor)).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  return `${sign}Rp ${digits}`;
};

const fmtBps = (bps) => `${(bps / 100).toFixed(1).replace(".", ",")}%`;
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c]));

function consumptionTxs() {
  return state.transactions.filter((t) => t.bucket === "needs" || t.bucket === "wants" || t.bucket === "giving");
}

function renderSummary() {
  const livingCost = consumptionTxs().reduce((a, t) => a + t.amountMinor, 0);
  const wealthTransfers = state.transactions.filter((t) => t.bucket === "emergency_fund" || t.bucket === "investment").reduce((a, t) => a + t.amountMinor, 0);
  const rf = computeRingFencedSafeToSpend(
    state.netIncomeMinor,
    state.efLockMinor,
    state.investLockMinor,
    state.fixedReservesMinor,
    consumptionTxs().filter((t) => t.category !== "6120").reduce((a, t) => a + t.amountMinor, 0),
    12,
  );
  const strip = document.getElementById("summaryStrip");
  strip.innerHTML = `
    <div class="metric"><div class="metric-label">Kas Likuid</div><div class="metric-value primary">${fmt(state.liquidCashMinor)}</div></div>
    <div class="metric"><div class="metric-label">Biaya Hidup (Tanpa Transfer)</div><div class="metric-value expense">${fmt(livingCost)}</div></div>
    <div class="metric"><div class="metric-label">Transfer Tabungan &amp; Investasi</div><div class="metric-value income">${fmt(wealthTransfers)}</div></div>
    <div class="metric"><div class="metric-label">Aman Dibelanjakan / Hari (Terkunci)</div><div class="metric-value">${fmt(rf.daily_safe_to_spend_minor)}</div></div>
  `;
}

function renderPareto() {
  const grouped = new Map();
  for (const t of consumptionTxs()) {
    const label = CAT_META[t.category]?.label || t.category;
    const prev = grouped.get(t.category) ?? { key: t.category, label, amount_minor: 0 };
    prev.amount_minor += t.amountMinor;
    grouped.set(t.category, prev);
  }
  const res = computeParetoAnalysis(Array.from(grouped.values()));
  const summary = document.getElementById("paretoSummary");
  summary.innerHTML = `${res.vital_few_count} dari ${res.total_categories} kategori (<strong>${fmtBps(res.pcr_bps)}</strong>) menyedot <strong>${fmtBps(res.vital_few_share_bps)}</strong> pengeluaran. Pangkas 15%: hemat <strong>${fmt(res.trim_15_monthly_saving_minor)}/bln</strong>.`;

  const box = document.getElementById("paretoChart");
  if (res.entries.length === 0) {
    box.innerHTML = `<p class="muted">Belum ada pengeluaran konsumsi pada periode ini.</p>`;
    return;
  }
  const W = 820, H = 260, padL = 66, padR = 48, padT = 22, padB = 56;
  const chartW = W - padL - padR, chartH = H - padT - padB;
  const maxAmt = Math.max(...res.entries.map((e) => e.amount_minor), 1);
  const bw = chartW / res.entries.length;
  const y80 = padT + chartH * (1 - 0.8);

  const bars = res.entries.map((e, i) => {
    const x = padL + i * bw + bw * 0.16;
    const w = bw * 0.68;
    const h = (e.amount_minor / maxAmt) * chartH;
    const y = padT + chartH - h;
    const fill = e.is_vital_few ? "var(--expense)" : "var(--primary)";
    const opacity = state.selectedCategory && state.selectedCategory !== e.key ? 0.35 : 0.9;
    return `
      <g class="pareto-bar" data-cat="${esc(e.key)}" style="cursor:pointer" opacity="${opacity}">
        <rect x="${x}" y="${y}" width="${w}" height="${Math.max(2, h)}" rx="5" fill="${fill}">
          <title>${esc(e.label)}: ${fmt(e.amount_minor)} (${fmtBps(e.cumulative_bps)} kumulatif)</title>
        </rect>
        <text x="${x + w / 2}" y="${H - 28}" text-anchor="middle" font-size="11" fill="var(--text-muted)">${esc(e.label.split(" ")[0])}</text>
        <text x="${x + w / 2}" y="${H - 12}" text-anchor="middle" font-size="10" fill="var(--text-muted)">${fmtBps(e.share_bps)}</text>
      </g>`;
  }).join("");

  const pts = res.entries.map((e, i) => {
    const x = padL + i * bw + bw * 0.5;
    const y = padT + chartH * (1 - e.cumulative_bps / 10000);
    return `${x},${y}`;
  }).join(" ");

  box.innerHTML = `
    <svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Grafik kombo Pareto 80/20">
      <line x1="${padL}" y1="${y80}" x2="${W - padR}" y2="${y80}" stroke="var(--warning)" stroke-dasharray="6 4" stroke-width="1.5" />
      <text x="${W - padR + 4}" y="${y80 + 4}" font-size="11" fill="var(--warning)">80%</text>
      ${bars}
      <polyline points="${pts}" fill="none" stroke="var(--text)" stroke-width="2.2" />
      ${res.entries.map((e, i) => {
        const x = padL + i * bw + bw * 0.5;
        const y = padT + chartH * (1 - e.cumulative_bps / 10000);
        return `<circle cx="${x}" cy="${y}" r="3.5" fill="var(--surface)" stroke="var(--text)" stroke-width="2" />`;
      }).join("")}
      <text x="${padL - 8}" y="${padT + 8}" text-anchor="end" font-size="10" fill="var(--text-muted)">${state.hide ? "•••" : "Maks"}</text>
      <text x="${padL - 8}" y="${padT + chartH}" text-anchor="end" font-size="10" fill="var(--text-muted)">0</text>
    </svg>`;

  box.querySelectorAll(".pareto-bar").forEach((el) => {
    el.addEventListener("click", () => {
      const cat = el.getAttribute("data-cat") || "";
      state.selectedCategory = state.selectedCategory === cat ? "" : cat;
      renderPareto();
      renderTransactions();
    });
  });
}

function renderTransactions() {
  const q = document.getElementById("txSearch").value.trim().toLowerCase();
  const acc = document.getElementById("txAccountFilter").value;
  const bkt = document.getElementById("txBucketFilter").value;

  const accSelect = document.getElementById("txAccountFilter");
  const prevAcc = accSelect.value;
  const accounts = Array.from(new Set(state.transactions.map((t) => t.account))).sort();
  accSelect.innerHTML = `<option value="">Semua akun</option>` + accounts.map((a) => `<option value="${esc(a)}">${esc(a)}</option>`).join("");
  accSelect.value = prevAcc;

  const rows = state.transactions.filter((t) => {
    if (state.selectedCategory && t.category !== state.selectedCategory) return false;
    if (acc && t.account !== acc) return false;
    if (bkt && t.bucket !== bkt) return false;
    if (q && !`${t.note} ${t.category} ${CAT_META[t.category]?.label || ""}`.toLowerCase().includes(q)) return false;
    return true;
  });

  const body = document.getElementById("txTableBody");
  if (!rows.length) {
    body.innerHTML = `<tr><td colspan="6" class="muted">Tidak ada transaksi sesuai filter aktif.</td></tr>`;
    return;
  }
  body.innerHTML = rows.map((t) => {
    const meta = CAT_META[t.category] || { label: t.category, parent: "Lainnya" };
    const isTransfer = t.bucket === "emergency_fund" || t.bucket === "investment";
    const opp = t.bucket === "wants" && t.amountMinor >= 100_000
      ? `<div class="muted" style="font-size:0.75rem">Biaya peluang 10 thn (7%): ${fmt(computeOpportunityCostFvMinor(t.amountMinor, 700, 10))}</div>`
      : "";
    return `
      <tr>
        <td class="tabular">${esc(t.date)}</td>
        <td>${esc(t.note)}${opp}</td>
        <td>${esc(meta.parent)} → <strong>${esc(meta.label)}</strong></td>
        <td>${esc(t.account)}</td>
        <td><span class="badge ${isTransfer ? "safe" : t.bucket === "wants" ? "warn" : ""}">${esc(t.bucket)}</span></td>
        <td class="num">${fmt(t.amountMinor)}</td>
      </tr>`;
  }).join("");
}

function renderEnvelopes() {
  const body = document.getElementById("envelopeTableBody");
  body.innerHTML = state.envelopes.map((env, idx) => {
    const r = computeEnvelopeRollover(env.policy, env.base, env.prevBudget, env.prevSpent);
    const prevRem = env.prevBudget - env.prevSpent;
    return `
      <tr>
        <td><strong>${esc(env.label)}</strong></td>
        <td class="num">${fmt(env.base)}</td>
        <td class="num" style="color:${prevRem < 0 ? "var(--expense)" : "var(--income)"}">${fmt(prevRem)}</td>
        <td>
          <select data-env-policy="${idx}" aria-label="Kebijakan roll-over ${esc(env.label)}">
            ${["reset", "carry_positive", "carry_signed", "sweep_to_wealth"].map((p) => `<option value="${p}" ${env.policy === p ? "selected" : ""}>${p}</option>`).join("")}
          </select>
        </td>
        <td><input type="checkbox" data-env-lock="${idx}" ${env.locked ? "checked" : ""} aria-label="Kunci cadangan ${esc(env.label)}" style="min-height:24px;width:24px" /></td>
        <td class="num"><strong>${fmt(r.effective_budget_minor)}</strong></td>
        <td class="num">${fmt(r.sweep_to_wealth_minor)}</td>
      </tr>`;
  }).join("");

  body.querySelectorAll("[data-env-policy]").forEach((sel) => {
    sel.addEventListener("change", (e) => {
      state.envelopes[Number(e.target.getAttribute("data-env-policy"))].policy = e.target.value;
      renderEnvelopes();
    });
  });
  body.querySelectorAll("[data-env-lock]").forEach((cb) => {
    cb.addEventListener("change", (e) => {
      state.envelopes[Number(e.target.getAttribute("data-env-lock"))].locked = e.target.checked;
      state.fixedReservesMinor = state.envelopes.filter((x) => x.locked).reduce((a, x) => a + x.base, 0);
      renderSummary();
    });
  });
}

function renderRunway() {
  const fc = compute90DayCashflowForecast("2026-12-19", state.liquidCashMinor, 185_000, 3_000_000, [
    { title: "Gaji", date: "2026-12-25", signed_amount_minor: state.netIncomeMinor },
    { title: "Sewa & Tagihan", date: "2027-01-01", signed_amount_minor: -2_800_000 },
    { title: "Gaji", date: "2027-01-25", signed_amount_minor: state.netIncomeMinor },
    { title: "Sewa & Tagihan", date: "2027-02-01", signed_amount_minor: -2_800_000 },
    { title: "Gaji", date: "2027-02-25", signed_amount_minor: state.netIncomeMinor },
  ]);
  const summary = document.getElementById("runwaySummary");
  summary.innerHTML = fc.first_crunch_date
    ? `<span class="badge vital">Risiko buffer rendah: ${esc(fc.first_crunch_date)}</span>`
    : `<span class="badge safe">Aman 90 hari · Saldo terendah ${fmt(fc.lowest_balance_minor)}</span>`;

  const W = 820, H = 220, padL = 62, padR = 20, padT = 18, padB = 34;
  const maxVal = Math.max(...fc.days.map((d) => d.balance_minor), fc.min_buffer_minor, 1);
  const minVal = Math.min(...fc.days.map((d) => d.balance_minor), 0);
  const span = Math.max(1, maxVal - minVal);
  const mapX = (i) => padL + (i / 90) * (W - padL - padR);
  const mapY = (v) => padT + (1 - (v - minVal) / span) * (H - padT - padB);
  const pts = fc.days.map((d) => `${mapX(d.day_index)},${mapY(d.balance_minor)}`).join(" ");
  const yBuf = mapY(fc.min_buffer_minor);

  document.getElementById("runwayChart").innerHTML = `
    <svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Proyeksi arus kas 90 hari">
      <line x1="${padL}" y1="${yBuf}" x2="${W - padR}" y2="${yBuf}" stroke="var(--warning)" stroke-dasharray="5 4" />
      <polyline points="${pts}" fill="none" stroke="var(--primary)" stroke-width="2.4" />
      <text x="${padL}" y="${H - 10}" font-size="11" fill="var(--text-muted)">Hari 0</text>
      <text x="${W - padR}" y="${H - 10}" text-anchor="end" font-size="11" fill="var(--text-muted)">Hari 90 (${fmt(fc.ending_balance_minor)})</text>
    </svg>`;
}

function renderProjections() {
  const contrib = Number(document.getElementById("slContrib").value);
  const retPct = Number(document.getElementById("slReturn").value);
  const infPct = Number(document.getElementById("slInflation").value);
  const trimPct = Number(document.getElementById("slTrim").value);
  const vitalSum = consumptionTxs().reduce((a, t) => a + t.amountMinor, 0) * 0.8;
  const trimmedMonthly = Math.round((vitalSum * trimPct) / 100);
  const totalMonthly = contrib + trimmedMonthly;

  document.getElementById("lblContrib").textContent = fmt(contrib);
  document.getElementById("lblReturn").textContent = `${retPct}%`;
  document.getElementById("lblInflation").textContent = `${infPct}%`;
  document.getElementById("lblTrim").textContent = `${trimPct}% (+${fmt(trimmedMonthly)}/bln)`;

  const initWealth = state.holdings.reduce((a, h) => a + h.value_minor, 0);
  const fv10 = computeFutureValueProjection(initWealth, totalMonthly, retPct * 100, infPct * 100, 10);
  const fv20 = computeFutureValueProjection(initWealth, totalMonthly, retPct * 100, infPct * 100, 20);
  const fv30 = computeFutureValueProjection(initWealth, totalMonthly, retPct * 100, infPct * 100, 30);
  document.getElementById("fvCards").innerHTML = [fv10, fv20, fv30].map((f) => `
    <div class="metric">
      <div class="metric-label">Nilai Riil ${f.years} Tahun</div>
      <div class="metric-value income">${fmt(f.future_value_minor)}</div>
      <div class="muted">Pertumbuhan: ${fmt(f.investment_growth_minor)}</div>
    </div>`).join("");

  const mc = runSeededMonteCarlo(20261219, initWealth, state.netIncomeMinor, Math.max(0, state.netIncomeMinor - totalMonthly), 800_000, retPct * 100, 500, 24, initWealth + totalMonthly * 24, 1000);
  document.getElementById("mcSummary").textContent = `1.000 simulasi (seed 20261219) · Peluang capai target 24 bln: ${(mc.goal_probability_bps / 100).toFixed(1)}%`;

  const W = 820, H = 220, padL = 62, padR = 20, padT = 18, padB = 34;
  const maxY = Math.max(...mc.bands.map((b) => b.p90_minor), 1);
  const minY = Math.min(...mc.bands.map((b) => b.p10_minor), 0);
  const span = Math.max(1, maxY - minY);
  const xOf = (m) => padL + ((m - 1) / Math.max(1, mc.months - 1)) * (W - padL - padR);
  const yOf = (v) => padT + (1 - (v - minY) / span) * (H - padT - padB);
  const upper = mc.bands.map((b) => `${xOf(b.month)},${yOf(b.p90_minor)}`).join(" ");
  const lower = mc.bands.slice().reverse().map((b) => `${xOf(b.month)},${yOf(b.p10_minor)}`).join(" ");
  const mid = mc.bands.map((b) => `${xOf(b.month)},${yOf(b.p50_minor)}`).join(" ");

  document.getElementById("mcChart").innerHTML = `
    <svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Pita proyeksi Monte Carlo P10 P50 P90">
      <polygon points="${upper} ${lower}" fill="var(--primary)" opacity="0.16" />
      <polyline points="${mid}" fill="none" stroke="var(--primary)" stroke-width="2.5" />
      <text x="${padL}" y="${H - 10}" font-size="11" fill="var(--text-muted)">Bln 1</text>
      <text x="${W - padR}" y="${H - 10}" text-anchor="end" font-size="11" fill="var(--text-muted)">Bln ${mc.months} · P10 ${fmt(mc.p10_final_minor)} · P50 ${fmt(mc.p50_final_minor)} · P90 ${fmt(mc.p90_final_minor)}</text>
    </svg>`;
}

function renderDebtsAndRebalance() {
  const extra = Number(document.getElementById("debtExtra").value || 0);
  const cmp = compareDebtStrategies(state.debts, extra);
  document.getElementById("debtComparison").innerHTML = `
    <div class="table-wrap">
      <table>
        <thead><tr><th>Strategi</th><th class="num">Lama Lunas</th><th class="num">Total Bunga</th><th>Urutan</th></tr></thead>
        <tbody>
          <tr><td><strong>Avalanche</strong> (bunga tertinggi)</td><td class="num">${cmp.avalanche.months_to_payoff} bln</td><td class="num">${fmt(cmp.avalanche.total_interest_minor)}</td><td>${esc(cmp.avalanche.payoff_order.join(" → "))}</td></tr>
          <tr><td><strong>Snowball</strong> (saldo terkecil)</td><td class="num">${cmp.snowball.months_to_payoff} bln</td><td class="num">${fmt(cmp.snowball.total_interest_minor)}</td><td>${esc(cmp.snowball.payoff_order.join(" → "))}</td></tr>
        </tbody>
      </table>
    </div>
    <p class="status-msg" style="margin-top:10px">Hemat bunga Avalanche: <strong>${fmt(cmp.interest_saved_avalanche_minor)}</strong></p>`;

  const reb = computeRebalancingDrift(state.holdings, 2_400_000);
  document.getElementById("rebalanceBox").innerHTML = `
    <div class="table-wrap">
      <table>
        <thead><tr><th>Kelas Aset</th><th class="num">Aktual</th><th class="num">Target</th><th class="num">Drift</th><th class="num">Arahkan Setoran</th></tr></thead>
        <tbody>
          ${reb.items.map((it) => `
            <tr>
              <td><strong>${esc(it.asset_class)}</strong> ${it.needs_rebalance ? '<span class="badge warn">Rebalance</span>' : ""}</td>
              <td class="num">${fmtBps(it.actual_weight_bps)}</td>
              <td class="num">${fmtBps(it.target_weight_bps)}</td>
              <td class="num">${it.drift_bps > 0 ? "+" : ""}${fmtBps(it.drift_bps)}</td>
              <td class="num">${fmt(it.suggested_contribution_minor)}</td>
            </tr>`).join("")}
        </tbody>
      </table>
    </div>`;
}

function parseImportRows(raw) {
  const text = raw.trim();
  if (!text) return [];
  if (text.startsWith("!")) {
    const out = [];
    let d = "", a = 0, m = "", c = "6100";
    for (const ln of text.split(/\r?\n/)) {
      const s = ln.trim();
      if (s === "^") { if (d && a) out.push({ date: d, note: m || "Impor QIF", amountMinor: Math.abs(a), category: c }); d = ""; a = 0; m = ""; c = "6100"; }
      else if (s.startsWith("D")) d = s.slice(1).trim();
      else if (s.startsWith("T")) a = Number.parseInt(s.slice(1).replace(/[^0-9-]/g, ""), 10) || 0;
      else if (s.startsWith("M") || s.startsWith("P")) m = s.slice(1).trim();
      else if (s.startsWith("L")) c = s.slice(1).trim() || "6100";
    }
    return out;
  }
  return text.split(/\r?\n/).map((ln) => ln.split(",")).filter((cols) => cols.length >= 3).map((cols) => ({
    date: cols[0].trim(),
    note: cols[1].trim(),
    amountMinor: Math.abs(Number.parseInt(cols[2].replace(/[^0-9-]/g, ""), 10) || 0),
    category: (cols[3] || "6100").trim(),
  })).filter((r) => r.date && r.amountMinor > 0);
}

async function encryptFpbackup(payloadObj, pass) {
  const enc = new TextEncoder();
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const keyMat = await crypto.subtle.importKey("raw", enc.encode(pass), "PBKDF2", false, ["deriveKey"]);
  const key = await crypto.subtle.deriveKey({ name: "PBKDF2", salt, iterations: 100000, hash: "SHA-256" }, keyMat, { name: "AES-GCM", length: 256 }, false, ["encrypt"]);
  const plain = enc.encode(JSON.stringify(payloadObj));
  const hashBuf = await crypto.subtle.digest("SHA-256", plain);
  const cipher = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, plain);
  const b64 = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf)));
  return JSON.stringify({ format: "fpbackup-v1", cipher: "AES-256-GCM", kdf: "PBKDF2-SHA256-100000", sha256: Array.from(new Uint8Array(hashBuf)).map((b) => b.toString(16).padStart(2, "0")).join(""), salt: b64(salt), iv: b64(iv), data: b64(cipher) }, null, 2);
}

async function decryptFpbackup(jsonStr, pass) {
  const pkg = JSON.parse(jsonStr);
  if (pkg.format !== "fpbackup-v1") throw new Error("Format .fpbackup tidak dikenali");
  const unb64 = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
  const keyMat = await crypto.subtle.importKey("raw", new TextEncoder().encode(pass), "PBKDF2", false, ["deriveKey"]);
  const key = await crypto.subtle.deriveKey({ name: "PBKDF2", salt: unb64(pkg.salt), iterations: 100000, hash: "SHA-256" }, keyMat, { name: "AES-GCM", length: 256 }, false, ["decrypt"]);
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv: unb64(pkg.iv) }, key, unb64(pkg.data));
  const hashHex = Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", plain))).map((b) => b.toString(16).padStart(2, "0")).join("");
  if (hashHex !== pkg.sha256) throw new Error("Integritas SHA-256 tidak cocok");
  return JSON.parse(new TextDecoder().decode(plain));
}

function renderAll() {
  renderSummary();
  renderPareto();
  renderTransactions();
  renderEnvelopes();
  renderRunway();
  renderProjections();
  renderDebtsAndRebalance();
}

function wireEvents() {
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.getAttribute("data-tab");
      document.querySelectorAll(".tab-btn").forEach((b) => b.setAttribute("aria-selected", String(b === btn)));
      document.querySelectorAll(".panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${target}`));
    });
  });
  document.getElementById("btnTheme").addEventListener("click", (e) => {
    state.dark = !state.dark;
    document.documentElement.dataset.theme = state.dark ? "dark" : "light";
    e.currentTarget.textContent = state.dark ? "Mode Terang" : "Mode Gelap";
  });
  document.getElementById("btnPrivacy").addEventListener("click", (e) => {
    state.hide = !state.hide;
    e.currentTarget.setAttribute("aria-pressed", String(state.hide));
    e.currentTarget.textContent = state.hide ? "Tampilkan Nominal" : "Sembunyikan Nominal";
    renderAll();
  });
  ["txSearch", "txAccountFilter", "txBucketFilter"].forEach((id) => {
    document.getElementById(id).addEventListener("input", renderTransactions);
    document.getElementById(id).addEventListener("change", renderTransactions);
  });
  document.getElementById("btnClearFilter").addEventListener("click", () => {
    state.selectedCategory = "";
    document.getElementById("txSearch").value = "";
    document.getElementById("txAccountFilter").value = "";
    document.getElementById("txBucketFilter").value = "";
    renderPareto();
    renderTransactions();
  });
  document.getElementById("btnAddTx").addEventListener("click", () => {
    const note = prompt("Keterangan pengeluaran:");
    if (!note) return;
    const amt = Number.parseInt((prompt("Nominal (Rp):") || "").replace(/[^0-9]/g, ""), 10);
    if (!amt || amt <= 0) return;
    state.transactions.unshift({ id: `t-${Date.now()}`, date: "2026-12-19", note: note.trim(), category: "6140", account: "GoPay", bucket: "wants", amountMinor: amt });
    renderAll();
  });
  ["slContrib", "slReturn", "slInflation", "slTrim"].forEach((id) => {
    document.getElementById(id).addEventListener("input", renderProjections);
  });
  document.getElementById("debtExtra").addEventListener("input", renderDebtsAndRebalance);
  document.getElementById("btnPreviewImport").addEventListener("click", () => {
    const rows = parseImportRows(document.getElementById("importText").value);
    const seen = new Set(state.transactions.map((t) => `${t.date}|${t.amountMinor}|${t.note.toLowerCase()}`));
    const fresh = rows.filter((r) => !seen.has(`${r.date}|${r.amountMinor}|${r.note.toLowerCase()}`));
    state.pendingImport = fresh;
    document.getElementById("importStatus").innerHTML = `<div class="status-msg">${rows.length} baris terbaca · ${fresh.length} baru · ${rows.length - fresh.length} duplikat dilewati.</div>`;
  });
  document.getElementById("btnApplyImport").addEventListener("click", () => {
    if (!state.pendingImport.length) {
      document.getElementById("importStatus").innerHTML = `<div class="status-msg err">Klik Pratinjau dulu untuk memvalidasi baris baru.</div>`;
      return;
    }
    for (const r of state.pendingImport) {
      state.transactions.unshift({ id: `imp-${Date.now()}-${Math.random()}`, date: r.date, note: r.note, category: r.category, account: "Rekening Bank", bucket: CAT_META[r.category]?.bucket || "needs", amountMinor: r.amountMinor });
    }
    const n = state.pendingImport.length;
    state.pendingImport = [];
    document.getElementById("importStatus").innerHTML = `<div class="status-msg">${n} transaksi berhasil diimpor.</div>`;
    renderAll();
  });
  document.getElementById("btnExportFpbackup").addEventListener("click", async () => {
    const pass = document.getElementById("backupPass").value;
    if (pass.length < 8) {
      document.getElementById("backupStatus").innerHTML = `<div class="status-msg err">Gunakan kata sandi minimal 8 karakter.</div>`;
      return;
    }
    const blob = new Blob([await encryptFpbackup({ schema_version: 4, state }, pass)], { type: "application/json" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "financeplus-studio-2026-12-19.fpbackup";
    a.click();
    document.getElementById("backupStatus").innerHTML = `<div class="status-msg">Cadangan terenkripsi AES-256-GCM berhasil dibuat.</div>`;
  });
  document.getElementById("fileRestoreFpbackup").addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const pass = document.getElementById("backupPass").value;
    try {
      const parsed = await decryptFpbackup(await file.text(), pass);
      if (parsed?.state?.transactions) Object.assign(state, parsed.state);
      document.getElementById("backupStatus").innerHTML = `<div class="status-msg">Cadangan terverifikasi SHA-256 &amp; berhasil dipulihkan.</div>`;
      renderAll();
    } catch (err) {
      document.getElementById("backupStatus").innerHTML = `<div class="status-msg err">Gagal memulihkan: ${esc(err.message)}</div>`;
    }
  });
  document.getElementById("btnExportV4").addEventListener("click", () => {
    const payload = { schema_version: 4, exported_at: new Date().toISOString(), transactions: state.transactions, envelopes: state.envelopes, debts: state.debts, holdings: state.holdings };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: "application/json" });
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = "financeplus-exchange-v4.json";
    a.click();
    document.getElementById("syncStatus").innerHTML = `<div class="status-msg">Paket JSON EXCHANGE_PROTOCOL v4 diekspor.</div>`;
  });
  document.getElementById("fileImportV4").addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const obj = JSON.parse(await file.text());
      if (![2, 3, 4].includes(obj.schema_version)) throw new Error(`Versi skema tidak didukung: ${obj.schema_version}`);
      if (Array.isArray(obj.transactions)) state.transactions = obj.transactions;
      if (Array.isArray(obj.envelopes)) state.envelopes = obj.envelopes;
      if (Array.isArray(obj.debts)) state.debts = obj.debts;
      if (Array.isArray(obj.holdings)) state.holdings = obj.holdings;
      document.getElementById("syncStatus").innerHTML = `<div class="status-msg">Bundel skema v${obj.schema_version} berhasil dimuat.</div>`;
      renderAll();
    } catch (err) {
      document.getElementById("syncStatus").innerHTML = `<div class="status-msg err">Gagal impor: ${esc(err.message)}</div>`;
    }
  });
  document.getElementById("btnPrintReport").addEventListener("click", () => window.print());
}

wireEvents();
renderAll();
