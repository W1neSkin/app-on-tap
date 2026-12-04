# Order server for the phone app. Port 8770. One order at a time.
# Usage: powershell -File scripts\order-server.ps1

$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Port = 8770
# No BOM. A BOM byte sequence left in a string becomes U+FEFF and JSON will not parse.
$Utf8 = New-Object System.Text.UTF8Encoding $false

function Read-Utf8Text([string]$Path) {
    # ReadAllText strips a UTF-8 BOM and still reads a file that has none.
    # Get-Content -Encoding UTF8 on Windows PowerShell 5 can keep U+FEFF, which
    # breaks state JSON for a Russian description and an English one.
    $text = [IO.File]::ReadAllText($Path, $Utf8)
    if ($text.Length -gt 0 -and [int][char]$text[0] -eq 0xFEFF) {
        return $text.Substring(1)
    }
    return $text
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

function Send-Json($Stream, [int]$Status, [string]$Reason, [string]$Json) {
    $body = $Utf8.GetBytes($Json)
    $head = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 $Status $Reason`r`nContent-Type: application/json; charset=utf-8`r`nContent-Length: $($body.Length)`r`nConnection: close`r`n`r`n")
    $Stream.Write($head, 0, $head.Length)
    if ($body.Length -gt 0) { $Stream.Write($body, 0, $body.Length) }
}

function ConvertTo-JsonLine($Value) {
    # ConvertTo-Json escapes quotes, slashes, and newlines. Pasting .error into a
    # hand-built string does not, so one Windows path in an error breaks the phone.
    return ($Value | ConvertTo-Json -Compress -Depth 8)
}

function Get-Utf8String([byte[]]$Bytes, [int]$Count) {
    if ($Count -le 0) { return "" }
    # GetString keeps a leading BOM as U+FEFF. Strip that one character.
    $text = $Utf8.GetString($Bytes, 0, $Count)
    if ($text.Length -gt 0 -and [int][char]$text[0] -eq 0xFEFF) {
        return $text.Substring(1)
    }
    return $text
}

function Read-Request($Stream) {
    # Content-Length is bytes. StreamReader.Read counts characters. A Russian
    # description is more bytes than characters, so the old reader waited forever.
    $raw = New-Object System.IO.MemoryStream
    try {
        $buf = New-Object byte[] 4096
        $split = -1
        while ($split -lt 0) {
            $n = $Stream.Read($buf, 0, $buf.Length)
            if ($n -le 0) { return $null }
            $raw.Write($buf, 0, $n)
            $data = $raw.ToArray()
            $limit = $data.Length - 3
            for ($i = 0; $i -lt $limit; $i++) {
                if ($data[$i] -eq 13 -and $data[$i + 1] -eq 10 -and $data[$i + 2] -eq 13 -and $data[$i + 3] -eq 10) {
                    $split = $i
                    break
                }
            }
            if ($split -lt 0 -and $data.Length -gt 65536) { return $null }
        }
        $data = $raw.ToArray()
        $headerText = [Text.Encoding]::ASCII.GetString($data, 0, $split)
        $lines = $headerText.Split(@("`r`n"), [StringSplitOptions]::None)
        if ($lines.Length -eq 0 -or -not $lines[0]) { return $null }
        $bits = $lines[0].Split(" ")
        if ($bits.Length -lt 2) { return $null }
        $headers = @{}
        for ($i = 1; $i -lt $lines.Length; $i++) {
            $parts = $lines[$i].Split(":", 2)
            if ($parts.Length -eq 2) { $headers[$parts[0].Trim().ToLower()] = $parts[1].Trim() }
        }
        $length = 0
        [void][int]::TryParse([string]$headers["content-length"], [ref]$length)
        if ($length -lt 0 -or $length -gt 1000000) { return $null }
        $bodyStart = $split + 4
        $have = $data.Length - $bodyStart
        if ($have -lt 0) { $have = 0 }
        $bodyBytes = New-Object byte[] ([Math]::Max($length, 0))
        $copied = 0
        if ($have -gt 0 -and $length -gt 0) {
            $take = [Math]::Min($have, $length)
            [Array]::Copy($data, $bodyStart, $bodyBytes, 0, $take)
            $copied = $take
        }
        while ($copied -lt $length) {
            $n = $Stream.Read($bodyBytes, $copied, $length - $copied)
            if ($n -le 0) { break }
            $copied += $n
        }
        return @{ method = $bits[0]; path = $bits[1]; headers = $headers; body = (Get-Utf8String $bodyBytes $copied) }
    } finally {
        $raw.Dispose()
    }
}

function Get-BusyPath { return (Join-Path $Root "data\orders\busy.txt") }

function Clear-BusyLock {
    # Drop the lock even if an earlier failure left it read-only or already gone.
    Remove-Item -LiteralPath (Get-BusyPath) -Force -ErrorAction SilentlyContinue
}

function Test-OrderBusy {
    $busy = Get-BusyPath
    if (-not (Test-Path -LiteralPath $busy)) { return $false }
    $text = ""
    try { $text = (Read-Utf8Text $busy).Trim() } catch { return $true }
    $parts = @($text.Split(" ", [StringSplitOptions]::RemoveEmptyEntries))
    $workerId = 0
    if ($parts.Length -ge 2) { [void][int]::TryParse($parts[$parts.Length - 1], [ref]$workerId) }
    if ($workerId -gt 0) {
        # A dead worker used to leave busy.txt forever, and every later order got 409.
        $alive = Get-Process -Id $workerId -ErrorAction SilentlyContinue
        if (-not $alive -or $alive.ProcessName -notmatch 'powershell') {
            Clear-BusyLock
            return $false
        }
        return $true
    }
    $age = (Get-Date) - (Get-Item -LiteralPath $busy).LastWriteTime
    if ($age.TotalSeconds -gt 15) {
        Clear-BusyLock
        return $false
    }
    return $true
}

function Start-Worker([string]$Id, [string]$Mode) {
    $script = Join-Path $PSScriptRoot "run-order.ps1"
    $busy = Get-BusyPath
    # Lock before the process exists so two requests cannot both start.
    # "0" means the pid is not known yet. Do not pass -Fixture; the phone must not choose it.
    [IO.File]::WriteAllText($busy, "$Id 0", $Utf8)
    try {
        $proc = Start-Process -FilePath (Join-Path $PSHOME "powershell.exe") -WorkingDirectory $Root `
            -WindowStyle Hidden -PassThru -ArgumentList @(
            "-NoProfile", "-ExecutionPolicy", "Bypass",
            "-File", $script, "-Id", $Id, "-Mode", $Mode
        )
    } catch {
        Clear-BusyLock
        throw
    }
    $proc.Refresh()
    if ($proc.HasExited) {
        # Parse error or a bad start: the script never reached its own finally.
        Clear-BusyLock
        return
    }
    [IO.File]::WriteAllText($busy, "$Id $($proc.Id)", $Utf8)
    $proc.Refresh()
    if ($proc.HasExited) { Clear-BusyLock }
}

function Get-AppsJson {
    $items = @()
    $apps = Join-Path $Root "data\apps"
    if (Test-Path -LiteralPath $apps) {
        Get-ChildItem $apps -Directory | ForEach-Object {
            $metaPath = Join-Path $_.FullName "meta.json"
            if (Test-Path -LiteralPath $metaPath) {
                $meta = Read-Utf8Text $metaPath | ConvertFrom-Json
                if ($meta.state -eq "ready") {
                    # Last build time. The phone shows it on each row.
                    $when = [DateTimeOffset]::new((Get-Item -LiteralPath $metaPath).LastWriteTime).ToUnixTimeMilliseconds()
                    $items += @{ slug = [string]$meta.slug; label = [string]$meta.label; modified = $when }
                }
            }
        }
    }
    # One hashtable becomes an object under ConvertTo-Json on Windows PowerShell 5, so build the array by hand.
    if ($items.Count -eq 0) { return "[]" }
    $items = @($items | Sort-Object { [long]$_.modified } -Descending)
    $pieces = @()
    foreach ($item in $items) { $pieces += ($item | ConvertTo-Json -Compress) }
    return "[" + ($pieces -join ",") + "]"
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

function Get-NamesJson([string]$OrderDir, [string]$Label) {
    $path = Join-Path $OrderDir "names.json"
    if (Test-Path -LiteralPath $path) {
        $raw = (Read-Utf8Text $path).Trim()
        if ($raw.StartsWith("[")) { return $raw }
    }
    $safe = $Label.Replace('\', '\\').Replace('"', '\"')
    return "[`"$safe`"]"
}

function Remove-StoredApp([string]$Slug) {
    # The phone copy can stay. This only removes the computer's copy.
    if ($Slug -notmatch '^[a-z][a-z0-9]{0,20}$') { return }
    foreach ($dir in @(
        (Join-Path $Root "data\apps\$Slug"),
        (Join-Path $Root "pages\$Slug")
    )) {
        if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force }
    }
    $prop = Join-Path $Root "orders\$Slug.properties"
    if (Test-Path -LiteralPath $prop) { Remove-Item -LiteralPath $prop -Force }
}

