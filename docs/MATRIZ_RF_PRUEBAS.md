# Matriz de Trazabilidad: RF / RNF / Casos Obligatorios → Pruebas

## 1. Trazabilidad de Requerimientos Funcionales (RF-01 a RF-15)

| RF | Descripción resumida | Fase | Pruebas nombradas | Estado final (Fase 6) |
|---|---|---|---|---|
| **RF-01** | Asistente primer arranque (`MANAGE_EXTERNAL_STORAGE`, `REQUEST_INSTALL_PACKAGES`) + modo limitado sin errores | F0 / F1 / F6 | `CoreMainScreenComposeTest.limitedModeBannerAndBiosPrivacyNotice_areRenderedCleanly` (instr.), `TieredConfigApplierTest.singleScreenAndLimitedMode_applyCorrectLayoutsAndNeverClaimConfiguredWithoutPermission` | **Implementado y pasando (F0–F6)** |
| **RF-02** | Detección single vs dual con `DisplayManager` (excluyendo HDMI/Miracast) + confirmación usuario | F0 / F1 | `DisplayHeuristicTest` (9 tests incl. fixture real AYN Thor), `DeviceProfileAndVariantResolverTest` (real Thor, dual genérico, single+HDMI + override usuario) | **Implementado y pasando (F0 + F1)** |
| **RF-03** | Elegir variante por perfil de dispositivo desde manifiesto | F1 | `DeviceProfileAndVariantResolverTest.variantResolver_respectsSingleNoSeparateVariantAndAzaharAlt` | **Implementado y pasando en Fase 1** |
| **RF-04** | Descarga reanudable HTTPS + verificación de APK/`packageId` + SHA-256/certificado cuando existen (sin bloquear descargas directas) + filtro prereleases | F1 / v1.0.1 | `ResumableDownloaderMockWebServerTest` (corte/reanudación 206, hash incorrecto, HTTP rechazado, 429), `ReleaseProvidersMockWebServerTest` (GitHub/Forgejo/Buildbot prerelease filter, 403/429, sin asset), `ApkVerificationAndBatchQueueTest.apkVerificationPolicy_allowsDirectDownloadWithoutPinnedHash_andRejectsMismatch` | **Implementado y pasando (descarga directa habilitada)** |
| **RF-05** | `PackageInstaller` sesión por APK con progreso; continuar si cancela o falla | F0 / F1 | Validado en Thor real (F0) + `ApkVerificationAndBatchQueueTest.batchInstallQueue_continuesWithRemainingAppsWhenOneCancelledOrConflicted` | **Implementado y pasando en Fase 1** |
| **RF-06** | Conflicto de firma o `packageId` compartido (Cemu) + diálogo explícito de pérdida de datos | F0 / F1 | `PackageConflictDetectionTest.*` + conflicto firma real en Thor (`STATUS_FAILURE_CONFLICT`) + diálogo obligatorio en `CoreMainScreen` | **Implementado y pasando (F0 + F1)** |
| **RF-07** | Estructura `Emulation/` en interno o microSD (`StorageManager`), idempotente, microSD removida / cambio UUID | F2 | `EmulationTreeAndStorageRootTest.ensureStructure_createsFullNormalizedTreeIdempotentlyWithoutOverwritingUserFiles`, `normalizePath_collapsesDuplicateSlashesAndBackslashes`, `storageRootEvaluator_detectsPermissionDeniedSdRemovedAndUuidChanged` | **Implementado y pasando en Fase 2** |
| **RF-08** | Plantillas (`{{ROMS_ROOT}}`, `{{BIOS_DIR}}`, `{{SD_UUID}}`, `{{CONTROLLER_*}}`), serializadores, validación esquema y `config_tier` | F0 / F2 / F3 | `CapabilityTierDerivationTest.*` (F0), `TemplateEngineAndSerializersTest.*`, `GoldenFilesSerializerTest.*` (F2), `TieredConfigApplierTest.execute_runsStrictlyAutoThenAssistedThenManual_andNeverWritesAndroidData`, `execute_twiceIsIdempotentAndCreatesTimestampedBackupsBeforeOverwrite`, `manifestDrivenTierChange_switchesBehaviorWithoutCodeChange` (F3) | **Implementado y pasando (F0 + F2 + F3)** |
| **RF-09** | Layouts de pantalla externa por emulador (o instrucciones manuales si privado) | F3 | `TieredConfigApplierTest.singleScreenAndLimitedMode_applyCorrectLayoutsAndNeverClaimConfiguredWithoutPermission` + verificación de `layout_option`/`secondary_display_layout` en Azahar y guía manual para Cemu/melonDS | **Implementado y pasando en Fase 3** |
| **RF-10** | Detección mandos `InputManager`/`InputDevice`, hot-plug, bindings por emulador | F0 / F4 | `ControllerManagerAndBindingsTest.analyzeGamepads_singleRealOdinController_resolvesExactGuidAndAxes`, `analyzeGamepads_twoControllers_preferredSwapAndHotplugReassignment`, `bindingGenerators_azaharFixesPa06_andSupportsDigitalTriggerFallback`, `bindingGenerators_edenCemuAndRetroArch_handleOneAndTwoPlayers`, `tieredConfigEngine_withTwoControllers_writesVerifiedBindingsAcrossEmulators` | **Implementado y pasando (F0 + F4)** |
| **RF-11** | Verificador BIOS/firmware/keys solo lectura (hashes de fuentes públicas, "no verificable" para privado, nunca loguea keys) | F5 | `BiosVerifierTest.catalog_coversAllSevenMinimumSystemsAndCitesPublicSources`, `matchKnownHash_recognizesPrimaryAndAlternativeOfficialChecksums`, `verifyOnDisk_correctFilenameWrongHashReportsMismatch_andSyntheticPrimaryAndAltPass`, `verifyKeysSyntax_malformedAndValidKeys_neverLeakKeyContentIntoResultOrLogs`, `privateEmulatorPaths_reportUnverifiable_andVerifierIsReadOnlyAndIdempotent` | **Implementado y pasando en Fase 5** |
| **RF-12** | Backups con timestamp en `Emulation/backups/` y restauración; declarar imposibilidad en `Android/data` | F2 | `ConfigBackupManagerTest.writeWithBackup_preservesExistingUserConfigAndRestoresExactBytes`, `backupAndWrite_blockAndroidDataAndDataDataPathsExplicitly`, `restoreBackup_failsIfBackupFileWasTampered`, `writeWithBackup_whenTargetDoesNotExist_writesCleanlyWithoutEmptyBackup` | **Implementado y pasando en Fase 2** |
| **RF-13** | Catálogo embebido de emuladores/perfiles (manifiesto firmado Ed25519 omitido por decisión explícita del usuario en v1.0.1) | F1 / v1.0.1 | `EmbeddedCatalogIntegrityTest.bundledEmbeddedCatalog_loadsDirectlyWithoutSignatureAndHasConsistentRepos` | **Simplificado por decisión del usuario (sin firma externa)** |
| **RF-14** | Aviso de nuevas versiones; no aplicar actualización incompatible sin avisar | F1 / F6 | `VersionCompatibilityGuardTest.*`, `SelfUpdateAndHardeningTest.selfUpdate_detectsStableReleaseWithSha256_skipsPrereleaseAndFlagsMajorJump`, `selfUpdate_rejectsReleaseWithoutSha256Asset_andHandlesPrivateRepo404AndRateLimit429`, `selfUpdate_rejectsCleartextHttpUrlInProductionMode` + diálogo obligatorio en `CoreMainScreen` | **Implementado y pasando (F1 + F6)** |
| **RF-15** | Registro de operaciones exportable sanitizado (sin tokens, seriales ni usuario) | F0 / F1 / F6 | `ReportSanitizerTest.*`, `Phase0ReportSerializationTest.*`, `EmuSetupDatabaseInstrumentedTest.operationLogger_sanitizesSecretsAndSdUuidBeforePersistingAndExporting` (instr. Room) | **Implementado y pasando (F0 + F1 + F6)** |

