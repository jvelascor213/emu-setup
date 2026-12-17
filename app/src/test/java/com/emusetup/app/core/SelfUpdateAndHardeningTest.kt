package com.emusetup.app.core

import com.emusetup.app.core.bios.BiosVerificationEngine
import com.emusetup.app.core.config.TemplateContext
import com.emusetup.app.core.config.TieredConfigEngine
import com.emusetup.app.core.download.DownloadFailureKind
import com.emusetup.app.core.download.DownloadResult
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.storage.EmulationTreeBuilder
import com.emusetup.app.core.update.SelfUpdateCheckResult
import com.emusetup.app.core.update.SelfUpdateChecker
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pruebas de FASE 6:
 * - Autoactualización vía GitHub Releases con MockWebServer (filtro prerelease, SHA-256 obligatorio,
 *   salto de versión mayor RF-14, repo privado 404 PA-12, rate limit 429, solo HTTPS).
 * - Endurecimiento de disco lleno (INSUFFICIENT_SPACE) sin corromper archivos.
 * - Suite de idempotencia transversal F2 -> F5 (ejecutar cada fase dos veces).
 */
class SelfUpdateAndHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun selfUpdate_detectsStableReleaseWithSha256_skipsPrereleaseAndFlagsMajorJump() = runTest {
        val validSha = "a".repeat(64)
        val apkUrl = server.url("/downloads/emu-setup-2.0.0.apk").toString()
        val shaUrl = server.url("/downloads/SHA256SUMS.txt").toString()

