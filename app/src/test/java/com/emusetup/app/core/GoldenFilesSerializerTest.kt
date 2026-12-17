package com.emusetup.app.core

import com.emusetup.app.core.config.ConfigSchemaValidator
import com.emusetup.app.core.config.IniSerializer
import com.emusetup.app.core.config.QtIniSerializer
import com.emusetup.app.core.config.RetroArchCfgSerializer
import com.emusetup.app.core.config.SchemaValidationResult
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TemplateEngine
import com.emusetup.app.core.config.TemplateRenderResult
import com.emusetup.app.core.config.XmlConfigSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pruebas Golden Files (requisito obligatorio):
 * Con los parámetros reales de la AYN Thor de referencia, cada plantilla + serializador genera
 * archivos idénticos a los de configs/ (salvo valores sanitizados documentados como bundle_assets_src_path).
 */
class GoldenFilesSerializerTest {

    private val thorContext = TemplateContext(
        emuRoot = "/storage/emulated/0/Emulation",
        biosDir = "/storage/emulated/0/RetroArch/system",
        savesDir = "/storage/emulated/0/RetroArch/saves",
        statesDir = "/storage/emulated/0/RetroArch/states",
        deviceName = "AYN Thor",
        controllerName = "Odin Controller",
        controllerDescriptor = "8e1073ea5832500672194344d81498833991c43c",
        controllerGuid = "00000000000001110000000000002020",
        isDualScreen = true,
        extraVariables = mapOf(
            "AZAHAR_LAYOUT_OPTION" to "1",
            "AZAHAR_SECONDARY_LAYOUT" to "2"
        )
    )

    private fun readTemplate(rel: String): String =
        File("src/main/assets/templates/$rel").readText(Charsets.UTF_8).replace("\r\n", "\n")

    private fun readGolden(rel: String): String =
        File("src/test/resources/golden/$rel").readText(Charsets.UTF_8).replace("\r\n", "\n")

    @Test
    fun azaharIni_matchesReferenceThorGoldenExactly() {
        val rendered = (TemplateEngine.render(readTemplate("azahar/config.ini.tpl"), thorContext) as TemplateRenderResult.Success).renderedText
        val serialized = IniSerializer.parse(rendered).serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("azahar-ini-v1", serialized))
        assertEquals(readGolden("azahar/config.ini"), serialized)
    }

    @Test
    fun edenQtIni_matchesReferenceThorGoldenExactly() {
        val rendered = (TemplateEngine.render(readTemplate("eden/config.ini.tpl"), thorContext) as TemplateRenderResult.Success).renderedText
        val serialized = QtIniSerializer.sanitizeSensitiveKeys(
            QtIniSerializer.parse(rendered),
            safeDeviceName = thorContext.deviceName
        ).serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("eden-qt-ini-v1", serialized))
        assertEquals(readGolden("eden/config.ini"), serialized)
    }

    @Test
    fun cemuSettingsAndControllerXml_matchReferenceThorGoldensExactly() {
        val renderedSettings = (TemplateEngine.render(readTemplate("cemu/settings.xml.tpl"), thorContext) as TemplateRenderResult.Success).renderedText
        val serializedSettings = XmlConfigSerializer.parse(renderedSettings, indentUnit = "    ").serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("cemu-xml-v1", serializedSettings))
        assertEquals(readGolden("cemu/settings.xml").trimEnd('\n'), serializedSettings)

        val renderedCtrl = (TemplateEngine.render(readTemplate("cemu/controller0.xml.tpl"), thorContext) as TemplateRenderResult.Success).renderedText
        val serializedCtrl = XmlConfigSerializer.parse(renderedCtrl, indentUnit = "\t").serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("cemu-controller-xml-v1", serializedCtrl))
        assertEquals(readGolden("cemu/controller0.xml").trimEnd('\n'), serializedCtrl)
    }

    @Test
    fun retroarchCfgAndOpt_matchReferenceThorGoldensWithoutDeviceSpecificBundlePath() {
        val renderedCfg = (TemplateEngine.render(readTemplate("retroarch/retroarch.cfg.tpl"), thorContext) as TemplateRenderResult.Success).renderedText
        val serializedCfg = RetroArchCfgSerializer.parse(renderedCfg).sanitizeDeviceSpecificAndSecrets().serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("retroarch-cfg-v1", serializedCfg))
        assertEquals(readGolden("retroarch/retroarch.cfg").trimEnd('\n'), serializedCfg)

        val optSerialized = RetroArchCfgSerializer.parse(readTemplate("retroarch/config/SwanStation/SwanStation.opt")).serialize()
        assertEquals(SchemaValidationResult.Valid, ConfigSchemaValidator.validate("retroarch-opt-v1", optSerialized))
        assertEquals(readGolden("retroarch/config/SwanStation.opt").trimEnd('\n'), optSerialized)
        assertTrue(optSerialized.contains("swanstation_GPU_Renderer = \"Vulkan\""))
    }
}
