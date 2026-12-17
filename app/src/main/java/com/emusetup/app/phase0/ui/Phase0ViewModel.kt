package com.emusetup.app.phase0.ui

import android.app.Application
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.net.Uri
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.emusetup.app.BuildConfig
import com.emusetup.app.phase0.export.Phase0ReportExporter
import com.emusetup.app.phase0.matrix.CapabilityMatrixStore
import com.emusetup.app.phase0.matrix.CapabilityTierRules
import com.emusetup.app.phase0.model.CapabilityMatrixEntry
import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DirectStorageProbeResult
import com.emusetup.app.phase0.model.DisplayHeuristicResult
import com.emusetup.app.phase0.model.DisplayHotplugEvent
import com.emusetup.app.phase0.model.DisplayRecord
import com.emusetup.app.phase0.model.InputDeviceRecord
import com.emusetup.app.phase0.model.InputHotplugEvent
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.LiveInputSample
import com.emusetup.app.phase0.model.PackageInstallerEvent
import com.emusetup.app.phase0.model.PermissionsState
import com.emusetup.app.phase0.model.Phase0Report
import com.emusetup.app.phase0.model.SafProbeResult
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.probe.DisplayDualScreenHeuristic
import com.emusetup.app.phase0.probe.DisplaySignalProbe
import com.emusetup.app.phase0.probe.InputDeviceProbe
import com.emusetup.app.phase0.probe.InstalledEmulatorProbe
import com.emusetup.app.phase0.probe.PackageInstallerEventBus
import com.emusetup.app.phase0.probe.PackageInstallerProbe
import com.emusetup.app.phase0.probe.PendingUserActionPrompt
import com.emusetup.app.phase0.probe.StorageAccessProbe
import com.emusetup.app.phase0.probe.StorageVolumeProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

data class Phase0UiState(
    val deviceBuild: DeviceBuildInfo,
    val permissions: PermissionsState,
    val storageVolumes: List<StorageVolumeRecord> = emptyList(),
    val directStorageProbes: List<DirectStorageProbeResult> = emptyList(),
    val safProbes: List<SafProbeResult> = emptyList(),
    val sharedStorageProbes: List<DirectStorageProbeResult> = emptyList(),
    val dummyAppStatus: InstalledPackageRecord,
    val packageInstallerEvents: List<PackageInstallerEvent> = emptyList(),
    val installInProgress: Boolean = false,
    val installProgress: Float = 0f,
    val displays: List<DisplayRecord> = emptyList(),
    val displayHeuristic: DisplayHeuristicResult,
    val userDualScreenConfirmation: TriState = TriState.UNKNOWN,
    val displayHotplugEvents: List<DisplayHotplugEvent> = emptyList(),
    val inputDevices: List<InputDeviceRecord> = emptyList(),
    val inputHotplugEvents: List<InputHotplugEvent> = emptyList(),
    val liveInputSamples: List<LiveInputSample> = emptyList(),
    val installedEmulators: List<InstalledPackageRecord> = emptyList(),
    val capabilityMatrix: List<CapabilityMatrixEntry> = emptyList(),
    val redactSdUuidOnExport: Boolean = true,
    val statusBannerMessage: String? = null
)

