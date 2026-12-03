# DESIGN.md — Material You / Soft Tonal Minimalism
Status: design proposal, not rendered UI or certified Google schema. JSON design DNA is normative for implementation. Adapt Material 3 to native Windows, not Android component cloning.

## Design intent
Calm, trustworthy, efficient for financial professionals. Emerald default, Lavender/Ocean optional; dark/system theme. Use CARP, clear hierarchy, one primary action per region, progressive disclosure. No gradients, glass, generic AI badges, excessive pill shapes, giant cards, decorative jargon, emoji icons, false progress, placeholder data or excessive whitespace. Use data density where work demands it.

## Tokens
Segoe UI (system), fallback sans; tabular figures where supported. Display 28/36 semibold; title 22/28; section 16/24; body 14/21; table 13/20; caption 12/18. 4px base spacing: 4,8,12,16,24,32,48; app bar 56, sidebar 220 (collapsed 64), card radius 16, input 8, dialog 24. Rows 36 compact/44 comfortable, controls 36–44, touch targets 48 where touch supported. Desktop max form width 640. Use semantic tokens only, muted surfaces, one accent per task. Dark theme separate tokens, never invert blindly. Text AA 4.5:1, large text and UI boundaries 3:1, test actual rendering. Status uses icon + text, not color alone.

## Layout and navigation
12-col dashboard at ≥1440 logical px, 8 at 1100–1439, 4 below; 16–24 gaps. Sidebar grouped: Ringkasan, Dokumen, Akuntansi, Penjualan & Pembelian, Kas & Bank, Persediaan, Aset, Penggajian, Perpajakan, Audit, Laporan, Pengaturan; optional Asisten only when installed. Compact nav for small windows; minimum target 1024x640, test 125/150/200% DPI. Dashboard row KPI 3 cols each; trend 8 and action queue 4; cash/aging/tax due cards 4 each. Only selected period and real data; clear filter chip and source drilldown. Tables use full width, sticky headers, right-aligned amounts, sortable columns, virtualized rows, explicit horizontal scroll where needed. No Bento for ledger grids. Persistent entity switcher and period selector, context never ambiguous.

## Screen contracts
| Screen | Content and interaction | Primary action |
|---|---|---|
| Onboarding | entity, profile eligibility, COA, opening, backup location | Buat pembukuan |
| Ringkasan | period, posted KPIs, charts, pending task queue; empty no fabricated stats | Tambah transaksi |
| Dokumen | queue, filter, left PDF/image preview, right fields/bboxes, confidence and duplicate flag | Verifikasi dokumen |
| Jurnal | list, date/source, debit-credit editor, imbalance inline, approval | Simpan draf / Posting per role |
| Bank | statement and ledger matching panes, difference summary | Rekonsiliasi |
| Pajak | obligation/profile, calculation trace, legal references, version and draft status | Hitung / Ekspor draf |
| Audit | engagement, scope, risk, workpaper, evidence preview, review status | Buat kertas kerja |
| Laporan | report selector, filters, comparative columns, drilldown, print preview | Ekspor |
| Pengaturan | theme, accessibility, local users, backup, rule packs | Simpan |
| Asisten | local model status, source links, tool output, draft-only | Kirim |

## States and accessibility
Loading reflects actual job stage, determinate progress where measurable; skeleton only while real data loads. Empty states explain next action; errors actionable and retain form values; disabled reason available; confirmation for irreversible posting/close, show entity/period/amount. Hover 100–150ms; focus 150ms; panel 180–220ms; reduced motion disables nonessential animations. Keyboard tab order, visible focus, Enter only intended action, Esc safe cancel, accessible names via Windows UIA verified with Narrator. Use Ctrl+F search, Ctrl+N new draft, Ctrl+S save draft; never bind posting to accidental shortcut. Locale id-ID, Rp amounts with full amount available on abbreviated KPI, no truncated negative values. Charts include legend, labeled axes, accessible table alternative.

## Design review / DNA workflow
Read supplied visual breakdown, extract tokens (not copied proprietary assets), map to Iced component inventory, record source and deviations. Run Impeccable and UI/UX Pro Max guidance for hierarchy, copy, accessibility, layout; manually adapt web/mobile outputs to native. REA only authorized references. JSON prompt = design-dna.json; generate reusable theme and components from tokens, not per-screen colors. Google DESIGN.md linter is optional after mapping to official schema; do not claim schema conformance. Capture actual light/dark screenshots for dashboard, OCR, journal, tax, audit, reports at 1024/1440/1920 widths and DPI variations; review against source, contrast, tab order, clipped text, loading/error/empty states. No visual acceptance from generated mockup alone.
