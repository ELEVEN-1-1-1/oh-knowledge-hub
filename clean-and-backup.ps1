# OH Knowledge Hub - Backup & Clean Script
# Run from the project root (oh-knowledge-hub). Double-click clean-and-backup.bat
# Result: personal data backed up + a clean project copy without personal info.

$ErrorActionPreference = 'Stop'

$SRC    = Split-Path -Parent $MyInvocation.MyCommand.Path
$BACKUP = 'D:\oh-knowledge-hub-data-backup'
$CLEAN  = 'D:\oh-knowledge-hub-clean'
$FE     = 'C:\dev\oh-knowledge-hub-frontend'
$FE_CLEAN = 'D:\oh-knowledge-hub-clean-frontend'

Write-Host '[1/4] Backing up personal data (data dir) ->' $BACKUP
if (Test-Path (Join-Path $SRC 'data')) {
    robocopy (Join-Path $SRC 'data') $BACKUP /E /NFL /NDL /NJH /NJS | Out-Null
}

Write-Host '[2/4] Copying clean backend copy ->' $CLEAN
robocopy $SRC $CLEAN /E /XD data target .idea .git /XF *.log test.txt /NFL /NDL /NJH /NJS | Out-Null

Write-Host '      Copying clean frontend copy ->' $FE_CLEAN
if (Test-Path $FE) {
    robocopy $FE $FE_CLEAN /E /XD node_modules dist /NFL /NDL /NJH /NJS | Out-Null
}

Write-Host '[3/4] Stripping personal info from the clean copy'

# 1) application-dev.yml: user path -> relative path
$yml = Join-Path $CLEAN 'src\main\resources\application-dev.yml'
if (Test-Path $yml) {
    $c = [System.IO.File]::ReadAllText($yml, [System.Text.Encoding]::UTF8)
    $c = $c -replace 'path: C:/Users/[^/]+/Desktop/OH-WorkSpace/oh-knowledge-hub/data/pool', 'path: data/pool'
    [System.IO.File]::WriteAllText($yml, $c, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host '      patched: application-dev.yml (pool path)'
}

# 2) WhisperService.java: hardcoded user path -> env var
$w = Join-Path $CLEAN 'src\main\java\com\oh\knowledgehub\service\voice\WhisperService.java'
if (Test-Path $w) {
    $c = [System.IO.File]::ReadAllText($w, [System.Text.Encoding]::UTF8)
    $c = $c -replace '"C:/Users/[^/]+/Desktop/OH-WorkSpace/whisper_transcribe.py"', 'System.getenv("WHISPER_SCRIPT_PATH")'
    [System.IO.File]::WriteAllText($w, $c, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host '      patched: WhisperService.java (script path -> env var)'
}

# 3) remove migration helper with hardcoded path
$mig = Join-Path $CLEAN 'docs\gen-migrate-sql.ps1'
if (Test-Path $mig) {
    Remove-Item $mig -Force
    Write-Host '      removed: docs\gen-migrate-sql.ps1'
}

# 4) log files are excluded by robocopy (/XF *.log); ensure none leaked
Get-ChildItem $CLEAN -Recurse -Include *.log -File -ErrorAction SilentlyContinue | Remove-Item -Force -ErrorAction SilentlyContinue

Write-Host '[4/4] Done.'
Write-Host '  Backed up :' $BACKUP
Write-Host '  Clean copy:' $CLEAN
Write-Host '  Frontend  :' $FE_CLEAN
Write-Host '  Note: MySQL database is NOT in this folder.'
Write-Host '        Back it up yourself if needed (mysqldump).'
Write-Host ''
pause
