# Product Requirements Document (PRD): Finance Plus — Personal Finance, Daily Expense & Salary Allocation Engine

* **Document ID:** `PRD-FP-PF-M09-M12`
* **Project:** Finance Plus (Mobile KMP First, Web Personal Finance Parity)
* **Continuation Of:** `FinancePlus-Mobile` (`PRD_SPRINT_M00`–`PRD_SPRINT_M08`) & `FinancePlus-Continuation` (`PRD_SPRINT_00`–`PRD_SPRINT_11`)
* **Primary Platform:** Kotlin Multiplatform (KMP) + Compose Multiplatform (Android & iOS shared core)
* **Secondary Platform:** Finance Plus Web — Personal Finance Module (via `EXCHANGE_PROTOCOL` v2 sync)
* **Status:** Draft Ready for Sprint Execution

---

## 1. Executive Summary & Problem Statement

### 1.1 Context

Following the completion of the foundational Finance Plus Mobile sprints (`M00`–`M08`) and core web roadmap (`00`–`11`), the next strategic evolution of **Finance Plus** focuses on **high-frequency Personal Finance Tracking**. Users need an effortless, offline-first mobile experience built with **Kotlin Multiplatform (KMP)** to log daily spending, automatically allocate monthly salary into disciplined financial buckets, and visualize their exact monthly cost of living.

### 1.2 Core User Problems Solved

1. **Invisible Cost of Living:** Users do not know their exact monthly baseline living cost (*kebutuhan hidup sehari-hari*) vs. discretionary lifestyle spending.
2. **Unstructured Payday Allocation:** When salary arrives, users lack an automated, mathematically sound framework to separate **Daily Expenses**, **Emergency Funds**, and **Investments** before spending occurs.
3. **Lack of Actionable Daily Pacing:** Monthly totals alone arrive too late. Users need day-by-day visibility (Daily Bar Chart + Gantt-style Monthly Budget Pacing Timeline) to course-correct mid-month before overspending.
4. **Cross-Device Fragmentation:** Users log expenses on mobile throughout the day but review deeper monthly financial recaps on the Web dashboard.

---

## 2. Product Goals & Success Metrics

| Goal | Key Metric (KPI) | Target |
| :--- | :--- | :--- |
| Frictionless Daily Logging | Time to record a daily expense (from app launch to saved) | $< 5$ seconds (max 3 taps) |
| Salary Allocation Discipline | % of active users configuring a monthly salary split | $\ge 80\%$ within first 7 days |
| Cost-of-Living Clarity | Accurate separation of Living Needs vs. Wealth Transfers | $100\%$ exclusion of internal savings/investments from consumption metrics |
| Financial Calculation Integrity | Rounding or floating-point discrepancy across all allocations & reports | $0$ minor-unit drift (exact integer arithmetic) |
| Cross-Platform Readiness | Shared business logic coverage in KMP `commonMain` | $\ge 85\%$ shared domain, engine, and repository logic |

---

## 3. Best-Practice Salary Allocation & Financial Calculation Framework

To ensure Finance Plus reflects real-world personal finance best practices, the **Salary Allocation Engine** must support proven percentage frameworks, exact mathematical distribution, and an automated **Emergency Fund Waterfall**.

### 3.1 Supported Salary Allocation Presets

All calculations apply to **Monthly Net Take-Home Income** ($I_{\text{net}}$), after mandatory payroll taxes/deductions.

#### Preset A: Pareto 80/20 Rule ("Pay Yourself First" — Simple & High Adherence)

*Ideal for users who want minimal categorization friction while strictly protecting savings.*

* **$20\%$ Wealth & Security (Locked on Payday):**
  * Default sub-split while building safety net: **$10\%$ Emergency Fund** + **$10\%$ Investments**.
  * Once Emergency Fund target is $100\%$ funded: **$20\%$ Investments** (auto-waterfall).
* **$80\%$ Total Living & Lifestyle Cap:** Covers all fixed bills, daily needs, and discretionary spending.

#### Preset B: Classic 50/30/20 Rule (Elizabeth Warren Balanced Standard)

*Ideal for balanced monthly cashflow control.*

