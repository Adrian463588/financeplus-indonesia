# REA & NDK ELF Binary Verification (`libfinance_ffi.so`)

Verified on `2026-12-03` against release JNI libraries built via `scripts/build-android-rust.ps1` (`cargo-ndk` + NDK `27.0.12077973` + `-C link-arg=-Wl,-z,max-page-size=16384`).

## Artifact Inventory & REA Hardening / Export Audit

| ABI | Size (bytes) | SHA-256 | NX (`PT_GNU_STACK`) | RELRO (`BIND_NOW`) | RPATH / RUNPATH | Dynamic Exports (REA) |
|---|---:|---|---|---|---|---|
| `arm64-v8a` | `5,014,816` | `0d02598f9385319d8b58da49f0d30a9784d43a41e99638d101024db59760c383` | `enabled` | `enabled` | `disabled` | `194` exports (`0` issues) |
| `x86_64` | `5,075,480` | `610decfa70e6dbe4f6032bed26303071373dbabd769189b2c4886494453f33d6` | `enabled` | `enabled` | `disabled` | `194` exports (`0` issues) |

Note: `rea::inspect_binary_layout` reports `unsupported_provider` on Windows (`pwntools-elf` requires Linux x64), so ELF `PT_LOAD` alignment was verified directly using Android NDK `llvm-readelf.exe -l`.

## 16 KB Page-Size Alignment (`llvm-readelf -l`)

- `arm64-v8a`: all 4 `LOAD` segments report `Align = 0x4000` (16,384 bytes).
- `x86_64`: all 4 `LOAD` segments report `Align = 0x4000` (16,384 bytes).
