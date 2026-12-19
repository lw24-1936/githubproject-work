$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $root 'backend')
try { mvn -q test } finally { Pop-Location }
Push-Location (Join-Path $root 'frontend')
try { if (-not (Test-Path -LiteralPath 'node_modules')) { npm ci }; npm run build } finally { Pop-Location }
Write-Host 'Backend tests and frontend production build passed.'
