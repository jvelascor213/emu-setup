package com.emusetup.app.core.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.emusetup.app.core.data.EmulatorInstallStateDao
import com.emusetup.app.core.data.EmulatorInstallStateEntity
import com.emusetup.app.core.data.OperationLogEntity
import com.emusetup.app.core.data.OperationLogger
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
import com.emusetup.app.core.worker.DownloadAndVerifyWorker
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.PermissionsState
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.probe.DisplaySignalProbe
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
import javax.inject.Inject

data class EmulatorCatalogRow(
    val entry: EmulatorManifestEntry,
    val variantResolution: VariantResolution,
    val installedRecord: InstalledPackageRecord?,
    val conflictEvaluation: InstallConflictEvaluation?,
    val versionCheck: VersionCompatibilityCheck?,
    val persistedState: EmulatorInstallStateEntity?,
    val resolvedDownloadUrl: String? = null,
    val resolvedVersionTag: String? = null
)

data class CoreUiState(
    val permissions: PermissionsState = PermissionsState(false, false, true),
    val loadedManifest: LoadedManifest? = null,
    val manifestError: String? = null,
    val remoteManifestUrlInput: String = "",
    val resolvedProfile: ResolvedDeviceProfile? = null,
    val userDualConfirmation: TriState = TriState.UNKNOWN,
    val useAzaharGooglePlay: Boolean = false,
    val includeOptionalEmulators: Boolean = false,
    val catalogRows: List<EmulatorCatalogRow> = emptyList(),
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
    private val installStateDao: EmulatorInstallStateDao,
    private val logger: OperationLogger
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoreUiState())
    val uiState: StateFlow<CoreUiState> = _uiState.asStateFlow()

    private val _installPrompts = MutableSharedFlow<AppInstallConfirmationPrompt>(extraBufferCapacity = 8)
    val installPrompts: SharedFlow<AppInstallConfirmationPrompt> = _installPrompts.asSharedFlow()

    private var latestInstallStates: Map<String, EmulatorInstallStateEntity> = emptyMap()
    private var resolvedUrlsCache: Map<String, Pair<String, String>> = emptyMap()

    init {
        observeDatabase()
        observeInstallerBus()
        refreshPermissionsAndManifest()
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
                _uiState.update { it.copy(bannerMessage = "${ev.emulatorId}: ${ev.status}") }
                rebuildCatalogRows()
            }
        }
    }

    fun refreshPermissionsAndManifest(remoteUrl: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val perms = readPermissions()
            _uiState.update { it.copy(permissions = perms, isBusy = true) }

            val result = manifestRepository.loadManifest(remoteManifestUrl = remoteUrl)
            result.onSuccess { loaded ->
                logger.log(
                    category = "MANIFEST",
                    level = "SUCCESS",
                    message = "Manifiesto v${loaded.manifest.manifestVersion} verificado Ed25519 (${loaded.origin}, key=${loaded.signatureKeyId})."
                )
                loaded.warning?.let { warn ->
                    logger.log("MANIFEST", "WARN", warn)
                }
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
                logger.log("MANIFEST", "ERROR", "Error cargando manifiesto firmado: ${err.message}")
                _uiState.update {
                    it.copy(
                        manifestError = err.message ?: "Error desconocido al verificar manifiesto.",
                        isBusy = false
                    )
                }
            }
        }
    }

    fun refreshPermissionsOnly() {
        _uiState.update { it.copy(permissions = readPermissions()) }
        rebuildCatalogRows()
    }

    fun setRemoteManifestUrl(url: String) {
        _uiState.update { it.copy(remoteManifestUrlInput = url) }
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
                resolvedUrlsCache = resolvedUrlsCache + (emulatorId to (asset.versionTag to asset.downloadUrl))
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

            val assetRes = releaseProviderRegistry.resolveAsset(selected.variant.source, preferPinned = true)
            val asset = assetRes.getOrElse { err ->
                logger.log("PROVIDER", "ERROR", "No se pudo resolver URL de descarga: ${err.message}", emulatorId)
                _uiState.update { it.copy(bannerMessage = "Error resolviendo URL: ${err.message}") }
                return@launch
            }

            if (asset.expectedSha256.isNullOrBlank() || asset.expectedSigningCertSha256.isNullOrBlank()) {
                val msg = "Descarga/instalación bloqueada por seguridad (RF-04): faltan expected_sha256 o signing_cert_sha256 fijados en el manifiesto para ${row.entry.name}."
                logger.log("VERIFY", "WARN", msg, emulatorId)
                _uiState.update { it.copy(bannerMessage = msg) }
                return@launch
            }

            val req = OneTimeWorkRequestBuilder<DownloadAndVerifyWorker>()
                .setInputData(
                    workDataOf(
                        DownloadAndVerifyWorker.KEY_EMULATOR_ID to emulatorId,
                        DownloadAndVerifyWorker.KEY_PACKAGE_ID to selected.variant.packageId,
                        DownloadAndVerifyWorker.KEY_VARIANT_ID to selected.variant.variantId,
                        DownloadAndVerifyWorker.KEY_DOWNLOAD_URL to asset.downloadUrl,
                        DownloadAndVerifyWorker.KEY_FILENAME to "${emulatorId}_${asset.assetName}",
                        DownloadAndVerifyWorker.KEY_EXPECTED_SHA256 to asset.expectedSha256,
                        DownloadAndVerifyWorker.KEY_EXPECTED_CERT_SHA256 to asset.expectedSigningCertSha256
                    )
                )
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "dl_$emulatorId",
                ExistingWorkPolicy.REPLACE,
                req
            )
            logger.log("DOWNLOAD", "INFO", "Descarga encolada en WorkManager para ${asset.assetName}.", emulatorId)
            _uiState.update { it.copy(bannerMessage = "Descarga encolada para ${row.entry.name}.") }
        }
    }

    fun installVerifiedApk(emulatorId: String) {
        viewModelScope.launch {
            val row = _uiState.value.catalogRows.firstOrNull { it.entry.id == emulatorId } ?: return@launch
            val selected = row.variantResolution as? VariantResolution.Selected ?: return@launch
            val apkPath = row.persistedState?.downloadedApkPath
            if (apkPath.isNullOrBlank()) {
                _uiState.update { it.copy(bannerMessage = "Primero descarga y verifica el APK de ${row.entry.name}.") }
                return@launch
            }
            val result = appPackageInstaller.verifyAndStartInstall(
                emulatorId = emulatorId,
                apkFile = File(apkPath),
                expectedPackageId = selected.variant.packageId,
                expectedSha256 = selected.variant.source.expectedSha256,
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
                val verCheck = selected?.let { sel ->
                    VersionCompatibilityGuard.evaluate(
                        installedVersion = installed?.versionName,
                        installedSchemaVersion = persisted?.appliedSchemaVersion,
                        targetVariant = sel.variant
                    )
                }
                val resolved = resolvedUrlsCache[entry.id]
                EmulatorCatalogRow(
                    entry = entry,
                    variantResolution = variantRes,
                    installedRecord = installed,
                    conflictEvaluation = conflict,
                    versionCheck = verCheck,
                    persistedState = persisted,
                    resolvedVersionTag = resolved?.first,
                    resolvedDownloadUrl = resolved?.second
                )
            }

        _uiState.update { it.copy(catalogRows = rows) }
    }
}
