# Serves built APKs on this PC, on port 8770.
# home-llm already uses 8765. This process is separate and has no API token:
# the browser cannot send one. The path is 128 random bits, and nothing is listed.
# Usage: powershell -File scripts\serve-apk.ps1

$ErrorActionPreference = "Stop"
$Root = Resolve-Path (Join-Path $PSScriptRoot "..")
$Port = 8770

function Load-Tokens {
    $map = @{}
    $apps = Join-Path $Root "data\apps"
    if (-not (Test-Path $apps)) { return $map }
    Get-ChildItem -Path $apps -Directory | ForEach-Object {
        $metaPath = Join-Path $_.FullName "meta.json"
        $apkPath = Join-Path $_.FullName "app.apk"
        if (-not (Test-Path $metaPath) -or -not (Test-Path $apkPath)) { return }
        $meta = Get-Content -Path $metaPath -Raw | ConvertFrom-Json
        $id = [string]$meta.downloadId
        if ($id -match '^[0-9a-f]{32}$') { $map[$id] = $apkPath }
    }
    return $map
}

function Send-Response($stream, [int]$Status, [string]$Reason, [byte[]]$Body, [string]$ContentType) {
    $header = "HTTP/1.1 $Status $Reason`r`nContent-Type: $ContentType`r`nContent-Length: $($Body.Length)`r`nConnection: close`r`n`r`n"
    $head = [Text.Encoding]::ASCII.GetBytes($header)
    $stream.Write($head, 0, $head.Length)
    if ($Body.Length -gt 0) { $stream.Write($Body, 0, $Body.Length) }
}

function Read-RequestPath($stream) {
    $stream.ReadTimeout = 5000
    $reader = New-Object System.IO.StreamReader($stream, [Text.Encoding]::ASCII, $false, 1024, $true)
    $request = $reader.ReadLine()
    if (-not $request) { return $null }
    # Drop the rest of the header. The body is not used.
    while ($true) {
        $line = $reader.ReadLine()
        if ($null -eq $line -or $line -eq "") { break }
    }
    $parts = $request.Split(" ")
    if ($parts.Length -lt 2 -or $parts[0] -ne "GET") { return $null }
    return $parts[1]
}

$tokens = Load-Tokens
if ($tokens.Count -eq 0) { Write-Error "No built app with a download id. Run scripts\build-app.ps1 first."; exit 1 }

try {
    New-NetFirewallRule -DisplayName "app-on-tap 8770" -Direction Inbound -Protocol TCP -LocalPort $Port -Action Allow -Profile Private -ErrorAction Stop | Out-Null
    Write-Output "Firewall allows inbound TCP $Port on private networks."
} catch {
    Write-Output "Could not add a firewall rule (this window is probably not elevated). If the phone cannot connect, allow TCP $Port on private networks."
}

$listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Any, $Port)
$listener.Start()
Write-Output "Listening on port $Port. Folders are not listed."
Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notlike "127.*" -and $_.PrefixOrigin -ne "WellKnown" } | ForEach-Object {
    foreach ($id in $tokens.Keys) {
        Write-Output ("http://{0}:{1}/dl/{2}" -f $_.IPAddress, $Port, $id)
    }
}

while ($true) {
    $client = $listener.AcceptTcpClient()
    try {
        $stream = $client.GetStream()
        $path = Read-RequestPath $stream
        $token = $null
        if ($path -match '^/dl/([0-9a-f]{32})$') { $token = $Matches[1] }
        if ($token -and $tokens.ContainsKey($token)) {
            $bytes = [System.IO.File]::ReadAllBytes($tokens[$token])
            Send-Response $stream 200 "OK" $bytes "application/vnd.android.package-archive"
            Write-Output "served"
        } else {
            Send-Response $stream 404 "Not Found" ([byte[]]@()) "text/plain"
            Write-Output "miss"
        }
    } catch {
        Write-Output "miss"
    } finally {
        $client.Close()
    }
}
