# Skill Usage Log — `android-professional-redesign-rust-hardening`

| Skill / Framework | Application in Change | Concrete Output Applied |
|---|---|---|
| `android-jetpack-compose-expert` | UDF (`ViewModel -> StateFlow -> Stateless Screen`), slot-based composables, `KeyboardOptions` & `VisualTransformation` | `CurrencyAmountField`, ViewModel callback submit result handling, stateless screen split |
| `android-compose-anti-slop` | `48.dp` min targets, Material 3 semantic roles (`MaterialTheme.colorScheme`), `font_scale 2.0x` audit, zero clickable `Box`/`Row` misuse | Verified WCAG contrast ratios, accessible segmented/flow rows, compact non-cliché cards |
| `edge-to-edge` | `enableEdgeToEdge()`, `WindowInsets`, `navigationBarsPadding().imePadding()` inside dialogs and bottom sheets | Sticky QuickEntry footer clear of 3-button nav & soft keyboard |
| `adaptive` | `NavigationSuiteScaffold` (`androidx.compose.material3:material3-adaptive-navigation-suite`) for Phone BottomBar / Tablet Rail | `MainActivity.kt` adaptive navigation + concise 1-word labels |
| `impeccable` | Visual critique, calm density hierarchy, typography contrast, removing decorative AI badges (`SQLite Terenkripsi Lokal`), audit gates | Clean Onboarding & Dashboard density without duplicate CTAs |
| `ui-ux-pro-max` | Fintech trust color pairing + tabular numeric formatting (`tnum`) + Indonesian locale currency UX | Forest emerald/sage Light & Dark palette + `RupiahVisualTransformation` |
| `emil-design-eng` | Functional transitions (`120/150/200 ms`), unsaved-changes confirmation safety, immediate button feedback | `MotionTokens`, QuickEntry discard confirm dialog, client idempotency key |
| `bmad-openspec-sdd` | Spec-Kit / OpenSpec change isolation (`specs/mobile/changes/...`), BDD acceptance criteria, matrix verification | `UI_UX_AUDIT.md` .. `VALIDATION_REPORT.md` + traceability checklist |
| `andrej-karpathy` + `ponytail` | Minimal surgical diffs, avoid unnecessary abstractions, keep desktop Windows `.fplus` format untouched | In-place `storage/` module split + preservation of `MobileStore` public API |
| `test-driven-development` + `systematic-debugging` | Red-Green-Keep tests for Rust encryption wrapper, DesignSystem formatters, ViewModel concurrency, Compose UI flows | `core_invariants.rs`, `:core:designsystem` tests, `:app` Compose UI E2E |
