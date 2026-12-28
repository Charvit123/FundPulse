# Starts the database and the backend with real funds from BharatStock, on your own computer only.
#
#   .\start-with-bharatstock.ps1              asks for the key the first time, and then remembers it
#   .\start-with-bharatstock.ps1 -NewKey      asks again, for example after you have replaced the key
#   .\start-with-bharatstock.ps1 -ForgetKey   deletes the saved key and starts nothing
#
# The key is never shown. Windows encrypts it for your account on this computer (DPAPI) and it is saved outside the
# project. Other accounts and computers cannot read the file, but programs that run under your account can.
param([switch] $NewKey, [switch] $ForgetKey)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$file = Join-Path $HOME '.fundpulse\bharatstock-key.txt'

if ($ForgetKey) {
    if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
    Write-Host 'No BharatStock key is saved on this computer now.'
    exit 0
}

function Get-PlainText([securestring] $Value) { [Net.NetworkCredential]::new('', $Value).Password.Trim() }

if (Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue) {
    Write-Host 'Something already uses port 8080. Stop the running backend with Ctrl+C in its window first.' -ForegroundColor Yellow
    exit 1
}
docker compose -f ..\compose.yaml up -d --wait
if ($LASTEXITCODE -ne 0) {
    Write-Host 'The database did not start. Open Docker Desktop, wait until it runs, and try again.' -ForegroundColor Yellow
    exit 1
}

$key = $null
if (-not $NewKey -and (Test-Path -LiteralPath $file)) {
    try {
        $key = Get-PlainText (Get-Content -LiteralPath $file -Raw | ForEach-Object Trim | ConvertTo-SecureString)
        Write-Host 'Using the saved BharatStock key.'
    } catch {
        Write-Host 'The saved key cannot be read. Please enter it again.' -ForegroundColor Yellow
    }
}
if (-not $key) {
    Write-Host ''
    Write-Host 'Paste or type your BharatStock key and press Enter. It is not shown.' -ForegroundColor Cyan
    while ($true) {
        $secret = Read-Host 'BharatStock key' -AsSecureString
        $key = Get-PlainText $secret
        # Java would repeat a value with other characters in its error message.
        if ($key -cmatch '^[\x21-\x7E]{8,}$') { break }
        Write-Host 'That does not look like a key. Please try again.' -ForegroundColor Yellow
    }
    New-Item -ItemType Directory -Force (Split-Path $file) | Out-Null
    ConvertFrom-SecureString $secret | Set-Content -LiteralPath $file -Encoding ascii
    Write-Host 'Saved, encrypted by Windows. You will not be asked again.' -ForegroundColor Green
}
try {
    $env:FUNDPULSE_FUND_DATA_PROVIDER = 'BHARATSTOCK'
    $env:FUNDPULSE_BHARATSTOCK_API_KEY = $key
    $key = $null
    Write-Host 'The backend starts now. Keep this window open.' -ForegroundColor Green
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
} finally {
    Remove-Item Env:FUNDPULSE_BHARATSTOCK_API_KEY, Env:FUNDPULSE_FUND_DATA_PROVIDER -ErrorAction SilentlyContinue
}
