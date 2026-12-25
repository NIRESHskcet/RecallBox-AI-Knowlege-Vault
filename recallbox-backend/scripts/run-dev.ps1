# Loads KEY=VALUE pairs from .env into the current PowerShell process, then starts the backend.
# Usage (from the project root):  .\scripts\run-dev.ps1
$envFile = Join-Path $PSScriptRoot "..\.env"
if (-not (Test-Path $envFile)) { Write-Error ".env not found. Copy .env.example to .env and fill it in."; exit 1 }
Get-Content $envFile | ForEach-Object {
  $line = $_.Trim()
  if ($line -eq "" -or $line.StartsWith("#")) { return }
  $i = $line.IndexOf("=")
  if ($i -lt 1) { return }
  $name = $line.Substring(0, $i).Trim()
  $value = $line.Substring($i + 1).Trim().Trim('"')
  Set-Item -Path "Env:$name" -Value $value
}
mvn spring-boot:run
