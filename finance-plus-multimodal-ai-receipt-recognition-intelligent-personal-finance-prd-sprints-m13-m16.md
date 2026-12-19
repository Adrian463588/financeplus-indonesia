# Product Requirements Document (PRD): Finance Plus — Multimodal AI Receipt Recognition & Intelligent Personal Finance Integration

* **Document ID:** `PRD-FP-AI-M13-M16`
* **Project:** Finance Plus (Mobile KMP First, Web Personal Finance Sync Extension)
* **Continuation Of:** `PRD-FP-PF-M09-M12` (`PRD_PERSONAL_FINANCE_KMP.md`)
* **Primary Platform:** Kotlin Multiplatform (KMP) + Compose Multiplatform (Android & iOS)
* **AI / ML Paradigm:** On-Device-First Multimodal Vision + Structured Extraction, with Optional Privacy-Preserving Cloud Multimodal LLM Fallback
* **Status:** Draft Ready for Continuation Sprint Execution

---

## 1. Executive Summary & Strategic Vision

### 1.1 Context

With **Sprints M09–M12** establishing the core **Salary Allocation Engine**, **Daily Expense Tracker**, **Visual Analytics (Pie/Donut, Daily Bar, Monthly Gantt Pacing)**, and **Web Sync (`EXCHANGE_PROTOCOL` v2)**, the single biggest remaining retention bottleneck in personal finance is **manual data entry fatigue**.

In daily urban Indonesian life, expenses are fragmented across digital ride-hailing apps (**Gojek**), integrated public transit (**JakLingko**, **MRT Jakarta**), food delivery platforms (**GoFood**, **ShopeeFood**), dining venues, and long thermal receipts from monthly grocery runs (**Hypermart** and major supermarkets).

### 1.2 Objective

Integrate **Multimodal Machine Learning / Multimodal LLMs** directly into the Finance Plus KMP mobile app so users can capture or share any digital e-receipt or physical thermal receipt and convert it—within seconds—into **mathematically verified, accurately bucketed (`NEEDS` vs. `WANTS`) Daily Expenses** that dynamically update their **Salary Allocation**, **Daily Safe-to-Spend**, **Burn Rate Index**, and **Emergency Fund Target**.

---

## 2. Product Goals & Success Metrics

| Goal | Key Metric (KPI) | Target |
| :--- | :--- | :--- |
| Frictionless Receipt-to-Expense | Time from Share/Capture to Confirmed Daily Expense | $< 6$ seconds (on-device fast path) |
| Total Amount Extraction Accuracy | Exact `grandTotal` match across target Indonesian receipt corpus | $\ge 97\%$ on digital receipts; $\ge 93\%$ on thermal paper |
| Auto-Categorization & Bucket Precision | Correct Category + `NEEDS`/`WANTS` assignment without edit | $\ge 88\%$ Day 1; $\ge 95\%$ after 10 user corrections |
| Zero Hallucinated Accounting | Transactions saved with broken arithmetic or floating-point drift | $0\%$ (enforced by deterministic `commonMain` validator) |
| Duplicate & Top-Up Guard | Accidental double-counting of re-scanned receipts or wallet top-ups | $< 0.5\%$ false positives / false negatives |
| Offline-First Reliability | Receipt scan, OCR, parsing, and expense save functioning offline | $100\%$ functional offline (Tier 1 on-device pipeline) |

---

## 3. Target Indonesian Receipt Taxonomy & Domain Parsing Rules

The Multimodal Extraction Engine MUST handle the exact real-world nuances of Indonesian digital and physical receipts:

