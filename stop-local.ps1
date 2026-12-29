# Arrete uniquement les services lances par start-local.ps1. La base reste demarree.
Set-Location $PSScriptRoot
if (-not (Test-Path logs\pids.txt)) { Write-Host 'Aucun service lance par start-local.ps1.'; exit 0 }
foreach ($id in Get-Content logs\pids.txt) {
    $p = Get-Process -Id $id -ErrorAction SilentlyContinue
    if ($p -and $p.ProcessName -eq 'java') { Stop-Process -Id $id -Force; Write-Host "Service $id arrete" }
}
Remove-Item logs\pids.txt
