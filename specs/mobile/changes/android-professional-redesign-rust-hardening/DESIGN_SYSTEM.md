# Design System Specification — FinancePlus Mobile

**Direction:** Professional Minimalist Fintech Design (`DESIGN.md` + `design-dna.json` compliant; calm, trustworthy, zero AI-slop templates).

---

## 1. Color Tokens & Verified WCAG 2.2 AA Contrast

### Light Palette (Default Fintech Forest)
| Role | Hex | Paired On-Color | Contrast Ratio | Target Requirement |
|---|---|---|---|---|
| `primary` | `#215C46` | `onPrimary` `#FFFFFF` | **7.82:1** | `>= 4.5:1` |
| `primaryContainer` | `#DCF2E7` | `onPrimaryContainer` `#0F3828` | **11.07:1** | `>= 4.5:1` |
| `background` | `#F7F8F5` | `onBackground` `#18231E` | **15.18:1** | `>= 4.5:1` |
| `surface` | `#FFFFFF` | `onSurfaceVariant` `#495A52` | **7.32:1** | `>= 4.5:1` |
| `outline` | `#6E7E76` | `#FFFFFF` | **4.28:1** | `>= 3.0:1` UI boundary |
| `income` | `#18794E` | `#FFFFFF` | **5.41:1** | `>= 4.5:1` |
| `expense` | `#B42318` | `#FFFFFF` | **6.57:1** | `>= 4.5:1` |
| `warning` | `#956000` | `#FFFFFF` | **5.32:1** | `>= 4.5:1` |

### Dark Palette
| Role | Hex | Paired On-Color | Contrast Ratio | Target Requirement |
|---|---|---|---|---|
| `primary` | `#A2D8B8` | `onPrimary` `#0E3524` | **8.40:1** | `>= 4.5:1` |
| `primaryContainer` | `#1E4635` | `onPrimaryContainer` `#DDF6E7` | **9.29:1** | `>= 4.5:1` |
| `background` | `#101713` | `onBackground` `#E7EFE9` | **15.53:1** | `>= 4.5:1` |
| `surface` | `#19221D` | `onSurfaceVariant` `#B7C6BC` | **9.18:1** | `>= 4.5:1` |
| `income` | `#9AD7B4` | `#101713` | **9.90:1** | `>= 4.5:1` |
| `expense` | `#FDA29B` | `#101713` | **8.40:1** | `>= 4.5:1` |
| `warning` | `#FEC84B` | `#101713` | **10.54:1** | `>= 4.5:1` |

*Optional Secondary Themes (`LavenderLight`, `OceanLight`) preserved cleanly in `Theme.kt`.*

---

## 2. Typography, Numbers & Accessibility Scaling
- **Respect `LocalDensity.fontScale` strictly** (`0.85x` to `2.0x`): zero fixed `dp` text height or density overrides.
- **Role Scale (`FinanceTypography`):**
  - Hero / Balance: `28sp` / `34sp` line-height, `SemiBold`, `fontFeatureSettings = "tnum"`
  - Page / Sheet Title (`titleLarge`): `22sp` / `30sp`, `SemiBold`
  - Section Title (`titleMedium`): `18sp` / `24sp`, `Medium`
  - Card / Row Title (`bodyLarge`): `16sp` / `22sp`, `Normal`
  - Body / Input (`bodyMedium`): `14sp` / `20sp`, `Normal`, tabular figures for monetary cells
  - Label / Helper (`labelMedium`): `12sp` / `16sp`, `Medium`
  - Navigation / Caption (`labelSmall`): `11sp` / `16sp`, `Medium`

---

## 3. Spacing, Shapes, Motion & Touch Targets
- **4dp Grid (`SpacingTokens`):** `xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xl = 24.dp`, `xxl = 32.dp`, `xxxl = 48.dp`.
- **Radii (`FinanceShapes`):** Input `8.dp`, Card/Container `16.dp`, Sheet/Dialog `24.dp`, Pill `50%`.
- **Touch Targets:** Minimum `48.dp × 48.dp` on all clickable chips, nav items, icon buttons, and segmented controls (`>= 44.dp` WCAG / `>= 48.dp` Material 3).
- **Motion (`MotionTokens`):** State transition `120 ms`, surface transition `150 ms`, container/sheet motion `200 ms`; honor `Settings.Global.ANIMATOR_DURATION_SCALE` gracefully.

---

## 4. Core Design System Components (`:core:designsystem`)
1. `AppTopBar` — Clean 1-line title + localized period subtitle (`Desember 2026`) + accessible `48.dp` action icons.
2. `FinancialBalanceCard` — Hero cash balance with visibility toggle (`eye`), masked display (`Rp ••••••`), and net-worth sub-line (`tnum`).
3. `FinancialSummaryCard` — Paired compact Pemasukan/Pengeluaran cards (`twoCol = maxWidth >= 300.dp && fontScale < 1.6f`).
4. `TransactionListItem` — Single concise financial event row (icon badge, title, formatted date + category/wallet, right-aligned signed IDR amount).
5. `CurrencyAmountField` + `RupiahVisualTransformation` — Live Indonesian grouping (`1500000` -> `1.500.000` with `Rp ` prefix), cursor preservation, integer `Long` parsing.
6. `PeriodSelector` — Segmented / wrapping selector (`Minggu ini`, `Bulan ini`, `Tahun ini`) without horizontal truncation.
7. `AppEmptyState`, `AppErrorState`, `AppLoadingState`, `PrimaryActionButton`.
8. `Formatters.kt` — `formatRupiah`, `parseRupiahDigits`, `formatIndonesianPeriod("2026-12" -> "Desember 2026")`, `formatIndonesianDate("2026-12-03" -> "3 Des 2026")`.
