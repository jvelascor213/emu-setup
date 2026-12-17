package com.emusetup.app.phase0.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConfigTier {
    AUTO,
    ASISTIDO,
    MANUAL,
    PENDING_VALIDATION
}

@Serializable
enum class TriState {
    YES,
    NO,
    PARTIAL,
    NOT_APPLICABLE,
    UNKNOWN
}

@Serializable
enum class ConfigLocation {
    SHARED_STORAGE,
    ANDROID_DATA,
    DATA_DATA,
    BOTH_SHARED_AND_PRIVATE,
    UNKNOWN
}

@Serializable
enum class DualScreenClassification {
    DUAL_PHYSICAL_LIKELY,
    SINGLE_WITH_EXTERNAL_DISPLAY,
    SINGLE_PHYSICAL,
    AMBIGUOUS_NEEDS_CONFIRMATION
}

@Serializable
data class DeviceBuildInfo(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val product: String,
    val hardware: String,
    val board: String,
    val supportedAbis: List<String>,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String
)

@Serializable
data class PermissionsState(
    val manageExternalStorageGranted: Boolean,
    val requestInstallPackagesGranted: Boolean,
    val limitedModeActive: Boolean
)

@Serializable
data class StorageVolumeRecord(
    val description: String,
    val isPrimary: Boolean,
    val isRemovable: Boolean,
    val isEmulated: Boolean,
    val state: String,
    val uuid: String?,
    val mediaStoreVolumeName: String?,
    val directoryPath: String?,
    val totalBytes: Long?,
    val availableBytes: Long?,
    val canWriteRoot: Boolean,
    val detectedKnownDirs: List<String>
)

@Serializable
data class DirectStorageProbeResult(
    val timestampIso: String,
    val targetPackage: String?,
    val targetPath: String,
    val manageExternalStorageGranted: Boolean,
    val exists: Boolean,
    val isDirectory: Boolean,
    val canRead: Boolean,
    val canWrite: Boolean,
    val listFilesReturnedNull: Boolean,
    val listFilesCount: Int?,
    val listFilesSample: List<String>,
    val createFileAttempted: Boolean,
    val createFileSucceeded: Boolean,
    val errorType: String?,
    val errorMessage: String?
)

@Serializable
data class SafProbeResult(
    val timestampIso: String,
    val requestedInitialPath: String,
    val outcome: String,
    val returnedTreeUri: String?,
    val documentName: String?,
    val canRead: Boolean?,
    val canWrite: Boolean?,
    val listFilesCount: Int?,
    val createFileSucceeded: Boolean?,
    val errorMessage: String?
)

@Serializable
data class InstalledPackageRecord(
    val id: String,
    val displayName: String,
    val packageName: String,
    val installed: Boolean,
    val versionName: String?,
    val versionCode: Long?,
    val signingCertSha256: List<String>,
    val sharedPackageConflictNote: String? = null,
    val lastUpdateTimeMs: Long? = null
)

@Serializable
data class PackageInstallerEvent(
    val timestampIso: String,
    val operation: String,
    val assetName: String?,
    val apkSha256: String?,
    val targetPackage: String,
    val sessionId: Int?,
    val statusCode: Int,
    val statusName: String,
    val statusMessage: String?,
    val otherPackageName: String?
)

@Serializable
data class DisplayProductInfoRecord(
    val name: String?,
    val manufacturerPnpId: String?,
    val productId: String?,
    val modelYear: Int?,
    val manufactureWeek: Int?,
    val manufactureYear: Int?,
    val connectionToSinkType: Int,
    val connectionToSinkLabel: String
)

@Serializable
data class DisplayModeRecord(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float
)

@Serializable
data class DisplayRecord(
    val displayId: Int,
    val name: String,
    val flags: Int,
    val decodedFlags: List<String>,
    val inPresentationCategory: Boolean,
    val state: Int,
    val stateLabel: String,
    val rotation: Int,
    val isValid: Boolean,
    val activeMode: DisplayModeRecord,
    val supportedModesCount: Int,
    val densityDpi: Int?,
    val deviceProductInfo: DisplayProductInfoRecord?
)