---

## 2. Casos de prueba obligatorios

| Caso obligatorio | Prueba(s) asociada(s) | Fase |
|---|---|---|
| Firma distinta | `PackageConflictDetectionTest.differentSignature_requiresUninstallConfirmation` + `CONFLICT_V2_DIFF_SIG_B` en dispositivo | F0 / F1 |
| Package ID compartido (Cemu) | `PackageConflictDetectionTest.sharedPackageIdCemu_withDifferentCert_reportsSharedPackageForkConflict` + instr. F1 | F0 / F1 |
| microSD extraída a mitad de operación | `EmulationTreeAndStorageRootTest.storageRootEvaluator_detectsPermissionDeniedSdRemovedAndUuidChanged` | **F2 (pasando)** |
| Permiso de archivos denegado o revocado | `EmulationTreeAndStorageRootTest.storageRootEvaluator_detectsPermissionDeniedSdRemovedAndUuidChanged` + `TieredConfigApplierTest.singleScreenAndLimitedMode_applyCorrectLayoutsAndNeverClaimConfiguredWithoutPermission` + `CoreMainScreenComposeTest` | **F2 / F3 / F6 (pasando)** |
| Config existente del usuario | `ConfigBackupManagerTest.writeWithBackup_preservesExistingUserConfigAndRestoresExactBytes` | **F2 (pasando)** |
| Un mando / dos / hot-plug | `ControllerManagerAndBindingsTest.analyzeGamepads_twoControllers_preferredSwapAndHotplugReassignment` + `tieredConfigEngine_withTwoControllers_writesVerifiedBindingsAcrossEmulators` | **F4 (pasando)** |
| BIOS con nombre correcto y hash incorrecto | `BiosVerifierTest.verifyOnDisk_correctFilenameWrongHashReportsMismatch_andSyntheticPrimaryAndAltPass` | **F5 (pasando)** |
| Keys con formato roto | `BiosVerifierTest.verifyKeysSyntax_malformedAndValidKeys_neverLeakKeyContentIntoResultOrLogs` | **F5 (pasando)** |
| Segunda pantalla que aparece o desaparece | `DisplayHeuristicTest.*` (fixture real Thor + single + dual genérico) + captura `displayHotplugEvents` en `DisplaySignalProbe` | **F0 / F1 (pasando)** |
| Monitor HDMI en un single screen | `DisplayHeuristicTest.singleScreen_withHdmiMonitor_classifiedAsSingleWithExternalDisplay` | **F0 (pasando)** |
| Idempotencia (cada fase dos veces) | `SelfUpdateAndHardeningTest.phaseIdempotencySuite_runningPhases2To5TwiceLeavesCleanConsistentState` + `EmulationTreeAndStorageRootTest` + `TieredConfigApplierTest` + `BiosVerifierTest` | **F2–F6 (pasando)** |
| Disco lleno sin corrupción | `SelfUpdateAndHardeningTest.resumableDownloader_abortsCleanlyWhenDiskSpaceInsufficient` | **F6 (pasando)** |

