package com.emusetup.app.phase0

import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.probe.InstallConflictKind
import com.emusetup.app.phase0.probe.PackageConflictEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageConflictDetectionTest {

    @Test
    fun notInstalled_reportsCleanInstall() {
        val rec = InstalledPackageRecord("azahar", "Azahar", "io.github.lime3ds.android", false, null, null, emptyList())
        val eval = PackageConflictEvaluator.evaluate(rec, "aaaa")
        assertEquals(InstallConflictKind.NONE_NOT_INSTALLED, eval.kind)
        assertFalse(eval.requiresUninstallConfirmation)
    }

    @Test
    fun matchingSignature_reportsCompatibleUpdate() {
        val rec = InstalledPackageRecord("azahar", "Azahar", "io.github.lime3ds.android", true, "2127.1", 10L, listOf("abcdef1234"))
        val eval = PackageConflictEvaluator.evaluate(rec, "ABCDEF1234")
        assertEquals(InstallConflictKind.NONE_COMPATIBLE_UPDATE, eval.kind)
        assertFalse(eval.requiresUninstallConfirmation)
    }

    @Test
    fun differentSignature_requiresUninstallConfirmation() {
        val rec = InstalledPackageRecord("eden", "Eden", "dev.eden.eden_emulator", true, "0.2.0", 20L, listOf("1111"))
        val eval = PackageConflictEvaluator.evaluate(rec, "2222")
        assertEquals(InstallConflictKind.SIGNATURE_MISMATCH, eval.kind)
        assertTrue(eval.requiresUninstallConfirmation)
    }

    @Test
    fun sharedPackageIdCemu_withDifferentCert_reportsSharedPackageForkConflict() {
        val rec = InstalledPackageRecord("cemu", "Cemu", "info.cemu.cemu", true, "0.5.0", 5L, listOf("official_cert"))
        val eval = PackageConflictEvaluator.evaluate(rec, "dualscreen_fork_cert")
        assertEquals(InstallConflictKind.SHARED_PACKAGE_ID_FORK_CONFLICT, eval.kind)
        assertTrue(eval.requiresUninstallConfirmation)
    }
}
