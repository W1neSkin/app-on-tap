# The model put real line breaks inside JavaScript quotes, so the notes never draw.
# This rewrites the saved pages. It does not call OpenRouter.
$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$Dir = Join-Path $Root "data\orders\e7a4fea2"
$Utf8 = New-Object System.Text.UTF8Encoding $false

function Repair-JsStrings([string]$Code) {
    # Only a single-quoted string that runs onto the next line is a break.
    # Other newlines are real script lines and must stay newlines.
    $lines = $Code -split "`n", -1
    $out = New-Object System.Text.StringBuilder
    $pending = $null
    foreach ($line in $lines) {
        $piece = if ($null -eq $pending) { $line.TrimEnd("`r") } else { $pending + '\n' + $line.TrimEnd("`r") }
        $quotes = 0
        $escape = $false
        foreach ($ch in $piece.ToCharArray()) {
            if ($escape) { $escape = $false; continue }
            if ($ch -eq '\') { $escape = $true; continue }
            if ($ch -eq "'") { $quotes++ }
        }
        if ($quotes % 2 -eq 1) {
            $pending = $piece
        } else {
            if ($out.Length -gt 0) { [void]$out.Append("`n") }
            [void]$out.Append($piece)
            $pending = $null
        }
    }
    if ($null -ne $pending) {
        if ($out.Length -gt 0) { [void]$out.Append("`n") }
        [void]$out.Append($pending)
    }
    return $out.ToString()
}

function Repair-Page([string]$Html) {
    $startTag = "<script>"
    $endTag = "</script>"
    $pos = 0
    $out = New-Object System.Text.StringBuilder
    while ($true) {
        $start = $Html.IndexOf($startTag, $pos)
        if ($start -lt 0) {
            [void]$out.Append($Html.Substring($pos))
            break
        }
        [void]$out.Append($Html.Substring($pos, $start - $pos))
        $codeStart = $start + $startTag.Length
        $end = $Html.IndexOf($endTag, $codeStart)
        if ($end -lt 0) { throw "script tag is not closed" }
        [void]$out.Append($startTag)
        [void]$out.Append((Repair-JsStrings $Html.Substring($codeStart, $end - $codeStart)))
        [void]$out.Append($endTag)
        $pos = $end + $endTag.Length
    }
    return $out.ToString()
}

$replyPath = Join-Path $Dir "model-reply.txt"
if (-not (Test-Path -LiteralPath $replyPath)) { throw "saved model reply is missing" }
$json = [IO.File]::ReadAllText($replyPath, $Utf8)
if ($json.Length -gt 0 -and [int][char]$json[0] -eq 0xFEFF) { $json = $json.Substring(1) }
$start = $json.IndexOf("{")
$end = $json.LastIndexOf("}")
$json = $json.Substring($start, $end - $start + 1)
for ($try = 0; $try -lt 6; $try++) {
    try {
        $parsed = $json | ConvertFrom-Json
        break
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
        if ($quote -lt 0) { throw "could not read the saved reply" }
        $json = $json.Insert($quote, '\')
    }
}
if (-not $parsed -or -not $parsed.designs) { throw "could not read the saved reply" }
$pieces = @()
$n = 0
foreach ($design in @($parsed.designs)) {
    $n++
    $page = Repair-Page ([string]$design.page)
    [IO.File]::WriteAllText((Join-Path $Dir "page-$n.html"), $page, $Utf8)
    $item = @{ name = [string]$design.name; page = $page }
    $pieces += ($item | ConvertTo-Json -Depth 4 -Compress)
    $broken = ([regex]::Matches($page, "<script>[\s\S]*?</script>")).Value -match "'[^'\r\n]*\r?\n"
    Write-Output ($design.name + " broken=" + [bool]$broken)
}
[IO.File]::WriteAllText((Join-Path $Dir "designs.json"), ("[" + ($pieces -join ",") + "]"), $Utf8)