        val releasesJson = """
            [
              {
                "tag_name": "v2.1.0-beta.1",
                "draft": false,
                "prerelease": true,
                "body": "Beta prerelease",
                "assets": [
                  { "name": "emu-setup-2.1.0-beta.apk", "browser_download_url": "$apkUrl", "size": 1000 }
                ]
              },
              {
                "tag_name": "v2.0.0",
                "draft": false,
                "prerelease": false,
                "body": "Nuevo esquema v2",
                "assets": [
                  { "name": "emu-setup-2.0.0.apk", "browser_download_url": "$apkUrl", "size": 2048000 },
                  { "name": "SHA256SUMS.txt", "browser_download_url": "$shaUrl", "size": 90 }
                ]
              }
            ]
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(releasesJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody("$validSha  emu-setup-2.0.0.apk\n"))

        val checker = SelfUpdateChecker(client, allowCleartextInTests = true)
        val res = checker.checkForUpdate(
            releasesApiUrl = server.url("/repos/jvelascor213/emu-setup/releases").toString(),
            currentVersion = "1.0.0",
            allowPrerelease = false
        )

        assertTrue(res is SelfUpdateCheckResult.UpdateAvailable)
        val avail = res as SelfUpdateCheckResult.UpdateAvailable
        assertEquals("v2.0.0", avail.release.tagName)
        assertEquals(validSha, avail.release.expectedSha256)
        assertTrue(avail.release.isMajorIncompatible)

        // Si ya estamos en 2.0.0 -> UpToDate
        server.enqueue(MockResponse().setResponseCode(200).setBody(releasesJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody("$validSha  emu-setup-2.0.0.apk\n"))
        val upToDate = checker.checkForUpdate(
            releasesApiUrl = server.url("/repos/jvelascor213/emu-setup/releases").toString(),
            currentVersion = "2.0.0"
        )
        assertTrue(upToDate is SelfUpdateCheckResult.UpToDate)
    }

    @Test
    fun selfUpdate_whenBetaChannelEnabled_acceptsPrereleaseAndComparesBetaSemver() = runTest {
        val betaSha = "b".repeat(64)
        val apkUrl = server.url("/downloads/emu-setup-1.0.2-beta.1.apk").toString()
        val shaUrl = server.url("/downloads/SHA256SUMS.txt").toString()

        val betaOnlyJson = """
            [
              {
                "tag_name": "v1.0.2-beta.1",
                "draft": false,
                "prerelease": true,
                "body": "Pre-release beta con canal beta",
                "assets": [
                  { "name": "emu-setup-1.0.2-beta.1.apk", "browser_download_url": "$apkUrl", "size": 1024 },
                  { "name": "SHA256SUMS.txt", "browser_download_url": "$shaUrl", "size": 90 }
                ]
              }
            ]
        """.trimIndent()

        val checker = SelfUpdateChecker(client, allowCleartextInTests = true)
        val url = server.url("/repos/jvelascor213/emu-setup/releases").toString()

        // Con canal beta desactivado: ignora el pre-release
        server.enqueue(MockResponse().setResponseCode(200).setBody(betaOnlyJson))
        val disabled = checker.checkForUpdate(url, currentVersion = "1.0.1", allowPrerelease = false)
        assertTrue(disabled is SelfUpdateCheckResult.PrivateOrNoPublicRelease)

        // Con canal beta activado: detecta v1.0.2-beta.1
        server.enqueue(MockResponse().setResponseCode(200).setBody(betaOnlyJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody("$betaSha  emu-setup-1.0.2-beta.1.apk\n"))
        val enabled = checker.checkForUpdate(url, currentVersion = "1.0.1-pre.1", allowPrerelease = true)
        assertTrue(enabled is SelfUpdateCheckResult.UpdateAvailable)
        val avail = enabled as SelfUpdateCheckResult.UpdateAvailable
        assertEquals("v1.0.2-beta.1", avail.release.tagName)
        assertTrue(avail.release.isPrerelease)
        assertFalse(avail.release.isMajorIncompatible)

        // Orden SemVer de pre-releases: pre.1 < pre.2 < estable < siguiente beta
        assertTrue(SelfUpdateChecker.compareSemver("v1.0.1-pre.2", "v1.0.1-pre.1") > 0)
        assertTrue(SelfUpdateChecker.compareSemver("v1.0.1", "v1.0.1-pre.2") > 0)
        assertTrue(SelfUpdateChecker.compareSemver("v1.0.2-beta.1", "v1.0.1") > 0)
    }

    @Test
    fun selfUpdate_rejectsReleaseWithoutSha256Asset_andHandlesPrivateRepo404AndRateLimit429() = runTest {
        val checker = SelfUpdateChecker(client, allowCleartextInTests = true)
        val url = server.url("/repos/jvelascor213/emu-setup/releases").toString()

        // 1) Release sin archivo .sha256 -> rechazado por seguridad
        val noShaJson = """
            [
              {
                "tag_name": "v1.1.0",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "emu-setup-1.1.0.apk", "browser_download_url": "${server.url("/a.apk")}", "size": 1000 }
                ]
              }
            ]
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(noShaJson))
        val missingSha = checker.checkForUpdate(url, "1.0.0")
        assertTrue(missingSha is SelfUpdateCheckResult.Error)
        assertTrue((missingSha as SelfUpdateCheckResult.Error).message.contains("SHA256", ignoreCase = true))

        // 2) Repo privado sin credenciales (HTTP 404 -> PA-12)
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        val private404 = checker.checkForUpdate(url, "1.0.0")
        assertTrue(private404 is SelfUpdateCheckResult.PrivateOrNoPublicRelease)
        assertTrue((private404 as SelfUpdateCheckResult.PrivateOrNoPublicRelease).message.contains("PA-12"))

        // 3) Rate limit (HTTP 429)
        server.enqueue(MockResponse().setResponseCode(429))
        val rateLimited = checker.checkForUpdate(url, "1.0.0")
        assertTrue(rateLimited is SelfUpdateCheckResult.Error)
        assertTrue((rateLimited as SelfUpdateCheckResult.Error).message.contains("429"))
    }

    @Test
    fun selfUpdate_rejectsCleartextHttpUrlInProductionMode() = runTest {
        val checker = SelfUpdateChecker(client, allowCleartextInTests = false)
        val res = checker.checkForUpdate("http://example.com/releases", "1.0.0")
        assertTrue(res is SelfUpdateCheckResult.Error)
        assertTrue((res as SelfUpdateCheckResult.Error).message.contains("HTTPS", ignoreCase = true))
    }

    @Test
    fun resumableDownloader_abortsCleanlyWhenDiskSpaceInsufficient() = runTest {
        val payload = ByteArray(1024 * 1024) { 0x5A } // 1 MB
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(okio.Buffer().write(payload))
                .setHeader("Content-Length", payload.size.toString())
        )

        val dest = File(tempFolder.newFolder("low_space"), "emu.apk")
        val downloader = ResumableDownloader(
            httpClient = client,
            allowCleartextInTests = true,
            minSafetyMarginBytes = 16L * 1024L * 1024L,
            usableSpaceProvider = { 5L * 1024L * 1024L } // solo 5 MB disponibles
        )

        val res = downloader.download(server.url("/emu.apk").toString(), dest)
        assertTrue(res is DownloadResult.Failure)
        assertEquals(DownloadFailureKind.INSUFFICIENT_SPACE, (res as DownloadResult.Failure).kind)
        assertFalse(dest.exists())
    }

    @Test
    fun phaseIdempotencySuite_runningPhases2To5TwiceLeavesCleanConsistentState() {
        val primaryRoot = tempFolder.newFolder("idempotent_root")
        val manifest: EmuManifest = json.decodeFromString(File("src/main/assets/manifest/manifest.json").readText())
        val dualProfile = manifest.deviceProfiles.first { it.id == "ayn_thor" }
        val engine = TieredConfigEngine { assetPath -> File("src/main/assets/$assetPath").readText(Charsets.UTF_8) }

        // FASE 2 dos veces
        val tree1 = EmulationTreeBuilder.ensureStructure(primaryRoot)
        val tree2 = EmulationTreeBuilder.ensureStructure(primaryRoot)
        assertTrue(tree1.createdDirs.isNotEmpty())
        assertTrue(tree2.createdDirs.isEmpty())

        val emuRoot = File(primaryRoot, "Emulation")
        val ctx = TemplateContext(
            emuRoot = emuRoot.absolutePath,
            deviceName = "AYN Thor",
            controllerName = "Odin Controller",
            controllerDescriptor = "8e1073ea5832500672194344d81498833991c43c",
            controllerGuid = "00000000000001110000000000002020",
            isDualScreen = true,
            extraVariables = mapOf("AZAHAR_LAYOUT_OPTION" to "1", "AZAHAR_SECONDARY_LAYOUT" to "2")
        )

        // FASE 3/4 dos veces
        val cfg1 = engine.execute(manifest, dualProfile, true, false, false, emptyMap(), true, emuRoot, primaryRoot, ctx)
        val cfg2 = engine.execute(manifest, dualProfile, true, false, false, emptyMap(), true, emuRoot, primaryRoot, ctx)
        assertEquals(cfg1.autoConfiguredCount, cfg2.autoConfiguredCount)
        assertEquals(cfg1.assistedReadyCount, cfg2.assistedReadyCount)
        assertEquals(cfg1.manualRequiredCount, cfg2.manualRequiredCount)

        // FASE 5 dos veces
        val bios1 = BiosVerificationEngine.verifyAll(emuRoot, primaryRoot)
        val bios2 = BiosVerificationEngine.verifyAll(emuRoot, primaryRoot)
        assertEquals(bios1, bios2)
    }
}
