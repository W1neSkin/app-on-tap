# Turns one description into three page variants, or builds the chosen one.
# Usage: powershell -File scripts\run-order.ps1 -Id <id> -Mode designs|more|fix|build
#        powershell -File scripts\run-order.ps1 -Id <id> -Mode designs -Fixture C:\path\reply.txt
# -Fixture is a local file standing in for the model. The server never passes it.
# If it is set and the file is missing, the run fails. It does not call OpenRouter.

param(
    [Parameter(Mandatory = $true)][string]$Id,
    [Parameter(Mandatory = $true)][string]$Mode,
    [string]$Fixture = ""
)

$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Dir = Join-Path $Root "data\orders\$Id"
$Busy = Join-Path $Root "data\orders\busy.txt"
$Utf8 = New-Object System.Text.UTF8Encoding $false

function Read-Utf8Text([string]$Path) {
    # Windows PowerShell 5 can leave a UTF-8 BOM as U+FEFF. That one character
    # makes ConvertFrom-Json reject both "Hello" and "Привет" request files.
    $text = [IO.File]::ReadAllText($Path, $Utf8)
    if ($text.Length -gt 0 -and [int][char]$text[0] -eq 0xFEFF) {
        return $text.Substring(1)
    }
    return $text
}

function Write-Utf8Text([string]$Path, [string]$Text) {
    # encoderShouldEmitUTF8Identifier = $false, so the next read does not see a BOM.
    [IO.File]::WriteAllText($Path, $Text, $Utf8)
}

function Read-EnvValue([string]$Name) {
    $path = Join-Path $Root ".env"
    if (-not (Test-Path -LiteralPath $path)) { return $null }
    foreach ($line in (Read-Utf8Text $path) -split "\r?\n") {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $parts = $line.Split('=', 2)
        if ($parts[0].Trim() -eq $Name) { return $parts[1].Trim() }
    }
    return $null
}

function Write-State([string]$State, [string]$ErrorMessage, [string]$Slug) {
    # Escape the error here. A quote or a backslash in a Windows path must stay valid JSON.
    $obj = @{ state = $State; error = [string]$ErrorMessage; slug = [string]$Slug }
    Write-Utf8Text (Join-Path $Dir "state.json") ($obj | ConvertTo-Json -Compress)
}

