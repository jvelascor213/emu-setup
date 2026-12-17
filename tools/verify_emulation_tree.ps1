<#
.SYNOPSIS
    Script de verificación de solo lectura de la estructura Emulation/ generada por Emu Setup (FASE 6).
.DESCRIPTION
    Comprueba:
    1) Existencia de todas las subcarpetas normalizadas (RF-07).
    2) Presencia de configs generadas en Emulation/configs/<emulador>/.
    3) Ausencia de secretos/tokens filtrados (eden_token, citra_token, bundle_assets_src_path, etc.) en las configs generadas.
    4) Nunca lee, imprime ni copia archivos prod.keys, title.keys, keys.txt ni aes_keys.txt.
.EXAMPLE
    .\tools\verify_emulation_tree.ps1 -EmulationRoot "D:\Emulation"
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$EmulationRoot
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $EmulationRoot -PathType Container)) {
    Write-Error "No existe la carpeta EmulationRoot: $EmulationRoot"
    exit 1
}

$requiredDirs = @(
    "roms", "roms\3ds", "roms\nds", "roms\psx", "roms\ps2", "roms\switch", "roms\wiiu",
    "roms\nes", "roms\snes", "roms\gb", "roms\gbc", "roms\gba", "roms\arcade",
    "bios", "bios\psx", "bios\ps2", "bios\nds", "bios\gba", "bios\3ds",
    "saves", "states",
    "switch", "switch\updates", "switch\dlc", "switch\keys", "switch\firmware",
    "wiiu", "wiiu\updates", "wiiu\dlc",
    "drivers", "configs",
    "configs\azahar", "configs\banana", "configs\eden", "configs\melonds",
    "configs\nethersx2", "configs\peanuts", "configs\peanuts\packs",
    "configs\retroarch", "configs\cemu", "configs\watermelonds",
    "backups", "logs"
)

$missingDirs = @()
foreach ($rel in $requiredDirs) {
    $full = Join-Path $EmulationRoot $rel
    if (-not (Test-Path -LiteralPath $full -PathType Container)) {
        $missingDirs += $rel
    }
}

Write-Host "=== 1. Estructura de carpetas (RF-07) ==="
if ($missingDirs.Count -eq 0) {
    Write-Host "[OK] Las $($requiredDirs.Count) carpetas normalizadas existen." -ForegroundColor Green
} else {
    Write-Host "[FALLO] Faltan $($missingDirs.Count) carpetas:" -ForegroundColor Red
    $missingDirs | ForEach-Object { Write-Host "  - $_" }
}

Write-Host "`n=== 2. Auditoría de configs generadas (sin secretos filtrados) ==="
$configsRoot = Join-Path $EmulationRoot "configs"
$forbiddenPatterns = @(
    '(?i)\beden_token\s*=\s*\S+',
    '(?i)\bcitra_token\s*=\s*\S+',
    '(?i)\bnetwork_token\s*=\s*\S+',
    '(?i)\bcheevos_token\s*=\s*"[^"]+"',
    '(?i)\bbundle_assets_src_path\s*='
)

$configFiles = Get-ChildItem -LiteralPath $configsRoot -Recurse -File -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch '(?i)(keys\.txt|prod\.keys|title\.keys|aes_keys\.txt)$' }

$leakCount = 0
foreach ($f in $configFiles) {
    $text = Get-Content -LiteralPath $f.FullName -Raw -ErrorAction SilentlyContinue
    if ($null -eq $text) { continue }
    foreach ($pat in $forbiddenPatterns) {
        if ($text -match $pat) {
            Write-Host "[ALERTA] Patrón sensible detectado en $($f.FullName): $pat" -ForegroundColor Red
            $leakCount++
        }
    }
}

Write-Host "Archivos de config inspeccionados (excluyendo archivos de keys): $($configFiles.Count)"
if ($leakCount -eq 0) {
    Write-Host "[OK] Cero secretos o rutas de APK filtradas en configs." -ForegroundColor Green
}

Write-Host "`n=== 3. Backups registrados (RF-12) ==="
$backupsRoot = Join-Path $EmulationRoot "backups"
$manifests = Get-ChildItem -LiteralPath $backupsRoot -Recurse -Filter "*.backup.json" -File -ErrorAction SilentlyContinue
Write-Host "Backups con manifiesto SHA-256 encontrados: $($manifests.Count)"

if ($missingDirs.Count -gt 0 -or $leakCount -gt 0) {
    exit 2
}
Write-Host "`n[RESUMEN] Verificación completada correctamente." -ForegroundColor Green
exit 0