| Domain / Merchant Type | Input Formats | Critical Extraction Nuances & Edge Cases | Default Category & Bucket Mapping |
| :--- | :--- | :--- | :--- |
| **Gojek Mobility** *(GoRide, GoCar, GoTransit, GoBluebird)* | App e-receipt screenshot, PDF invoice, OS Share | Distinguish service sub-type (`GoRide`/`GoCar` vs. `GoFood`/`GoSend`). Extract base fare, platform/app fee, toll/parking, tip, and voucher/GoPay Coins discount. Capture Booking/Order ID (e.g., `RB-...`, `GK-...`) for deduplication. | `Transportation` $\rightarrow$ **`NEEDS`** *(configurable rule for late-night/weekend leisure rides $\rightarrow$ `WANTS`)* |
| **JakLingko & MRT Jakarta** *(Public Transit)* | JakLingko app trip history/receipt screenshot, MRT-J QR ticket receipt, e-money tap summary | Extract origin–destination route (e.g., *Lebak Bulus – Bundaran HI*), single fare (`Rp 3.000`–`Rp 14.000`), and trip timestamp. **CRITICAL:** Differentiate **Actual Trip Fare** (expense) from **Card/Balance Top-Up** (wallet transfer, excluded from Living Cost). | `Public Transit` $\rightarrow$ **`NEEDS`** |
| **GoFood & ShopeeFood** *(Food Delivery)* | Long scrolling screenshot, PDF email receipt, OS Share | Separate **Food Subtotal**, **Delivery Fee**, **Service/Handling Fee**, **Packaging Fee**, **Driver Tip**, and **Promo/Voucher/Shopee Coins Discount**. Extract actual net cash outflow (`Total Bayar`), not pre-discount price. Capture Order ID / `No. Pesanan`. | `Food & Dining` $\rightarrow$ Configurable default (`Daily Meals` $\rightarrow$ **`NEEDS`** vs. `Dining Out / Delivery` $\rightarrow$ **`WANTS`**) |
| **Physical Dining / Cafe / Warung** | Camera capture (thermal paper, handwritten bill, EDC slip) | Handle Indonesian **PB1 10% restaurant tax**, **Service Charge 5–10%**, rounding adjustments (`Pembulatan`), faded thermal ink, crumpled paper, and multi-column prices. Reject EDC approval slips without item context only as quick-total receipts with confidence flag. | `Food & Dining` $\rightarrow$ Merchant-aware (`Warung/Canteen` $\rightarrow$ **`NEEDS`**, `Coffee Shop/Fine Dining` $\rightarrow$ **`WANTS`**) |
| **Hypermart & Monthly Groceries** *(Hypermart, Super Indo, Indomaret, Alfamart, Transmart, Lotte Mart)* | **Multi-photo / Long-receipt stitched capture** or PDF e-receipt | Extract **line-item arrays** (SKU/name, qty, unit price, line discount `DISC`/`HEMAT`, line total), **PPN/VAT**, member/HiCard discounts, and Grand Total. **CRITICAL:** Support **Mixed-Basket Splitting** so staple groceries (`Beras, Telur, Minyak, Sabun` $\rightarrow$ **`NEEDS`**) and discretionary items (`Es Krim, Snack Impor, Mainan` $\rightarrow$ **`WANTS`**) can be split into accurate bucket totals from one receipt! | Multi-bucket split (`Groceries` $\rightarrow$ **`NEEDS`** + `Treats/Household Extras` $\rightarrow$ **`WANTS`**) |

### 3.1 Indonesian Currency & Date Normalization Rules

* **Currency Parsing:** Correctly interpret `Rp 45.000`, `Rp45.000`, `IDR 45,000`, `45.000,00`, `45.000,-`, and negative discounts `(5.000)` or `-Rp5.000` into exact `Money(minorUnits: Long, currencyCode = "IDR")`.
* **Date Parsing:** Support Indonesian month names and abbreviations (`Jan`, `Feb`, `Mar`, `Apr`, `Mei`, `Jun`, `Jul`, `Agu`/`Agt`, `Sep`, `Okt`, `Nov`, `Des`) alongside `DD/MM/YYYY`, `DD-MM-YY`, and `24-hour WIB/WITA/WIT` timestamps.

---

## 4. Hybrid On-Device-First Multimodal AI Architecture (KMP)

