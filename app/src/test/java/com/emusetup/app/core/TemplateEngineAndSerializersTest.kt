package com.emusetup.app.core

import com.emusetup.app.core.config.ConfigSchemaValidator
import com.emusetup.app.core.config.IniSerializer
import com.emusetup.app.core.config.JsonConfigSerializer
import com.emusetup.app.core.config.QtIniSerializer
import com.emusetup.app.core.config.RetroArchCfgSerializer
import com.emusetup.app.core.config.SchemaValidationResult
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TemplateEngine
import com.emusetup.app.core.config.TemplateRenderResult
import com.emusetup.app.core.config.XmlConfigSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateEngineAndSerializersTest {

    @Test
    fun templateEngine_rendersKnownVariablesAndFlagsMissingPlaceholders() {
        val ctx = TemplateContext(
            emuRoot = "/storage/emulated/0/Emulation",
            sdUuid = "1234-ABCD",
            controllerName = "Odin Controller"
        )
        val ok = TemplateEngine.render("roms={{ROMS_ROOT}}\nbios={{BIOS_DIR}}\npad={{CONTROLLER_NAME}}", ctx)
        assertTrue(ok is TemplateRenderResult.Success)
        assertEquals(
            "roms=/storage/emulated/0/Emulation/roms\nbios=/storage/emulated/0/Emulation/bios\npad=Odin Controller",
            (ok as TemplateRenderResult.Success).renderedText
        )

        val missing = TemplateEngine.render("bad={{UNKNOWN_KEY}}", ctx)
        assertTrue(missing is TemplateRenderResult.UnresolvedVariables)
        assertEquals(listOf("UNKNOWN_KEY"), (missing as TemplateRenderResult.UnresolvedVariables).missingKeys)
    }

    @Test
    fun serializers_handleIniQtIniXmlRetroArchAndJson() {
        val ini = IniSerializer.parse("[Renderer]\n# comment\ngraphics_api = 1\n")
        ini.set("Renderer", "graphics_api", "2")
        assertTrue(ini.serialize().contains("# comment\ngraphics_api = 2"))

        val qt = QtIniSerializer.parse("[WebService]\neden_token=secret123\n[System]\ndevice_name=Personal\nserial_unit=SN99\n")
        QtIniSerializer.sanitizeSensitiveKeys(qt, safeDeviceName = "Generic")
        assertEquals("", qt.get("WebService", "eden_token"))
        assertEquals("", qt.get("System", "serial_unit"))
        assertEquals("Generic", qt.get("System", "device_name"))

        val xml = XmlConfigSerializer.parse("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<content><Graphic><api>1</api></Graphic></content>")
        xml.setText("2", "content", "Graphic", "api")
        assertTrue(xml.serialize().contains("<api>2</api>"))

        val ra = RetroArchCfgSerializer.parse("bundle_assets_src_path = \"/data/app/x/base.apk\"\nsystem_directory = \"/old\"\n")
        ra.sanitizeDeviceSpecificAndSecrets().set("system_directory", "/new/bios")
        assertNull(ra.get("bundle_assets_src_path"))
        assertEquals("system_directory = \"/new/bios\"", ra.serialize())

        val json = JsonConfigSerializer.parse("""{"layout":"single"}""")
        json.setString("layout", "dual").setBoolean("vsync", true)
        assertTrue(json.serialize().contains("\"layout\": \"dual\""))
    }

    @Test
    fun schemaValidator_rejectsLeakedSecretsAndUnresolvedVars() {
        val badEden = "[Controls]\n[Renderer]\nbackend=1\n[System]\n[Data%20Storage]\n[WebService]\neden_token=LEAKED\n"
        val res = ConfigSchemaValidator.validate("eden-qt-ini-v1", badEden)
        assertTrue(res is SchemaValidationResult.Invalid)

        val badRa = "bundle_assets_src_path = \"/data/app/foo/base.apk\"\nsystem_directory = \"{{BIOS_DIR}}\"\n"
        val resRa = ConfigSchemaValidator.validate("retroarch-cfg-v1", badRa)
        assertTrue(resRa is SchemaValidationResult.Invalid)
        assertTrue((resRa as SchemaValidationResult.Invalid).errors.size >= 2)
    }
}