* **$50\%$ Essential Living Needs:** Housing/rent, utilities, groceries, daily meals, commuting, insurance, healthcare.
* **$30\%$ Wants & Lifestyle:** Dining out, entertainment, hobbies, shopping, streaming subscriptions, travel.
* **$20\%$ Future Wealth & Security:** Split by default into **$10\%$ Emergency Fund** + **$10\%$ Investments** (configurable ratio).

#### Preset C: 50/20/20/10 Wealth-Builder (Recommended Default for Salaried Professionals)

*Explicitly separates Daily Expenses, Emergency Fund, Investments, and Guilt-Free Lifestyle.*

* **$50\%$ Daily Living Needs (Baseline Cost of Living)**
* **$20\%$ Emergency Fund** (redirects to Investments once target is reached)
* **$20\%$ Long-Term Investments** (Index funds, mutual funds, stocks, bonds, gold)
* **$10\%$ Lifestyle, Self-Development & Giving** (Wants, courses, charity/zakat)

#### Preset D: 70/20/10 Starter / High Cost-of-Living Rule

*Ideal for early-career earners or high-inflation periods where living costs exceed $50\%$.*

* **$70\%$ Living Expenses** ($55\%$ Needs + $15\%$ Wants)
* **$20\%$ Savings & Investments** ($10\%$ Emergency Fund + $10\%$ Investments)
* **$10\%$ Debt Acceleration / Giving / Upskilling**

#### Preset E: Custom User Allocation

* Users define custom buckets with real-time validation enforcing:

$$
\sum_{i=1}^{n} p_i = 100\%
$$

where each bucket percentage $p_i \in [0, 100]$.

---

### 3.2 Core Financial Formulas (Engine Specification)

#### 1. Exact Bucket Allocation (Largest Remainder / Hamilton Method)

All currency values MUST be stored as `Long` in **minor currency units** (e.g., IDR rupiah or USD cents) — **never** `Float` or `Double`. Given net income $I_{\text{net}}$ and bucket percentages $p_1, p_2, \dots, p_n$:

$$
B_i^{\text{raw}} = \frac{I_{\text{net}} \times p_i}{100}, \quad B_i^{\text{floor}} = \left\lfloor B_i^{\text{raw}} \right\rfloor
$$

Any remainder $R = I_{\text{net}} - \sum_{i=1}^{n} B_i^{\text{floor}}$ is distributed ($+1$ minor unit each) to the buckets with the highest fractional remainders, guaranteeing:

$$
\sum_{i=1}^{n} B_i = I_{\text{net}}
$$

#### 2. Dynamic Emergency Fund Target (Feedback Loop from Daily Expenses)

Instead of arbitrary guesses, Finance Plus calculates the user's recommended Emergency Fund target from their **actual rolling 3-month average Essential Living Needs** ($\bar{E}_{\text{needs}}$) — falling back to their planned Needs budget ($B_{\text{needs}}$) during the first month:

$$
\text{EF}_{\text{target}} = \bar{E}_{\text{needs}} \times M
$$

Where risk multiplier $M$ is selected by user profile:

* **Single, stable income:** $M = 6$ months (minimum $3$)
* **Married / with dependents:** $M = 9$ months
* **Freelancer / variable income:** $M = 12$ months

**Smart Waterfall Rule:**

* If $\text{EF}_{\text{current}} < \text{EF}_{\text{target}}$, allocate $p_{\text{EF}}$ to Emergency Fund and display *"Estimated months to full Emergency Fund"*:

$$
T_{\text{EF}} = \left\lceil \frac{\text{EF}_{\text{target}} - \text{EF}_{\text{current}}}{B_{\text{EF}}} \right\rceil
$$

* If $\text{EF}_{\text{current}} \ge \text{EF}_{\text{target}}$, trigger a smart prompt to auto-cascade $p_{\text{EF}}$ into the **Investment** bucket.

#### 3. Daily Safe-to-Spend & Burn-Rate Pacing

To help users control day-to-day living expenses:

$$
\text{Daily Baseline Allowance} = \frac{B_{\text{living}}}{D_{\text{total}}}
$$

$$
\text{Dynamic Daily Safe-to-Spend} = \max\left(0,\; \frac{B_{\text{living}} - E_{\text{living, mtd}}}{D_{\text{remaining}}}\right)
$$

$$
\text{Burn Rate Index (BRI)} = \frac{E_{\text{living, mtd}} / B_{\text{living}}}{D_{\text{elapsed}} / D_{\text{total}}}
$$

