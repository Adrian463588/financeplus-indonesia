$ErrorActionPreference = "Stop"
$env:PATH = "$env:USERPROFILE\.cargo\bin;$env:PATH"
if (-not $env:ANDROID_NDK_HOME) {
    $env:ANDROID_NDK_HOME = "$env:LOCALAPPDATA\Android\Sdk\ndk\27.0.12077973"
}

$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    cargo build -p finance-ffi
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    cargo run -p finance-ffi --bin uniffi-bindgen -- generate `
        --library target/debug/finance_ffi.dll `
        --language kotlin `
        --out-dir android/core/bridge/src/main/java
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"
    $env:CARGO_TARGET_X86_64_LINUX_ANDROID_RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"
    cargo ndk -t arm64-v8a -t x86_64 -o android/app/src/main/jniLibs build --release -p finance-ffi
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
