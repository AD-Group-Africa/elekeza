$ErrorActionPreference = 'Stop'
$RepoRoot  = (git rev-parse --show-toplevel).Trim()
$ZipOutDir = Join-Path $env:USERPROFILE 'audit-zips'
$ZipPath   = Join-Path $ZipOutDir 'payment-security-sprint-2-claude-audit.zip'
$StageDir  = Join-Path $env:TEMP ("audit-stage-" + (Get-Date -Format 'yyyyMMddHHmmss'))
New-Item -ItemType Directory -Force -Path $ZipOutDir, $StageDir | Out-Null

$ExcludeDirs = @(
    '.git','.gradle','.idea','.vscode','node_modules','.next','build','dist','target','out',
    '__pycache__','.venv','venv','coverage','logs','tmp','uploads','.pytest_cache','.mypy_cache',
    'flyway-validation','.cache','.turbo','.parcel-cache'
)

$IncludeExt = @(
    '.kt','.kts','.java','.groovy','.gradle','.properties','.xml','.yml','.yaml','.toml','.conf','.ini',
    '.ts','.tsx','.js','.jsx','.mjs','.cjs','.json','.html','.htm','.css','.scss','.sass','.less','.vue','.svelte',
    '.sql','.md','.txt','.sh','.bash','.ps1','.psm1','.bat','.cmd',
    '.prisma','.graphql','.gql','.proto','.thrift'
)

$IncludeNames = @(
    'Dockerfile','Dockerfile.dev','Dockerfile.prod',
    'docker-compose.yml','docker-compose.yaml',
    'Makefile','Jenkinsfile','Procfile',
    'README','LICENSE','NOTICE','CODEOWNERS'
)

$ExcludeNames = @(
    'package-lock.json','yarn.lock','pnpm-lock.yaml','gradle.lockfile',
    'composer.lock','Gemfile.lock','poetry.lock','Cargo.lock'
)

function Test-ShouldInclude {
    param([System.IO.FileInfo]$File)
    $name = $File.Name
    $ext  = $File.Extension.ToLower()
    if ($ExcludeNames -contains $name) { return $false }
    if ($IncludeExt   -contains $ext)  { return $true }
    if ($IncludeNames -contains $name) { return $true }
    if ($name -match '^\.env\.(example|sample|template)$') { return $true }
    return $false
}

$AllFiles = Get-ChildItem -Path $RepoRoot -Recurse -File -Force | Where-Object {
    $rel   = $_.FullName.Substring($RepoRoot.Length + 1).Replace('\','/')
    $parts = $rel -split '/'
    foreach ($d in $ExcludeDirs) { if ($parts -contains $d) { return $false } }
    if ($_.Length -gt 5MB) { return $false }
    return $true
}

$Files = $AllFiles | Where-Object { Test-ShouldInclude $_ }
$totalMB = [math]::Round((($Files | Measure-Object Length -Sum).Sum / 1MB), 2)
Write-Host "Selected $($Files.Count) files, $totalMB MB total." -ForegroundColor Cyan

if ($totalMB -gt 100) {
    Write-Host "`nSTILL TOO BIG ($totalMB MB > 100 MB cap). Top 20 offenders:" -ForegroundColor Red
    $Files | Sort-Object Length -Descending | Select-Object -First 20 |
        ForEach-Object { "{0,8:N2} MB  {1}" -f ($_.Length / 1MB), $_.FullName.Substring($RepoRoot.Length + 1) }
    Write-Host "`nZIP NOT created." -ForegroundColor Yellow
    return
}

foreach ($f in $Files) {
    $rel     = $f.FullName.Substring($RepoRoot.Length + 1)
    $dest    = Join-Path $StageDir $rel
    $destDir = Split-Path $dest -Parent
    if (-not (Test-Path $destDir)) { New-Item -ItemType Directory -Force -Path $destDir | Out-Null }
    Copy-Item -LiteralPath $f.FullName -Destination $dest -Force
}

$patterns = @('BEGIN PRIVATE KEY','AKIA[0-9A-Z]{16}','sk_live_','sk_test_','Bearer\s+[A-Za-z0-9\-\._~+/]{20,}')
$hits = Get-ChildItem -Path $StageDir -Recurse -File |
    Select-String -Pattern $patterns -AllMatches -ErrorAction SilentlyContinue
if ($hits) {
    Write-Host "SECRET PATTERNS FOUND IN ZIP STAGE — ABORTING" -ForegroundColor Red
    $hits | Select-Object -First 20 | ForEach-Object { "{0}:{1} :: {2}" -f $_.Path,$_.LineNumber,$_.Line.Trim() }
    return
}

if (Test-Path $ZipPath) { Remove-Item -Force $ZipPath }
Compress-Archive -Path (Join-Path $StageDir '*') -DestinationPath $ZipPath -CompressionLevel Optimal

Write-Host ""
Write-Host "ZIP created: $ZipPath"
Write-Host "Size:        $([math]::Round((Get-Item $ZipPath).Length / 1MB, 2)) MB"
Write-Host "Files:       $($Files.Count)"
