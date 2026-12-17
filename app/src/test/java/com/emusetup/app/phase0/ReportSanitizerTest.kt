package com.emusetup.app.phase0

import com.emusetup.app.phase0.export.ReportSanitizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportSanitizerTest {

    @Test
    fun sanitizeText_redactsTokensSerialsDeviceNameAndUserPaths() {
        val raw = """
            eden_token=super-secret-token-123
            citra_token = another-secret
            serial_battery=BAT998877
            serial_unit=UNIT112233
            device_name=Demo User Personal
            path=C:\Users\testuser\ayn-thor-setup\apps.json
            mac=/Users/testuser/Documents/test.txt
            sd=/storage/6D5B-7089/Emulation/bios
        """.trimIndent()

        val sanitized = ReportSanitizer.sanitizeText(raw, redactSdUuid = true)

        assertFalse(sanitized.contains("super-secret-token-123"))
        assertFalse(sanitized.contains("another-secret"))
        assertFalse(sanitized.contains("BAT998877"))
        assertFalse(sanitized.contains("UNIT112233"))
        assertFalse(sanitized.contains("Demo User Personal"))
        assertFalse(sanitized.contains("\\Users\\testuser"))
        assertFalse(sanitized.contains("/Users/testuser"))
        assertFalse(sanitized.contains("6D5B-7089"))
        assertTrue(sanitized.contains("/storage/[REDACTED_SD_UUID]/Emulation/bios"))
    }

    @Test
    fun sanitizeText_preservesSdUuidWhenRedactionDisabled() {
        val raw = "/storage/6D5B-7089/Emulation/bios"
        val out = ReportSanitizer.sanitizeText(raw, redactSdUuid = false)
        assertTrue(out.contains("6D5B-7089"))
    }
}
