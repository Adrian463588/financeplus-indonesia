# ADR-001: Shared Rust Core + Native Kotlin/Compose Android Companion

- **Status:** Accepted | **Date:** 2026-12-03 | **Baseline Desktop Commit:** `4de3ed3`
- **Drivers:** Single source of truth for double-entry accounting & IDR exact money math; offline-first personal finance; controlled business field capture with desktop posting authority; 16 KB Android page-size compatibility; zero cloud dependency.

## Decision
1. **Workspace Monorepo:** Convert root `Cargo.toml` into a Cargo workspace with `[workspace] members = [".", "crates/finance-core", "crates/finance-ffi"]`, preserving root `financeplus` desktop crate (`v0.1.0`) and `migrations/001.sql` intact.
2. **Rust Core (`crates/finance-core`, `unsafe_code = "forbid"`):** Owns all money math (`i64` minor units, checked arithmetic, zero floats), double-entry invariants, workspace isolation, SQLite (`rusqlite` bundled), encrypted evidence blobs & portable backups (`argon2` + `chacha20poly1305`), Indonesian/English OCR field parser, period reporting, RFC4180 CSV with formula-injection neutralization, and `.fplus` v1 signed/encrypted exchange protocol (`ed25519-dalek` + `chacha20poly1305` + `zip`).
3. **FFI Bridge (`crates/finance-ffi`):** Uses `uniffi = "0.28"` to generate panic-free Kotlin bindings; built for `aarch64-linux-android` (`arm64-v8a`) and `x86_64-linux-android` (`x86_64`) via `cargo-ndk` with `-Wl,-z,max-page-size=16384`.
4. **Native Android Shell (`android/`):** Kotlin + Jetpack Compose Material 3 (`:core:designsystem`, `:core:bridge`, `:core:platform`, `:app`) following MVVM/UDF (`ViewModel` + `StateFlow` + `collectAsStateWithLifecycle`). Kotlin owns CameraX, Photo Picker/SAF, bundled ML Kit Text Recognition (`com.google.mlkit:text-recognition`), Android Keystore, `BiometricPrompt`, `PdfDocument`, and UI navigation. No Room DB duplicate store; Rust SQLite is sole financial database per workspace.
5. **Desktop Compatibility Adapter (`src/mobile_exchange.rs`):** Bridges `.fplus` v1 import/staging/approval/ACK/snapshot and company reference export into the existing desktop `Ledger` without breaking `migrations/001.sql`.

## Consequences
- Positive: Zero divergence in accounting rules between Windows and Android; deterministic replay & idempotency tests run in `cargo test`; clean separation of platform IO from financial domain.
- Tradeoffs: Requires NDK + `cargo-ndk` to rebuild `.so` artifacts; Android APK ships ~5-10 MB per ABI for Rust + SQLite + bundled ML Kit Latin OCR.
