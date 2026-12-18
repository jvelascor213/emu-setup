package com.emusetup.app.core.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import android.os.Environment
import com.emusetup.app.core.bios.AndroidBiosVerifier
import com.emusetup.app.core.bios.BiosVerificationReport
import com.emusetup.app.core.config.AndroidTieredConfigApplier
import com.emusetup.app.core.config.ConfigGeneratorService
import com.emusetup.app.core.config.GeneratedConfigOutcome
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TieredExecutionReport
import com.emusetup.app.core.data.EmulatorInstallStateDao
import com.emusetup.app.core.data.EmulatorInstallStateEntity
import com.emusetup.app.core.data.OperationLogEntity
import com.emusetup.app.core.data.OperationLogger
import com.emusetup.app.core.i18n.AppLanguage
import com.emusetup.app.core.i18n.AppLanguageManager
import com.emusetup.app.core.input.ControllerManager
import com.emusetup.app.core.input.ControllerRegistryState
import com.emusetup.app.core.installer.AppInstallConfirmationPrompt
import com.emusetup.app.core.installer.AppInstallStatus
import com.emusetup.app.core.installer.AppPackageInstaller
import com.emusetup.app.core.installer.AppPackageInstallerBus
import com.emusetup.app.core.manifest.DeviceProfileResolver
import com.emusetup.app.core.manifest.EmulatorManifestEntry
import com.emusetup.app.core.manifest.LoadedManifest
import com.emusetup.app.core.manifest.ManifestRepository
import com.emusetup.app.core.manifest.ResolvedDeviceProfile
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VariantResolver
import com.emusetup.app.core.manifest.VersionCompatibilityCheck
import com.emusetup.app.core.manifest.VersionCompatibilityGuard
import com.emusetup.app.core.providers.ReleaseProviderRegistry
import com.emusetup.app.core.providers.ResolvedReleaseAsset
import com.emusetup.app.core.saves.AndroidSaveBackupManager
import com.emusetup.app.core.saves.DetectedGameSave
import com.emusetup.app.core.saves.LocalSaveBackupItem
import com.emusetup.app.core.saves.PendingSaveExportRequest
import com.emusetup.app.core.saves.SaveBackupEngine
import com.emusetup.app.core.saves.SaveBackupScope
import com.emusetup.app.core.saves.SaveExportResult
import com.emusetup.app.core.saves.SaveImportResult
import com.emusetup.app.core.saves.SaveScanReport
import com.emusetup.app.core.storage.BackupMetadata
import com.emusetup.app.core.storage.ConfigBackupManager
import com.emusetup.app.core.storage.EmulationPaths
import com.emusetup.app.core.storage.EmulationTreeBuilder
import com.emusetup.app.core.storage.RestoreResult
import com.emusetup.app.core.storage.StorageRootEvaluation
import com.emusetup.app.core.storage.StorageRootManager
import com.emusetup.app.core.storage.TreeBuildResult
import com.emusetup.app.core.update.AndroidSelfUpdateManager
import com.emusetup.app.core.update.SelfUpdateCheckResult
import com.emusetup.app.core.update.SelfUpdateDownloadOutcome
import com.emusetup.app.core.update.SelfUpdateReleaseInfo
import com.emusetup.app.core.worker.DownloadAndVerifyWorker
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.PermissionsState
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.probe.DisplaySignalProbe
import com.emusetup.app.phase0.probe.InputDeviceProbe
import com.emusetup.app.phase0.probe.InstallConflictEvaluation
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import com.emusetup.app.phase0.probe.PackageConflictEvaluator
import com.emusetup.app.phase0.probe.PackageInstallerProbe
import com.emusetup.app.phase0.probe.StorageAccessProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import javax.inject.Inject

enum class InstallButtonMode {
    NONE,
    INSTALL_NEW,
    REINSTALL_OR_REPAIR
}

data class EmulatorCatalogRow(
    val entry: EmulatorManifestEntry,
    val variantResolution: VariantResolution,
    val installedRecord: InstalledPackageRecord?,
    val conflictEvaluation: InstallConflictEvaluation?,
    val versionCheck: VersionCompatibilityCheck?,
    val persistedState: EmulatorInstallStateEntity?,
    val resolvedDownloadUrl: String? = null,
    val resolvedVersionTag: String? = null,
    val hasCachedApkFile: Boolean = false
) {
    /**
     * Solo muestra "Descargar" si NO está instalado o si la versión instalada es inferior a la más reciente.
     */
    val showDownloadButton: Boolean
        get() {
            val isInstalled = installedRecord?.installed == true
            if (!isInstalled) return true
            val st = versionCheck?.status ?: return false
            return st == com.emusetup.app.core.manifest.VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE ||
                st == com.emusetup.app.core.manifest.VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING
        }

    /**
     * Tras instalar y verificar la versión actual, reemplaza "Instalar APK" por "Reinstalar / Reparar".
     */
    val installButtonMode: InstallButtonMode
        get() {
            val st = persistedState?.status ?: return InstallButtonMode.NONE
            if (!hasCachedApkFile || st == "DOWNGRADE_BLOCKED" || st == "FAILED" || st == "DOWNLOADING") {
                return InstallButtonMode.NONE
            }
            val isInstalled = installedRecord?.installed == true
            val isUpToDate = versionCheck?.status == com.emusetup.app.core.manifest.VersionCompatibilityStatus.UP_TO_DATE
            return when {
                st == "INSTALLED" || (isInstalled && isUpToDate) -> InstallButtonMode.REINSTALL_OR_REPAIR
                st == "VERIFIED" -> InstallButtonMode.INSTALL_NEW
                else -> InstallButtonMode.NONE
            }
        }
}

