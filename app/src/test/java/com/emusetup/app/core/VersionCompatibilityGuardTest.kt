package com.emusetup.app.core

import com.emusetup.app.core.data.EmulatorInstallStateEntity
import com.emusetup.app.core.manifest.EmulatorManifestEntry
import com.emusetup.app.core.manifest.EmulatorVariantEntry
import com.emusetup.app.core.manifest.EmulatorVariantsBlock
import com.emusetup.app.core.manifest.ReleaseSourceSpec
import com.emusetup.app.core.manifest.TierEvidenceEntry
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VersionCompatibilityGuard
import com.emusetup.app.core.manifest.VersionCompatibilityStatus
import com.emusetup.app.core.ui.EmulatorCatalogRow
import com.emusetup.app.core.ui.InstallButtonMode
import com.emusetup.app.phase0.model.InstalledPackageRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun azaharSuffixAndNewerInstalledVersion_areUpToDateAndPreventDowngrade() {
        val azVariant = variant(pinned = "2127.1.1", schema = "azahar-ini-v1", minCompat = null, maxCompat = null)

        // Misma base con sufijo -googleplay -> al día (no ofrece descarga)
        val sameWithSuffix = VersionCompatibilityGuard.evaluate("2127.1.1-googleplay", null, azVariant, candidateVersion = "2127.1.1")
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, sameWithSuffix.status)

        // Instalada más nueva que la disponible -> al día (evita downgrade)
        val newerInstalled = VersionCompatibilityGuard.evaluate("2128.0-googleplay", null, azVariant, candidateVersion = "2127.1.1")
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, newerInstalled.status)

        // versionCode instalado mayor que candidato -> al día (evita downgrade)
        val higherCode = VersionCompatibilityGuard.evaluate(
            installedVersion = "2127.1.1",
            installedSchemaVersion = null,
            targetVariant = azVariant,
            candidateVersion = "2127.2.0",
            installedVersionCode = 500L,
            candidateVersionCode = 400L
        )
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, higherCode.status)
    }

    @Test
    fun catalogRow_hidesDownloadWhenUpToDate_andSwitchesInstallButtonToReinstallAfterInstall() {
        val v = variant(pinned = "2127.1.1", minCompat = null, maxCompat = null)
        val entry = EmulatorManifestEntry(
            id = "azahar",
            name = "Azahar",
            systemIds = listOf("3ds"),
            configTier = "AUTO",
            configTierEvidence = TierEvidenceEntry(status = "VERIFIED", summary = "test"),
            variants = EmulatorVariantsBlock(dual = v)
        )
        val sel = VariantResolution.Selected(emulatorId = "azahar", variant = v, reason = "dual")

        // 1) Instalado y al día -> oculta "Descargar"; si ya se instaló y hay APK en caché -> "Reinstalar / Reparar"
        val upToDateRow = EmulatorCatalogRow(
            entry = entry,
            variantResolution = sel,
            installedRecord = InstalledPackageRecord("azahar", "Azahar", "org.azahar_emu.azahar", true, "2127.1.1", 10L, emptyList()),
            conflictEvaluation = null,
            versionCheck = VersionCompatibilityGuard.evaluate("2127.1.1", null, v),
            persistedState = EmulatorInstallStateEntity("azahar", "org.azahar_emu.azahar", "dual", "INSTALLED", "/tmp/a.apk", "abc", "2127.1.1", null, "OK", "now"),
            hasCachedApkFile = true
        )
        assertFalse(upToDateRow.showDownloadButton)
        assertEquals(InstallButtonMode.REINSTALL_OR_REPAIR, upToDateRow.installButtonMode)

        // 2) No instalado + APK verificado -> muestra "Descargar" y "Instalar APK"
        val notInstalledRow = EmulatorCatalogRow(
            entry = entry,
            variantResolution = sel,
            installedRecord = InstalledPackageRecord("azahar", "Azahar", "org.azahar_emu.azahar", false, null, null, emptyList()),
            conflictEvaluation = null,
            versionCheck = VersionCompatibilityGuard.evaluate(null, null, v),
            persistedState = EmulatorInstallStateEntity("azahar", "org.azahar_emu.azahar", "dual", "VERIFIED", "/tmp/a.apk", "abc", "2127.1.1", null, "OK", "now"),
            hasCachedApkFile = true
        )
        assertTrue(notInstalledRow.showDownloadButton)
        assertEquals(InstallButtonMode.INSTALL_NEW, notInstalledRow.installButtonMode)

        // 3) Downgrade bloqueado -> oculta botón instalar
        val downgradeRow = upToDateRow.copy(
            persistedState = upToDateRow.persistedState!!.copy(status = "DOWNGRADE_BLOCKED")
        )
        assertEquals(InstallButtonMode.NONE, downgradeRow.installButtonMode)
    }

    @Test
    fun gitHashAndRollingNightlyVersions_matchInstalledReleaseTagAndUpdateWhenNewerTagAppears() {
        // Caso real Eden: APK reporta hash git "1f6734c" pero el release instalado es "v0.2.1"
        val edenVar = variant(pinned = "v0.2.1", schema = "eden-qt-ini-v1", minCompat = null, maxCompat = null)
        val edenSameTag = VersionCompatibilityGuard.evaluate(
            installedVersion = "1f6734c",
            installedSchemaVersion = null,
            targetVariant = edenVar,
            candidateVersion = "v0.2.1",
            installedVersionCode = 200L,
            installedReleaseTag = "v0.2.1",
            recordedInstalledVersionCode = 200L
        )
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, edenSameTag.status)

        // Cuando salga Eden v0.2.2 -> vuelve a detectar actualización
        val edenNewerTag = VersionCompatibilityGuard.evaluate(
            installedVersion = "1f6734c",
            installedSchemaVersion = null,
            targetVariant = edenVar,
            candidateVersion = "v0.2.2",
            installedVersionCode = 200L,
            installedReleaseTag = "v0.2.1",
            recordedInstalledVersionCode = 200L
        )
        assertEquals(VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE, edenNewerTag.status)

        // Caso real melonDS: APK reporta "Beta 1.10.0 (dabf96c) GH (NIGHTLY)" y release tag es "nightly-release"
        val melonVar = variant(pinned = "nightly-release", schema = "melonds-manual-v1", minCompat = null, maxCompat = null)
        // Sin Room previo: tag móvil no asume actualización falsa
        val melonNoRoom = VersionCompatibilityGuard.evaluate(
            installedVersion = "Beta 1.10.0 (dabf96c) GH (NIGHTLY)",
            installedSchemaVersion = null,
            targetVariant = melonVar,
            candidateVersion = "nightly-release"
        )
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, melonNoRoom.status)

        // Tras consultar API: si la nightly en GitHub fue publicada ANTES de instalar -> UP_TO_DATE
        val melonSameBuild = VersionCompatibilityGuard.evaluate(
            installedVersion = "Beta 1.10.0 (dabf96c) GH (NIGHTLY)",
            installedSchemaVersion = null,
            targetVariant = melonVar,
            candidateVersion = "nightly-release",
            installedLastUpdateTimeMs = 1_700_000_000_000L,
            releasePublishedAtMs = 1_699_900_000_000L
        )
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, melonSameBuild.status)

        // Tras consultar API: si GitHub tiene una nightly publicada DESPUÉS de instalar -> UPDATE_AVAILABLE_COMPATIBLE
        val melonNewerBuild = VersionCompatibilityGuard.evaluate(
            installedVersion = "Beta 1.10.0 (dabf96c) GH (NIGHTLY)",
            installedSchemaVersion = null,
            targetVariant = melonVar,
            candidateVersion = "nightly-release",
            installedLastUpdateTimeMs = 1_700_000_000_000L,
            releasePublishedAtMs = 1_700_500_000_000L
        )
        assertEquals(VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE, melonNewerBuild.status)

        // Caso real Eden con known_apk_version_name ("1f6734c" == "v0.2.1") incluso SIN Room previo
        val edenKnown = edenVar.copy(source = edenVar.source.copy(knownApkVersionName = "1f6734c"))
        val edenNoRoom = VersionCompatibilityGuard.evaluate(
            installedVersion = "1f6734c",
            installedSchemaVersion = null,
            targetVariant = edenKnown,
            candidateVersion = "v0.2.1"
        )
        assertEquals(VersionCompatibilityStatus.UP_TO_DATE, edenNoRoom.status)

        // Y si en Forgejo sale Eden v0.2.2 -> vuelve a mostrar actualización
        val edenNextRelease = VersionCompatibilityGuard.evaluate(
            installedVersion = "1f6734c",
            installedSchemaVersion = null,
            targetVariant = edenKnown,
            candidateVersion = "v0.2.2"
        )
        assertEquals(VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE, edenNextRelease.status)
    }
}
