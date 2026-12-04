# Build one app from an order file. No model call.
# The house key signs the APK. The password stays in .env, which git ignores.
# Usage: powershell -File scripts\build-app.ps1
#        powershell -File scripts\build-app.ps1 -OrderFile orders\list.properties

param(
    [string]$OrderFile = ""
)

$ErrorActionPreference = "Stop"
$Root = Resolve-Path (Join-Path $PSScriptRoot "..")
$Shell = Join-Path $Root "shell"
$Jdk = "C:\Program Files\Android\Android Studio\jbr"
$Sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
$BuildTools = Join-Path $Sdk "build-tools\34.0.0"

function Fail([string]$Message) {
    # run-order.ps1 reads this. The phone never sees the PowerShell stack.
    $note = Join-Path $Root "shell\build-error.txt"
    [IO.File]::WriteAllText($note, $Message, (New-Object System.Text.UTF8Encoding $false))
    Write-Error $Message
    exit 1
}

function Read-EnvValue([string]$Path, [string]$Name) {
    if (-not (Test-Path $Path)) { return $null }
    foreach ($line in Get-Content -Path $Path) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $parts = $line.Split('=', 2)
        if ($parts[0].Trim() -eq $Name) { return $parts[1].Trim() }
    }
    return $null
}

function New-Secret {
    # Hex only, so the password cannot be read as another keytool flag.
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return (($bytes | ForEach-Object { $_.ToString("x2") }) -join "")
}

function Ensure-HouseKey {
    $data = Join-Path $Root "data"
    $keystore = Join-Path $data "house.keystore"
    $envFile = Join-Path $Root ".env"
    New-Item -ItemType Directory -Force -Path $data | Out-Null

    if (Test-Path $keystore) {
        $password = Read-EnvValue $envFile "HOUSE_KEY_PASSWORD"
        if (-not $password) { Fail "data\house.keystore exists but .env has no HOUSE_KEY_PASSWORD." }
        return $password
    }

    $password = New-Secret
    # This file is gitignored. Copy it off the PC with the keystore before installing.
    Set-Content -Path $envFile -Value "HOUSE_KEY_PASSWORD=$password" -Encoding ascii
    $note = @(
        "This key signs every app this house installs."
        "Copy house.keystore and the HOUSE_KEY_PASSWORD line in the repo .env file"
        "to a disk that is not this PC. Do that before the first phone install."
        "If this key is lost, Android will not update those apps."
        "Do not commit the keystore or the password."
    )
    Set-Content -Path (Join-Path $data "BACKUP.txt") -Value $note -Encoding ascii

    & (Join-Path $Jdk "bin\keytool.exe") -genkeypair -keystore $keystore -storetype PKCS12 `
        -alias house -keyalg RSA -keysize 2048 -validity 10000 `
        -storepass $password -keypass $password -dname "CN=app-on-tap, O=home"
    if ($LASTEXITCODE -ne 0) { Fail "keytool could not create the house key." }
    # Write-Host, not Write-Output: the password is the function's return value.
    Write-Host "Created data\house.keystore. Copy it and .env off this PC before you install."
    return $password
}

. (Join-Path $PSScriptRoot "icon.ps1")

if (-not (Test-Path (Join-Path $Jdk "bin\java.exe"))) { Fail "Android Studio JDK is not at $Jdk" }
if (-not (Test-Path (Join-Path $BuildTools "aapt2.exe"))) { Fail "build-tools 34.0.0 are not installed." }

if (-not $OrderFile) { $OrderFile = Join-Path $Root "orders\list.properties" }
if (-not [System.IO.Path]::IsPathRooted($OrderFile)) { $OrderFile = Join-Path $Root $OrderFile }
if (-not (Test-Path $OrderFile)) { Fail "Order file not found: $OrderFile" }

$order = @{}
# UTF-8. Get-Content in Windows PowerShell 5 would turn "Русские Шрифты" into junk
# and then reject the name.
$orderUtf8 = New-Object System.Text.UTF8Encoding $false
foreach ($line in [IO.File]::ReadAllLines($OrderFile, $orderUtf8)) {
    if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
    $parts = $line.Split('=', 2)
    $order[$parts[0].Trim()] = $parts[1].Trim()
}

$slug = $order["slug"]
$label = $order["label"]
$versionText = $order["versionCode"]
if ($slug -notmatch '^[a-z][a-z0-9]{0,20}$') { Fail "slug must be a short lowercase name." }
# Letters from any language, so a Russian title can be the launcher name.
if ($label -notmatch '^[\p{L}\p{N} ]{1,30}$' -or $label.Trim() -eq "") { Fail "label must be letters, digits, and spaces, up to 30." }
$versionCode = 0
if (-not [int]::TryParse($versionText, [ref]$versionCode) -or $versionCode -lt 1) { Fail "versionCode must be an integer of 1 or more." }

