package com.emusetup.app.core

import com.emusetup.app.core.config.EmulatorExecutionStatus
import com.emusetup.app.core.config.ExternalDisplayLayoutPolicy
import com.emusetup.app.core.config.ExternalLayoutMode
import com.emusetup.app.core.config.IniSerializer
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TieredConfigEngine
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.storage.EmulationTreeBuilder
import com.emusetup.app.phase0.model.InstalledPackageRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TieredConfigApplierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    private val manifest: EmuManifest by lazy {
        json.decodeFromString(File("src/main/assets/manifest/manifest.json").readText())
    }

    private val engine = TieredConfigEngine { assetPath ->
        File("src/main/assets/$assetPath").readText(Charsets.UTF_8)
    }

    private fun sampleContext(emuRoot: File, isDual: Boolean) = TemplateContext(
        emuRoot = emuRoot.absolutePath,
        deviceName = "AYN Thor",
        controllerName = "Odin Controller",
        controllerDescriptor = "8e1073ea5832500672194344d81498833991c43c",
        controllerGuid = "00000000000001110000000000002020",
        isDualScreen = isDual,
        extraVariables = mapOf(
            "AZAHAR_LAYOUT_OPTION" to if (isDual) "1" else "2",
            "AZAHAR_SECONDARY_LAYOUT" to if (isDual) "2" else "0"
        )
    )

    @Test
    fun execute_runsStrictlyAutoThenAssistedThenManual_andNeverWritesAndroidData() {
        val primaryRoot = tempFolder.newFolder("sdcard")
        EmulationTreeBuilder.ensureStructure(primaryRoot)
        val emuRoot = File(primaryRoot, "Emulation")
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }

        val installed = mapOf(
            "azahar" to InstalledPackageRecord("azahar", "Azahar", "io.github.lime3ds.android", true, "2127.1.1", 1L, emptyList()),
            "nethersx2" to InstalledPackageRecord("nethersx2", "NetherSX2", "xyz.aethersx2.android", true, "v2.2n-4248", 1L, emptyList())
        )

        val report = engine.execute(
            manifest = manifest,
            profile = dualProfile,
            isDualScreen = true,
            includeOptional = false,
            useAzaharGooglePlay = false,
            installedByEmulatorId = installed,
            hasStoragePermission = true,
            emulationRoot = emuRoot,
            primarySharedStorageRoot = primaryRoot,
            templateContext = sampleContext(emuRoot, isDual = true)
        )

        // Orden estricto: AUTO -> ASISTIDO -> MANUAL
        val tiers = report.entries.map { it.manifestTier }
        val firstAssistedIdx = tiers.indexOf("ASISTIDO")
        val firstManualIdx = tiers.indexOf("MANUAL")
        assertTrue(tiers.first() == "AUTO")
        assertTrue(firstAssistedIdx in 1 until firstManualIdx)

        // Azahar: AUTO escrito y verificado con layout dual (RF-09)
        val azahar = report.entries.first { it.emulatorId == "azahar" }
        assertEquals(EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY, azahar.executionStatus)
        val azNative = File(primaryRoot, "Azahar/config/config.ini")
        assertTrue(azNative.exists())
        val parsedAz = IniSerializer.parse(azNative.readText())
        assertEquals("1", parsedAz.get("Layout", "layout_option"))
        assertEquals("2", parsedAz.get("Layout", "secondary_display_layout"))

        // RetroArch: .opt en compartido + retroarch.cfg listo para importar
        val ra = report.entries.first { it.emulatorId == "retroarch" }
        assertEquals(EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY, ra.executionStatus)
        assertTrue(File(primaryRoot, "RetroArch/config/SwanStation/SwanStation.opt").exists())
        assertTrue(File(emuRoot, "configs/retroarch/retroarch.cfg").exists())

        // Eden y Cemu: ASISTIDO (nunca declarados configurados automáticamente ni tocando Android/data)
        val eden = report.entries.first { it.emulatorId == "eden" }
        assertEquals(EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT, eden.executionStatus)
        assertTrue(File(emuRoot, "configs/eden/config.ini").exists())
        assertFalse(File(primaryRoot, "Android/data").exists())

        // NetherSX2 y melonDS: MANUAL con mensaje exacto y rutas copiables
        val nethersx2 = report.entries.first { it.emulatorId == "nethersx2" }
        assertEquals(EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED, nethersx2.executionStatus)
        assertTrue(nethersx2.headline.startsWith("Abre NetherSX2"))
        assertTrue(nethersx2.manualValues.any { it.value.endsWith("/bios/ps2") })
    }

    @Test
    fun execute_twiceIsIdempotentAndCreatesTimestampedBackupsBeforeOverwrite() {
        val primaryRoot = tempFolder.newFolder("sdcard_idem")
        EmulationTreeBuilder.ensureStructure(primaryRoot)
        val emuRoot = File(primaryRoot, "Emulation")
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }
        val ctx = sampleContext(emuRoot, isDual = true)

        val run1 = engine.execute(manifest, dualProfile, true, false, false, emptyMap(), true, emuRoot, primaryRoot, ctx)
        val az1 = run1.entries.first { it.emulatorId == "azahar" }
        assertEquals(0, az1.backupsCreated.size)

        val run2 = engine.execute(manifest, dualProfile, true, false, false, emptyMap(), true, emuRoot, primaryRoot, ctx)
        val az2 = run2.entries.first { it.emulatorId == "azahar" }
        assertEquals(EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY, az2.executionStatus)
        assertEquals(2, az2.backupsCreated.size)
    }

    @Test
    fun manifestDrivenTierChange_switchesBehaviorWithoutCodeChange() {
        val primaryRoot = tempFolder.newFolder("sdcard_manifest")
        EmulationTreeBuilder.ensureStructure(primaryRoot)
        val emuRoot = File(primaryRoot, "Emulation")
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }

        // Si una nueva versión cambia Azahar de AUTO a MANUAL en el manifiesto, el motor obedece al manifiesto
        val modifiedManifest = manifest.copy(
            emulators = manifest.emulators.map {
                if (it.id == "azahar") it.copy(configTier = "MANUAL") else it
            }
        )
        val report = engine.execute(modifiedManifest, dualProfile, true, false, false, emptyMap(), true, emuRoot, primaryRoot, sampleContext(emuRoot, true))
        val az = report.entries.first { it.emulatorId == "azahar" }
        assertEquals(EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED, az.executionStatus)
        assertFalse(File(primaryRoot, "Azahar/config/config.ini").exists())
    }

    @Test
    fun singleScreenAndLimitedMode_applyCorrectLayoutsAndNeverClaimConfiguredWithoutPermission() {
        val singleAz = ExternalDisplayLayoutPolicy.planFor("azahar", isDualScreen = false)
        assertEquals(ExternalLayoutMode.APPLIED_IN_SHARED_CONFIG, singleAz.mode)
        assertEquals("2", singleAz.iniOverrides["layout_option"])
        assertEquals("0", singleAz.iniOverrides["secondary_display_layout"])

        val dualCemu = ExternalDisplayLayoutPolicy.planFor("cemu", isDualScreen = true)
        assertEquals(ExternalLayoutMode.MANUAL_INSTRUCTIONS, dualCemu.mode)
        assertTrue(dualCemu.manualInstructions.isNotEmpty())

        val singleProfile = manifest.deviceProfiles.first { it.id == "generic_single_android13" }
        val limitedReport = engine.execute(
            manifest = manifest,
            profile = singleProfile,
            isDualScreen = false,
            includeOptional = false,
            useAzaharGooglePlay = false,
            installedByEmulatorId = emptyMap(),
            hasStoragePermission = false,
            emulationRoot = null,
            primarySharedStorageRoot = null,
            templateContext = TemplateContext(emuRoot = "/storage/emulated/0/Emulation", isDualScreen = false)
        )
        assertTrue(limitedReport.limitedMode)
        assertEquals(0, limitedReport.autoConfiguredCount)
        assertEquals(EmulatorExecutionStatus.SKIPPED_LIMITED_MODE, limitedReport.entries.first { it.emulatorId == "azahar" }.executionStatus)
        assertEquals(EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE, limitedReport.entries.first { it.emulatorId == "cemu" }.executionStatus)
    }
}