* $\text{BRI} \le 0.95$: **On Track (Healthy / Under Budget)**
* $0.95 < \text{BRI} \le 1.05$: **On Pace (Watch Closely)**
* $\text{BRI} > 1.05$: **Overspending Pace (Alert)**

#### 4. True Monthly Cost of Living & Net Savings Rate

$$
\text{Monthly Cost of Living} = \sum E_{\text{needs}} + \sum E_{\text{wants}}
$$

*(Note: Contributions to Emergency Fund and Investments are recorded as **Wealth Allocations / Transfers**, never inflating Consumption Expenses.)*

$$
\text{Net Savings Rate} = \frac{I_{\text{net}} - \text{Monthly Cost of Living}}{I_{\text{net}}} \times 100\%
$$

---

## 4. Functional Requirements

### 4.1 Module 1: Daily Expense Tracker (KMP Mobile Core)

* **FR-1.1 Quick-Add Expense Sheet:** Accessible via global Floating Action Button (FAB). Includes numeric keypad, amount, category grid, automatic bucket mapping (`NEEDS` / `WANTS`), payment wallet/account, date/time (defaults to `now`), and optional note/tag.
* **FR-1.2 Recurring & Fixed Living Bills:** Support recurring monthly expenses (e.g., rent, internet, electricity, gym) with start/due date windows so they appear automatically in the Monthly Cashflow Timeline and alert users before due dates.
* **FR-1.3 Payday Cycle Configuration:** Support both **Calendar Month** (Day 1–31) and **Custom Payday Cycle** (e.g., Day 25 to Day 24 of next month).
* **FR-1.4 Daily Transaction Feed:** Grouped chronologically by day with sticky headers displaying **Day Total Spend**, **Variance vs. Daily Allowance**, and instant swipe-to-edit/delete with Undo Snackbar.
* **FR-1.5 Wealth Contribution Logging:** Dedicated one-tap "Execute Payday Split" checklist that logs transfers into **Emergency Fund** and **Investment** buckets on payday, updating progress rings immediately.

### 4.2 Module 2: Salary Allocation & Payday Calculator

* **FR-2.1 Interactive Salary Split Wizard:** User enters monthly net salary (and optional side income/bonus). Live preview updates exact currency amounts per bucket across presets (`Pareto 80/20`, `50/30/20`, `50/20/20/10`, `70/20/10`, `Custom`).
* **FR-2.2 Category-to-Bucket Mapping:** Every expense category maps to a parent bucket (e.g., Groceries -> `NEEDS`, Coffee Shop -> `WANTS`) with per-transaction override capability.
* **FR-2.3 Emergency Fund & Investment Tracker:** Visual progress bar for Emergency Fund coverage (e.g., *"3.4 / 6.0 months of living expenses covered"*) and monthly investment realization rate.

### 4.3 Module 3: Analytics, Charts & Monthly Recap (Compose Multiplatform)

All charts must support light/dark mode, touch tooltips, smooth animations, empty-state handling, and accessibility descriptions.

* **FR-3.1 Expense Breakdown Pie / Donut Chart:**
  * Segmented toggle: **By Category** (Food, Transport, Housing, Utilities, Health, Lifestyle, etc.) vs. **By Allocation Bucket** (Needs vs. Wants vs. Emergency vs. Investment).
  * Center label displays **Total Monthly Spend** (or selected slice amount + $\%$ of spend + $\%$ of salary).
  * Tapping a slice highlights the corresponding category row and filters the breakdown list below.
* **FR-3.2 Daily Expense Bar Chart (Per-Day Spending Across the Month):**
  * X-axis: Days of the active cycle ($1 \dots N$).
  * Y-axis: Daily spend amount.
  * Horizontal dashed benchmark line showing the **Target Daily Allowance**.
  * Semantic bar coloring:
    * **Teal/Green:** Spend $\le 100\%$ of daily allowance.
    * **Amber:** Spend between $101\%$ and $125\%$.
    * **Coral/Red:** Spend $> 125\%$ (high-spend day spike).
  * Tapping any bar opens a compact tooltip + bottom drawer listing that specific day's transactions.
