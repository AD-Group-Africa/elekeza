# ============================================================
# Push-Sprint2.ps1  (final — safe under PowerShell 5.1)
# ============================================================
$ErrorActionPreference = 'Continue'

$BranchName = 'audit/sprint-2-payment-security'
$ZipName    = 'payment-security-sprint-2-claude-audit.zip'
$ZipOutDir  = Join-Path $env:USERPROFILE 'audit-zips'
$CommitMsg  = 'feat: complete payment security sprint 2'

# Helper: run git quietly, return exit code (never throws on stderr warnings)
function Invoke-Git {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$GitArgs)
    $output = & git @GitArgs 2>&1
    $code   = $LASTEXITCODE
    if ($output) {
        $output | ForEach-Object {
            if ($_ -is [System.Management.Automation.ErrorRecord]) {
                Write-Host ("  " + $_.Exception.Message) -ForegroundColor DarkYellow
            } else {
                Write-Host ("  " + $_) -ForegroundColor DarkGray
            }
        }
    }
    return $code
}

$Sprint2Globs = @(
    'docs/PAYMENT-SECURITY-SPRINT-2-BASELINE.md'
    'docs/PAYMENT-V18-POSTGRES-VALIDATION.md'
    'docs/PAYMENT-DARAJA-SANDBOX-VERIFICATION.md'
    'docs/PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md'
    'docs/PAYMENT-EVENT-AUDIT.md'
    'docs/PAYMENT-SECURITY-SPRINT-2-REPORT.md'
    'backend/src/main/kotlin/com/elekeza/backend/payments/'
    'backend/src/main/kotlin/com/elekeza/backend/finance/'
    'backend/src/main/resources/db/migration/V18__payment_integrity.sql'
    'backend/src/test/kotlin/com/elekeza/backend/payments/'
    'backend/src/test/kotlin/com/elekeza/backend/governance/'
    'infrastructure/nginx/templates/nginx.conf.template'
    'docs/GOVERNANCE-DECISION-REGISTER.md'
    'docs/GOVERNANCE-HIERARCHY-SPEC.md'
    'docs/GOVERNANCE-REGRESSION-REVIEW-2026-10-16.md'
    'docs/INTEGRATION-READINESS-REPORT-2026-10-16.md'
    'docs/PAYMENT-SECURITY-REMEDIATION-2026-10-16.md'
    'docs/PRIVILEGED-ACCESS-AUDIT-2026-10-16.md'
    'docs/RELEASE-ASSURANCE-REVIEW-2026-10-16.md'
    'docs/AUDIT_2026-10-15_FINAL_PILOT_READINESS.md'
)

$ExcludeFromCommit = @(
    'frontend/public/sw.js'
    'frontend/src/app/super-admin/page.tsx'
    'Push-Sprint2.ps1'
    'backend/flyway-validation'
)

$RepoRoot = (git rev-parse --show-toplevel).Trim()
Set-Location $RepoRoot
Write-Host "`n=== Repo: $RepoRoot ===`n" -ForegroundColor Cyan

# ---------- PHASE 1: INSPECT ----------
Write-Host "--- PHASE 1: Inspection ---" -ForegroundColor Yellow
git branch --show-current
git rev-parse HEAD
Write-Host "`n-- git status --short --"; git status --short
Write-Host "`n-- remotes --"; git remote -v | ForEach-Object { $_ -replace '://[^@]+@','://<redacted>@' }

Read-Host "`nReview. Press ENTER to continue, Ctrl+C to abort" | Out-Null

# ---------- PHASE 2: BRANCH ----------
Write-Host "`n--- PHASE 2: Branch ---" -ForegroundColor Yellow
$local  = git branch --list $BranchName
$remote = git branch -r --list "*/$BranchName"
if ($local) {
    Invoke-Git checkout $BranchName | Out-Null
} elseif ($remote) {
    Invoke-Git checkout -b $BranchName --track "origin/$BranchName" | Out-Null
} else {
    Invoke-Git checkout -b $BranchName | Out-Null
}

# ---------- PHASE 3: STAGE ----------
Write-Host "`n--- PHASE 3: Stage ---" -ForegroundColor Yellow
foreach ($g in $Sprint2Globs) {
    $code = Invoke-Git add -- $g
    if ($code -eq 0) {
        Write-Host "  staged: $g" -ForegroundColor Green
    } else {
        Write-Host "  skip (not found): $g" -ForegroundColor DarkYellow
    }
}

# Unstage anything on the exclusion list that got pulled in via directory globs
foreach ($e in $ExcludeFromCommit) {
    Invoke-Git restore --staged -- $e | Out-Null
}

$Staged = @(git diff --cached --name-only)
if ($Staged.Count -eq 0) {
    Write-Host "`nNothing staged. Aborting." -ForegroundColor Red
    exit 1
}

Write-Host "`n-- Staged files ($($Staged.Count)) --" -ForegroundColor Cyan
$Staged | ForEach-Object { Write-Host "  $_" }
Write-Host "`n-- Staged stat --"; git diff --cached --stat

$confirm = Read-Host "`nConfirm every staged file belongs to Sprint 2 / current work (y/yes)"
if ($confirm -notmatch '^(y|yes)$') {
    Write-Host "Aborted. Nothing committed." -ForegroundColor Red
    exit 1
}

