# Threat Model (STRIDE & OWASP MASVS) — FinancePlus Mobile

| Threat | Category | Affected Asset | Mitigation Implemented | Verification |
|---|---|---|---|---|
| Plaintext local DB / receipt theft on lost device | Information Disclosure | SQLite DB, receipt images | Workspace-isolated DBs, ChaCha20-Poly1305 encrypted evidence blobs, Android Keystore key wrapping, `allowBackup=false`, Biometric/Device Credential gate, passphrase-encrypted `.fplusbak` | `cargo test` encryption/wrong-key tests; Manifest inspection |
| Malicious `.fplus` / ZIP bomb / path traversal | Tampering / DoS | Import parser | Pre-extraction entry count (<=1000), expanded size (<=250MB), per-file limit (<=20MB), `enclosed_name()` check, reject symlinks/duplicates before writing | `cargo test` malformed ZIP & traversal suite (T09) |
| Spoofed or tampered `.fplus` package / ACK | Spoofing / Tampering | Desktop–Mobile exchange | Ed25519 signature over manifest + SHA-256 hashes + AEAD authenticated tag; reject untrusted/tampered packages | `cargo test` tampered signature/hash tests |
| Duplicate import / replay under new `package_id` | Integrity | Ledger balances | `import_receipt` table keyed by `(workspace_id, event_id, revision)` + `payload_hash`; idempotent `request_key` on `journal` | `cargo test` replay test (T08) |
| Cross-workspace data leak | Elevation / Disclosure | Personal vs Business | Separate DBs & `workspace_id` FK scoping; explicit `kind` & `workspace_id` check on exchange import | `cargo test` workspace isolation tests (T01, T08) |
| CSV spreadsheet formula injection | Tampering | Exported `.csv` | Neutralize leading `=`, `+`, `-`, `@`, `\t`, `\r` with `'` in human CSV exports | `cargo test` CSV formula injection test (T10) |
| Silent OCR misread posting wrong Rp amount | Integrity | Journal balances | Rust OCR parser marks `Unknown`/`Low` confidence; UI requires explicit human review & confirm before commit | Rust parser tests + Compose review flow (T04) |
| Panic across Rust/Kotlin FFI | DoS / Crash | `libfinance_ffi.so` | `unsafe_code = "forbid"` in Rust crates; typed `Result<_, FinanceError>` across all UniFFI methods | `cargo clippy`, unit tests |