* **FR-3.3 Monthly Budget Pacing & Cashflow Gantt-Style Timeline:**
  * Horizontal timeline spanning Day $1$ through Day $N$ of the active billing cycle with a vertical **"Today"** marker line.
  * **Row Group A — Bucket Utilization Bars (Pacing Gantt):** Horizontal bars for `Needs`, `Wants`, and top categories showing $\%$ of budget consumed relative to the vertical "Today" progress line. Immediately exposes if a bucket is burning ahead of schedule.
  * **Row Group B — Fixed & Recurring Expense Schedule:** Horizontal pill blocks positioned on their expected/due date spans (e.g., Rent: Day 1–3, Electricity: Day 5–10, Subscriptions: Day 15) with status indicators (`Paid`, `Upcoming`, `Overdue`).
* **FR-3.4 Monthly Executive Recap ("Rekapan Bulanan"):**
  * Consolidated monthly report card answering:
    * Total Net Income vs. Total Living Cost (`Needs` + `Wants`)
    * Exact **Baseline Living Cost** (`Needs` only)
    * Daily Average Spend & Highest Spend Day
    * Emergency Fund & Investment Allocated vs. Actual
    * Net Surplus / Deficit & Net Savings Rate ($\%$)
  * **6-Month / 12-Month Trend Grouped Bar Chart:** Side-by-side monthly bars comparing Income, Living Expense, and Total Saved/Invested.
  * **Exportable Summary:** Export monthly recap as CSV/JSON (and printable PDF/Markdown summary in Web).

### 4.4 Module 4: Web Personal Finance Parity & Sync Alignment

* **FR-4.1 Shared Sync Schema (`EXCHANGE_PROTOCOL` v2 Extension):** Extend the existing Finance Plus exchange protocol with versioned DTOs for `SalaryPlan`, `AllocationBucket`, `DailyExpense`, `RecurringBill`, and `MonthlyRecapSnapshot`.
* **FR-4.2 Offline-First Conflict Resolution:** Mobile KMP operates $100\%$ offline with local persistence; records carry UUIDv7, `updatedAtEpochMs`, and `syncState` (`PENDING`, `SYNCED`, `CONFLICT`) for deterministic Last-Write-Wins (LWW) or manual merge when syncing with the Web Personal Finance module.

---

## 5. Technical Architecture (Kotlin Multiplatform Best Practices)

### 5.1 KMP Module Structure

Align with existing `FinancePlus-Mobile/ARCHITECTURE.md`:

```text
shared/
  src/commonMain/kotlin/com/financeplus/personalfinance/
    domain/
      model/          # Money (Long minor units), AllocationRule, Expense, BucketType, MonthlyRecap
      engine/         # SalaryAllocationEngine, EmergencyFundCalculator, PacingAnalyticsEngine
      repository/     # PersonalFinanceRepository, SalaryPlanRepository
      usecase/        # LogDailyExpenseUseCase, CalculateSalarySplitUseCase, GetMonthlyReportUseCase
    data/
      local/          # SQLDelight / Room KMP tables, DAOs, Mappers
      sync/           # ExchangeProtocolV2Serializer (kotlinx.serialization)
      repository/     # Offline-first repository implementations
    presentation/
      state/          # Immutable UiState, UiIntent, UiEffect (MVI / UDF)
      viewmodel/      # DailyExpenseViewModel, SalaryPlanViewModel, AnalyticsReportViewModel
      components/     # Compose Multiplatform reusable UI + FinanceChart abstraction
        charts/       # DonutChartCanvas, DailySpendBarChartCanvas, BudgetGanttTimelineCanvas
  src/commonTest/     # Unit tests for engines, rounding invariants, date-cycle boundaries
```

### 5.2 Key Engineering Standards

* **Exact Money Handling:** Implement an inline `value class Money(val minorUnits: Long, val currencyCode: String)` with overflow-safe arithmetic. Zero `Double` or `Float` in financial persistence or domain calculations.
* **Time & Cycle Boundaries:** Use `kotlinx-datetime` (`LocalDate`, `LocalDateTime`, `TimeZone`) injected via a testable `ClockProvider` so month-end (28/29/30/31 days) and custom payday cycles (e.g., 25th–24th) are $100\%$ deterministic in unit tests.
* **Compose Multiplatform Charting Strategy:**
  * Wrap all charts behind an internal `FinanceChart` composable API so UI screens never couple directly to third-party chart internals.
  * Prefer **pure Compose Multiplatform `Canvas`** (with `Modifier.pointerInput` hit-testing and `animateFloatAsState`) for the **Donut Chart**, **Daily Spend Bar Chart with Threshold Line**, and **Monthly Gantt Pacing Timeline** to guarantee $100\%$ Android/iOS/Desktop visual parity, Material 3 theming, and zero external library breakage. (Optionally leverage `KoalaPlot` or `HDCharts` only if advanced zoom/pan multi-series plots are required later.)