function Get-OpenOrderJson {
    # The phone asks for this when it opens, so a repaired answer can be shown
    # without sending the description to the model again.
    $orders = Join-Path $Root "data\orders"
    if (-not (Test-Path -LiteralPath $orders)) { return '{"state":"idle"}' }
    $dirs = @(Get-ChildItem -LiteralPath $orders -Directory | Sort-Object LastWriteTime -Descending)
    foreach ($dir in $dirs) {
        $statePath = Join-Path $dir.FullName "state.json"
        $designsPath = Join-Path $dir.FullName "designs.json"
        if (-not (Test-Path -LiteralPath $statePath)) { continue }
        $state = Read-Utf8Text $statePath | ConvertFrom-Json
        $id = $dir.Name
        if ($id -notmatch '^[0-9a-f]{8}$') { continue }
        # The phone was closed or updated while the computer is still working.
        if ([string]$state.state -eq "designing" -or [string]$state.state -eq "building" -or [string]$state.state -eq "fixing") {
            return "{`"id`":`"$id`",`"state`":`"$([string]$state.state)`"}"
        }
        # A failed build still has the looks. The phone explains it and lets the person try again.
        if ([string]$state.state -eq "failed" -and (Test-Path -LiteralPath $designsPath)) {
            $designs = (Read-Utf8Text $designsPath).Trim()
            $label = (Read-LauncherName $dir.FullName).Replace('\', '\\').Replace('"', '\"')
            $err = ([string]$state.error).Replace('\', '\\').Replace('"', '\"')
            return "{`"id`":`"$id`",`"state`":`"failed`",`"error`":`"$err`",`"label`":`"$label`",`"designs`":$designs}"
        }
        if (-not (Test-Path -LiteralPath $designsPath)) { continue }
        if ([string]$state.state -eq "choosing" -and (Test-Path -LiteralPath $designsPath)) {
            $designs = (Read-Utf8Text $designsPath).Trim()
            $label = (Read-LauncherName $dir.FullName).Replace('\', '\\').Replace('"', '\"')
            $names = Get-NamesJson $dir.FullName $label
            return "{`"id`":`"$id`",`"state`":`"choosing`",`"label`":`"$label`",`"names`":$names,`"designs`":$designs}"
        }
        if ([string]$state.state -eq "ready" -and [string]$state.slug) {
            return "{`"id`":`"$id`",`"state`":`"ready`",`"slug`":`"$([string]$state.slug)`"}"
        }
    }
    return '{"state":"idle"}'
}

