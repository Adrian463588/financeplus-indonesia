# Mobile verification

Device coverage uses a Samsung Galaxy S20 Ultra with Android 13 and the isolated debug application ID id.financeplus.mobile.qa. The QA workspaces use local records created through the app and the existing Rust bridge. The store application ID is retained for normal builds.

## Automated checks

- App and design-system unit tests cover journal direction, currency formatting, Indonesian savings rates, and existing defaults. The direction regression includes reversal, transfer, mixed posting, and an unknown account.
- The Compose journey covers personal and company setup, amount validation, a posted expense, wallet groups, annual report selection, the secure import prompt, documents, and a POS cash count.
- The layout test renders a 320dp-wide dark report at 200% font scale and reaches the annual filter, savings rate, and expense row.
- Android lint reports zero errors and 60 warnings.
- Rust formatting, workspace Clippy with warnings denied, and the locked workspace test run passed. The Rust test run reported 11 passed and 1 ignored. Cargo audit and cargo deny were unavailable in the host toolchain.

## Handset checks

- Compared [light reports](../../../../docs/screenshots/mobile-refinement/report-light.png) and [scrolled reports](../../../../docs/screenshots/mobile-refinement/report-bottom-light.png) with the supplied baseline. Category amounts align on the right, and export actions scroll clear of navigation.
- Inspected [transactions](../../../../docs/screenshots/mobile-refinement/transactions-light.png), [wallets](../../../../docs/screenshots/mobile-refinement/wallets-light.png), and the [budget](../../../../docs/screenshots/mobile-refinement/budget-light.png) in the light palette. A local Rp 50.000 expense against a Rp 100.000 limit showed 50%. The update snackbar appeared above navigation.
- Inspected [onboarding](../../../../docs/screenshots/mobile-refinement/onboarding-dark.png), [business home](../../../../docs/screenshots/mobile-refinement/business-home-dark.png), [documents](../../../../docs/screenshots/mobile-refinement/documents-dark.png), and [sync](../../../../docs/screenshots/mobile-refinement/sync-dark.png) in dark mode. The business banner opened the Android document picker after the passphrase prompt. The picker was cancelled before selecting a file.
- Calculated contrast for the mobile palette. Light muted text on the canvas is 5.26:1, income on white is 5.87:1, and expense on white is 5.07:1. On the dark panel, income is 10.21:1 and expense is 8.66:1.

Tablet, foldable, and TalkBack runs remain unverified. This evidence covers the Android refinement and Rust regression checks. The production distribution and Windows desktop GUI were outside this visual review.