* **Database Performance:** Index `expenses(cycle_year_month, occurred_date, bucket_type)` so monthly aggregations, Pie Chart rollups, and Daily Bar Chart queries execute in $< 15\text{ ms}$ on-device even with $10{,}000+$ transactions.

---

## 6. Sprint Roadmap (Continuation: Sprints M09–M12 + Web Parity)

| Sprint | Focus Area | Key Deliverables | Exit Gate / Verification |
| :--- | :--- | :--- | :--- |
| **Sprint M09** | **Salary Allocation Engine & Budgeting Core (KMP Domain + DB)** | `Money` value class, SQLDelight/Room KMP schema (`salary_plans`, `allocation_buckets`, `categories`), `SalaryAllocationEngine` (Pareto 80/20, 50/30/20, 50/20/20/10, 70/20/10, Custom + Hamilton rounding), `EmergencyFundCalculator`, Salary Setup Wizard UI. | $100\%$ unit test pass on all rounding invariants, waterfall transitions, and preset sum $= 100\%$. |
| **Sprint M10** | **Daily Expense Tracking & Living Cost Engine (KMP Mobile)** | Quick-Add Expense Bottom Sheet ($< 3$ taps), Daily Transaction Feed with day totals, Recurring Bills manager, Payday Cycle selector (Calendar vs. Custom Day), Real-time Daily Safe-to-Spend & Burn Rate Index header card. | UI + integration tests verifying Needs vs. Wants separation and Wealth Transfers excluded from consumption total. |
| **Sprint M11** | **Visual Analytics, Charts & Monthly Recap (Compose Multiplatform)** | Interactive Category/Bucket Pie/Donut Chart, Daily Expense Bar Chart with Daily Allowance threshold line + day drill-down, Monthly Gantt-Style Budget Pacing & Recurring Schedule Timeline, Monthly Executive Recap card & 6-Month Trend chart. | Screenshot/UI verification in Light & Dark modes, touch hit-test verification, empty/zero-spend & leap-year edge-case tests. |
| **Sprint M12** | **Export, Polish & Web Personal Finance Sync (`EXCHANGE_PROTOCOL` v2)** | CSV/JSON monthly recap export, `EXCHANGE_PROTOCOL` v2 personal finance payload serializer/deserializer, sync queue & LWW conflict handler, Web Personal Finance API/contract documentation & parity checklist for Web Sprints `W12`–`W13`. | Round-trip serialization test (Mobile -> JSON -> Web contract -> Mobile) with zero data loss; full regression against `TEST_PLAN.md`. |

---

## 7. Non-Functional Requirements & Edge Cases

1. **Zero-Income / Variable-Income Edge Case:** If a user has not yet set a monthly salary, Daily Expense tracking and Pie/Bar charts MUST still function cleanly without division-by-zero crashes (percentages display relative to total spend rather than income, with a subtle CTA to configure a salary plan).
2. **Leap Year & Short-Month Payday Cycles:** If a custom payday is set to Day `31`, months with 28/29/30 days must clamp safely to the last valid calendar day of that month.
3. **Overspending Overflow Handling:** If a user spends $> 100\%$ of a bucket, progress bars and Gantt pacing tracks must cap visual width cleanly at $100\%$ while switching to an error/alert color state and showing the exact overage percentage (e.g., `118% • Over by Rp 450.000`).
4. **Currency Formatting:** Support locale-aware formatting (default `IDR` with `Rp 1.250.000` formatting and zero decimal digits, while keeping `Money` extensible for `USD`, `SGD`, etc.).
5. **Privacy & Local-First Security:** Support optional "Hide Balances" toggle (masked as `Rp •••••••`) on the main Dashboard and Analytics screen for public viewing privacy.