function Convert-ModelJson([string]$Text) {
    # Keep the raw reply on disk. The phone must only see a short error, never this text.
    Write-Utf8Text (Join-Path $Dir "reply.txt") $Text
    $trimmed = $Text.Trim()
    if ($trimmed.Length -gt 0 -and [int][char]$trimmed[0] -eq 0xFEFF) {
        $trimmed = $trimmed.Substring(1).Trim()
    }
    $start = $trimmed.IndexOf("{")
    $end = $trimmed.LastIndexOf("}")
    if ($start -lt 0 -or $end -le $start) { throw "model did not return json" }
    $json = $trimmed.Substring($start, $end - $start + 1)
    # The model sometimes leaves one quote raw inside the HTML. PowerShell
    # reports the failure a couple of characters later. Escape that quote and retry.
    for ($try = 0; $try -lt 6; $try++) {
        try {
            return $json | ConvertFrom-Json
        } catch {
            $message = [string]$_.Exception.Message
            $pos = -1
            if ($message -match '\((\d+)\)') { $pos = [int]$Matches[1] }
            $quote = -1
            $from = [Math]::Min($pos, $json.Length - 1)
            for ($i = $from; $i -ge [Math]::Max(0, $pos - 8); $i--) {
                if ($json[$i] -eq '"' -and ($i -eq 0 -or $json[$i - 1] -ne '\')) {
                    $quote = $i
                    break
                }
            }
            if ($quote -lt 0) { throw "could not read the answer" }
            $json = $json.Insert($quote, '\')
        }
    }
    throw "could not read the answer"
}

function Test-Page([string]$Html, $HardwareWidth) {
    if ($Html.Length -lt 40 -or $Html.Length -gt 200000) { return $false }
    if ($Html -notmatch 'Tap\.load' -or $Html -notmatch 'Tap\.save') { return $false }
    if ($Html -match '(?i)(src|href)\s*=\s*[''"]https?:') { return $false }
    # 1440 hardware pixels used as a CSS width is the huge clipped page.
    $hw = 0
    if ($HardwareWidth) { [void][int]::TryParse([string]$HardwareWidth, [ref]$hw) }
    if ($hw -ge 800 -and $Html -match "(?i)width\s*[:=]\s*['\`"]?$hw") { return $false }
    return $true
}

function Invoke-Model([string]$Prompt) {
    # Last line of defense. Fixture mode must stop here, before the key is read.
    if ($Fixture) { throw "fixture mode cannot call OpenRouter" }
    $key = Read-EnvValue "OPENROUTER_API_KEY"
    if (-not $key) { throw "OPENROUTER_API_KEY is empty" }
    # Sonnet 5.5 is the price/quality pick (4 Dec 2026): $2 / $10 per million tokens.
    # Three phone pages are about 10–20 thousand output tokens, so one order is
    # well under a dollar. The cap stops a long answer from eating the $10 account.
    $payload = @{
        model = "anthropic/claude-sonnet-5.5"
        max_tokens = 20000
        messages = @(@{ role = "user"; content = $Prompt })
    } | ConvertTo-Json -Depth 6 -Compress
    $bytes = $Utf8.GetBytes($payload)
    # Windows PowerShell 5 reads a JSON reply with no charset as Latin-1.
    # Russian letters then become Ð—Ð°Ð¼ÐµÑ‚ÐºÐ¸. Read the raw bytes as UTF-8.
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $request = [System.Net.HttpWebRequest]::Create("https://openrouter.ai/api/v1/chat/completions")
    $request.Method = "POST"
    $request.ContentType = "application/json; charset=utf-8"
    $request.Headers.Add("Authorization", "Bearer $key")
    $request.Timeout = 300000
    $request.ReadWriteTimeout = 300000
    $request.ContentLength = $bytes.Length
    $requestStream = $request.GetRequestStream()
    $requestStream.Write($bytes, 0, $bytes.Length)
    $requestStream.Close()
    $webResponse = $request.GetResponse()
    try {
        $reader = New-Object System.IO.StreamReader($webResponse.GetResponseStream(), $Utf8)
        $raw = $reader.ReadToEnd()
    } finally {
        $webResponse.Close()
    }
    $response = $raw | ConvertFrom-Json
    if ($response.usage) {
        Write-Utf8Text (Join-Path $Dir "usage.json") ($response.usage | ConvertTo-Json -Compress)
    }
    return [string]$response.choices[0].message.content
}

function Get-ModelReply([string]$Prompt) {
    if ($Fixture) {
        # Missing file is a failed order. Do not fall through to OpenRouter.
        if (-not (Test-Path -LiteralPath $Fixture)) { throw "fixture file is missing" }
        return (Read-Utf8Text $Fixture)
    }
    return (Invoke-Model $Prompt)
}

function Save-Designs($Parsed, $HardwareWidth) {
    $kept = @()
    foreach ($design in @($Parsed.designs)) {
        $page = [string]$design.page
        if (Test-Page $page $HardwareWidth) { $kept += @{ name = [string]$design.name; page = $page } }
    }
    if ($kept.Count -eq 0) { throw "no usable design" }
    $pieces = @()
    foreach ($design in $kept) { $pieces += ($design | ConvertTo-Json -Depth 4 -Compress) }
    Write-Utf8Text (Join-Path $Dir "designs.json") ("[" + ($pieces -join ",") + "]")
    # Launcher names stay in the request language. A continued app keeps the name it already has.
    $incoming = @()
    if ($Parsed.label) { $incoming += [string]$Parsed.label }
    if ($Parsed.names) { foreach ($n in @($Parsed.names)) { $incoming += [string]$n } }
    $clean = @()
    foreach ($n in $incoming) {
        $t = $n.Trim()
        if ($t -match '^[\p{L}\p{N} ]{1,30}$' -and $clean -notcontains $t) { $clean += $t }
    }
    $keepName = Test-Path -LiteralPath (Join-Path $Dir "slug.txt")
    $labelPath = Join-Path $Dir "label.txt"
    if ($keepName -and (Test-Path -LiteralPath $labelPath)) {
        $old = (Read-Utf8Text $labelPath).Trim()
        if ($old -and $clean -notcontains $old) { $clean = @($old) + $clean }
    }
    if ($clean.Count -eq 0) { $clean = @("App") }
    if (-not $keepName) { Write-Utf8Text $labelPath ([string]$clean[0]) }
    $quoted = foreach ($n in $clean) { '"' + ($n.Replace('\', '\\').Replace('"', '\"')) + '"' }
    Write-Utf8Text (Join-Path $Dir "names.json") ("[" + ($quoted -join ",") + "]")
    Write-State "choosing" "" ""
}

function Remove-BusyLock {
    # Always drop the lock. A failed order must not leave the phone on "busy".
    Remove-Item -LiteralPath $Busy -Force -ErrorAction SilentlyContinue
}

function Read-LauncherName([string]$OrderDir) {
    # Keep the name as written, including Russian. Do not lowercase the tail of each word.
    $path = Join-Path $OrderDir "label.txt"
    if (-not (Test-Path -LiteralPath $path)) { return "App" }
    $text = ((Read-Utf8Text $path).Trim() -replace '[-_]+', ' ' -replace '\s+', ' ').Trim()
    if (-not $text) { return "App" }
    if ($text.Length -gt 30) { $text = $text.Substring(0, 30).Trim() }
    $chars = $text.ToCharArray()
    $hasUpper = $false
    foreach ($ch in $chars) { if ([char]::IsUpper($ch)) { $hasUpper = $true; break } }
    if (-not $hasUpper -and $chars.Length -gt 0) {
        $chars[0] = [char]::ToUpper($chars[0])
        $text = -join $chars
    }
    return $text
}

function Get-TapLine {
    # One list. If a page calls one of these, the build turns that ability on.
    # A new ability is added here once, then every later app can use it.
    @(
        "Storage is only Tap.load() and Tap.save(json)."
        "Pictures already on the phone: Tap.photos() returns JSON [{id,name}], Tap.photo(id) returns a small data URL. Use them for a gallery. Do not invent pictures. The build sees the call and asks for photo access."
        "A file input lets the person pick a file. The phone opens the picker. Do not request permission yourself."
        "Tap.share(text) opens the share sheet. Tap.copy(text) copies text."
    ) -join " "
}

function Get-ScreenLine($phone) {
    # Prefer the CSS size the phone computed. Fall back to hardware px divided by density.
    $cssW = 0
    $cssH = 0
    if ($phone.cssWidth) { [void][int]::TryParse([string]$phone.cssWidth, [ref]$cssW) }
    if ($phone.cssHeight) { [void][int]::TryParse([string]$phone.cssHeight, [ref]$cssH) }
    if ($cssW -lt 200) {
        $dpi = 160
        if ($phone.density) { $dpi = [int]$phone.density }
        if ($dpi -lt 1) { $dpi = 160 }
        $cssW = [int]([math]::Round([double]$phone.width / ($dpi / 160.0)))
        $cssH = [int]([math]::Round([double]$phone.height / ($dpi / 160.0)))
    }
    return "Lay the page out for $cssW by $cssH CSS pixels on $($phone.manufacturer) $($phone.model), Android $($phone.release). Body text is about 16 to 20 pixels. The page fits that width. A CSS width of $($phone.width) is wrong: that number is hardware pixels."
}

try {
    # Pid lets the server drop this file if the process is killed before finally.
    Write-Utf8Text $Busy "$Id $PID"
    $request = Read-Utf8Text (Join-Path $Dir "request.json") | ConvertFrom-Json
    $phone = $request.phone
    $description = [string]$request.description
    $contract = @(
        "Return JSON only. No markdown."
        "The person asked for an app. Make exactly 3 different screen designs for THAT request."
        "Do not offer a catalog of other app kinds."
        "Each design is one HTML document with its own style and script."
        "The three designs must look different. Sample content must be visible without calling Tap first."
        (Get-TapLine)
        "No remote images, scripts, or links. No localStorage."
        (Get-ScreenLine $phone)
        "Use the language of the request for the screen and for the launcher names."
        'Shape: {"label":"short name","names":["name","name","name"],"designs":[{"name":"one or two words","page":"<!DOCTYPE html>..."}]}'
        "names are 3 short launcher names in the language of the request. label is the first of them."
        "Request: $description"
    ) -join "`n"
    if ($Mode -eq "designs") {
        Write-State "designing" "" ""
        Save-Designs (Convert-ModelJson (Get-ModelReply $contract)) $phone.width
    } elseif ($Mode -eq "more") {
        Write-State "designing" "" ""
        $chosen = Read-Utf8Text (Join-Path $Dir "chosen-page.html")
        $notePath = Join-Path $Dir "note.txt"
        $note = ""
        if (Test-Path -LiteralPath $notePath) { $note = (Read-Utf8Text $notePath).Trim() }
        $again = $contract + "`n`nThe person picked this design. Make 3 variations of THIS layout, not a new kind of app:`n" + $chosen
        if ($note) { $again += "`n`nThe person also asked to change it: $note" }
        Save-Designs (Convert-ModelJson (Get-ModelReply $again)) $phone.width
    } elseif ($Mode -eq "fix") {
        # The app already has a design. One corrected page, then the same build. Not three new looks.
        Write-State "fixing" "" ""
        $chosen = Read-Utf8Text (Join-Path $Dir "chosen-page.html")
        $note = ""
        $notePath = Join-Path $Dir "note.txt"
        if (Test-Path -LiteralPath $notePath) { $note = (Read-Utf8Text $notePath).Trim() }
        $fix = @(
            "Return JSON only. No markdown."
            "This app is already built. Keep the same layout, colors, and type."
            "Do not draw a new design. Change only what the person asked."
            "One HTML document. Sample content must be visible without calling Tap first."
            (Get-TapLine)
            "No remote images, scripts, or links. No localStorage."
            (Get-ScreenLine $phone)
            'Shape: {"page":"<!DOCTYPE html>..."}'
            "Current page:"
            $chosen
            "The person asked to change it: $note"
        ) -join "`n"
        $fixed = Convert-ModelJson (Get-ModelReply $fix)
        $page = [string]$fixed.page
        if (-not $page -and $fixed.designs) { $page = [string]@($fixed.designs)[0].page }
        if (-not (Test-Page $page $phone.width)) { throw "the fix could not be used" }
        $piece = (@{ name = "Current"; page = $page } | ConvertTo-Json -Depth 4 -Compress)
        Write-Utf8Text (Join-Path $Dir "designs.json") ("[" + $piece + "]")
        Write-Utf8Text (Join-Path $Dir "chosen.txt") "0"
        $Mode = "build"
    }
    if ($Mode -eq "build") {
        Write-State "building" "" ""
        $index = [int](Read-Utf8Text (Join-Path $Dir "chosen.txt")).Trim()
        $designs = Read-Utf8Text (Join-Path $Dir "designs.json") | ConvertFrom-Json
        $picked = @($designs)[$index]
        # Design name stays on the card. The launcher name is the model's label.
        $label = Read-LauncherName $Dir
        # slug.txt means this build updates an app that already exists.
        $keepPath = Join-Path $Dir "slug.txt"
        $version = 1
        if (Test-Path -LiteralPath $keepPath) {
            $slug = (Read-Utf8Text $keepPath).Trim()
            $prevFile = Join-Path $Root "orders\$slug.properties"
            if (Test-Path -LiteralPath $prevFile) {
                foreach ($line in [IO.File]::ReadAllLines($prevFile, $Utf8)) {
                    if ($line -like "versionCode=*") {
                        $n = 0
                        if ([int]::TryParse($line.Substring(12), [ref]$n)) { $version = $n + 1 }
                    }
                }
            }
        } else {
            $slug = "app" + (Get-Random -Minimum 1000 -Maximum 9999)
        }
        $pageDir = Join-Path $Root "pages\$slug"
        New-Item -ItemType Directory -Force -Path $pageDir | Out-Null
        Write-Utf8Text (Join-Path $pageDir "page.html") ([string]$picked.page)
        $orderLines = @("slug=$slug", "label=$label", "versionCode=$version")
        $iconPath = Join-Path $Dir "icon.txt"
        $iconIndex = -1
        if (Test-Path -LiteralPath $iconPath) {
            [void][int]::TryParse((Read-Utf8Text $iconPath).Trim(), [ref]$iconIndex)
        }
        if ($iconIndex -ge 0 -and $iconIndex -le 5) {
            $palette = @(
                @(25, 118, 210), @(56, 142, 60), @(245, 124, 0),
                @(123, 31, 162), @(0, 131, 143), @(194, 24, 91)
            )
            $rgb = $palette[$iconIndex]
            $orderLines += "icon=$($rgb[0]),$($rgb[1]),$($rgb[2])"
        }
        $orderFile = Join-Path $Root "orders\$slug.properties"
        [IO.File]::WriteAllLines($orderFile, $orderLines, $Utf8)
        & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot "build-app.ps1") -OrderFile $orderFile
        if ($LASTEXITCODE -ne 0) {
            # The phone shows this sentence. A raw Gradle log would not help there.
            $why = "The app was not built."
            $errFile = Join-Path $Root "shell\build-error.txt"
            if (Test-Path -LiteralPath $errFile) {
                $line = (Read-Utf8Text $errFile).Trim()
                if ($line -match 'label|name') { $why = "The app was not built. The name was not accepted." }
            }
            throw $why
        }
        Write-State "ready" "" $slug
    } elseif ($Mode -ne "designs" -and $Mode -ne "more" -and $Mode -ne "fix") {
        throw "unknown mode"
    }
} catch {
    try { Write-State "failed" ([string]$_.Exception.Message) "" } catch { }
} finally {
    Remove-BusyLock
}
