package com.emusetup.app.core

import com.emusetup.app.core.manifest.EmulatorVariantEntry
import com.emusetup.app.core.manifest.ReleaseSourceSpec
import com.emusetup.app.core.manifest.VersionCompatibilityGuard
import com.emusetup.app.core.manifest.VersionCompatibilityStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class VersionCompatibilityGuardTest {

    private fun variant(
        pinned: String = "2.0.0",
        schema: String = "emu-v2",
        minCompat: String? = "1.5.0",
        maxCompat: String? = "2.5.0"
    ) = EmulatorVariantEntry(
        variantId = "emu_std",
        packageId = "org.example.emu",
        source = ReleaseSourceSpec(
            provider = "github_release",
            pinnedVersion = pinned,
            assetRegex = ".*\\.apk$"
        ),
        configSchemaVersion = schema,
        minCompatibleVersion = minCompat,
        maxCompatibleVersion = maxCompat
    )

    @Test
    fun notInstalled_reportsNotInstalled() {
        val check = VersionCompatibilityGuard.evaluate(null, null, variant())
        assertEquals(VersionCompatibilityStatus.NOT_INSTALLED, check.status)
    }

    @Test
    fun sameVersion_reportsUpToDate() {
        val check = VersionCompatibilityGuard.evaluate("v2.0.0", "emu-v2", variant("2.0.0"))
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, check.status)
    }

    @Test
    fun newerCompatibleVersionSameSchema_reportsUpdateCompatible() {
        val check = VersionCompatibilityGuard.evaluate("1.8.0", "emu-v2", variant("2.0.0", schema = "emu-v2"))
        assertEquals(VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE, check.status)
    }

    @Test
    fun schemaMismatchOrAboveMax_blocksWithoutWarningConfirmation() {
        val schemaBreak = VersionCompatibilityGuard.evaluate("1.8.0", "emu-v1", variant("2.0.0", schema = "emu-v2"))
        assertEquals(VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING, schemaBreak.status)

        val aboveMax = VersionCompatibilityGuard.evaluate("2.0.0", "emu-v2", variant("2.0.0", maxCompat = "2.5.0"), candidateVersion = "3.0.0")
        assertEquals(VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING, aboveMax.status)
    }
}