To maximize privacy, speed, offline capability, and cross-platform maintainability across Android and iOS, Finance Plus adopts a **Three-Tier Extraction Pipeline** orchestrated in `commonMain` via platform `expect`/`actual` drivers.

```text
[Capture Entry: Camera / Multi-Shot Long Receipt / Gallery / PDF / OS Share Sheet]
                                     │
                                     ▼
        [Stage 0: Image Pre-Processing & Privacy Shield (Platform Driver)]
          • Auto document crop, deskew, contrast enhancement (thermal paper)
          • Long-receipt stitching (for Hypermart bills)
          • Perceptual hash (pHash) computation for duplicate check
          • Optional PII Redaction mask (phone, card PAN, street address)
                                     │
                                     ▼
    ┌────────────────────────────────────────────────────────────────────┐
    │ TIER 1: On-Device Pipeline (Default, 100% Offline, Zero API Cost) │
    │  • Android: ML Kit Text Recognition v2 + On-Device Multimodal SLM │
    │    (Gemini Nano / AICore or LiteRT-LM / MediaPipe Gemma-class)    │
    │  • iOS: VisionKit + Apple Vision OCR + Local CoreML / Foundation  │
    │  • Deterministic Indonesian Receipt Template Parsers (commonMain) │
    └────────────────────────────────────────────────────────────────────┘
                                     │
                    Compute Field Confidence Score (C)
                       ┌─────────────┴─────────────┐
             C >= 0.85 │                           │ C < 0.85 AND User Opted-In
             (or Offline)                          │ Cloud Assist AND Online
                       ▼                           ▼
         [Proceed to Stage 3]      ┌─────────────────────────────────────┐
                                   │ TIER 2: Hybrid Cloud Multimodal LLM │
                                   │  • Sends compressed, PII-redacted   │
                                   │    image + strict JSON Schema       │
                                   │  • Supports BYOK or Encrypted Proxy │
                                   │  • Strict timeout + fallback to T1  │
                                   └─────────────────────────────────────┘
                                                   │
                                                   ▼
    ┌────────────────────────────────────────────────────────────────────┐
    │ STAGE 3: Deterministic Financial Validator & Intelligence Engine  │
    │                       (100% KMP commonMain)                        │
    │  • Exact Long arithmetic reconciliation (Zero LLM math trust!)     │
    │  • Duplicate Receipt & Top-Up Transfer detection                   │
    │  • Personalized Merchant/Item -> Category/Bucket Learning Lookup   │
    │  • Live Salary Allocation & Burn Rate Impact Simulation            │
    └────────────────────────────────────────────────────────────────────┘
                                     │
                                     ▼
       [Human-in-the-Loop Review & 1-Tap Confirm Sheet -> Daily Expense]
```

### 4.1 Deterministic Mathematical Reconciliation (Never Trust Raw LLM Math)

AI models occasionally misread a digit or hallucinate a sum. Every extracted `ReceiptDraft` MUST pass through `ReceiptFinancialValidator` in `commonMain`:

$$
\text{ComputedTotal} = \left(\sum_{k=1}^{m} \text{Item}_k\right) + \text{Tax} + \text{ServiceFee} + \text{DeliveryFee} + \text{PlatformFee} + \text{Tip} - \text{TotalDiscount} + \text{Rounding}
$$

$$
\Delta = \left| \text{ExtractedGrandTotal} - \text{ComputedTotal} \right|
$$

* **If $\Delta = 0$:** Mark draft as `MATH_VERIFIED` (green shield badge).
* **If $0 < \Delta \le \text{Rp } 500$:** Auto-record minor rounding difference as `Rounding Adjustment` and flag softly for user glance.
* **If $\Delta > \text{Rp } 500$:** Mark draft as `NEEDS_REVIEW`, highlight the exact mismatch in amber, preserve the receipt image zoom-viewer next to the editable total/line items, and require explicit user confirmation before saving.

### 4.2 Confidence Scoring Formula

Field-level extraction confidence determines UI highlight cues and optional Tier 2 escalation:

