package com.emusetup.app.phase0

import com.emusetup.app.phase0.matrix.CapabilityTierRules
import com.emusetup.app.phase0.model.CapabilityMatrixEntry
import com.emusetup.app.phase0.model.ConfigLocation
import com.emusetup.app.phase0.model.ConfigTier
import com.emusetup.app.phase0.model.TriState
import org.junit.Assert.assertEquals
import org.junit.Test

class CapabilityTierDerivationTest {

    private fun baseEntry() = CapabilityMatrixEntry(
        emulatorId = "test",
        emulatorName = "TestEmu",
        packageName = "org.example.emu",
        hypothesisTier = ConfigTier.ASISTIDO,
        testChecklistSteps = emptyList()
    )

    @Test
    fun untestedEntry_isPendingValidation() {
        val entry = baseEntry().copy(tested = false, configLocation = ConfigLocation.SHARED_STORAGE)
        assertEquals(ConfigTier.PENDING_VALIDATION, CapabilityTierRules.deriveSuggestedTier(entry))
    }

    @Test
    fun sharedStorageConfig_suggestsAuto() {
        val entry = baseEntry().copy(
            tested = true,
            configLocation = ConfigLocation.SHARED_STORAGE,
            supportsCustomDataDirInSharedStorage = TriState.YES
        )
        assertEquals(ConfigTier.AUTO, CapabilityTierRules.deriveSuggestedTier(entry))
    }

    @Test
    fun androidDataWithImportFeature_suggestsAsistido() {
        val entry = baseEntry().copy(
            tested = true,
            configLocation = ConfigLocation.ANDROID_DATA,
            supportsConfigImportFromSharedStorage = TriState.YES
        )
        assertEquals(ConfigTier.ASISTIDO, CapabilityTierRules.deriveSuggestedTier(entry))
    }

    @Test
    fun dataDataWithoutAnyImportOrDriverFeature_suggestsManual() {
        val entry = baseEntry().copy(
            tested = true,
            configLocation = ConfigLocation.DATA_DATA,
            supportsCustomDataDirInSharedStorage = TriState.NO,
            supportsConfigImportFromSharedStorage = TriState.NO,
            supportsGpuDriverInstallFromSharedStorage = TriState.NOT_APPLICABLE
        )
        assertEquals(ConfigTier.MANUAL, CapabilityTierRules.deriveSuggestedTier(entry))
    }
}