data class CoreUiState(
    val permissions: PermissionsState = PermissionsState(false, false, true),
    val loadedManifest: LoadedManifest? = null,
    val manifestError: String? = null,
    val resolvedProfile: ResolvedDeviceProfile? = null,
    val userDualConfirmation: TriState = TriState.UNKNOWN,
    val useAzaharGooglePlay: Boolean = false,
    val includeOptionalEmulators: Boolean = false,
    val catalogRows: List<EmulatorCatalogRow> = emptyList(),
    val availableVolumes: List<StorageVolumeRecord> = emptyList(),
    val storageEvaluation: StorageRootEvaluation? = null,
    val lastTreeBuildResult: TreeBuildResult? = null,
    val lastGeneratedConfigs: List<GeneratedConfigOutcome> = emptyList(),
    val lastTieredReport: TieredExecutionReport? = null,
    val controllerState: ControllerRegistryState = ControllerRegistryState(),
    val biosReport: BiosVerificationReport? = null,
    val saveScanReport: SaveScanReport? = null,
    val localSaveBackups: List<LocalSaveBackupItem> = emptyList(),
    val customSaveBackupDirUri: String? = null,
    val selfUpdateCheck: SelfUpdateCheckResult? = null,
    val selfUpdateRepoUrlInput: String = "https://api.github.com/repos/jvelascor213/emu-setup/releases?per_page=10",
    val allowBetaSelfUpdates: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.SPANISH,
    val backups: List<BackupMetadata> = emptyList(),
    val operationLogs: List<OperationLogEntity> = emptyList(),
    val bannerMessage: String? = null,
    val isBusy: Boolean = false
)

