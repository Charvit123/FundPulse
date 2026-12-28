# Starts the database and the backend with real funds from BharatStock, on your own computer only.
# It asks for the key without showing it. The key stays in the memory of this window and of the backend. It is not
# written to a file, to the history of PowerShell or to the log, so it has to be entered again at each start.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue) {
    Write-Host 'Something already uses port 8080. Stop the running backend with Ctrl+C in its window first.' -ForegroundColor Yellow
    exit 1
}
docker compose -f ..\compose.yaml up -d --wait
if ($LASTEXITCODE -ne 0) {
    Write-Host 'The database did not start. Open Docker Desktop, wait until it runs, and try again.' -ForegroundColor Yellow
    exit 1
}

Write-Host ''
Write-Host 'Paste or type your BharatStock key and press Enter. It is not shown.' -ForegroundColor Cyan
while ($true) {
    $key = [Net.NetworkCredential]::new('', (Read-Host 'BharatStock key' -AsSecureString)).Password.Trim()
    # Java would repeat a value with other characters in its error message.
    if ($key -cmatch '^[\x21-\x7E]{8,}$') { break }
    Write-Host 'That does not look like a key. Please try again.' -ForegroundColor Yellow
}
try {
    $env:FUNDPULSE_FUND_DATA_PROVIDER = 'BHARATSTOCK'
    $env:FUNDPULSE_BHARATSTOCK_API_KEY = $key
    $key = $null
    Write-Host 'Thank you. The backend starts now. Keep this window open.' -ForegroundColor Green
    .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=local'
} finally {
    Remove-Item Env:FUNDPULSE_BHARATSTOCK_API_KEY, Env:FUNDPULSE_FUND_DATA_PROVIDER -ErrorAction SilentlyContinue
}