$$
C_{\text{overall}} = 0.40\,C_{\text{total}} + 0.25\,C_{\text{merchant}} + 0.15\,C_{\text{date}} + 0.20\,C_{\text{items}}
$$

* $C_{\text{overall}} \ge 0.85$ and `MATH_VERIFIED`: **Fast-Confirm Mode** (1-tap Save enabled immediately).
* $0.60 \le C_{\text{overall}} < 0.85$: Highlight low-confidence fields in amber for quick verification.
* $C_{\text{overall}} < 0.60$: Offer one-tap *"Enhance with Cloud AI"* (if enabled) or fallback to clean manual Quick-Add pre-filled with whatever fields succeeded.

---

## 5. Deep Integration with Personal Finance, Daily Expense & Salary Allocation

### 5.1 Mixed-Basket Split for Supermarket Receipts (Hypermart Mode)

* When a receipt contains multiple line items across distinct spending buckets (e.g., Hypermart monthly shopping), the Review Sheet shows a **Bucket Split Summary Pill**:
  * Example: *Total `Rp 642.500` $\rightarrow$ `Groceries (NEEDS): Rp 515.000` (14 items) + `Snacks & Lifestyle (WANTS): Rp 127.500` (4 items)*.
* Users can tap any line item to flip it between `NEEDS` and `WANTS` (with real-time recalculation using exact `Long` arithmetic) or toggle **"Keep as Single Expense"** if they prefer simplicity.
* When saved as a split, Finance Plus writes a single parent `ReceiptRecord` linked to child `DailyExpense` entries (one per bucket/category) so **Pie Charts**, **Daily Bar Charts**, **Gantt Pacing Bars**, and **Baseline Living Cost ($\bar{E}_{\text{needs}}$)** remain $100\%$ accurate without double-counting.

### 5.2 Real-Time Salary Allocation Impact Preview (Before Saving)

Before the user taps **"Confirm & Save"**, the Review Sheet queries `SalaryAllocationEngine` and `PacingAnalyticsEngine` (`PRD-FP-PF-M09-M12`) to render a compact **Budget Impact Banner**:

* Shows exact before $\rightarrow$ after shift:
  * Target Bucket Utilization: e.g., `Needs: 46.2% → 49.8%`
  * Updated Dynamic Daily Safe-to-Spend: e.g., `Rp 118.000/day → Rp 109.500/day`
  * Burn Rate Index warning if this receipt pushes $\text{BRI} > 1.05$.

### 5.3 Active Personalization & Correction Memory (Offline Learning Loop)

* Every time a user edits an AI-predicted **Merchant Name**, **Category**, **Bucket (`NEEDS`/`WANTS`)**, or **Hypermart Item Keyword**, Finance Plus persists a local `CorrectionRule` (`merchant_pattern`, `item_keyword`, `target_category_id`, `target_bucket`, `hit_count`, `updated_at`).
* Subsequent scans apply local `CorrectionRule` matches with highest priority—requiring zero cloud retraining and working $100\%$ offline.

### 5.4 Grounded AI Personal Finance Coach (Zero-Hallucination Insights)

* **Strict Grounding Rule:** The AI Coach NEVER computes financial totals via LLM text generation. All metrics (monthly living cost, GoFood delivery fee total, transit savings opportunity, Burn Rate Index, Emergency Fund coverage months) are computed deterministically by KMP SQL queries and financial engines, then passed as a structured `MonthlyFinancialFacts` JSON payload to generate concise, human-friendly coaching cards (via on-device SLM or deterministic natural-language templates when offline/low-end device).
* **Actionable Insights Examples:**
  1. **Delivery Fee Leakage Alert:** Tracks cumulative GoFood/ShopeeFood delivery + platform fees across the cycle.
  2. **Commute Optimization Insight:** Compares monthly GoRide/GoCar spend vs. JakLingko/MRT Jakarta trips.
  3. **Emergency Fund Drift Check:** Detects when rising Hypermart/groceries baseline (`Needs`) shifts the 3-month rolling average $\bar{E}_{\text{needs}}$, prompting an Emergency Fund target recalibration ($\text{EF}_{\text{target}} = \bar{E}_{\text{needs}} \times M$).
  4. **Payday Allocation Health:** Summarizes whether actual spending respected the user's chosen split (`Pareto 80/20`, `50/30/20`, `50/20/20/10`, etc.).