---

## 3. Matriz de dispositivos y limitaciones declaradas

| Dispositivo / Entorno | Rol | Qué se valida aquí | Limitaciones declaradas honestamente |
|---|---|---|---|
| **AYN Thor (física, Android 13, arm64-v8a)** | Dispositivo de referencia dual screen | Captura real Fase 0 (`DisplayManager`, `InputDevice` Odin Controller, `StorageManager` + microSD, `Android/data` bloqueo real, `PackageInstaller`, Matriz de Capacidades de los 9 emuladores, E2E) | El agente no tiene acceso directo al hardware físico; depende del JSON exportado por el usuario desde la app de Fase 0. |
| **AVD con displays secundarios simulados (Android 13/14+)** | Simulación dual screen y hotplug | Flujos UI en pantalla secundaria, `PackageInstaller`, permisos, `MockWebServer`, Room | Los displays secundarios simulados reportan nombres/flags virtuales (`Overlay`), no `DeviceProductInfo.BUILT_IN` real de panel DSI. |
| **Single screen Android 13 (AVD / fixture)** | Dispositivo single screen + HDMI simulado | Clasificación single screen, exclusión de HDMI/Miracast, selección de variantes | Sin hardware HDMI físico real; HDMI/Miracast cubierto por fixtures reales y unit tests. |
| **Con y sin microSD** | Almacenamiento dual | `StorageManager`, selección de raíz, cambio de UUID, extracción en vivo | La extracción física de microSD se prueba manualmente en la Thor y mediante simulación de estado `MEDIA_REMOVED` en pruebas unitarias/instrumentación. |
