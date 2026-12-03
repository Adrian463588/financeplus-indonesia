# Indonesia regulatory baseline — 3 December 2026
Status: source discovery only; no legal or accounting certification. Obtain applicable full authoritative text, article/paragraph, effective/transition dates, amendments, eligibility and reviewer signoff before enabling every rule. P0 limited to validated cases; unsupported scenarios explicit.

| Source | Scope | Status / action |
|---|---|---|
| [IAI SAK EP](https://web.iaiglobal.or.id/SAK-IAI/Tentang%20SAK%20Entitas%20Privat%20%28EP%29) | EP effective 1 Jan 2025 | verified overview; licensed full text required |
| [IAI SAK updates](https://web.iaiglobal.or.id/Berita-IAI/detail/telah_terbit_dsak_terkini_edisi_desember_2025) | PSAK 118/119 effective 1 Jan 2027 | separate future profile; not current EMKM rules |
| [IAI](https://web.iaiglobal.or.id/) | SAK EMKM, SAK Indonesia | obtain applicable text, profile eligibility and reporting checklist |
| [JDIH Kemenkeu](https://jdih.kemenkeu.go.id/) | UU HPP 7/2021, KUP/PPh/PPN as amended, PP 50/2022, PP 55/2022 | baseline candidates, verify consolidated texts |
| [PP 20/2026](https://jdih.kemenkeu.go.id/dok/pp-20-tahun-2026/overview) | changes PP 55/2022, 22 Apr 2026 | verified metadata; eligibility and transition tests mandatory |
| [DJP PPN explanation](https://www.pajak.go.id/id/node/113453) | PMK 131/2024, 12% nominal and 11/12 DPP for relevant transactions | verify special DPP, exemptions, luxury, PMK 11/2025 and amendments |
| [JDIH](https://jdih.kemenkeu.go.id/) | PP 58/2023, PMK 168/2023 PPh21; PMK 81/2024 and amendments; UU 10/2020 meterai | candidates; search superseding 2026 rules and current payroll/BPJS/THR |
| [PER-12/PJ/2026](https://jdih.kemenkeu.go.id/dok/per-12pj2026) | amends PER-11/PJ/2025 | metadata 28 Sep 2026; operational commencement/transition verify article before encoding |
| [DJP Coretax XML](https://www.pajak.go.id/id/coretaxpedia/templat-impor-data-ke-coretax-djp) | official import format | verify each current template, supported document, field constraints and external acceptance |
| [IAPI SA](https://iapi.or.id/cpt-special-content/standar-audit-sa/) | SA 230, 240, 315, 320, 330, 450, 500, 520, 530, 570, 700 etc. | map applicable revisions to workpapers; no opinion automation |
| [BPK regulations](https://peraturan.bpk.go.id/) | UU 27/2022 PDP, UU 5/2011 Akuntan Publik | verify retention, data subject rights, authority and obligations |

## Rule pack lifecycle
Discover → compare amendments → record applicability → encode typed parameters/formula in Rust (no untrusted script execution) → reviewer approves golden cases → sign manifest → import offline → verify signature/checksum/schema → activate for effective period → preserve old versions. Invalid/expired/unreviewed pack blocks affected calculations, not access to historical reports. Effective period and retrieval date distinct; warn last verified date. Offline cannot promise always latest. Retention according to reviewed legal schedule, legal hold, encrypted archival; never auto-delete accounting evidence.

Example manifest fields: rule_id, jurisdiction, legal_ref, article, source_url, retrieved_on, effective_from/to, applicability, exclusions, transitional_policy, calculation_kind, parameters, rounding, tests, reviewer, review_status, content_sha256, signature, key_id. Reject overlaps and missing coverage. Developer cannot self-approve regulatory rule as professional reviewer.

## Coretax boundary
Generate draft only for supported templates; use quick-xml escaping, validate schema if officially supplied, otherwise validate template-derived contract and label limitation. No credentials or scraping behind login. User imports in official Coretax online outside core app, confirms actual response and attaches receipt. Corrections preserve original export and version. A generated XML is not proof of filing or payment.