# Dot-sourcing defines the helpers and does not bind the port.
if ($MyInvocation.InvocationName -eq '.') { return }

$Token = Read-EnvValue "ORDER_TOKEN"
if (-not $Token) { Write-Error "ORDER_TOKEN is missing from .env"; exit 1 }
New-Item -ItemType Directory -Force -Path (Join-Path $Root "data\orders") | Out-Null

$listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Any, $Port)
$listener.Start()
Write-Output "Order server on port $Port"

while ($true) {
    $client = $listener.AcceptTcpClient()
    try {
        $stream = $client.GetStream()
        # A client that connects and sends nothing must not block every later request.
        $stream.ReadTimeout = 20000
        $req = Read-Request $stream
        if ($null -eq $req) { continue }
        $auth = [string]$req.headers["authorization"]
        if ($auth -ne "Bearer $Token") { Send-Json $stream 401 "Unauthorized" '{"error":"unauthorized"}'; continue }
        $path = [string]$req.path
        if ($req.method -eq "GET" -and $path -eq "/apps") {
            Send-Json $stream 200 "OK" (Get-AppsJson)
        } elseif ($req.method -eq "GET" -and $path -match '^/apps/([a-z][a-z0-9]{0,20})/page$') {
            $page = Join-Path $Root "pages\$($Matches[1])\page.html"
            if (-not (Test-Path -LiteralPath $page)) { Send-Json $stream 404 "Not Found" '{"error":"not found"}'; continue }
            $html = $Utf8.GetBytes((Read-Utf8Text $page))
            $head = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: text/html; charset=utf-8`r`nContent-Length: $($html.Length)`r`nConnection: close`r`n`r`n")
            $stream.Write($head, 0, $head.Length)
            $stream.Write($html, 0, $html.Length)
        } elseif ($req.method -eq "POST" -and $path -match '^/apps/([a-z][a-z0-9]{0,20})/delete$') {
            Remove-StoredApp $Matches[1]
            Send-Json $stream 200 "OK" '{"ok":true}'
        } elseif ($req.method -eq "POST" -and $path -match '^/apps/([a-z][a-z0-9]{0,20})/continue$') {
            if (Test-OrderBusy) { Send-Json $stream 409 "Busy" '{"error":"busy"}'; continue }
            $slug = $Matches[1]
            $page = Join-Path $Root "pages\$slug\page.html"
            if (-not (Test-Path -LiteralPath $page)) { Send-Json $stream 404 "Not Found" '{"error":"not found"}'; continue }
            $posted = $req.body | ConvertFrom-Json
            $note = ""
            if ($posted.PSObject.Properties.Name -contains "note") { $note = [string]$posted.note }
            $noteSafe = $note.Replace('\', '\\').Replace('"', '\"').Replace("`r", "").Replace("`n", " ")
            $phoneJson = "{}"
            if ($posted.phone) { $phoneJson = ($posted.phone | ConvertTo-Json -Compress -Depth 6) }
            $idBytes = New-Object byte[] 4
            [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($idBytes)
            $id = (($idBytes | ForEach-Object { $_.ToString("x2") }) -join "")
            $dir = Join-Path $Root "data\orders\$id"
            New-Item -ItemType Directory -Force -Path $dir | Out-Null
            [IO.File]::WriteAllText((Join-Path $dir "request.json"), "{`"description`":`"$noteSafe`",`"phone`":$phoneJson}", $Utf8)
            [IO.File]::WriteAllText((Join-Path $dir "chosen-page.html"), (Read-Utf8Text $page), $Utf8)
            [IO.File]::WriteAllText((Join-Path $dir "note.txt"), $note, $Utf8)
            [IO.File]::WriteAllText((Join-Path $dir "slug.txt"), $slug, $Utf8)
            $metaPath = Join-Path $Root "data\apps\$slug\meta.json"
            $kept = "App"
            if (Test-Path -LiteralPath $metaPath) {
                $meta = Read-Utf8Text $metaPath | ConvertFrom-Json
                if ($meta.label) { $kept = [string]$meta.label }
            }
            [IO.File]::WriteAllText((Join-Path $dir "label.txt"), $kept, $Utf8)
            $keptSafe = $kept.Replace('\', '\\').Replace('"', '\"')
            [IO.File]::WriteAllText((Join-Path $dir "names.json"), "[`"$keptSafe`"]", $Utf8)
            [IO.File]::WriteAllText((Join-Path $dir "state.json"), '{"state":"fixing","error":"","slug":""}', $Utf8)
            Start-Worker $id "fix"
            Send-Json $stream 200 "OK" ("{`"id`":`"$id`",`"state`":`"fixing`"}")
        } elseif ($req.method -eq "GET" -and $path -eq "/orders/open") {
            Send-Json $stream 200 "OK" (Get-OpenOrderJson)
        } elseif ($req.method -eq "POST" -and $path -eq "/orders") {
            if (Test-OrderBusy) { Send-Json $stream 409 "Busy" '{"error":"busy"}'; continue }
            $idBytes = New-Object byte[] 4
            [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($idBytes)
            $id = (($idBytes | ForEach-Object { $_.ToString("x2") }) -join "")
            $dir = Join-Path $Root "data\orders\$id"
            New-Item -ItemType Directory -Force -Path $dir | Out-Null
            [IO.File]::WriteAllText((Join-Path $dir "request.json"), [string]$req.body, $Utf8)
            [IO.File]::WriteAllText((Join-Path $dir "state.json"), '{"state":"designing","error":"","slug":""}', $Utf8)
            Start-Worker $id "designs"
            Send-Json $stream 200 "OK" ("{`"id`":`"$id`",`"state`":`"designing`"}")
        } elseif ($path -match '^/orders/([0-9a-f]{8})$' -and $req.method -eq "GET") {
            $dir = Join-Path $Root "data\orders\$($Matches[1])"
            $state = Read-Utf8Text (Join-Path $dir "state.json") | ConvertFrom-Json
            if ($state.state -eq "choosing" -and (Test-Path -LiteralPath (Join-Path $dir "designs.json"))) {
                $designs = (Read-Utf8Text (Join-Path $dir "designs.json")).Trim()
                $label = (Read-LauncherName $dir).Replace('\', '\\').Replace('"', '\"')
                $names = Get-NamesJson $dir $label
                Send-Json $stream 200 "OK" ("{`"state`":`"choosing`",`"label`":`"$label`",`"names`":$names,`"designs`":$designs}")
            } elseif ($state.state -eq "ready") {
                Send-Json $stream 200 "OK" (ConvertTo-JsonLine @{ state = "ready"; slug = [string]$state.slug })
            } elseif ($state.state -eq "failed" -and (Test-Path -LiteralPath (Join-Path $dir "designs.json"))) {
                $designs = (Read-Utf8Text (Join-Path $dir "designs.json")).Trim()
                $label = (Read-LauncherName $dir).Replace('\', '\\').Replace('"', '\"')
                $err = ([string]$state.error).Replace('\', '\\').Replace('"', '\"')
                Send-Json $stream 200 "OK" ("{`"state`":`"failed`",`"error`":`"$err`",`"label`":`"$label`",`"designs`":$designs}")
            } else {
                Send-Json $stream 200 "OK" (ConvertTo-JsonLine @{ state = [string]$state.state; error = [string]$state.error })
            }
        } elseif ($path -match '^/orders/([0-9a-f]{8})/(choose|more)$' -and $req.method -eq "POST") {
            $id = $Matches[1]
            $mode = if ($Matches[2] -eq "choose") { "build" } else { "more" }
            $dir = Join-Path $Root "data\orders\$id"
            $posted = $req.body | ConvertFrom-Json
            $index = [int]$posted.index
            if ($mode -eq "build") {
                # The person may have edited the launcher name or picked an icon color.
                if ($posted.PSObject.Properties.Name -contains "name") {
                    $chosenName = ([string]$posted.name).Trim()
                    if ($chosenName -match '^[\p{L}\p{N} ]{1,30}$') {
                        [IO.File]::WriteAllText((Join-Path $dir "label.txt"), $chosenName, $Utf8)
                    }
                }
                $iconIndex = -1
                if ($posted.PSObject.Properties.Name -contains "color") {
                    [void][int]::TryParse([string]$posted.color, [ref]$iconIndex)
                }
                if ($iconIndex -ge 0 -and $iconIndex -le 5) {
                    [IO.File]::WriteAllText((Join-Path $dir "icon.txt"), "$iconIndex", $Utf8)
                }
                [IO.File]::WriteAllText((Join-Path $dir "chosen.txt"), "$index", $Utf8)
                # Mark the build before the worker starts, so the phone does not
                # read the old "choosing" and stop waiting.
                [IO.File]::WriteAllText((Join-Path $dir "state.json"), '{"state":"building","error":"","slug":""}', $Utf8)
            } else {
                $designs = Read-Utf8Text (Join-Path $dir "designs.json") | ConvertFrom-Json
                [IO.File]::WriteAllText((Join-Path $dir "chosen-page.html"), [string]@($designs)[$index].page, $Utf8)
                $note = ""
                if ($posted.PSObject.Properties.Name -contains "note") { $note = [string]$posted.note }
                [IO.File]::WriteAllText((Join-Path $dir "note.txt"), $note, $Utf8)
                [IO.File]::WriteAllText((Join-Path $dir "state.json"), '{"state":"designing","error":"","slug":""}', $Utf8)
            }
            Start-Worker $id $mode
            Send-Json $stream 200 "OK" '{"ok":true}'
        } elseif ($path -match '^/apps/([a-z][a-z0-9]{0,20})/apk$' -and $req.method -eq "GET") {
            # An app removed from the phone can be installed again from the copy on the computer.
            $apk = Join-Path $Root "data\apps\$($Matches[1])\app.apk"
            if (-not (Test-Path -LiteralPath $apk)) { Send-Json $stream 404 "Not Found" '{"error":"not found"}'; continue }
            $bytes = [IO.File]::ReadAllBytes($apk)
            $head = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: application/vnd.android.package-archive`r`nContent-Length: $($bytes.Length)`r`nConnection: close`r`n`r`n")
            $stream.Write($head, 0, $head.Length)
            $stream.Write($bytes, 0, $bytes.Length)
        } elseif ($path -match '^/orders/([0-9a-f]{8})/apk$' -and $req.method -eq "GET") {
            $dir = Join-Path $Root "data\orders\$($Matches[1])"
            $state = Read-Utf8Text (Join-Path $dir "state.json") | ConvertFrom-Json
            $apk = Join-Path $Root "data\apps\$($state.slug)\app.apk"
            $bytes = [IO.File]::ReadAllBytes($apk)
            $head = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: application/vnd.android.package-archive`r`nContent-Length: $($bytes.Length)`r`nConnection: close`r`n`r`n")
            $stream.Write($head, 0, $head.Length)
            $stream.Write($bytes, 0, $bytes.Length)
        } else {
            Send-Json $stream 404 "Not Found" '{"error":"not found"}'
        }
    } catch {
        Write-Output $_.Exception.Message
    } finally {
        $client.Close()
    }
}
