package com.emusetup.app.core

import com.emusetup.app.core.manifest.ReleaseSourceSpec
import com.emusetup.app.core.providers.ForgejoReleaseProvider
import com.emusetup.app.core.providers.GitHubReleaseProvider
import com.emusetup.app.core.providers.ReleaseProviderException
import com.emusetup.app.core.providers.RetroArchBuildbotProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReleaseProvidersMockWebServerTest {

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
    fun github_filtersPrereleasesUnlessExplicitlyAllowed() = runTest {
        val body = """
            [
              {
                "tag_name": "v2.0.0-rc1",
                "draft": false,
                "prerelease": true,
                "assets": [
                  { "name": "app-2.0.0-rc1.apk", "browser_download_url": "https://example.org/app-2.0.0-rc1.apk" }
                ]
              },
              {
                "tag_name": "v1.9.0",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "app-1.9.0.apk", "browser_download_url": "https://example.org/app-1.9.0.apk" }
                ]
              }
            ]
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
        val provider = GitHubReleaseProvider(client, json, apiBaseUrl = server.url("/").toString(), allowCleartextInTests = true)
        val source = ReleaseSourceSpec(
            provider = "github_release",
            repo = "org/app",
            pinnedVersion = "1.9.0",
            allowPrerelease = false,
            assetRegex = "^app-.*\\.apk$"
        )

        val resolved = provider.resolveAsset(source, preferPinned = false).getOrThrow()
        assertEquals("v1.9.0", resolved.versionTag)
        assertEquals("app-1.9.0.apk", resolved.assetName)

        // Cuando allowPrerelease = true, sí acepta el RC
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))
        val resolvedRc = provider.resolveAsset(source.copy(allowPrerelease = true), preferPinned = false).getOrThrow()
        assertEquals("v2.0.0-rc1", resolvedRc.versionTag)
    }

    @Test
    fun github_handlesRateLimit403And429AndMissingAsset() = runTest {
        val provider = GitHubReleaseProvider(client, json, apiBaseUrl = server.url("/").toString(), allowCleartextInTests = true)
        val source = ReleaseSourceSpec(provider = "github_release", repo = "org/app", pinnedVersion = "1.0", assetRegex = "^match\\.apk$")

        server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))
        val r403 = provider.resolveAsset(source, preferPinned = false)
        assertTrue(r403.exceptionOrNull() is ReleaseProviderException.RateLimited)

        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
        val r429 = provider.resolveAsset(source, preferPinned = false)
        assertTrue(r429.exceptionOrNull() is ReleaseProviderException.RateLimited)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"tag_name":"1.0","draft":false,"prerelease":false,"assets":[{"name":"other.zip","browser_download_url":"https://example.org/other.zip"}]}]"""
            )
        )
        val noAsset = provider.resolveAsset(source, preferPinned = false)
        assertTrue(noAsset.exceptionOrNull() is ReleaseProviderException.NoMatchingAsset)
    }

    @Test
    fun forgejo_filtersDraftAndPrereleasesBeforeMatchingAsset() = runTest {
        val body = """
            [
              {
                "tag_name": "v0.4.0-nightly",
                "draft": false,
                "prerelease": true,
                "assets": [
                  { "name": "banana-native-v0.4.0-nightly.apk", "browser_download_url": "https://git.eden-emu.dev/a.apk" }
                ]
              },
              {
                "tag_name": "v0.3.54",
                "draft": false,
                "prerelease": false,
                "assets": [
                  { "name": "banana-native-v0.3.54.apk", "browser_download_url": "https://git.eden-emu.dev/b.apk" }
                ]
              }
            ]
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(body))

        val provider = ForgejoReleaseProvider(client, json, allowCleartextInTests = true)
        val source = ReleaseSourceSpec(
            provider = "forgejo_release",
            apiUrl = server.url("/api/v1/repos/Wick3dPhant0m/BananaNative/releases").toString(),
            pinnedVersion = "0.3.54",
            allowPrerelease = false,
            assetRegex = "^banana-native-.*\\.apk$"
        )

        val resolved = provider.resolveAsset(source, preferPinned = false).getOrThrow()
        assertEquals("v0.3.54", resolved.versionTag)
        assertEquals("banana-native-v0.3.54.apk", resolved.assetName)
    }

    @Test
    fun retroarchBuildbot_resolvesStableVersionAndVerifiesHead200() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"tag_name":"v1.22.2","draft":false,"prerelease":false,"assets":[]}]"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(200))

        val base = server.url("/").toString()
        val provider = RetroArchBuildbotProvider(
            httpClient = client,
            json = json,
            githubApiBaseUrl = base,
            buildbotBaseUrl = base,
            allowCleartextInTests = true
        )
        val source = ReleaseSourceSpec(
            provider = "retroarch_buildbot",
            repo = "libretro/RetroArch",
            pinnedVersion = "1.22.2",
            assetRegex = "^RetroArch_aarch64\\.apk$"
        )

        val resolved = provider.resolveAsset(source, preferPinned = false).getOrThrow()
        assertEquals("1.22.2", resolved.versionTag)
        assertTrue(resolved.downloadUrl.endsWith("/stable/1.22.2/android/RetroArch_aarch64.apk"))
    }
}