---

## 6. Functional Requirements

### 6.1 Module 1: Capture & Ingestion (Sprint M13)

* **FR-AI-1.1 Multi-Entry Capture:** Support (a) In-app Camera Receipt Scanner with auto-edge detection, flash toggle, and thermal contrast boost; (b) **Long-Receipt Multi-Shot Capture** (stitch up to 4 overlapping vertical captures for long Hypermart receipts); (c) Photo Gallery & PDF e-receipt picker (batch up to 10 receipts); (d) **OS Share Sheet Integration** (Android `ACTION_SEND` / `ACTION_SEND_MULTIPLE` & iOS Share Extension) so users share screenshots directly from Gojek, ShopeeFood, JakLingko, or MRT-J into Finance Plus.
* **FR-AI-1.2 Offline Processing Queue:** Captured/shared receipts enqueue into a persistent local `ReceiptIngestionQueue` (`PENDING`, `EXTRACTING`, `READY_FOR_REVIEW`, `CONFIRMED`, `FAILED`) so users never lose a receipt if the app closes or network drops.
* **FR-AI-1.3 Local Image Storage & Compression:** Store compressed WebP/JPEG receipt thumbnails and full images securely inside app-private encrypted storage, with a configurable auto-purge/retention policy (e.g., keep full image 90 days, keep structured data forever).

### 6.2 Module 2: Multimodal Extraction & Indonesian Parsers (Sprint M14)

* **FR-AI-2.1 Strict Structured Output Contract:** Both Tier 1 (On-Device) and Tier 2 (Cloud Fallback) must emit a single canonical `ExtractedReceiptDto` (`@Serializable`) containing merchant, service type (`RIDE_HAILING`, `PUBLIC_TRANSIT`, `FOOD_DELIVERY`, `DINING`, `GROCERY`, `UTILITY`, `OTHER`), transaction type (`EXPENSE`, `WALLET_TOPUP`, `REFUND`), order/receipt ID, occurred timestamp, itemized lines, fee breakdown (`tax`, `serviceFee`, `deliveryFee`, `platformFee`, `tip`, `discount`), `grandTotal`, payment method hint, and field-level confidence scores.
* **FR-AI-2.2 Indonesian Template & Heuristic Layer:** Dedicated, unit-tested parsers in `commonMain` for Gojek (GoRide/GoCar/GoFood), ShopeeFood, JakLingko, MRT Jakarta, Hypermart, and generic Indonesian thermal receipts—augmenting raw OCR/SLM output for maximum accuracy and speed.
* **FR-AI-2.3 Duplicate & Top-Up Guard:**
  * Flag potential duplicates if `(orderId matches)` OR `(perceptualImageHash Hamming distance <= 6)` OR `(same normalized merchant + same exact amount + timestamp within ±15 minutes)`.
  * Automatically detect wallet/transit top-ups (`Top Up GoPay`, `Isi Saldo JakLingko`, `Top Up Kartu MRT`, `Isi Saldo e-Money`) and classify them as `WALLET_TRANSFER` (excluded from Daily Expense & Cost of Living) unless the user explicitly overrides.

### 6.3 Module 3: Review UX, Mixed-Basket Split & Learning Loop (Sprint M15)

* **FR-AI-3.1 Split-View Receipt Review Sheet:** Top collapsible zoomable receipt preview (with bounding-box highlight of detected total where available); bottom editable expense form with confidence badges, `MATH_VERIFIED` indicator, fee breakdown accordion, and live **Salary Allocation Impact Banner**.
* **FR-AI-3.2 Hypermart Mixed-Basket Editor:** Line-item list with quick `NEEDS` / `WANTS` toggle chips per item, bulk-assign action, and live split totals that stay locked to the exact receipt `grandTotal`.
* **FR-AI-3.3 Active Correction Memory:** Persist user edits to merchant/item categorization locally and expose a simple "Smart Rules" management screen under Settings so users can view or delete learned rules.