@HiltViewModel
class CoreViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val manifestRepository: ManifestRepository,
    private val releaseProviderRegistry: ReleaseProviderRegistry,
    private val appPackageInstaller: AppPackageInstaller,
    private val storageRootManager: StorageRootManager,
    private val configGeneratorService: ConfigGeneratorService,
    private val tieredConfigApplier: AndroidTieredConfigApplier,
    private val controllerManager: ControllerManager,
    private val biosVerifier: AndroidBiosVerifier,
    private val saveBackupManager: AndroidSaveBackupManager,
    private val selfUpdateManager: AndroidSelfUpdateManager,
    private val appLanguageManager: AppLanguageManager,
    private val installStateDao: EmulatorInstallStateDao,
    private val logger: OperationLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoreUiState())
    val uiState: StateFlow<CoreUiState> = _uiState.asStateFlow()

    private val _installPrompts = MutableSharedFlow<AppInstallConfirmationPrompt>(extraBufferCapacity = 8)
    val installPrompts: SharedFlow<AppInstallConfirmationPrompt> = _installPrompts.asSharedFlow()

    private val _saveShareEvents = MutableSharedFlow<Pair<String, Uri>>(extraBufferCapacity = 4)
    val saveShareEvents: SharedFlow<Pair<String, Uri>> = _saveShareEvents.asSharedFlow()

    private var latestInstallStates: Map<String, EmulatorInstallStateEntity> = emptyMap()
    private var resolvedUrlsCache: Map<String, ResolvedReleaseAsset> = emptyMap()
    private var pendingDriveExport: PendingSaveExportRequest? = null
    private var userManuallySetAzaharVariant: Boolean = false

    init {
        val pm = appContext.packageManager
        val playInstalled = InstalledEmulatorProbe.inspectPackage(pm, "azahar", "Azahar", "io.github.lime3ds.android").installed
        val vanillaInstalled = InstalledEmulatorProbe.inspectPackage(pm, "azahar", "Azahar", "org.azahar_emu.azahar").installed
        _uiState.update {
            it.copy(
                allowBetaSelfUpdates = selfUpdateManager.isBetaChannelEnabled(),
                appLanguage = appLanguageManager.currentLanguage,
                useAzaharGooglePlay = playInstalled && !vanillaInstalled,
                customSaveBackupDirUri = saveBackupManager.getCustomLocalTreeUri()
            )
        }
        viewModelScope.launch {
            appLanguageManager.language.collect { lang ->
                _uiState.update { it.copy(appLanguage = lang) }
            }
        }
        observeDatabase()
        observeInstallerBus()
        observeControllers()
        refreshPermissionsAndManifest()
        refreshStorageState()
    }

    private fun observeControllers() {
        controllerManager.startObservingHotplug()
        viewModelScope.launch {
            controllerManager.state.collect { cState ->
                _uiState.update { it.copy(controllerState = cState) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        controllerManager.stopObservingHotplug()
    }

    fun refreshControllers() {
        controllerManager.refresh()
    }

    fun setAppLanguage(language: AppLanguage) {
        appLanguageManager.setLanguage(language)
        _uiState.update { it.copy(appLanguage = language) }
        viewModelScope.launch {
            logger.log("APP", "INFO", "Idioma de aplicación actualizado a ${language.tag}.")
        }
    }

    fun setPreferredPlayer1(descriptor: String) {
        controllerManager.setPreferredPlayer1(descriptor)
        viewModelScope.launch {
            logger.log("INPUT", "INFO", "Jugador 1 asignado manualmente al mando con descriptor ${descriptor.take(12)}...")
        }
    }

    private fun observeDatabase() {
        viewModelScope.launch {
            logger.observeRecent(200).collect { logs ->
                _uiState.update { it.copy(operationLogs = logs) }
            }
        }
        viewModelScope.launch {
            installStateDao.observeAll().collect { states ->
                latestInstallStates = states.associateBy { it.emulatorId }
                rebuildCatalogRows()
            }
        }
    }

    private fun observeInstallerBus() {
        viewModelScope.launch {
            AppPackageInstallerBus.prompts.collect { prompt ->
                _installPrompts.emit(prompt)
            }
        }
        viewModelScope.launch {
            AppPackageInstallerBus.results.collect { ev ->
                val level = when (ev.status) {
                    AppInstallStatus.SUCCESS -> "SUCCESS"
                    AppInstallStatus.USER_ABORTED, AppInstallStatus.PENDING_USER_ACTION -> "WARN"
                    else -> "ERROR"
                }
                logger.log(
                    category = "INSTALLER",
                    level = level,
                    message = "${ev.operation} ${ev.packageId}: ${ev.status} (${ev.message ?: "sin detalle"})",
                    emulatorId = ev.emulatorId
                )
                if (ev.operation == "INSTALL" && ev.status == AppInstallStatus.SUCCESS) {
                    val prev = latestInstallStates[ev.emulatorId]
                    val installedNow = InstalledEmulatorProbe.inspectPackage(
                        pm = appContext.packageManager,
                        id = ev.emulatorId,
                        displayName = ev.emulatorId,
                        packageName = ev.packageId
                    )
                    if (prev != null) {
                        installStateDao.upsert(
                            prev.copy(
                                status = "INSTALLED",
                                installedVersionName = installedNow.versionName ?: prev.installedVersionName,
                                downloadedVersionCode = installedNow.versionCode ?: prev.downloadedVersionCode,
                                lastMessage = "Instalado y verificado (${installedNow.versionName ?: "?"}).",
                                updatedAtIso = Instant.now().toString()
                            )
                        )
                    }
                }
                _uiState.update { it.copy(bannerMessage = "${ev.emulatorId}: ${ev.status}") }
                rebuildCatalogRows()
            }
        }
    }

    fun refreshPermissionsAndManifest() {
        viewModelScope.launch(Dispatchers.IO) {
            val perms = readPermissions()
            _uiState.update { it.copy(permissions = perms, isBusy = true) }

            val result = manifestRepository.loadManifest()
            result.onSuccess { loaded ->
                logger.log(
                    category = "CATALOG",
                    level = "SUCCESS",
                    message = "Catálogo integrado cargado (v${loaded.manifest.manifestVersion}, ${loaded.manifest.emulators.size} emuladores)."
                )
                val build = DisplaySignalProbe.captureBuildInfo()
                val displays = DisplaySignalProbe.captureDisplays(appContext)
                val profile = DeviceProfileResolver.resolve(
                    build = build,
                    displays = displays,
                    profiles = loaded.manifest.deviceProfiles,
                    userDualConfirmation = _uiState.value.userDualConfirmation
                )
                logger.log(
                    category = "DEVICE",
                    level = "INFO",
                    message = "Perfil activo: ${profile.profile.id} (dual=${profile.effectiveIsDualScreen}, ${profile.matchReason})"
                )
                _uiState.update {
                    it.copy(
                        loadedManifest = loaded,
                        manifestError = null,
                        resolvedProfile = profile,
                        isBusy = false,
                        bannerMessage = loaded.warning
                    )
                }
                rebuildCatalogRows()
            }.onFailure { err ->
                logger.log("CATALOG", "ERROR", "Error cargando catálogo integrado: ${err.message}")
                _uiState.update {
                    it.copy(
                        manifestError = err.message ?: "Error desconocido al cargar el catálogo.",
                        isBusy = false
                    )
                }
            }
        }
    }

    fun refreshPermissionsOnly() {
        _uiState.update { it.copy(permissions = readPermissions()) }
        rebuildCatalogRows()
        refreshStorageState()
    }

    fun refreshStorageState() {
        viewModelScope.launch(Dispatchers.IO) {
            val vols = storageRootManager.listVolumes()
            val eval = storageRootManager.evaluateCurrent()
            val backups = eval.emulationRootDir?.let { ConfigBackupManager.listBackups(it) }.orEmpty()
            _uiState.update {
                it.copy(
                    availableVolumes = vols,
                    storageEvaluation = eval,
                    backups = backups
                )
            }
        }
    }

    fun selectStorageVolume(volume: StorageVolumeRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { storageRootManager.saveChoice(volume) }
                .onSuccess {
                    val eval = storageRootManager.evaluateCurrent()
                    val backups = eval.emulationRootDir?.let { ConfigBackupManager.listBackups(it) }.orEmpty()
                    val saveBackups = eval.emulationRootDir?.let { saveBackupManager.listLocalBackups(it) }.orEmpty()
                    logger.log(
                        category = "STORAGE",
                        level = "INFO",
                        message = "Raíz de almacenamiento seleccionada: ${volume.description} (primary=${volume.isPrimary}, removable=${volume.isRemovable})."
                    )
                    _uiState.update {
                        it.copy(
                            storageEvaluation = eval,
                            backups = backups,
                            localSaveBackups = saveBackups,
                            bannerMessage = eval.message
                        )
                    }
                }
                .onFailure { err ->
                    logger.log("STORAGE", "ERROR", "No se pudo guardar volumen: ${err.message}")
                    _uiState.update { it.copy(bannerMessage = "Error seleccionando volumen: ${err.message}") }
                }
        }
    }

    fun createOrVerifyEmulationTree() {
        viewModelScope.launch(Dispatchers.IO) {
            val eval = storageRootManager.evaluateCurrent()
            val activePath = eval.activeVolume?.directoryPath
            if (activePath == null) {
                logger.log("STORAGE", "WARN", eval.message)
                _uiState.update { it.copy(storageEvaluation = eval, bannerMessage = eval.message) }
                return@launch
            }
            val result = EmulationTreeBuilder.ensureStructure(File(activePath))
            val level = if (result.isSuccess) "SUCCESS" else "WARN"
            val summary = "Estructura Emulation/ verificada: ${result.createdDirs.size} creadas, ${result.alreadyExistedDirs.size} ya existían, ${result.failedDirs.size} errores."
            logger.log("STORAGE", level, summary)
            val backups = eval.emulationRootDir?.let { ConfigBackupManager.listBackups(it) }.orEmpty()
            _uiState.update {
                it.copy(
                    storageEvaluation = eval,
                    lastTreeBuildResult = result,
                    backups = backups,
                    bannerMessage = summary
                )
            }
        }
    }

    fun generateStagedConfigTemplates() {
        viewModelScope.launch(Dispatchers.IO) {
            val eval = storageRootManager.evaluateCurrent()
            val emuRoot = eval.emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = eval.message) }
                return@launch
            }
            // Asegura árbol primero (idempotente)
            EmulationTreeBuilder.ensureStructure(File(eval.activeVolume!!.directoryPath!!))

            val isDual = _uiState.value.resolvedProfile?.effectiveIsDualScreen == true
            val build = DisplaySignalProbe.captureBuildInfo()
            val primaryGamepad = InputDeviceProbe.captureInputDevices().firstOrNull { it.isGamepadOrJoystick }
            val guid = primaryGamepad?.let { g ->
                "000000000000" + g.productId.toString(16).padStart(4, '0') +
                    "000000000000" + g.vendorId.toString(16).padStart(4, '0')
            } ?: "00000000000000000000000000000000"

            val ctx = TemplateContext(
                emuRoot = EmulationPaths.normalizePath(emuRoot.absolutePath),
                sdUuid = eval.activeVolume.uuid.orEmpty(),
                deviceName = build.model.ifBlank { "Handheld" },
                controllerName = primaryGamepad?.name ?: "Generic Gamepad",
                controllerDescriptor = primaryGamepad?.descriptor.orEmpty(),
                controllerGuid = guid,
                isDualScreen = isDual,
                extraVariables = mapOf(
                    "AZAHAR_LAYOUT_OPTION" to if (isDual) "1" else "2",
                    "AZAHAR_SECONDARY_LAYOUT" to if (isDual) "2" else "0"
                )
            )

            val outcomes = configGeneratorService.generateAllStagedConfigs(emuRoot, ctx)
            val okCount = outcomes.count { it.succeeded }
            val backupCount = outcomes.count { it.backupCreated != null }
            val failCount = outcomes.count { !it.succeeded }
            val summary = "Plantillas generadas en Emulation/configs/: $okCount OK, $backupCount backups creados, $failCount errores."
            logger.log("CONFIG", if (failCount == 0) "SUCCESS" else "WARN", summary)
            val backups = ConfigBackupManager.listBackups(emuRoot)
            _uiState.update {
                it.copy(
                    lastGeneratedConfigs = outcomes,
                    backups = backups,
                    bannerMessage = summary
                )
            }
        }
    }

    fun applyTieredConfiguration() {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _uiState.value
            val manifest = state.loadedManifest?.manifest ?: return@launch
            val resolvedProfile = state.resolvedProfile ?: return@launch

            val hasStoragePerm = StorageAccessProbe.hasManageExternalStorage()
            val eval = storageRootManager.evaluateCurrent()
            val emuRoot = eval.emulationRootDir
            if (hasStoragePerm && eval.activeVolume?.directoryPath != null) {
                EmulationTreeBuilder.ensureStructure(File(eval.activeVolume.directoryPath))
            }

            val isDual = resolvedProfile.effectiveIsDualScreen
            val build = DisplaySignalProbe.captureBuildInfo()
            val cState = controllerManager.state.value
            val p1 = cState.player1
            val p2 = cState.player2

            val effectiveEmuRootPath = emuRoot?.absolutePath ?: "/storage/emulated/0/Emulation"
            val ctx = TemplateContext(
                emuRoot = EmulationPaths.normalizePath(effectiveEmuRootPath),
                sdUuid = eval.activeVolume?.uuid.orEmpty(),
                deviceName = build.model.ifBlank { "Handheld" },
                controllerName = p1?.name ?: "Generic Gamepad",
                controllerDescriptor = p1?.descriptor.orEmpty(),
                controllerGuid = p1?.edenGuid ?: "00000000000000000000000000000000",
                isDualScreen = isDual,
                extraVariables = mapOf(
                    "AZAHAR_LAYOUT_OPTION" to if (isDual) "1" else "2",
                    "AZAHAR_SECONDARY_LAYOUT" to if (isDual) "2" else "0"
                )
            )

            val installedMap = InstalledEmulatorProbe.captureInstalledEmulators(appContext.packageManager)
                .associateBy { it.id }

            val primarySharedRoot = if (hasStoragePerm) Environment.getExternalStorageDirectory() else null

            val report = tieredConfigApplier.execute(
                manifest = manifest,
                profile = resolvedProfile.profile,
                isDualScreen = isDual,
                includeOptional = state.includeOptionalEmulators,
                useAzaharGooglePlay = state.useAzaharGooglePlay,
                installedByEmulatorId = installedMap,
                hasStoragePermission = hasStoragePerm,
                emulationRoot = emuRoot,
                primarySharedStorageRoot = primarySharedRoot,
                templateContext = ctx,
                player1 = p1,
                player2 = p2
            )

            val summaryMsg = "Configuración por niveles completada: " +
                "${report.autoConfiguredCount} AUTO, ${report.assistedReadyCount} ASISTIDO, ${report.manualRequiredCount} MANUAL."
            logger.log("CONFIG", "SUCCESS", summaryMsg)

            val updatedBackups = emuRoot?.let { ConfigBackupManager.listBackups(it) }.orEmpty()
            _uiState.update {
                it.copy(
                    lastTieredReport = report,
                    backups = updatedBackups,
                    bannerMessage = summaryMsg
                )
            }
        }
    }

    fun restoreBackup(metadata: BackupMetadata) {
        viewModelScope.launch(Dispatchers.IO) {
            val eval = storageRootManager.evaluateCurrent()
            val emuRoot = eval.emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = eval.message) }
                return@launch
            }
            when (val res = ConfigBackupManager.restoreBackup(emuRoot, metadata)) {
                is RestoreResult.Restored -> {
                    val msg = "Backup restaurado y verificado (${metadata.emulatorId}): ${File(res.originalPath).name}."
                    logger.log("BACKUP", "SUCCESS", msg, metadata.emulatorId)
                    _uiState.update {
                        it.copy(
                            backups = ConfigBackupManager.listBackups(emuRoot),
                            bannerMessage = msg
                        )
                    }
                }
                is RestoreResult.BlockedPrivatePath -> {
                    logger.log("BACKUP", "WARN", res.reason, metadata.emulatorId)
                    _uiState.update { it.copy(bannerMessage = res.reason) }
                }
                is RestoreResult.Failed -> {
                    logger.log("BACKUP", "ERROR", res.reason, metadata.emulatorId)
                    _uiState.update { it.copy(bannerMessage = res.reason) }
                }
            }
        }
    }

    /**
     * Escaneo estrictamente de solo lectura de BIOS/firmware/keys en la raíz Emulation/ (RF-11).
     * Nunca copia, sube, muestra ni registra el contenido de claves.
     */
    fun runBiosVerification() {
        viewModelScope.launch(Dispatchers.IO) {
            val hasStoragePerm = StorageAccessProbe.hasManageExternalStorage()
            if (!hasStoragePerm) {
                val msg = "Modo limitado: concede MANAGE_EXTERNAL_STORAGE para escanear BIOS/keys en Emulation/."
                _uiState.update { it.copy(bannerMessage = msg) }
                return@launch
            }
            val eval = storageRootManager.evaluateCurrent()
            val emuRoot = eval.emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = eval.message) }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true) }
            val report = biosVerifier.verify(
                emulationRoot = emuRoot,
                primarySharedStorageRoot = Environment.getExternalStorageDirectory()
            )
            val safeSummary = report.toSafeAuditSummary()
            logger.log("BIOS", "INFO", safeSummary)
            _uiState.update {
                it.copy(
                    biosReport = report,
                    isBusy = false,
                    bannerMessage = safeSummary
                )
            }
        }
    }

    // ==================== SAVES (Importar / Exportar / Google Drive SAF / Compartir) ====================

    fun refreshSaves() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!StorageAccessProbe.hasManageExternalStorage()) {
                _uiState.update {
                    it.copy(bannerMessage = "Modo limitado: concede MANAGE_EXTERNAL_STORAGE para escanear e importar/exportar saves.")
                }
                return@launch
            }
            val eval = storageRootManager.evaluateCurrent()
            val emuRoot = eval.emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = eval.message) }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true) }
            val report = saveBackupManager.scan(emuRoot, Environment.getExternalStorageDirectory())
            val localBackups = saveBackupManager.listLocalBackups(emuRoot)
            val msg = "Saves escaneados: ${report.totalGames} juego(s) (${report.totalFiles} archivo(s)) · ${localBackups.size} backup(s) locales."
            logger.log("SAVES", "INFO", msg)
            _uiState.update {
                it.copy(
                    saveScanReport = report,
                    localSaveBackups = localBackups,
                    isBusy = false,
                    bannerMessage = msg
                )
            }
        }
    }

    fun ensureOrderedSaveFolders() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!StorageAccessProbe.hasManageExternalStorage()) {
                _uiState.update { it.copy(bannerMessage = "Concede MANAGE_EXTERNAL_STORAGE primero.") }
                return@launch
            }
            val emuRoot = storageRootManager.evaluateCurrent().emulationRootDir ?: return@launch
            val backupRoot = saveBackupManager.ensureOrderedFolders(emuRoot)
            val report = saveBackupManager.scan(emuRoot, Environment.getExternalStorageDirectory())
            val localBackups = saveBackupManager.listLocalBackups(emuRoot)
            val msg = "Carpetas ordenadas de saves verificadas en ${backupRoot.absolutePath} y Emulation/saves/."
            logger.log("SAVES", "SUCCESS", msg)
            _uiState.update {
                it.copy(
                    saveScanReport = report,
                    localSaveBackups = localBackups,
                    bannerMessage = msg
                )
            }
        }
    }

    fun setCustomSaveBackupTreeUri(uri: Uri?) {
        saveBackupManager.setCustomLocalTreeUri(uri?.toString())
        _uiState.update {
            it.copy(
                customSaveBackupDirUri = uri?.toString(),
                bannerMessage = if (uri != null) {
                    "Directorio aparte guardado para respaldos de saves."
                } else {
                    "Se usará el directorio local por defecto (Emulation/saves_backups/EmuSetup_Saves)."
                }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            logger.log("SAVES", "INFO", "Directorio local aparte actualizado (activo=${uri != null}).")
        }
    }

    private fun resolveGamesForScope(
        scope: SaveBackupScope,
        emulatorId: String?,
        gameId: String?
    ): Pair<List<DetectedGameSave>, String?> {
        val report = _uiState.value.saveScanReport ?: return emptyList<DetectedGameSave>() to null
        return when (scope) {
            SaveBackupScope.BY_GAME -> {
                val found = report.groups.flatMap { it.games }.firstOrNull { it.id == gameId }
                if (found != null) listOf(found) to found.gameTitle else emptyList<DetectedGameSave>() to null
            }
            SaveBackupScope.BY_EMULATOR -> {
                val grp = report.groups.firstOrNull { it.emulatorId == emulatorId }
                (grp?.games.orEmpty()) to null
            }
            SaveBackupScope.ALL -> {
                report.groups.flatMap { it.games } to null
            }
        }
    }

    fun exportSavesToLocal(scope: SaveBackupScope, emulatorId: String? = null, gameId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val emuRoot = storageRootManager.evaluateCurrent().emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = "Selecciona primero la raíz Emulation/ en Carpetas.") }
                return@launch
            }
            val (games, gameTitle) = resolveGamesForScope(scope, emulatorId, gameId)
            if (games.isEmpty()) {
                _uiState.update { it.copy(bannerMessage = "No hay saves detectados para exportar en esta selección.") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Creando respaldo ordenado de saves...") }
            val res = saveBackupManager.exportToLocalOrCustomDir(emuRoot, scope, games, emulatorId, gameTitle)
            val localBackups = saveBackupManager.listLocalBackups(emuRoot)
            when (res) {
                is SaveExportResult.Success -> {
                    logger.log("SAVES", "SUCCESS", res.message, emulatorId)
                    _uiState.update { it.copy(isBusy = false, localSaveBackups = localBackups, bannerMessage = res.message) }
                }
                is SaveExportResult.Failure -> {
                    logger.log("SAVES", "ERROR", res.reason, emulatorId)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.reason) }
                }
            }
        }
    }

    fun prepareDriveExport(scope: SaveBackupScope, emulatorId: String? = null, gameId: String? = null): String? {
        val (games, gameTitle) = resolveGamesForScope(scope, emulatorId, gameId)
        if (games.isEmpty()) {
            _uiState.update { it.copy(bannerMessage = "No hay saves detectados para guardar en Google Drive.") }
            return null
        }
        val fileName = SaveBackupEngine.suggestedZipFileName(scope, emulatorId, gameTitle)
        pendingDriveExport = PendingSaveExportRequest(scope, emulatorId, gameId, fileName)
        return fileName
    }

    fun completeDriveExportToUri(destinationUri: Uri) {
        val req = pendingDriveExport ?: return
        pendingDriveExport = null
        viewModelScope.launch(Dispatchers.IO) {
            val (games, gameTitle) = resolveGamesForScope(req.scope, req.emulatorId, req.gameId)
            if (games.isEmpty()) {
                _uiState.update { it.copy(bannerMessage = "No hay archivos de guardado para exportar.") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Guardando backup ZIP en Google Drive / destino elegido...") }
            when (val res = saveBackupManager.exportToDocumentUri(destinationUri, req.scope, games, req.emulatorId, gameTitle)) {
                is SaveExportResult.Success -> {
                    logger.log("SAVES", "SUCCESS", res.message, req.emulatorId)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.message) }
                }
                is SaveExportResult.Failure -> {
                    logger.log("SAVES", "ERROR", res.reason, req.emulatorId)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.reason) }
                }
            }
        }
    }

    fun shareSavesZip(scope: SaveBackupScope, emulatorId: String? = null, gameId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val (games, gameTitle) = resolveGamesForScope(scope, emulatorId, gameId)
            if (games.isEmpty()) {
                _uiState.update { it.copy(bannerMessage = "No hay saves detectados para compartir.") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Preparando ZIP de saves para compartir...") }
            val (res, uri) = saveBackupManager.prepareShareableZip(scope, games, emulatorId, gameTitle)
            if (res is SaveExportResult.Success && uri != null) {
                logger.log("SAVES", "SUCCESS", "ZIP de saves preparado para compartir: ${res.zipFile.name}.", emulatorId)
                _uiState.update { it.copy(isBusy = false, bannerMessage = "Abriendo selector de compartir para ${res.zipFile.name}...") }
                _saveShareEvents.emit(res.zipFile.name to uri)
            } else {
                val err = (res as? SaveExportResult.Failure)?.reason ?: "No se pudo preparar el archivo para compartir."
                logger.log("SAVES", "ERROR", err, emulatorId)
                _uiState.update { it.copy(isBusy = false, bannerMessage = err) }
            }
        }
    }

    fun shareExistingLocalBackup(item: LocalSaveBackupItem) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { saveBackupManager.getShareUriForExistingFile(item.file) }
                .onSuccess { uri -> _saveShareEvents.emit(item.displayName to uri) }
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = "Error compartiendo ${item.displayName}: ${err.message}") } }
        }
    }

    fun importSavesFromUri(sourceUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!StorageAccessProbe.hasManageExternalStorage()) {
                _uiState.update { it.copy(bannerMessage = "Concede MANAGE_EXTERNAL_STORAGE para importar saves.") }
                return@launch
            }
            val emuRoot = storageRootManager.evaluateCurrent().emulationRootDir
            if (emuRoot == null) {
                _uiState.update { it.copy(bannerMessage = "Selecciona primero la raíz Emulation/ en Carpetas.") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Verificando SHA-256 e importando saves...") }
            val primary = Environment.getExternalStorageDirectory()
            when (val res = saveBackupManager.importFromDocumentUri(sourceUri, emuRoot, primary)) {
                is SaveImportResult.Success -> {
                    val report = saveBackupManager.scan(emuRoot, primary)
                    logger.log("SAVES", "SUCCESS", res.message)
                    _uiState.update { it.copy(isBusy = false, saveScanReport = report, bannerMessage = res.message) }
                }
                is SaveImportResult.Failure -> {
                    logger.log("SAVES", "ERROR", res.reason)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.reason) }
                }
            }
        }
    }

    fun importSavesFromLocalBackup(item: LocalSaveBackupItem) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!StorageAccessProbe.hasManageExternalStorage()) {
                _uiState.update { it.copy(bannerMessage = "Concede MANAGE_EXTERNAL_STORAGE para importar saves.") }
                return@launch
            }
            val emuRoot = storageRootManager.evaluateCurrent().emulationRootDir ?: return@launch
            val primary = Environment.getExternalStorageDirectory()
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Restaurando ${item.displayName} con verificación SHA-256...") }
            when (val res = saveBackupManager.importFromLocalFile(item.file, emuRoot, primary)) {
                is SaveImportResult.Success -> {
                    val report = saveBackupManager.scan(emuRoot, primary)
                    logger.log("SAVES", "SUCCESS", res.message)
                    _uiState.update { it.copy(isBusy = false, saveScanReport = report, bannerMessage = res.message) }
                }
                is SaveImportResult.Failure -> {
                    logger.log("SAVES", "ERROR", res.reason)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = res.reason) }
                }
            }
        }
    }

    fun setSelfUpdateRepoUrl(url: String) {
        _uiState.update { it.copy(selfUpdateRepoUrlInput = url) }
    }

    fun setAllowBetaSelfUpdates(enabled: Boolean) {
        selfUpdateManager.setBetaChannelEnabled(enabled)
        _uiState.update {
            it.copy(
                allowBetaSelfUpdates = enabled,
                bannerMessage = if (enabled) {
                    "Opción Beta activada: se incluirán pre-releases y betas de GitHub."
                } else {
                    "Opción Beta desactivada: solo se buscarán releases estables."
                }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            logger.log("SELF_UPDATE", "INFO", "Opción Beta (pre-releases GitHub) = $enabled.")
        }
    }

    fun checkSelfUpdate() {
        viewModelScope.launch(Dispatchers.IO) {
            selfUpdateManager.cleanupOrphanedCacheFiles()
            val url = _uiState.value.selfUpdateRepoUrlInput.trim()
                .ifBlank { selfUpdateManager.defaultReleasesApiUrl() }
            val allowBeta = _uiState.value.allowBetaSelfUpdates
            _uiState.update {
                it.copy(
                    isBusy = true,
                    bannerMessage = if (allowBeta) {
                        "Comprobando actualizaciones (incluyendo betas/pre-releases)..."
                    } else {
                        "Comprobando actualizaciones estables de Emu Setup..."
                    }
                )
            }
            val result = selfUpdateManager.checkForUpdate(url, allowPrerelease = allowBeta)
            val msg = when (result) {
                is SelfUpdateCheckResult.UpToDate ->
                    "Emu Setup está actualizado (v${result.currentVersion}, último release ${result.latestTag})."
                is SelfUpdateCheckResult.UpdateAvailable ->
                    "Nueva versión${if (result.release.isPrerelease) " BETA/PRE-RELEASE" else ""} disponible: ${result.release.tagName} (actual v${result.currentVersion})."
                is SelfUpdateCheckResult.PrivateOrNoPublicRelease -> result.message
                is SelfUpdateCheckResult.Error -> result.message
            }
            logger.log("SELF_UPDATE", "INFO", msg)
            _uiState.update {
                it.copy(
                    selfUpdateCheck = result,
                    isBusy = false,
                    bannerMessage = msg
                )
            }
        }
    }

    fun downloadAndInstallSelfUpdate(release: SelfUpdateReleaseInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!appPackageInstaller.canRequestPackageInstalls()) {
                val msg = "Concede REQUEST_INSTALL_PACKAGES antes de instalar la actualización de Emu Setup."
                _uiState.update { it.copy(bannerMessage = msg) }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, bannerMessage = "Descargando y verificando ${release.apkName}...") }
            when (val outcome = selfUpdateManager.downloadAndVerifyUpdate(release)) {
                is SelfUpdateDownloadOutcome.ReadyToInstall -> {
                    logger.log(
                        "SELF_UPDATE",
                        "SUCCESS",
                        "APK ${release.apkName} verificado (SHA-256 + certificado coincidente). Abriendo PackageInstaller."
                    )
                    val launch = selfUpdateManager.launchVerifiedSelfInstall(
                        apkFile = outcome.apkFile,
                        expectedSha256 = outcome.sha256Hex,
                        expectedCertSha256 = outcome.certSha256
                    )
                    val msg = launch.fold(
                        onSuccess = { "Sesión PackageInstaller abierta para actualizar a ${release.tagName} (confirma en pantalla)." },
                        onFailure = { "Error abriendo PackageInstaller: ${it.message}" }
                    )
                    _uiState.update { it.copy(isBusy = false, bannerMessage = msg) }
                }
                is SelfUpdateDownloadOutcome.Blocked -> {
                    logger.log("SELF_UPDATE", "ERROR", outcome.reason)
                    _uiState.update { it.copy(isBusy = false, bannerMessage = outcome.reason) }
                }
            }
        }
    }

    fun setUserDualConfirmation(value: TriState) {
        _uiState.update { it.copy(userDualConfirmation = value) }
        viewModelScope.launch(Dispatchers.IO) {
            val manifest = _uiState.value.loadedManifest?.manifest ?: return@launch
            val build = DisplaySignalProbe.captureBuildInfo()
            val displays = DisplaySignalProbe.captureDisplays(appContext)
            val profile = DeviceProfileResolver.resolve(
                build = build,
                displays = displays,
                profiles = manifest.deviceProfiles,
                userDualConfirmation = value
            )
            logger.log("DEVICE", "INFO", "Confirmación usuario dual=$value -> perfil '${profile.profile.id}'.")
            _uiState.update { it.copy(resolvedProfile = profile) }
            rebuildCatalogRows()
        }
    }

    fun setUseAzaharGooglePlay(enabled: Boolean) {
        userManuallySetAzaharVariant = true
        _uiState.update { it.copy(useAzaharGooglePlay = enabled) }
        rebuildCatalogRows()
    }

    fun setIncludeOptionalEmulators(enabled: Boolean) {
        _uiState.update { it.copy(includeOptionalEmulators = enabled) }
        rebuildCatalogRows()
    }

    fun resolveReleaseForEmulator(emulatorId: String, checkLatestOnline: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val row = _uiState.value.catalogRows.firstOrNull { it.entry.id == emulatorId } ?: return@launch
            val selected = row.variantResolution as? VariantResolution.Selected ?: return@launch
            _uiState.update { it.copy(bannerMessage = "Consultando release de ${row.entry.name}...") }

            val res = releaseProviderRegistry.resolveAsset(
                source = selected.variant.source,
                preferPinned = !checkLatestOnline
            )
            res.onSuccess { asset ->
                resolvedUrlsCache = resolvedUrlsCache + (emulatorId to asset)
                logger.log(
                    category = "PROVIDER",
                    level = "SUCCESS",
                    message = "Resuelto ${asset.assetName} (${asset.versionTag}, pinned=${asset.fromPinnedFallback}).",
                    emulatorId = emulatorId
                )
                _uiState.update {
                    it.copy(bannerMessage = "${row.entry.name}: ${asset.assetName} (${asset.versionTag})")
                }
                rebuildCatalogRows()
            }.onFailure { err ->
                logger.log("PROVIDER", "ERROR", "Fallo resolviendo release: ${err.message}", emulatorId)
                _uiState.update {
                    it.copy(bannerMessage = "Error en proveedor (${row.entry.name}): ${err.message}")
                }
            }
        }
    }

    fun enqueueDownloadAndVerify(emulatorId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val row = _uiState.value.catalogRows.firstOrNull { it.entry.id == emulatorId } ?: return@launch
            val selected = row.variantResolution as? VariantResolution.Selected ?: return@launch

            _uiState.update { it.copy(bannerMessage = "Resolviendo descarga directa de ${row.entry.name}...") }

            // Resuelve directamente el release estable desde GitHub/Forgejo/Buildbot (con fallback automático)
            val assetRes = releaseProviderRegistry.resolveAsset(selected.variant.source, preferPinned = false)
                .recoverCatching {
                    releaseProviderRegistry.resolveAsset(selected.variant.source, preferPinned = true).getOrThrow()
                }
            val asset = assetRes.getOrElse { err ->
                logger.log("PROVIDER", "ERROR", "No se pudo resolver URL de descarga: ${err.message}", emulatorId)
                _uiState.update { it.copy(bannerMessage = "Error resolviendo URL: ${err.message}") }
                return@launch
            }

            resolvedUrlsCache = resolvedUrlsCache + (emulatorId to asset)
            rebuildCatalogRows()

            val req = OneTimeWorkRequestBuilder<DownloadAndVerifyWorker>()
                .setInputData(
                    workDataOf(
                        DownloadAndVerifyWorker.KEY_EMULATOR_ID to emulatorId,
                        DownloadAndVerifyWorker.KEY_PACKAGE_ID to selected.variant.packageId,
                        DownloadAndVerifyWorker.KEY_VARIANT_ID to selected.variant.variantId,
                        DownloadAndVerifyWorker.KEY_DOWNLOAD_URL to asset.downloadUrl,
                        DownloadAndVerifyWorker.KEY_FILENAME to "${emulatorId}_${asset.assetName}",
                        DownloadAndVerifyWorker.KEY_EXPECTED_SHA256 to asset.expectedSha256,
                        DownloadAndVerifyWorker.KEY_EXPECTED_CERT_SHA256 to asset.expectedSigningCertSha256,
                        DownloadAndVerifyWorker.KEY_RELEASE_TAG to asset.versionTag
                    )
                )
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "dl_$emulatorId",
                ExistingWorkPolicy.REPLACE,
                req
            )
            logger.log("DOWNLOAD", "INFO", "Descarga encolada para ${asset.assetName} (${asset.versionTag}).", emulatorId)
            _uiState.update { it.copy(bannerMessage = "Descargando ${row.entry.name} (${asset.versionTag})...") }
        }
    }

    fun installVerifiedApk(emulatorId: String) {
        viewModelScope.launch {
            val row = _uiState.value.catalogRows.firstOrNull { it.entry.id == emulatorId } ?: return@launch
            val selected = row.variantResolution as? VariantResolution.Selected ?: return@launch
            val apkPath = row.persistedState?.downloadedApkPath
            if (apkPath.isNullOrBlank()) {
                _uiState.update { it.copy(bannerMessage = "Primero descarga el APK de ${row.entry.name}.") }
                return@launch
            }
            val result = appPackageInstaller.verifyAndStartInstall(
                emulatorId = emulatorId,
                apkFile = File(apkPath),
                expectedPackageId = selected.variant.packageId,
                expectedSha256 = selected.variant.source.expectedSha256 ?: row.persistedState.downloadedSha256,
                expectedSigningCertSha256 = selected.variant.source.signingCertSha256,
                onProgress = {}
            )
            result.onFailure { err ->
                logger.log("INSTALLER", "ERROR", "Instalación rechazada: ${err.message}", emulatorId)
                _uiState.update { it.copy(bannerMessage = err.message) }
            }
        }
    }

    fun confirmUninstallEmulator(emulatorId: String, packageId: String) {
        viewModelScope.launch {
            logger.log("INSTALLER", "WARN", "Usuario confirmó desinstalación destructiva de $packageId.", emulatorId)
            appPackageInstaller.uninstallPackage(emulatorId, packageId)
        }
    }

    suspend fun buildExportableLogsText(): String = logger.exportSanitizedText()

    private fun readPermissions(): PermissionsState {
        val storage = StorageAccessProbe.hasManageExternalStorage()
        val install = PackageInstallerProbe.canRequestPackageInstalls(appContext)
        return PermissionsState(
            manageExternalStorageGranted = storage,
            requestInstallPackagesGranted = install,
            limitedModeActive = !storage || !install
        )
    }

    private fun rebuildCatalogRows() {
        val state = _uiState.value
        val manifest = state.loadedManifest?.manifest ?: return
        val profile = state.resolvedProfile?.profile ?: return
        val pm = appContext.packageManager

        val rows = manifest.emulators
            .filter { state.includeOptionalEmulators || !it.optional }
            .map { entry ->
                val useAlt = entry.id == "azahar" && state.useAzaharGooglePlay
                val variantRes = VariantResolver.resolve(entry, profile, useAltVariant = useAlt)
                val selected = variantRes as? VariantResolution.Selected
                val installed = selected?.let { sel ->
                    InstalledEmulatorProbe.inspectPackage(
                        pm = pm,
                        id = entry.id,
                        displayName = entry.name,
                        packageName = sel.variant.packageId
                    )
                }
                val conflict = if (selected != null && installed != null) {
                    PackageConflictEvaluator.evaluate(
                        installed = installed,
                        expectedCertSha256 = selected.variant.source.signingCertSha256
                    )
                } else {
                    null
                }
                val persisted = latestInstallStates[entry.id]
                val resolved = resolvedUrlsCache[entry.id]
                val candidateTag = resolved?.versionTag ?: selected?.variant?.source?.pinnedVersion

                // Reconoce el tag del release instalado (también para instalaciones hechas antes de esta versión)
                val sameInstalledVersion = installed?.installed == true &&
                    persisted != null &&
                    (persisted.status == "INSTALLED" || persisted.status == "VERIFIED") &&
                    !persisted.installedVersionName.isNullOrBlank() &&
                    persisted.installedVersionName.equals(installed.versionName, ignoreCase = true)

                val effectiveInstalledReleaseTag = if (sameInstalledVersion) {
                    persisted!!.downloadedReleaseTag ?: run {
                        val apkName = persisted.downloadedApkPath?.let { File(it).name }.orEmpty()
                        val cand = candidateTag.orEmpty()
                        val normCand = VersionCompatibilityGuard.normalizeVersion(cand)
                        if (cand.isNotBlank() && (apkName.contains(cand, ignoreCase = true) || apkName.contains(normCand, ignoreCase = true))) {
                            cand
                        } else {
                            null
                        }
                    }
                } else {
                    null
                }

                val verCheck = selected?.let { sel ->
                    VersionCompatibilityGuard.evaluate(
                        installedVersion = installed?.versionName,
                        installedSchemaVersion = persisted?.appliedSchemaVersion,
                        targetVariant = sel.variant,
                        candidateVersion = candidateTag ?: sel.variant.source.pinnedVersion,
                        installedVersionCode = installed?.versionCode,
                        installedReleaseTag = effectiveInstalledReleaseTag,
                        recordedInstalledVersionCode = persisted?.downloadedVersionCode,
                        installedLastUpdateTimeMs = installed?.lastUpdateTimeMs,
                        releasePublishedAtMs = resolved?.publishedAtMs
                    )
                }
                val apkFileExists = persisted?.downloadedApkPath
                    ?.takeIf { it.isNotBlank() }
                    ?.let { File(it).isFile }
                    ?: false
                EmulatorCatalogRow(
                    entry = entry,
                    variantResolution = variantRes,
                    installedRecord = installed,
                    conflictEvaluation = conflict,
                    versionCheck = verCheck,
                    persistedState = persisted,
                    resolvedVersionTag = resolved?.versionTag,
                    resolvedDownloadUrl = resolved?.downloadUrl,
                    hasCachedApkFile = apkFileExists
                )
            }

        _uiState.update { it.copy(catalogRows = rows) }
    }
}
