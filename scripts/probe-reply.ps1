# One-off look at the saved model reply. Does not call OpenRouter.
$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$statePath = Join-Path $Root "data\orders\e7a4fea2\state.json"
$state = [IO.File]::ReadAllText($statePath, [Text.UTF8Encoding]::new($false)) | ConvertFrom-Json
$err = [string]$state.error
$mark = $err.IndexOf("(17051): ")
if ($mark -lt 0) { throw "saved error has no reply" }
$json = $err.Substring($mark + "(17051): ".Length)
Write-Output ("LEN=" + $json.Length + " HEAD=" + $json.Substring(0, 1))
$pos = 17051
for ($i = $pos - 12; $i -le $pos + 4; $i++) {
    Write-Output ("AT " + $i + " CODE " + [int]$json[$i] + " [" + $json[$i] + "]")
}
$fixes = 0
$parsed = $null
for ($try = 0; $try -lt 6; $try++) {
    try {
        $parsed = $json | ConvertFrom-Json
        break
    } catch {
        $message = [string]$_.Exception.Message
        $pos = -1
        if ($message -match '\((\d+)\)') { $pos = [int]$Matches[1] }
        # The reported index sits a couple of characters after the raw quote.
        $quote = -1
        $from = [Math]::Min($pos, $json.Length - 1)
        for ($i = $from; $i -ge [Math]::Max(0, $pos - 8); $i--) {
            if ($json[$i] -eq '"' -and ($i -eq 0 -or $json[$i - 1] -ne '\')) {
                $quote = $i
                break
            }
        }
        $canFix = $quote -ge 0
        Write-Output ("TRY=" + $try + " POS=" + $pos + " FIX=" + $canFix)
        if (-not $canFix) { throw "could not read the answer" }
        $json = $json.Insert($quote, '\')
        $fixes++
    }
}
Write-Output ("FIXES=" + $fixes + " COUNT=" + @($parsed.designs).Count)
foreach ($d in @($parsed.designs)) {
    $page = [string]$d.page
    $hasTap = ($page -match 'Tap\.load' -and $page -match 'Tap\.save')
    $remote = ($page -match '(?i)(src|href)\s*=\s*[''"]https?:')
    Write-Output ($d.name + " len=" + $page.Length + " tap=" + $hasTap + " remote=" + $remote)
}