### 6.4 Module 4: Grounded AI Insights, Privacy & Web Sync v3 (Sprint M16)

* **FR-AI-4.1 AI Financial Coach Cards:** Display 1–3 high-signal, data-backed coaching cards on the Analytics/Recap screen (with "View Exact Numbers" drill-down so users can verify every figure).
* **FR-AI-4.2 Privacy & AI Control Center:** Explicit settings toggle for:
  * `Processing Mode`: **On-Device Only (Strict Offline)** vs. **Hybrid Smart Assist (On-Device + Cloud Fallback with PII Redaction)**.
  * Optional BYOK (Bring Your Own API Key) stored securely via Android Keystore / iOS Keychain (never in plaintext SharedPreferences or Git).
  * PII Redaction preview toggle (masks phone numbers, delivery addresses, card last-4 digits before any optional cloud call).
* **FR-AI-4.3 `EXCHANGE_PROTOCOL` v3 Extension:** Extend the Mobile $\leftrightarrow$ Web sync schema with `ReceiptMetadataDto`, `ReceiptLineItemDto`, `FeeBreakdownDto`, and `ReceiptSource` (`MANUAL`, `AI_ON_DEVICE`, `AI_CLOUD_HYBRID`, `OS_SHARE`) so Web Personal Finance displays itemized breakdowns, delivery-fee analytics, and optional synced receipt proofs without breaking `v2` clients.

---

## 7. Technical Architecture (KMP Extension of `PRD-FP-PF-M09-M12`)

```text
shared/
  src/commonMain/kotlin/com/financeplus/personalfinance/
    ai/
      contract/       # ReceiptVisionEngine (interface), MultimodalLlmClient, ExtractedReceiptDto
      parser/         # IndonesianReceiptParserRegistry (GojekParser, ShopeeFoodParser,
                      # JakLingkoMrtParser, HypermartGroceryParser, GenericThermalParser)
      validator/      # ReceiptFinancialValidator (exact Long math), DuplicateReceiptDetector,
                      # TopUpTransferClassifier
      learning/       # MerchantCorrectionEngine, ItemBucketClassifier
      insights/       # GroundedFinancialInsightsEngine, MonthlyFinancialFactsBuilder
      pipeline/       # HybridReceiptExtractionOrchestrator (Tier 1 -> Confidence Gate -> Tier 2 -> Stage 3)
      privacy/        # PiiRedactionRules, AiPrivacyConfig
    data/
      local/          # New tables: receipts, receipt_line_items, receipt_ingestion_queue,
                      # merchant_correction_rules, ai_insight_snapshots
      sync/           # ExchangeProtocolV3Serializer (backward-compatible with v2)
    presentation/
      capture/        # ReceiptScannerScreen, LongReceiptStitcherUi, QueueStatusBanner
      review/         # ReceiptReviewSheet, MixedBasketSplitEditor, BudgetImpactBanner
      insights/       # AiCoachCard, FeeLeakageInsightCard, AiPrivacySettingsScreen
  src/androidMain/    # CameraX + ML Kit DocScanner/OCR + Gemini Nano / LiteRT-LM driver + ACTION_SEND receiver + Keystore
  src/iosMain/        # VisionKit + Apple Vision OCR + CoreML/Local driver + Share Extension bridge + Keychain
  src/commonTest/     # Golden Indonesian receipt fixture tests (Gojek, GoFood, ShopeeFood,
                      # JakLingko, MRT, Warung, Hypermart mixed basket, math & duplicate invariants)
```

---

## 8. Continuation Sprint Roadmap (Sprints M13–M16)

