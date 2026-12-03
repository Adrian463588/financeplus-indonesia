param(
    [Parameter(Mandatory)][string]$MakeNsis,
    [string]$Version = '0.2.0',
    [string]$ModelDir = 'output/models'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw 'Versi harus berbentuk SemVer' }
$manifestVersion = (Select-String -Path Cargo.toml -Pattern '^version = "(\d+\.\d+\.\d+)"' | Select-Object -First 1).Matches[0].Groups[1].Value
if ($Version -ne $manifestVersion) { throw 'Versi paket harus sama dengan Cargo.toml' }
$release = Join-Path $root "output/v$Version"
$bundle = Join-Path $release 'portable'
$models = Join-Path $bundle 'models'
New-Item -ItemType Directory -Force -Path $bundle, $models | Out-Null

$hashes = @{
    'text-detection.onnx'   = 'A917B23DBD9524B465DF7E922641B3FF2981623DF4DED5A0234004EF2FEE7CFE'
    'text-recognition.onnx' = '86C145C2EDB96C8CAED5B1EBB8F44D706408922211451C309C625157DD6061C5'
}
foreach ($name in $hashes.Keys) {
    $model = Join-Path $ModelDir $name
    if ((Get-FileHash -LiteralPath $model).Hash -ne $hashes[$name]) { throw "Checksum model $name tidak cocok" }
    Copy-Item -LiteralPath $model -Destination $models -Force
}
Copy-Item -LiteralPath (Join-Path $ModelDir 'LICENSE.md') -Destination $models -Force
Copy-Item -LiteralPath 'target/release/financeplus.exe', 'PANDUAN.md' -Destination $bundle -Force
Copy-Item -LiteralPath templates -Destination $bundle -Recurse -Force

$notices = Join-Path $bundle 'THIRD-PARTY-NOTICES.txt'
@'
FinancePlus Indonesia | Third-party notices

Ocrs models (https://github.com/robertknight/ocrs-models), trained on the
HierText dataset by Google Research. Licensed under CC BY-SA 4.0.
The models are redistributed unmodified. See models/LICENSE.md.

Windows PDF rendering uses Windows.Data.Pdf. SQLite is bundled.
'@ | Set-Content -Encoding utf8 $notices

$target = 'x86_64-pc-windows-msvc'
$packages = cargo metadata --format-version 1 --locked --filter-platform $target | ConvertFrom-Json
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$linked = cargo tree --locked --target $target --edges normal,build --prefix none --format '{p}'
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
foreach ($crate in $packages.packages | Where-Object source) {
    $tag = "$($crate.name) v$($crate.version)"
    if ($linked -notcontains $tag -and $linked -notcontains "$tag (*)") { continue }
    Add-Content -Encoding utf8 $notices "`n--- $tag | $($crate.license) ---"
    $licenses = Get-ChildItem -File -LiteralPath (Split-Path -Parent $crate.manifest_path) |
        Where-Object Name -Match '^(licen[sc]e|copying|notice|unlicense|copyright)([._-]|$)'
    foreach ($license in $licenses) {
        Add-Content -Encoding utf8 $notices (Get-Content -Raw -LiteralPath $license.FullName)
    }
}

$nsis = Resolve-Path -LiteralPath $MakeNsis
$installer = Join-Path $release "FinancePlus-Indonesia-$Version-Setup-x64.exe"
$zip = Join-Path $release "FinancePlus-Indonesia-$Version-Windows-x64.zip"
& $nsis "-DBUNDLE=$bundle" "-DOUTPUT=$installer" "-DVERSION=$Version" scripts/installer.nsi
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Compress-Archive -Path (Join-Path $bundle '*') -DestinationPath $zip -Force
Get-FileHash -Algorithm SHA256 -LiteralPath $zip, $installer |
    ForEach-Object { "$($_.Hash.ToLowerInvariant())  $([IO.Path]::GetFileName($_.Path))" } |
    Set-Content -Encoding ascii (Join-Path $release 'SHA256SUMS.txt')
Get-Item -LiteralPath $zip, $installer
