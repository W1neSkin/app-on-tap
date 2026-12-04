# Replay the saved model reply through the worker. Does not call OpenRouter.
$ErrorActionPreference = "Stop"
$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$dir = Join-Path $Root "data\orders\e7a4fea2"
$state = [IO.File]::ReadAllText((Join-Path $dir "state.json"), [Text.UTF8Encoding]::new($false)) | ConvertFrom-Json
$err = [string]$state.error
$mark = $err.IndexOf("(17051): ")
if ($mark -lt 0) { throw "saved reply is missing" }
$reply = Join-Path $dir "model-reply.txt"
[IO.File]::WriteAllText($reply, $err.Substring($mark + "(17051): ".Length), [Text.UTF8Encoding]::new($false))
& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot "run-order.ps1") -Id e7a4fea2 -Mode designs -Fixture $reply
if ($LASTEXITCODE -ne 0) { throw "replay failed" }
$done = [IO.File]::ReadAllText((Join-Path $dir "state.json"), [Text.UTF8Encoding]::new($false))
Write-Output $done
