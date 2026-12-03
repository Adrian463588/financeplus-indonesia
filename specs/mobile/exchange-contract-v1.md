# Mobile–Desktop Exchange Contract v1 (`.fplus`)

- **Schema Version:** `1`
- **Container Format:** AEAD-encrypted outer envelope (`FPLUS1` magic + 16-byte Argon2id salt + 12-byte ChaCha20-Poly1305 nonce + ciphertext) wrapping a bounded ZIP archive.
- **Inner ZIP Entries:**
  - `manifest.json` (canonical metadata, `package_id`, `kind`, `workspace_id`, `entity_id`, `device_id`, `created_at_utc`, `source_core_version`, `file_hashes`, `signer_pubkey_hex`, `signature_hex` Ed25519 over canonical manifest payload + hashes).
  - `events.jsonl` (newline-delimited JSON events; monetary values encoded as integer strings `"125000"` to avoid IEEE-754 precision loss).
  - `evidence/<sha256>` (raw/decrypted attachment bytes verified against SHA-256 in manifest).
  - Optional `snapshot.json` (`ReportingSnapshot`).
  - Optional `ack.json` (`Vec<AckItem>`).
  - Optional `reference.json` (`CompanyReference`: entity, branches, COA, closed_through date).

## Security & Bounds Limits
- Max compressed envelope/ZIP: `100 MB`
- Max expanded archive size: `250 MB`
- Max archive entries: `1000`
- Max single evidence blob: `20 MB`
- Path validation: reject `..`, leading `/`, `\`, null bytes, duplicate entry names, symlinks.
- Signature & Hash validation: verify Ed25519 signature using trusted device public key fingerprint (or explicit trust-on-first-pairing); verify SHA-256 of every entry before staging/committing.

## Idempotency & Conflict Matrix
| Condition | Outcome | Ledger Effect |
|---|---|---|
| Same `event_id` + `revision` + `payload_hash` | `DuplicateNoOp` (returns stored receipt) | Zero writes |
| Same `event_id` + `revision` + different `payload_hash` | `Conflict` (quarantined) | Zero writes |
| Higher `revision` on unposted draft | `Staged` (updates staged draft if `base_revision` matches) | Zero ledger post |
| Higher `revision` attempting direct edit of `posted` entry | `Rejected` (`POSTED_IMMUTABLE_REQUIRES_REVERSAL`) | Zero writes |
| Wrong `workspace_id` / `entity_id` | `Rejected` (`WORKSPACE_MISMATCH`) | Zero writes |
| Date `<= closed_through` | `Rejected` (`PERIOD_LOCKED`) | Zero writes |
| Unknown account code | `Rejected` (`UNKNOWN_ACCOUNT`) | Zero writes |
| Unsupported `schema_version` | `Rejected` (`UNSUPPORTED_SCHEMA`) | Zero writes |
