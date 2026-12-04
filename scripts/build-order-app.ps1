# Builds and installs the order app. The token and PC address stay out of git.
# Usage: powershell -File scripts\build-order-app.ps1

$ErrorActionPreference = "Stop"
$Root = Resolve-Path (Join-Path $PSScriptRoot "..")
$Client = Join-Path $Root "client"
$Jdk = "C:\Program Files\Android\Android Studio\jbr"
$Sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$Utf8 = New-Object System.Text.UTF8Encoding $false

function Read-EnvValue([string]$Name) {
    $path = Join-Path $Root ".env"
    if (-not (Test-Path $path)) { return $null }
    foreach ($line in Get-Content $path) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $parts = $line.Split('=', 2)
        if ($parts[0].Trim() -eq $Name) { return $parts[1].Trim() }
    }
    return $null
}

function Add-Env([string]$Name, [string]$Value) {
    Add-Content -Path (Join-Path $Root ".env") -Value "$Name=$Value" -Encoding ascii
}

$password = Read-EnvValue "HOUSE_KEY_PASSWORD"
if (-not $password) { Write-Error "HOUSE_KEY_PASSWORD is missing"; exit 1 }
$token = Read-EnvValue "ORDER_TOKEN"
if (-not $token) {
    $bytes = New-Object byte[] 16
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $token = (($bytes | ForEach-Object { $_.ToString("x2") }) -join "")
    Add-Env "ORDER_TOKEN" $token
}

$ip = Get-NetIPConfiguration | Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq "Up" } |
    ForEach-Object { $_.IPv4Address.IPAddress } |
    Where-Object { $_ -match '^(192\.168\.|10\.)' } |
    Select-Object -First 1
if (-not $ip) { Write-Error "No home-network address found"; exit 1 }

[IO.File]::WriteAllLines((Join-Path $Client "secrets.properties"), @(
    "pcHost=$ip",
    "orderToken=$token",
    "pcPort=8770"
), $Utf8)
$sdk = ($Sdk -replace '\\', '/')
[IO.File]::WriteAllText((Join-Path $Client "local.properties"), "sdk.dir=$sdk", $Utf8)

$env:JAVA_HOME = $Jdk
$env:HOUSE_KEY_PASSWORD = $password
Push-Location $Client
& .\gradlew.bat assembleRelease --console=plain
$code = $LASTEXITCODE
Pop-Location
if ($code -ne 0) { Write-Error "Gradle failed"; exit $code }

$apk = Join-Path $Client "app\build\outputs\apk\release\app-release.apk"
$adb = Join-Path $Sdk "platform-tools\adb.exe"
& $adb install -r $apk
if ($LASTEXITCODE -ne 0) { Write-Error "adb install failed"; exit $LASTEXITCODE }
Write-Output "Installed tap.home.order. PC address $ip port 8770."