@Serializable
data class DisplayHeuristicResult(
    val classification: DualScreenClassification,
    val confidence: String,
    val reasons: List<String>,
    val secondaryDisplayIds: List<Int>,
    val externalDisplayIds: List<Int>
)

@Serializable
data class DisplayHotplugEvent(
    val timestampIso: String,
    val eventType: String,
    val displayId: Int,
    val displayName: String?
)

@Serializable
data class MotionRangeRecord(
    val axis: Int,
    val axisName: String,
    val source: Int,
    val min: Float,
    val max: Float,
    val flat: Float,
    val fuzz: Float
)

@Serializable
data class InputDeviceRecord(
    val id: Int,
    val name: String,
    val descriptor: String,
    val vendorId: Int,
    val productId: Int,
    val controllerNumber: Int,
    val isExternal: Boolean,
    val isVirtual: Boolean,
    val sources: Int,
    val decodedSources: List<String>,
    val isGamepadOrJoystick: Boolean,
    val vibratorCount: Int,
    val supportedGamepadKeys: Map<String, Boolean>,
    val motionRanges: List<MotionRangeRecord>
)

@Serializable
data class InputHotplugEvent(
    val timestampIso: String,
    val eventType: String,
    val deviceId: Int,
    val deviceName: String?
)

@Serializable
data class LiveInputSample(
    val timestampIso: String,
    val deviceId: Int,
    val deviceName: String,
    val deviceDescriptor: String,
    val eventKind: String,
    val codeOrAxis: Int,
    val label: String,
    val value: Float
)

@Serializable
data class CapabilityMatrixEntry(
    val emulatorId: String,
    val emulatorName: String,
    val packageName: String,
    val hypothesisTier: ConfigTier,
    val testChecklistSteps: List<String>,
    val tested: Boolean = false,
    val observedVersionName: String? = null,
    val configLocation: ConfigLocation = ConfigLocation.UNKNOWN,
    val observedConfigPaths: String = "",
    val supportsCustomDataDirInSharedStorage: TriState = TriState.UNKNOWN,
    val supportsConfigImportFromSharedStorage: TriState = TriState.UNKNOWN,
    val supportsGpuDriverInstallFromSharedStorage: TriState = TriState.UNKNOWN,
    val respectsConfigurableRomBiosPaths: TriState = TriState.UNKNOWN,
    val dualScreenLayoutStorage: ConfigLocation = ConfigLocation.UNKNOWN,
    val suggestedTier: ConfigTier = ConfigTier.PENDING_VALIDATION,
    val confirmedTier: ConfigTier = ConfigTier.PENDING_VALIDATION,
    val notes: String = ""
)

@Serializable
data class Phase0Report(
    val schemaVersion: String = "1.0.0-phase0",
    val generatedAtIso: String,
    val appVersionName: String,
    val sanitizedSdUuid: Boolean,
    val deviceBuild: DeviceBuildInfo,
    val permissions: PermissionsState,
    val storageVolumes: List<StorageVolumeRecord>,
    val directStorageProbes: List<DirectStorageProbeResult>,
    val safProbes: List<SafProbeResult>,
    val sharedStorageProbes: List<DirectStorageProbeResult>,
    val dummyAppStatus: InstalledPackageRecord,
    val packageInstallerEvents: List<PackageInstallerEvent>,
    val displays: List<DisplayRecord>,
    val displayHeuristic: DisplayHeuristicResult,
    val userDualScreenConfirmation: TriState,
    val displayHotplugEvents: List<DisplayHotplugEvent>,
    val inputDevices: List<InputDeviceRecord>,
    val inputHotplugEvents: List<InputHotplugEvent>,
    val liveInputSamples: List<LiveInputSample>,
    val installedEmulators: List<InstalledPackageRecord>,
    val capabilityMatrix: List<CapabilityMatrixEntry>
)