$pageDir = Join-Path $Root "pages\$slug"
$pageFile = Join-Path $pageDir "page.html"
if (-not (Test-Path $pageFile)) { Fail "Missing $pageDir\page.html" }
# The page asked for the gallery. Turn photo access on. Nobody has to mark the order by hand.
$pageText = [IO.File]::ReadAllText($pageFile)
if ($pageText -match 'Tap\.photos\s*\(' -or $pageText -match 'Tap\.photo\s*\(') {
    $order["photos"] = "1"
    $utf8mark = New-Object System.Text.UTF8Encoding $false
    [IO.File]::WriteAllText((Join-Path $pageDir "photos.txt"), "1", $utf8mark)
}

$password = Ensure-HouseKey
$env:HOUSE_KEY_PASSWORD = $password
$env:JAVA_HOME = $Jdk

$appId = "tap.home.$slug"
$pageForGradle = ($pageDir -replace '\\', '/')
$orderLines = @(
    "applicationId=$appId"
    "label=$label"
    "versionCode=$versionCode"
    "pageDir=$pageForGradle"
)
if ($order["photos"] -eq "1") { $orderLines += "photos=1" }
$utf8 = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllLines((Join-Path $Shell "order.properties"), $orderLines, $utf8)

$sdkForGradle = ($Sdk -replace '\\', '/')
Set-Content -Path (Join-Path $Shell "local.properties") -Value "sdk.dir=$sdkForGradle" -Encoding ascii

$palette = @(
    @(25, 118, 210), @(56, 142, 60), @(245, 124, 0),
    @(123, 31, 162), @(0, 131, 143), @(194, 24, 91)
)
$hash = 0
foreach ($ch in $slug.ToCharArray()) { $hash = ($hash * 33 + [int]$ch) % $palette.Count }
$rgb = $palette[$hash]
# A color chosen on the phone replaces the hash color. The name's first letter is the icon.
if ($order["icon"] -match '^(\d{1,3}),(\d{1,3}),(\d{1,3})$') {
    $rgb = @([int]$Matches[1], [int]$Matches[2], [int]$Matches[3])
}
$letter = $label.Trim().Substring(0, 1).ToUpper()
Save-Icon (Join-Path $Shell "generated\res") $letter $rgb[0] $rgb[1] $rgb[2]

Push-Location $Shell
$timer = [Diagnostics.Stopwatch]::StartNew()
& .\gradlew.bat assembleRelease --console=plain
$code = $LASTEXITCODE
$timer.Stop()
Pop-Location
if ($code -ne 0) { Fail "Gradle failed after $($timer.Elapsed.TotalSeconds) seconds." }
Write-Output ("Gradle finished in {0:N1} seconds." -f $timer.Elapsed.TotalSeconds)

$apk = Join-Path $Shell "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { Fail "Gradle did not write the release APK." }

$badging = & (Join-Path $BuildTools "aapt2.exe") dump badging $apk
if ($LASTEXITCODE -ne 0) { Fail "aapt2 could not read the APK." }
$permissionLines = @($badging | Where-Object { $_ -match '^uses-permission' })
# A gallery order may read pictures. Anything else is still refused.
$photoPermissions = @(
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
    "android.permission.READ_EXTERNAL_STORAGE"
)
$unexpected = @()
foreach ($line in $permissionLines) {
    $name = ""
    if ($line -match "name='([^']+)'") { $name = $Matches[1] }
    $allowed = $order["photos"] -eq "1" -and ($photoPermissions -contains $name)
    if (-not $allowed) { $unexpected += $line }
}
if ($unexpected.Count -ne 0) {
    Fail ("APK permission list is not allowed: " + ($unexpected -join "; "))
}
$packageLine = @($badging | Where-Object { $_ -match '^package:' } | Select-Object -First 1)
if ($packageLine -notmatch [regex]::Escape("name='$appId'")) { Fail "APK package is not $appId. $packageLine" }
if ($packageLine -notmatch "versionCode='$versionCode'") { Fail "APK versionCode is not $versionCode. $packageLine" }

& (Join-Path $BuildTools "apksigner.bat") verify $apk
if ($LASTEXITCODE -ne 0) { Fail "The APK is not signed with a verifiable certificate." }

$appDir = Join-Path $Root "data\apps\$slug"
New-Item -ItemType Directory -Force -Path $appDir | Out-Null
Copy-Item $apk (Join-Path $appDir "app.apk") -Force

$tokenPath = Join-Path $appDir "download-id.txt"
if (Test-Path $tokenPath) {
    $token = (Get-Content -Path $tokenPath -Raw).Trim()
} else {
    $tokenBytes = New-Object byte[] 16
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($tokenBytes)
    $token = (($tokenBytes | ForEach-Object { $_.ToString("x2") }) -join "")
    Set-Content -Path $tokenPath -Value $token -Encoding ascii
}

$meta = @{
    applicationId = $appId
    versionCode = $versionCode
    label = $label
    slug = $slug
    shellVersion = 1
    state = "ready"
    downloadId = $token
} | ConvertTo-Json
$utf8 = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText((Join-Path $appDir "meta.json"), $meta, $utf8)
Write-Output "APK is ready: data\apps\$slug\app.apk"
Write-Output "Package $appId version $versionCode. Permission list is empty."
Write-Output "Serve it with scripts\serve-apk.ps1"
