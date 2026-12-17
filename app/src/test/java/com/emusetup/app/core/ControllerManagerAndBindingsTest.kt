package com.emusetup.app.core

import android.view.MotionEvent
import com.emusetup.app.core.config.ConfigSchemaValidator
import com.emusetup.app.core.config.IniSerializer
import com.emusetup.app.core.config.QtIniSerializer
import com.emusetup.app.core.config.RetroArchCfgSerializer
import com.emusetup.app.core.config.SchemaValidationResult
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TieredConfigEngine
import com.emusetup.app.core.input.ControllerProfileAnalyzer
import com.emusetup.app.core.input.EmulatorBindingGenerators
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.storage.EmulationTreeBuilder
import com.emusetup.app.phase0.model.InputDeviceRecord
import com.emusetup.app.phase0.model.MotionRangeRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pruebas unitarias de FASE 4 (RF-10):
 * - Análisis de mandos con fixture real de AYN Thor (Odin Controller).
 * - Multi-mando (1 mando, 2 mandos, cambio de P1 preferido, hot-plug desconexión/reconexión).
 * - Generadores de bindings para Azahar (corrección PA-06), Eden, Cemu y RetroArch.
 * - Integración completa en TieredConfigEngine.
 */
class ControllerManagerAndBindingsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true }

    private val manifest: EmuManifest by lazy {
        json.decodeFromString(File("src/main/assets/manifest/manifest.json").readText())
    }

    private val engine = TieredConfigEngine { assetPath ->
        File("src/main/assets/$assetPath").readText(Charsets.UTF_8)
    }

    private fun axis(axisId: Int, name: String) = MotionRangeRecord(
        axis = axisId,
        axisName = name,
        source = 0x01000010,
        min = -1f,
        max = 1f,
        flat = 0.05f,
        fuzz = 0f
    )

    /** Fixture exacto capturado en Fase 0 en AYN Thor real. */
    private fun odinControllerRecord(id: Int = 10, controllerNumber: Int = 1) = InputDeviceRecord(
        id = id,
        name = "Odin Controller",
        descriptor = "8e1073ea5832500672194344d81498833991c43c",
        vendorId = 0x2020,
        productId = 0x0111,
        controllerNumber = controllerNumber,
        isExternal = true,
        isVirtual = false,
        sources = 0x01000511,
        decodedSources = listOf("SOURCE_GAMEPAD", "SOURCE_JOYSTICK", "SOURCE_DPAD"),
        isGamepadOrJoystick = true,
        vibratorCount = 0,
        supportedGamepadKeys = mapOf("KEYCODE_BUTTON_A" to true, "KEYCODE_BUTTON_B" to true),
        motionRanges = listOf(
            axis(MotionEvent.AXIS_X, "AXIS_X"),
            axis(MotionEvent.AXIS_Y, "AXIS_Y"),
            axis(MotionEvent.AXIS_Z, "AXIS_Z"),
            axis(MotionEvent.AXIS_RZ, "AXIS_RZ"),
            axis(MotionEvent.AXIS_HAT_X, "AXIS_HAT_X"),
            axis(MotionEvent.AXIS_HAT_Y, "AXIS_HAT_Y"),
            axis(MotionEvent.AXIS_GAS, "AXIS_GAS"),
            axis(MotionEvent.AXIS_BRAKE, "AXIS_BRAKE")
        )
    )

    /** Segundo mando Bluetooth externo (estilo Xbox/8BitDo con RX/RY y LTRIGGER/RTRIGGER). */
    private fun externalBtControllerRecord(id: Int = 25, controllerNumber: Int = 2) = InputDeviceRecord(
        id = id,
        name = "8BitDo Pro 2 & BT",
        descriptor = "bt-descriptor-8bitdo-pro2-0002",
        vendorId = 0x2DC8,
        productId = 0x6006,
        controllerNumber = controllerNumber,
        isExternal = true,
        isVirtual = false,
        sources = 0x01000511,
        decodedSources = listOf("SOURCE_GAMEPAD", "SOURCE_JOYSTICK"),
        isGamepadOrJoystick = true,
        vibratorCount = 1,
        supportedGamepadKeys = mapOf("KEYCODE_BUTTON_A" to true),
        motionRanges = listOf(
            axis(MotionEvent.AXIS_X, "AXIS_X"),
            axis(MotionEvent.AXIS_Y, "AXIS_Y"),
            axis(MotionEvent.AXIS_RX, "AXIS_RX"),
            axis(MotionEvent.AXIS_RY, "AXIS_RY"),
            axis(MotionEvent.AXIS_HAT_X, "AXIS_HAT_X"),
            axis(MotionEvent.AXIS_HAT_Y, "AXIS_HAT_Y"),
            axis(MotionEvent.AXIS_LTRIGGER, "AXIS_LTRIGGER"),
            axis(MotionEvent.AXIS_RTRIGGER, "AXIS_RTRIGGER")
        )
    )

    private fun virtualKeyboardRecord() = InputDeviceRecord(
        id = -1,
        name = "Virtual",
        descriptor = "virtual-kbd",
        vendorId = 0,
        productId = 0,
        controllerNumber = 0,
        isExternal = false,
        isVirtual = true,
        sources = 0x00000101,
        decodedSources = listOf("SOURCE_KEYBOARD"),
        isGamepadOrJoystick = true, // incluso si reportara flag, isVirtual=true debe filtrarse
        vibratorCount = 0,
        supportedGamepadKeys = emptyMap(),
        motionRanges = emptyList()
    )

    @Test
    fun analyzeGamepads_singleRealOdinController_resolvesExactGuidAndAxes() {
        val profiles = ControllerProfileAnalyzer.analyzeGamepads(
            listOf(virtualKeyboardRecord(), odinControllerRecord())
        )

        assertEquals(1, profiles.size)
        val p1 = profiles.first()
        assertEquals(0, p1.slotIndex)
        assertEquals("Odin Controller", p1.name)
        assertEquals("00000000000001110000000000002020", p1.edenGuid)
        assertEquals(MotionEvent.AXIS_Z, p1.axes.rightX)
        assertEquals(MotionEvent.AXIS_RZ, p1.axes.rightY)
        assertEquals(MotionEvent.AXIS_BRAKE, p1.axes.leftTriggerAxis)
        assertEquals(MotionEvent.AXIS_GAS, p1.axes.rightTriggerAxis)
        assertEquals(MotionEvent.AXIS_HAT_X, p1.axes.hatX)
        assertEquals(MotionEvent.AXIS_HAT_Y, p1.axes.hatY)
    }

    @Test
    fun analyzeGamepads_twoControllers_preferredSwapAndHotplugReassignment() {
        val odin = odinControllerRecord()
        val bt = externalBtControllerRecord()

        // 2 mandos conectados: Odin = P1, 8BitDo = P2
        val twoPads = ControllerProfileAnalyzer.analyzeGamepads(listOf(bt, odin))
        assertEquals(2, twoPads.size)
        assertEquals("Odin Controller", twoPads[0].name)
        assertEquals(0, twoPads[0].slotIndex)
        assertEquals("8BitDo Pro 2 & BT", twoPads[1].name)
        assertEquals(1, twoPads[1].slotIndex)
        assertEquals(MotionEvent.AXIS_RX, twoPads[1].axes.rightX)
        assertEquals(MotionEvent.AXIS_RY, twoPads[1].axes.rightY)
        assertEquals(MotionEvent.AXIS_LTRIGGER, twoPads[1].axes.leftTriggerAxis)
        assertEquals(MotionEvent.AXIS_RTRIGGER, twoPads[1].axes.rightTriggerAxis)

        // Usuario elige el BT como P1 preferido
        val swapped = ControllerProfileAnalyzer.analyzeGamepads(
            listOf(odin, bt),
            preferredPlayer1Descriptor = bt.descriptor
        )
        assertEquals(bt.descriptor, swapped[0].descriptor)
        assertEquals(odin.descriptor, swapped[1].descriptor)

        // Hot-plug: se desconecta el BT -> Odin vuelve a ser P1 automáticamente sin fallar
        val afterDisconnect = ControllerProfileAnalyzer.analyzeGamepads(
            listOf(odin),
            preferredPlayer1Descriptor = bt.descriptor
        )
        assertEquals(1, afterDisconnect.size)
        assertEquals(odin.descriptor, afterDisconnect[0].descriptor)
        assertEquals(0, afterDisconnect[0].slotIndex)

        // Hot-plug: se desconectan todos -> lista vacía limpia
        val zeroPads = ControllerProfileAnalyzer.analyzeGamepads(emptyList())
        assertTrue(zeroPads.isEmpty())
    }

    @Test
    fun bindingGenerators_azaharFixesPa06_andSupportsDigitalTriggerFallback() {
        val odin = ControllerProfileAnalyzer.toProfile(odinControllerRecord(), slotIndex = 0)
        val doc = IniSerializer.parse("[Controls]\nbutton_zr=engine:gamepad,code:22\ncstick_up=engine:gamepad,code:14\n")
        EmulatorBindingGenerators.applyAzaharBindings(doc, odin)

        assertEquals("engine:gamepad,axis:23,threshold:0.5,direction:1", doc.get("Controls", "button_zl"))
        assertEquals("engine:gamepad,axis:22,threshold:0.5,direction:1", doc.get("Controls", "button_zr"))
        assertEquals("engine:gamepad,axis:14,threshold:0.5,direction:-1", doc.get("Controls", "cstick_up"))
        assertEquals("engine:gamepad,axis:14,threshold:0.5,direction:1", doc.get("Controls", "cstick_down"))

        // Mando sin ejes analógicos de gatillo -> cae a keycode digital 104/105
        val digitalOnlyRecord = odinControllerRecord().copy(
            motionRanges = listOf(
                axis(MotionEvent.AXIS_X, "AXIS_X"),
                axis(MotionEvent.AXIS_Y, "AXIS_Y")
            )
        )
        val digitalPad = ControllerProfileAnalyzer.toProfile(digitalOnlyRecord, 0)
        assertNull(digitalPad.axes.leftTriggerAxis)
        assertNull(digitalPad.axes.rightTriggerAxis)
        val doc2 = IniSerializer.parse("[Controls]\n")
        EmulatorBindingGenerators.applyAzaharBindings(doc2, digitalPad)
        assertEquals("engine:gamepad,code:104", doc2.get("Controls", "button_zl"))
        assertEquals("engine:gamepad,code:105", doc2.get("Controls", "button_zr"))
    }

    @Test
    fun bindingGenerators_edenCemuAndRetroArch_handleOneAndTwoPlayers() {
        val p1 = ControllerProfileAnalyzer.toProfile(odinControllerRecord(), slotIndex = 0)
        val p2 = ControllerProfileAnalyzer.toProfile(externalBtControllerRecord(), slotIndex = 1)

        // Eden: 1 mando -> player_1_connected = false
        val eden1 = QtIniSerializer.parse("[Controls]\n")
        EmulatorBindingGenerators.applyEdenBindings(eden1, p1, player2 = null)
        assertEquals("true", eden1.get("Controls", "player_0_connected"))
        assertEquals("false", eden1.get("Controls", "player_1_connected"))
        assertTrue(eden1.get("Controls", "player_0_rstick")!!.contains("axis_y:14,axis_x:11"))

        // Eden: 2 mandos -> player_1_connected = true con ejes RX/RY del segundo mando
        val eden2 = QtIniSerializer.parse("[Controls]\n")
        EmulatorBindingGenerators.applyEdenBindings(eden2, p1, player2 = p2)
        assertEquals("true", eden2.get("Controls", "player_1_connected"))
        assertTrue(eden2.get("Controls", "player_1_rstick")!!.contains("axis_y:13,axis_x:12"))
        assertTrue(eden2.get("Controls", "player_1_rstick")!!.contains("guid:00000000000060060000000000002dc8"))

        // Cemu XML: escapa caracteres XML (&) y pasa validador de esquema
        val cemu0 = EmulatorBindingGenerators.generateCemuControllerXml(p1, "Wii U GamePad")
        val cemu1 = EmulatorBindingGenerators.generateCemuControllerXml(p2, "Wii U Pro Controller")
        assertTrue(ConfigSchemaValidator.validate("cemu-controller-xml-v1", cemu0) is SchemaValidationResult.Valid)
        assertTrue(ConfigSchemaValidator.validate("cemu-controller-xml-v1", cemu1) is SchemaValidationResult.Valid)
        assertTrue(cemu0.contains("<toggle_display>0</toggle_display>"))
        assertFalse(cemu1.contains("<toggle_display>"))
        assertTrue(cemu1.contains("<display_name>8BitDo Pro 2 &amp; BT</display_name>"))

        // RetroArch CFG: 2 mandos
        val ra = RetroArchCfgSerializer.parse("input_driver = \"android\"\n")
        EmulatorBindingGenerators.applyRetroArchBindings(ra, p1, p2)
        assertEquals("0", ra.get("input_player1_joypad_index"))
        assertEquals("1", ra.get("input_player2_joypad_index"))
        assertEquals("96", ra.get("input_player2_a_btn"))
    }

    @Test
    fun tieredConfigEngine_withTwoControllers_writesVerifiedBindingsAcrossEmulators() {
        val primaryRoot = tempFolder.newFolder("sdcard_p4")
        EmulationTreeBuilder.ensureStructure(primaryRoot)
        val emuRoot = File(primaryRoot, "Emulation")
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }

        val p1 = ControllerProfileAnalyzer.toProfile(odinControllerRecord(), slotIndex = 0)
        val p2 = ControllerProfileAnalyzer.toProfile(externalBtControllerRecord(), slotIndex = 1)

        val ctx = TemplateContext(
            emuRoot = emuRoot.absolutePath,
            deviceName = "AYN Thor",
            controllerName = p1.name,
            controllerDescriptor = p1.descriptor,
            controllerGuid = p1.edenGuid,
            isDualScreen = true,
            extraVariables = mapOf(
                "AZAHAR_LAYOUT_OPTION" to "1",
                "AZAHAR_SECONDARY_LAYOUT" to "2"
            )
        )

        val report = engine.execute(
            manifest = manifest,
            profile = dualProfile,
            isDualScreen = true,
            includeOptional = false,
            useAzaharGooglePlay = false,
            installedByEmulatorId = emptyMap(),
            hasStoragePermission = true,
            emulationRoot = emuRoot,
            primarySharedStorageRoot = primaryRoot,
            templateContext = ctx,
            player1 = p1,
            player2 = p2
        )

        assertTrue(report.entries.none { it.errors.isNotEmpty() })

        // Azahar nativo con corrección PA-06 aplicada
        val azIni = IniSerializer.parse(File(primaryRoot, "Azahar/config/config.ini").readText())
        assertEquals("engine:gamepad,axis:22,threshold:0.5,direction:1", azIni.get("Controls", "button_zr"))
        assertEquals("engine:gamepad,axis:14,threshold:0.5,direction:-1", azIni.get("Controls", "cstick_up"))

        // Eden con P1 y P2
        val edenIni = QtIniSerializer.parse(File(emuRoot, "configs/eden/config.ini").readText())
        assertEquals("true", edenIni.get("Controls", "player_0_connected"))
        assertEquals("true", edenIni.get("Controls", "player_1_connected"))

        // Cemu controller0.xml (GamePad) y controller1.xml (Pro Controller P2)
        val cemu0 = File(emuRoot, "configs/cemu/controller0.xml")
        val cemu1 = File(emuRoot, "configs/cemu/controller1.xml")
        assertTrue(cemu0.exists())
        assertTrue(cemu1.exists())
        assertTrue(cemu1.readText().contains("<type>Wii U Pro Controller</type>"))

        // RetroArch P1 + P2
        val raCfg = RetroArchCfgSerializer.parse(File(emuRoot, "configs/retroarch/retroarch.cfg").readText())
        assertEquals("0", raCfg.get("input_player1_joypad_index"))
        assertEquals("1", raCfg.get("input_player2_joypad_index"))
    }
}