# ---------- PHASE 4: SECRETS SCAN ----------
Write-Host "`n--- PHASE 4: Secret scan on staged files ---" -ForegroundColor Yellow
$patterns = @(
    'BEGIN PRIVATE KEY','BEGIN RSA PRIVATE KEY','AKIA[0-9A-Z]{16}',
    'sk_live_','sk_test_','password\s*=\s*["''][^"'']+','secret\s*=\s*["''][^"'']+',
    'Bearer\s+[A-Za-z0-9\-\._~+/]+=*','api[_-]?key\s*=\s*["''][^"'']+'
)
$hits = @()
foreach ($f in $Staged) {
    if (-not (Test-Path $f)) { continue }
    foreach ($p in $patterns) {
        $m = Select-String -Path $f -Pattern $p -AllMatches -ErrorAction SilentlyContinue
        if ($m) { $hits += [pscustomobject]@{ File=$f; Pattern=$p; Line=$m.Line.Trim() } }
    }
}
if ($hits.Count -gt 0) {
    Write-Host "`nPOSSIBLE SECRETS — DO NOT COMMIT:" -ForegroundColor Red
    $hits | ForEach-Object { Write-Host ("  {0} :: {1} :: {2}" -f $_.File,$_.Pattern,$_.Line) }
    Read-Host "Fix and re-run, or press ENTER to abort"
    exit 1
}
Write-Host "No secret patterns detected in staged files." -ForegroundColor Green

# ---------- PHASE 5: COMMIT + PUSH ----------
Write-Host "`n--- PHASE 5: Commit and push ---" -ForegroundColor Yellow
$push = Read-Host "Commit and push to origin/$BranchName? (y/yes)"
if ($push -notmatch '^(y|yes)$') {
    Write-Host "Aborted. Staged changes preserved." -ForegroundColor Red
    exit 1
}

$commitCode = Invoke-Git commit -m $CommitMsg
if ($commitCode -ne 0) {
    Write-Host "`nCommit FAILED (exit $commitCode). Nothing pushed." -ForegroundColor Red
    exit 1
}

$sha = (git rev-parse HEAD).Trim()

$pushCode = Invoke-Git push -u origin $BranchName
if ($pushCode -ne 0) {
    Write-Host "`nPush FAILED (exit $pushCode). Local commit $sha preserved on $BranchName." -ForegroundColor Red
    Write-Host "Fix auth/branch-protection, then run: git push -u origin $BranchName" -ForegroundColor Yellow
    exit 1
}
Write-Host "`nPUSHED: $sha -> origin/$BranchName" -ForegroundColor Green

# ---------- PHASE 6: ZIP ----------
Write-Host "`n--- PHASE 6: Build sanitised ZIP ---" -ForegroundColor Yellow
New-Item -ItemType Directory -Force -Path $ZipOutDir | Out-Null
$ZipPath  = Join-Path $ZipOutDir $ZipName
$StageDir = Join-Path $env:TEMP ("audit-stage-" + (Get-Date -Format 'yyyyMMddHHmmss'))
if (Test-Path $StageDir) { Remove-Item -Recurse -Force $StageDir }
New-Item -ItemType Directory -Force -Path $StageDir | Out-Null

$ExcludeDirs = @('.git','node_modules','.next','build','dist','target','out','.gradle','.idea','.vscode','__pycache__','.venv','venv','coverage','logs','tmp','uploads','.pytest_cache','.mypy_cache','flyway-validation')
$ExcludeFileGlobs = @('.env','.env.*','*.pem','*.key','*.pfx','*.jks','*.keystore','*.log','*.db','*.sqlite','*.sqlite3','*.zip','*.tar','*.gz','sw.js','Push-Sprint2.ps1')

$Files = Get-ChildItem -Path $RepoRoot -Recurse -File -Force | Where-Object {
    $rel = $_.FullName.Substring($RepoRoot.Length + 1).Replace('\','/')
    $parts = $rel -split '/'
    foreach ($d in $ExcludeDirs) { if ($parts -contains $d) { return $false } }
    foreach ($g in $ExcludeFileGlobs) { if ($_.Name -like $g) { return $false } }
    return $true
}
foreach ($f in $Files) {
    $rel = $f.FullName.Substring($RepoRoot.Length + 1)
    $dest = Join-Path $StageDir $rel
    $destDir = Split-Path $dest -Parent
    if (-not (Test-Path $destDir)) { New-Item -ItemType Directory -Force -Path $destDir | Out-Null }
    Copy-Item -LiteralPath $f.FullName -Destination $dest -Force
}
Write-Host "Staged $($Files.Count) files into temp dir."

$zipHits = Get-ChildItem -Path $StageDir -Recurse -File | Select-String -Pattern $patterns -AllMatches -ErrorAction SilentlyContinue
if ($zipHits) {
    Write-Host "SECRET PATTERNS IN ZIP STAGE — ABORTING" -ForegroundColor Red
    $zipHits | Select-Object -First 20 | ForEach-Object { Write-Host ("  {0}:{1} :: {2}" -f $_.Path,$_.LineNumber,$_.Line.Trim()) }
    exit 1
}

if (Test-Path $ZipPath) { Remove-Item -Force $ZipPath }
Compress-Archive -Path (Join-Path $StageDir '*') -DestinationPath $ZipPath -CompressionLevel Optimal
$zipSizeMB = [math]::Round((Get-Item $ZipPath).Length / 1MB, 2)
Write-Host "`nZIP CREATED: $ZipPath ($zipSizeMB MB)" -ForegroundColor Green

# ---------- PHASE 7: REPORT ----------
Write-Host "`n=== FINAL REPORT ===" -ForegroundColor Cyan
Write-Host "Branch:         $BranchName"
Write-Host "Commit SHA:     $sha"
Write-Host "ZIP path:       $ZipPath"
Write-Host "ZIP size:       $zipSizeMB MB"
Write-Host "ZIP file count: $($Files.Count)"
Write-Host "`n-- Remaining unstaged work (preserved) --"; git status --short
Write-Host "`nNext: upload ZIP to Claude, paste the audit prompt."