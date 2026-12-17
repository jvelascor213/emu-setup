package com.emusetup.app.core

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.emusetup.app.core.data.EmuSetupDatabase
import com.emusetup.app.core.data.EmulatorInstallStateEntity
import com.emusetup.app.core.data.OperationLogger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de instrumentación Room (RF-15 y persistencia reanudable).
 */
@RunWith(AndroidJUnit4::class)
class EmuSetupDatabaseInstrumentedTest {

    private lateinit var db: EmuSetupDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            EmuSetupDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun operationLogger_sanitizesSecretsAndSdUuidBeforePersistingAndExporting() = runBlocking {
        val logger = OperationLogger(db.operationLogDao())
        logger.log(
            category = "CONFIG",
            level = "INFO",
            message = "Aplicado en /storage/1234-ABCD/Emulation con eden_token=SUPERSECRET123",
            emulatorId = "eden"
        )

        val exported = logger.exportSanitizedText()
        assertTrue(exported.contains("[REDACTED_SD_UUID]"))
        assertFalse(exported.contains("1234-ABCD"))
        assertFalse(exported.contains("SUPERSECRET123"))
    }

    @Test
    fun installStateDao_upsertsAndRetrievesEmulatorInstallState() = runBlocking {
        val dao = db.installStateDao()
        val state = EmulatorInstallStateEntity(
            emulatorId = "azahar",
            packageId = "io.github.lime3ds.android",
            variantId = "vanilla",
            status = "VERIFIED",
            downloadedApkPath = "/cache/azahar.apk",
            downloadedSha256 = "a".repeat(64),
            installedVersionName = "2127.1.1",
            appliedSchemaVersion = "azahar-ini-v1",
            lastMessage = "APK verificado",
            updatedAtIso = "2026-12-16T00:00:00Z"
        )
        dao.upsert(state)

        val loaded = dao.getById("azahar")
        assertNotNull(loaded)
        assertEquals("VERIFIED", loaded?.status)
        assertEquals("azahar-ini-v1", loaded?.appliedSchemaVersion)
    }
}