class Phase0ViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val matrixStore = CapabilityMatrixStore(appContext)

    private val _uiState: MutableStateFlow<Phase0UiState>
    val uiState: StateFlow<Phase0UiState>

    private val _installerPrompts = MutableSharedFlow<PendingUserActionPrompt>(extraBufferCapacity = 8)
    val installerPrompts: SharedFlow<PendingUserActionPrompt> = _installerPrompts.asSharedFlow()

    private var displayListener: DisplayManager.DisplayListener? = null
    private var inputListener: InputManager.InputDeviceListener? = null
    private var pendingSafRequestedPath: String = "primary:Android/data"

    init {
        val build = DisplaySignalProbe.captureBuildInfo()
        val displays = DisplaySignalProbe.captureDisplays(appContext)
        val perms = readPermissions()
        val installed = InstalledEmulatorProbe.captureInstalledEmulators(appContext.packageManager)
        val matrix = matrixStore.load().map { entry ->
            val pkg = installed.firstOrNull { it.id == entry.emulatorId }
            entry.copy(observedVersionName = pkg?.versionName ?: entry.observedVersionName)
        }

        _uiState = MutableStateFlow(
            Phase0UiState(
                deviceBuild = build,
                permissions = perms,
                storageVolumes = StorageVolumeProbe.captureVolumes(appContext),
                dummyAppStatus = PackageInstallerProbe.inspectDummyApp(appContext),
                displays = displays,
                displayHeuristic = DisplayDualScreenHeuristic.evaluate(build, displays),
                inputDevices = InputDeviceProbe.captureInputDevices(),
                installedEmulators = installed,
                capabilityMatrix = matrix
            )
        )
        uiState = _uiState.asStateFlow()

        observeInstallerEvents()
        registerHardwareListeners()
    }

    private fun readPermissions(): PermissionsState {
        val storage = StorageAccessProbe.hasManageExternalStorage()
        val install = PackageInstallerProbe.canRequestPackageInstalls(appContext)
        return PermissionsState(
            manageExternalStorageGranted = storage,
            requestInstallPackagesGranted = install,
            limitedModeActive = !storage || !install
        )
    }

    private fun observeInstallerEvents() {
        viewModelScope.launch {
            PackageInstallerEventBus.events.collect { ev ->
                val dummy = PackageInstallerProbe.inspectDummyApp(appContext)
                _uiState.update { state ->
                    state.copy(
                        dummyAppStatus = dummy,
                        installInProgress = false,
                        installProgress = 0f,
                        packageInstallerEvents = (listOf(ev) + state.packageInstallerEvents).take(40),
                        statusBannerMessage = "${ev.operation}: ${ev.statusName}"
                    )
                }
            }
        }
        viewModelScope.launch {
            PackageInstallerEventBus.userActions.collect { prompt ->
                _installerPrompts.emit(prompt)
            }
        }
    }

    private fun registerHardwareListeners() {
        displayListener = DisplaySignalProbe.registerHotplugListener(appContext) { ev ->
            val displays = DisplaySignalProbe.captureDisplays(appContext)
            _uiState.update { state ->
                state.copy(
                    displays = displays,
                    displayHeuristic = DisplayDualScreenHeuristic.evaluate(state.deviceBuild, displays),
                    displayHotplugEvents = (listOf(ev) + state.displayHotplugEvents).take(30)
                )
            }
        }
        inputListener = InputDeviceProbe.registerHotplugListener(appContext) { ev ->
            val inputs = InputDeviceProbe.captureInputDevices()
            _uiState.update { state ->
                state.copy(
                    inputDevices = inputs,
                    inputHotplugEvents = (listOf(ev) + state.inputHotplugEvents).take(30)
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        displayListener?.let { DisplaySignalProbe.unregisterHotplugListener(appContext, it) }
        inputListener?.let { InputDeviceProbe.unregisterHotplugListener(appContext, it) }
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val perms = readPermissions()
            val volumes = StorageVolumeProbe.captureVolumes(appContext)
            val dummy = PackageInstallerProbe.inspectDummyApp(appContext)
            val displays = DisplaySignalProbe.captureDisplays(appContext)
            val inputs = InputDeviceProbe.captureInputDevices()
            val emulators = InstalledEmulatorProbe.captureInstalledEmulators(appContext.packageManager)

            _uiState.update { state ->
                val syncedMatrix = state.capabilityMatrix.map { entry ->
                    val pkg = emulators.firstOrNull { it.id == entry.emulatorId }
                    if (pkg?.installed == true) entry.copy(observedVersionName = pkg.versionName) else entry
                }
                state.copy(
                    permissions = perms,
                    storageVolumes = volumes,
                    dummyAppStatus = dummy,
                    displays = displays,
                    displayHeuristic = DisplayDualScreenHeuristic.evaluate(state.deviceBuild, displays),
                    inputDevices = inputs,
                    installedEmulators = emulators,
                    capabilityMatrix = syncedMatrix
                )
            }
        }
    }

    fun runDirectAndroidDataProbe() {
        viewModelScope.launch(Dispatchers.IO) {
            val installedPkgs = _uiState.value.installedEmulators
                .filter { it.installed }
                .map { it.packageName }
                .ifEmpty {
                    listOf(
                        "dev.eden.eden_emulator",
                        "info.cemu.cemu",
                        "com.retroarch.aarch64"
                    )
                }
            val results = StorageAccessProbe.probeAndroidDataDirect(installedPkgs)
            _uiState.update {
                it.copy(
                    permissions = readPermissions(),
                    directStorageProbes = results,
                    statusBannerMessage = "Prueba directa Android/data completada (${results.size} rutas)."
                )
            }
        }
    }

    fun runSharedStorageWriteProbe() {
        viewModelScope.launch(Dispatchers.IO) {
            val roots = _uiState.value.storageVolumes
                .mapNotNull { it.directoryPath }
                .distinct()
            val results = StorageAccessProbe.probeSharedStorageWritable(roots)
            _uiState.update {
                it.copy(
                    permissions = readPermissions(),
                    sharedStorageProbes = results,
                    statusBannerMessage = "Prueba almacenamiento compartido completada (${results.size} volúmenes)."
                )
            }
        }
    }

    fun prepareSafProbe(requestedPath: String) {
        pendingSafRequestedPath = requestedPath
    }

    fun onSafTreeResult(uri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = StorageAccessProbe.evaluateSafResult(appContext, pendingSafRequestedPath, uri)
            _uiState.update {
                it.copy(
                    safProbes = (listOf(result) + it.safProbes).take(20),
                    statusBannerMessage = "SAF (${result.requestedInitialPath}): ${result.outcome}"
                )
            }
        }
    }

    fun installDummyAsset(assetPath: String, operationLabel: String) {
        if (!PackageInstallerProbe.canRequestPackageInstalls(appContext)) {
            _uiState.update {
                it.copy(
                    permissions = readPermissions(),
                    statusBannerMessage = "Permiso REQUEST_INSTALL_PACKAGES denegado (modo limitado). Concédelo para probar PackageInstaller."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(installInProgress = true, installProgress = 0f) }
            val result = PackageInstallerProbe.installBundledApk(
                context = appContext,
                assetPath = assetPath,
                operationLabel = operationLabel,
                onProgress = { p -> _uiState.update { it.copy(installProgress = p) } }
            )
            result.onFailure { err ->
                _uiState.update {
                    it.copy(
                        installInProgress = false,
                        installProgress = 0f,
                        statusBannerMessage = "Error iniciando $operationLabel: ${err.message}"
                    )
                }
            }
        }
    }

    fun confirmUninstallDummy() {
        PackageInstallerProbe.uninstallDummy(appContext)
    }

    fun setUserDualScreenConfirmation(value: TriState) {
        _uiState.update { it.copy(userDualScreenConfirmation = value) }
    }

    fun recordLiveKeyEvent(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return
        val dev = event.device
        val sample = LiveInputSample(
            timestampIso = Instant.now().toString(),
            deviceId = event.deviceId,
            deviceName = dev?.name ?: "unknown",
            deviceDescriptor = dev?.descriptor.orEmpty(),
            eventKind = "KEY_DOWN",
            codeOrAxis = event.keyCode,
            label = KeyEvent.keyCodeToString(event.keyCode),
            value = 1f
        )
        _uiState.update { it.copy(liveInputSamples = (listOf(sample) + it.liveInputSamples).take(30)) }
    }

    fun recordLiveMotionEvent(event: MotionEvent) {
        val dev = event.device ?: return
        val axesToCheck = listOf(
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y,
            MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
            MotionEvent.AXIS_RX, MotionEvent.AXIS_RY,
            MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
            MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS
        )
        val activeAxis = axesToCheck.firstOrNull { axis -> kotlin.math.abs(event.getAxisValue(axis)) >= 0.6f }
            ?: return
        val axisVal = event.getAxisValue(activeAxis)
        val latest = _uiState.value.liveInputSamples.firstOrNull()
        if (latest != null && latest.eventKind == "AXIS" && latest.codeOrAxis == activeAxis &&
            kotlin.math.sign(latest.value) == kotlin.math.sign(axisVal)
        ) {
            return
        }
        val sample = LiveInputSample(
            timestampIso = Instant.now().toString(),
            deviceId = event.deviceId,
            deviceName = dev.name.orEmpty(),
            deviceDescriptor = dev.descriptor.orEmpty(),
            eventKind = "AXIS",
            codeOrAxis = activeAxis,
            label = MotionEvent.axisToString(activeAxis),
            value = axisVal
        )
        _uiState.update { it.copy(liveInputSamples = (listOf(sample) + it.liveInputSamples).take(30)) }
    }

    fun updateMatrixEntry(updated: CapabilityMatrixEntry) {
        val withSuggested = updated.copy(
            suggestedTier = CapabilityTierRules.deriveSuggestedTier(updated)
        )
        val nextList = _uiState.value.capabilityMatrix.map {
            if (it.emulatorId == withSuggested.emulatorId) withSuggested else it
        }
        _uiState.update { it.copy(capabilityMatrix = nextList) }
        viewModelScope.launch(Dispatchers.IO) {
            matrixStore.save(nextList)
        }
    }

    fun setRedactSdUuid(redact: Boolean) {
        _uiState.update { it.copy(redactSdUuidOnExport = redact) }
    }

    fun buildCurrentReport(): Phase0Report {
        val s = _uiState.value
        return Phase0Report(
            generatedAtIso = Instant.now().toString(),
            appVersionName = BuildConfig.VERSION_NAME,
            sanitizedSdUuid = s.redactSdUuidOnExport,
            deviceBuild = s.deviceBuild,
            permissions = s.permissions,
            storageVolumes = s.storageVolumes,
            directStorageProbes = s.directStorageProbes,
            safProbes = s.safProbes,
            sharedStorageProbes = s.sharedStorageProbes,
            dummyAppStatus = s.dummyAppStatus,
            packageInstallerEvents = s.packageInstallerEvents,
            displays = s.displays,
            displayHeuristic = s.displayHeuristic,
            userDualScreenConfirmation = s.userDualScreenConfirmation,
            displayHotplugEvents = s.displayHotplugEvents,
            inputDevices = s.inputDevices,
            inputHotplugEvents = s.inputHotplugEvents,
            liveInputSamples = s.liveInputSamples,
            installedEmulators = s.installedEmulators,
            capabilityMatrix = s.capabilityMatrix
        )
    }

    fun exportReportToUri(uri: Uri) {
        viewModelScope.launch {
            val report = buildCurrentReport()
            val result = withContext(Dispatchers.IO) {
                Phase0ReportExporter.writeToUri(appContext, uri, report, _uiState.value.redactSdUuidOnExport)
            }
            _uiState.update {
                it.copy(
                    statusBannerMessage = result.fold(
                        onSuccess = { "Informe JSON guardado correctamente." },
                        onFailure = { err -> "Error guardando JSON: ${err.message}" }
                    )
                )
            }
        }
    }

    fun setStatusBanner(msg: String?) {
        _uiState.update { it.copy(statusBannerMessage = msg) }
    }
}
