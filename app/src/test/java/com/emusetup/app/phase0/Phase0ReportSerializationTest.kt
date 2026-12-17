package com.emusetup.app.phase0

import com.emusetup.app.phase0.export.Phase0ReportExporter
import com.emusetup.app.phase0.matrix.CapabilityMatrixDefaults
import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DisplayHeuristicResult
import com.emusetup.app.phase0.model.DualScreenClassification
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.PermissionsState
import com.emusetup.app.phase0.model.Phase0Report
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.model.TriState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase0ReportSerializationTest {

    @Test
    fun phase0Report_roundTripsJsonAndSanitizesSdUuid() {
        val report = Phase0Report(
            generatedAtIso = "2026-12-16T19:00:00Z",
            appVersionName = "0.1.0-phase0",
            sanitizedSdUuid = true,
            deviceBuild = DeviceBuildInfo(
                manufacturer = "AYN",
                brand = "AYN",
                model = "Thor",
                device = "thor",
                product = "thor",
                hardware = "qcom",
                board = "kalama",
                supportedAbis = listOf("arm64-v8a"),
                androidRelease = "13",
                sdkInt = 33,
                securityPatch = "2024-01-01"
            ),
            permissions = PermissionsState(
                manageExternalStorageGranted = true,
                requestInstallPackagesGranted = true,
                limitedModeActive = false
            ),
            storageVolumes = listOf(
                StorageVolumeRecord(
                    description = "SD Card",
                    isPrimary = false,
                    isRemovable = true,
                    isEmulated = false,
                    state = "mounted",
                    uuid = "6D5B-7089",
                    mediaStoreVolumeName = "6d5b-7089",
                    directoryPath = "/storage/6D5B-7089",
                    totalBytes = 1000L,
                    availableBytes = 500L,
                    canWriteRoot = true,
                    detectedKnownDirs = listOf("/storage/6D5B-7089/bios")
                )
            ),
            directStorageProbes = emptyList(),
            safProbes = emptyList(),
            sharedStorageProbes = emptyList(),
            dummyAppStatus = InstalledPackageRecord(
                id = "probe_dummy",
                displayName = "Dummy",
                packageName = "com.emusetup.probedummy",
                installed = false,
                versionName = null,
                versionCode = null,
                signingCertSha256 = emptyList()
            ),
            packageInstallerEvents = emptyList(),
            displays = emptyList(),
            displayHeuristic = DisplayHeuristicResult(
                classification = DualScreenClassification.SINGLE_PHYSICAL,
                confidence = "HIGH",
                reasons = emptyList(),
                secondaryDisplayIds = emptyList(),
                externalDisplayIds = emptyList()
            ),
            userDualScreenConfirmation = TriState.UNKNOWN,
            displayHotplugEvents = emptyList(),
            inputDevices = emptyList(),
            inputHotplugEvents = emptyList(),
            liveInputSamples = emptyList(),
            installedEmulators = emptyList(),
            capabilityMatrix = CapabilityMatrixDefaults.createInitialEntries()
        )

        val jsonText = Phase0ReportExporter.toJsonString(report, redactSdUuid = true)
        assertFalse(jsonText.contains("6D5B-7089", ignoreCase = true))
        assertTrue(jsonText.contains("[REDACTED_SD_UUID]"))

        val decoded = Phase0ReportExporter.fromJsonString(jsonText)
        assertEquals(report.schemaVersion, decoded.schemaVersion)
        assertEquals(9, decoded.capabilityMatrix.size)
        assertEquals("[REDACTED_SD_UUID]", decoded.storageVolumes.first().uuid)
        assertEquals("[REDACTED_SD_UUID]", decoded.storageVolumes.first().mediaStoreVolumeName)
    }
}