| Sprint | Focus Area | Key Deliverables | Exit Gate / Verification |
| :--- | :--- | :--- | :--- |
| **Sprint M13** | **Capture Pipeline, OS Share Sheet & On-Device Vision Drivers** | `ReceiptVisionEngine` KMP abstraction, Android CameraX/ML Kit & iOS VisionKit/Vision drivers, Multi-Shot Long-Receipt capture, OS Share Sheet receiver (`ACTION_SEND` / iOS Share Extension), `ReceiptIngestionQueue` persistence, perceptual hashing, PII redaction layer. | E2E capture + OS share test from sample Gojek/ShopeeFood images into local queue offline; zero crash on camera permission denial or low-memory devices. |
| **Sprint M14** | **Multimodal Extraction Engine & Indonesian Receipt Parsers** | `HybridReceiptExtractionOrchestrator`, Tier 1 on-device SLM/OCR extraction, optional Tier 2 structured-JSON Multimodal LLM client, Indonesian parsers (**Gojek/GoFood, ShopeeFood, JakLingko, MRT Jakarta, Dining, Hypermart**), `ReceiptFinancialValidator`, `DuplicateReceiptDetector`, `TopUpTransferClassifier`. | $\ge 95\%$ pass rate across a curated golden test corpus of $\ge 35$ anonymized Indonesian receipt fixtures covering all 6 target receipt categories + math reconciliation + duplicate/top-up edge cases. |
| **Sprint M15** | **Review-Confirm UX, Hypermart Mixed-Basket Split & Active Learning** | Split-view `ReceiptReviewSheet`, `MixedBasketSplitEditor` (`NEEDS` vs. `WANTS` line-item split), live `BudgetImpactBanner` wired to `SalaryAllocationEngine` & `PacingAnalyticsEngine`, `MerchantCorrectionEngine` local learning loop & Smart Rules UI. | Integration tests proving split Hypermart receipt updates `Needs`/`Wants` Pie Chart, Daily Bar Chart, Gantt Pacing, and `Safe-to-Spend` accurately with zero rounding drift; verified learning rule override on repeat scan. |
| **Sprint M16** | **Grounded AI Coach, Privacy Center, `EXCHANGE_PROTOCOL` v3 & Release Hardening** | `GroundedFinancialInsightsEngine` (delivery fee leakage, commute optimization, EF baseline drift), `AiPrivacySettingsScreen` (On-Device Only vs. Hybrid, secure Keystore/Keychain BYOK), `EXCHANGE_PROTOCOL` v3 backward-compatible sync serialization, on-device latency/memory benchmarks, full regression & release prep. | Zero hallucinated figures in insight unit tests; v2 $\leftrightarrow$ v3 round-trip sync compatibility tests passing; full regression against `TEST_PLAN.md` and `PRD-FP-PF-M09-M12`. |

---

## 9. Security, Privacy & Non-Functional Requirements

1. **Strict On-Device Default:** Cloud Multimodal LLM fallback MUST be **OFF by default** (opt-in with clear privacy explanation). All core receipt scanning, OCR, Indonesian parsing, and daily expense logging MUST work $100\%$ offline.
2. **Zero Secret Leakage:** Any optional user API key (BYOK) or cloud token MUST be stored exclusively in hardware-backed Android Keystore (`EncryptedSharedPreferences` / Tink) or iOS Keychain—never logged, never synced via `EXCHANGE_PROTOCOL`, and never committed to source control.
3. **PII Redaction Before Egress:** Before any image or OCR text leaves the device (when Hybrid Cloud mode is enabled), redact detected Indonesian mobile numbers (`+628...` / `08...`), payment card digits, e-wallet phone IDs, and home delivery addresses.
4. **Thermal & Memory Efficiency:** Downscale captured images cleanly (max long edge `1600px` per segment) before ML inference to prevent OOM crashes on mid-range Android devices (4GB RAM) while keeping small thermal text crisp.
5. **Graceful Degradation:** If a device lacks NPU/AICore support for an on-device multimodal LLM, automatically fall back to **On-Device OCR + Deterministic Indonesian Template Parsers** seamlessly with zero broken UI or dead buttons.