param([string]$ToolDir = 'output/tools')
$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Path $ToolDir -Force | Out-Null

function Get-CheckedTool($Name, $Url, $Sha256) {
    $archive = Join-Path $ToolDir "$Name.zip"
    if (!(Test-Path -LiteralPath $archive)) {
        Invoke-WebRequest -Uri $Url -OutFile $archive
    }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $Sha256) {
        throw "Checksum $Name tidak cocok"
    }
    $folder = Join-Path $ToolDir $Name
    Expand-Archive -LiteralPath $archive -DestinationPath $folder -Force
    (Get-ChildItem -LiteralPath $folder -Recurse -Filter "$Name.exe" | Select-Object -First 1).FullName
}

$audit = Get-CheckedTool cargo-audit `
    'https://github.com/rustsec/rustsec/releases/download/cargo-audit/v0.23.0/cargo-audit-x86_64-pc-windows-msvc-v0.23.0.zip' `
    'AAFEB61206730029601A72E669A12231F8674427E6248D02F6CB382CB36D56B4'
& $audit audit
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$gitleaks = Get-CheckedTool gitleaks `
    'https://github.com/gitleaks/gitleaks/releases/download/v8.30.1/gitleaks_8.30.1_windows_x64.zip' `
    'D29144DEFF3A68AA93CED33DDDF84B7FDC26070ADD4AA0F4513094C8332AFC4E'
& $gitleaks git --redact --no-banner --log-opts='-1' .
exit $LASTEXITCODE
