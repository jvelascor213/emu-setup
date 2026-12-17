package com.emusetup.app.core

import com.emusetup.app.core.manifest.DeviceProfileResolver
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VariantResolver
import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DisplayModeRecord
import com.emusetup.app.phase0.model.DisplayProductInfoRecord
import com.emusetup.app.phase0.model.DisplayRecord
import com.emusetup.app.phase0.model.TriState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DeviceProfileAndVariantResolverTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val manifest: EmuManifest by lazy {
        json.decodeFromString(
            File("src/main/assets/manifest/manifest.json").readText()
        )
    }

    private fun qcmInfo() = DisplayProductInfoRecord(
        name = "",
        manufacturerPnpId = "QCM",
        productId = "1",
        modelYear = -1,
        manufactureWeek = 27,
        manufactureYear = 2006,
        connectionToSinkType = 0,
        connectionToSinkLabel = "UNKNOWN"
    )

    @Test
    fun realAynThorFixture_resolvesAynThorProfileFromManifest() {
        val thorBuild = DeviceBuildInfo(
            manufacturer = "AYN",
            brand = "qti",
            model = "AYN Thor",
            device = "kalama",
            product = "kalama",
            hardware = "qcom",
            board = "kalama",
            supportedAbis = listOf("arm64-v8a"),
            androidRelease = "13",
            sdkInt = 33,
            securityPatch = "2024-01-01"
        )
        val displays = listOf(
            DisplayRecord(0, "Pantalla integrada", 131, listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE"), false, 2, "STATE_ON", 1, true, DisplayModeRecord(2, 1080, 1920, 120f), 2, 369, qcmInfo()),
            DisplayRecord(4, "Screen-2", 139, listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE", "FLAG_PRESENTATION"), true, 2, "STATE_ON", 1, true, DisplayModeRecord(3, 1080, 1240, 120f), 2, 320, qcmInfo())
        )

        val resolved = DeviceProfileResolver.resolve(thorBuild, displays, manifest.deviceProfiles)
        assertEquals("ayn_thor", resolved.profile.id)
        assertTrue(resolved.effectiveIsDualScreen)
        assertEquals("HIGH", resolved.heuristic.confidence)
    }

    @Test
    fun unknownDualHandheld_resolvesGenericDualProfile() {
        val otherBuild = DeviceBuildInfo("OtherOEM", "Other", "DualBox", "dual", "dual", "qcom", "qcom", listOf("arm64-v8a"), "13", 33, "2024-01-01")
        val displays = listOf(
            DisplayRecord(0, "Built-in 0", 131, listOf("FLAG_SECURE"), false, 2, "STATE_ON", 0, true, DisplayModeRecord(1, 1920, 1080, 60f), 1, 400, DisplayProductInfoRecord("P0", "OEM", "1", null, null, null, 1, "BUILT_IN")),
            DisplayRecord(1, "Built-in 1", 139, listOf("FLAG_PRESENTATION"), true, 2, "STATE_ON", 0, true, DisplayModeRecord(1, 1280, 720, 60f), 1, 320, DisplayProductInfoRecord("P1", "OEM", "2", null, null, null, 1, "BUILT_IN"))
        )

        val resolved = DeviceProfileResolver.resolve(otherBuild, displays, manifest.deviceProfiles)
        assertEquals("generic_dual_android13", resolved.profile.id)
        assertTrue(resolved.effectiveIsDualScreen)
    }

    @Test
    fun singleScreenWithHdmi_resolvesGenericSingleProfile_andUserCanOverride() {
        val singleBuild = DeviceBuildInfo("Retroid", "Retroid", "Pocket 5", "rp5", "rp5", "qcom", "qcom", listOf("arm64-v8a"), "13", 33, "2024-01-01")
        val displays = listOf(
            DisplayRecord(0, "Built-in", 131, listOf("FLAG_SECURE"), false, 2, "STATE_ON", 0, true, DisplayModeRecord(1, 1920, 1080, 60f), 1, 400, DisplayProductInfoRecord("P0", "RET", "1", null, null, null, 1, "BUILT_IN")),
            DisplayRecord(2, "HDMI Monitor", 139, listOf("FLAG_PRESENTATION"), true, 2, "STATE_ON", 0, true, DisplayModeRecord(1, 1920, 1080, 60f), 1, 160, DisplayProductInfoRecord("TV", "SAM", "9", null, null, null, 2, "DIRECT"))
        )

        val autoResolved = DeviceProfileResolver.resolve(singleBuild, displays, manifest.deviceProfiles)
        assertEquals("generic_single_android13", autoResolved.profile.id)
        assertFalse(autoResolved.effectiveIsDualScreen)

        val userForcedDual = DeviceProfileResolver.resolve(singleBuild, displays, manifest.deviceProfiles, userDualConfirmation = TriState.YES)
        assertEquals("generic_dual_android13", userForcedDual.profile.id)
        assertTrue(userForcedDual.userOverrideApplied)
    }

    @Test
    fun variantResolver_respectsSingleNoSeparateVariantAndAzaharAlt() {
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }
        val singleProfile = manifest.deviceProfiles.first { it.id == "generic_single_android13" }

        val azahar = manifest.emulators.first { it.id == "azahar" }
        val azVanilla = VariantResolver.resolve(azahar, dualProfile, useAltVariant = false) as VariantResolution.Selected
        val azPlay = VariantResolver.resolve(azahar, dualProfile, useAltVariant = true) as VariantResolution.Selected
        assertEquals("azahar_vanilla", azVanilla.variant.variantId)
        assertEquals("org.azahar_emu.azahar", azVanilla.variant.packageId)
        assertEquals("azahar_googleplay", azPlay.variant.variantId)
        assertEquals("io.github.lime3ds.android", azPlay.variant.packageId)

        val cemu = manifest.emulators.first { it.id == "cemu" }
        val cemuSingle = VariantResolver.resolve(cemu, singleProfile)
        assertTrue(cemuSingle is VariantResolution.NoVariantForProfile)

        val retroarch = manifest.emulators.first { it.id == "retroarch" }
        val raSingle = VariantResolver.resolve(retroarch, singleProfile)
        assertTrue(raSingle is VariantResolution.Selected)
    }
}
