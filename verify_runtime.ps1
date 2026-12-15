<#
  Runtime verification for entropy_tech mixins.

  Why: the GameTest env differs from the real pack, so "applied in GameTest" does
  not prove "applied in game". This script reads the real client log and checks:
    1. which entropy_tech jar was actually loaded;
    2. every declared mixin was applied;
    3. no mixin injection failure / startup crash;
    4. no entropy_tech WARN/ERROR.

  The mixin list is read from src/main/resources/entropy_tech*.mixins.json —
  NEVER hardcode it here again. The old hardcoded list drifted out of sync and
  reported five phantom MISSING lines on every run. Both configs are read:
  entropy_tech.mixins.json (required) and entropy_tech_extendedae.mixins.json
  (required=false — only a WARN when that optional mod is absent).

  Usage: launch the game once (main menu is enough), then run
         verify_runtime.cmd  (double-click)
         or: powershell -NoProfile -ExecutionPolicy Bypass -File verify_runtime.ps1 -Version 0.15.0
#>
param(
    [string]$Version = '',
    [string]$LogPath = 'D:\.minecraft\versions\Antr开发\logs\debug.log'
)

$ErrorActionPreference = 'Stop'

# ---- 1. 期望的 mixin 表：以 mixins.json 为准，避免脚本与配置漂移 ------------
$configDir = Join-Path $PSScriptRoot 'src\main\resources'
$configs = @(Get-ChildItem -Path $configDir -Filter 'entropy_tech*.mixins.json' -ErrorAction SilentlyContinue)
if ($configs.Count -eq 0) {
    Write-Host "MIXIN CONFIG NOT FOUND under $configDir" -ForegroundColor Red
    Write-Host "  (run this from the repo root so the list can be resolved)" -ForegroundColor DarkGray
    exit 3
}

$entries = @()
foreach ($c in $configs) {
    $data = Get-Content -Raw -LiteralPath $c.FullName | ConvertFrom-Json
    $required = ($data.required -ne $false)
    foreach ($m in @($data.mixins)) {
        $entries += [pscustomobject]@{ Name = $m; Required = $required; Config = $c.Name }
    }
}
$requiredMixins = @($entries | Where-Object { $_.Required })
$optionalMixins = @($entries | Where-Object { -not $_.Required })

if (-not (Test-Path -LiteralPath $LogPath)) {
    Write-Host "LOG NOT FOUND: $LogPath" -ForegroundColor Red
    Write-Host "  pass -LogPath <path> if the instance lives somewhere else" -ForegroundColor DarkGray
    exit 2
}
Write-Host "log: $LogPath" -ForegroundColor DarkGray
Write-Host ("mixin list: {0} required + {1} optional (from {2})" -f $requiredMixins.Count, $optionalMixins.Count, ($configs.Name -join ", ")) -ForegroundColor DarkGray
$lines = Get-Content -LiteralPath $LogPath

$fail = 0

Write-Host '=== 1. loaded jar ===' -ForegroundColor Cyan
$jarLine = $lines | Where-Object { $_ -match 'Found mod file "(entropy_tech-[^"]+)"' } | Select-Object -First 1
if (-not $jarLine) {
    Write-Host '  NOT FOUND - mod not installed?' -ForegroundColor Red; $fail++
} else {
    $loaded = [regex]::Match($jarLine, 'Found mod file "([^"]+)"').Groups[1].Value
    Write-Host "  $loaded"
    if ($Version) {
        if ($loaded -notmatch [regex]::Escape($Version)) {
            Write-Host "  EXPECTED $Version - game not restarted or jar not swapped" -ForegroundColor Red; $fail++
        }
    } else {
        Write-Host '  VERSION ASSERTION SKIPPED - pass -Version <x.y.z> to enforce it' -ForegroundColor Yellow
    }
}

function Test-Mixins($list, [bool]$required) {
    foreach ($m in $list) {
        $hit = $lines | Where-Object { $_ -match ("Mixing " + $m.Name + " ") } | Select-Object -First 1
        if ($hit) {
            Write-Host ('  {0,-40} OK' -f $m.Name) -ForegroundColor Green
        } elseif ($required) {
            Write-Host ('  {0,-40} MISSING - not effective' -f $m.Name) -ForegroundColor Red
            $script:fail++
        } else {
            Write-Host ('  {0,-40} absent (optional: {1})' -f $m.Name, $m.Config) -ForegroundColor DarkYellow
        }
    }
}

Write-Host ''
Write-Host '=== 2. mixin applied? ===' -ForegroundColor Cyan
Test-Mixins $requiredMixins $true
if ($optionalMixins.Count -gt 0) {
    Write-Host '  -- optional configs --' -ForegroundColor DarkGray
    Test-Mixins $optionalMixins $false
}

Write-Host ''
Write-Host '=== 3. mixin failure / crash ===' -ForegroundColor Cyan
$bad = $lines | Where-Object { $_ -match 'Mixin apply failed|InjectionError|Failed to inject|A mod crashed' }
if ($bad) { $bad | Select-Object -First 8 | ForEach-Object { Write-Host "  $_" -ForegroundColor Red }; $fail++ }
else { Write-Host '  none' -ForegroundColor Green }

Write-Host ''
Write-Host '=== 4. entropy_tech WARN/ERROR ===' -ForegroundColor Cyan
$warn = $lines | Where-Object { $_ -match 'entropy_tech' -and $_ -match '/(WARN|ERROR)/' }
if ($warn) { $warn | Select-Object -First 10 | ForEach-Object { Write-Host "  $_" -ForegroundColor Yellow } }
else { Write-Host '  none' -ForegroundColor Green }

Write-Host ''
if ($fail -eq 0) {
    Write-Host 'RESULT: ALL PASS - proceed to manual in-game checks' -ForegroundColor Green
} else {
    Write-Host "RESULT: $fail CHECK(S) FAILED - fix before testing features" -ForegroundColor Red
}
exit $fail