package com.emusetup.app.core

import com.emusetup.app.core.download.DownloadFailureKind
import com.emusetup.app.core.download.DownloadResult
import com.emusetup.app.core.download.ResumableDownloader
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class ResumableDownloaderMockWebServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val client = OkHttpClient()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun download_resumesAfterMidStreamDisconnectAndVerifiesSha256() = runTest {
        val fullPayload = ("EMU_SETUP_RESUMABLE_BLOCK_").repeat(500).toByteArray()
        val expectedHash = sha256(fullPayload)
        val splitAt = 4096
        val firstChunk = fullPayload.copyOfRange(0, splitAt)
        val restChunk = fullPayload.copyOfRange(splitAt, fullPayload.size)

        // 1. Primera respuesta: anuncia tamaño total pero corta el socket tras 4096 bytes
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(firstChunk))
                .setHeader("Content-Length", fullPayload.size.toString())
                .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
        )

        // 2. Segunda respuesta: reanuda con HTTP 206 Partial Content
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Length", restChunk.size.toString())
                .setBody(Buffer().write(restChunk))
        )

        val downloader = ResumableDownloader(client, allowCleartextInTests = true)
        val dest = File(tempFolder.root, "test.apk")
        val url = server.url("/test.apk").toString()

        val firstAttempt = downloader.download(url, dest, expectedHash)
        assertTrue(firstAttempt is DownloadResult.Failure)
        assertEquals(DownloadFailureKind.NETWORK_INTERRUPTED, (firstAttempt as DownloadResult.Failure).kind)
        assertTrue(File(tempFolder.root, "test.apk.part").exists())

        val secondAttempt = downloader.download(url, dest, expectedHash)
        assertTrue(secondAttempt is DownloadResult.Success)
        val ok = secondAttempt as DownloadResult.Success
        assertTrue(ok.wasResumed)
        assertEquals(expectedHash, ok.sha256Hex)
        assertEquals(fullPayload.size.toLong(), dest.length())

        // Verificar que la segunda petición envió cabecera Range exacta
        server.takeRequest()
        val secondReq = server.takeRequest()
        assertEquals("bytes=$splitAt-", secondReq.getHeader("Range"))
    }

    @Test
    fun download_hashMismatchDeletesPartFileAndFails() = runTest {
        val payload = "corrupted-apk-bytes".toByteArray()
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(payload)))

        val downloader = ResumableDownloader(client, allowCleartextInTests = true)
        val dest = File(tempFolder.root, "bad.apk")
        val res = downloader.download(server.url("/bad.apk").toString(), dest, expectedSha256 = "0".repeat(64))

        assertTrue(res is DownloadResult.Failure)
        assertEquals(DownloadFailureKind.HASH_MISMATCH, (res as DownloadResult.Failure).kind)
        assertFalse(dest.exists())
        assertFalse(File(tempFolder.root, "bad.apk.part").exists())
    }

    @Test
    fun download_rejectsHttpWhenCleartextNotAllowed_andReportsRateLimit() = runTest {
        val strictDownloader = ResumableDownloader(client, allowCleartextInTests = false)
        val dest = File(tempFolder.root, "insecure.apk")
        val insecureRes = strictDownloader.download("http://example.org/app.apk", dest)
        assertTrue(insecureRes is DownloadResult.Failure)
        assertEquals(DownloadFailureKind.INSECURE_URL, (insecureRes as DownloadResult.Failure).kind)

        server.enqueue(MockResponse().setResponseCode(429))
        val testDownloader = ResumableDownloader(client, allowCleartextInTests = true)
        val rateRes = testDownloader.download(server.url("/rl.apk").toString(), dest)
        assertTrue(rateRes is DownloadResult.Failure)
        assertEquals(DownloadFailureKind.RATE_LIMITED, (rateRes as DownloadResult.Failure).kind)
    }
}
