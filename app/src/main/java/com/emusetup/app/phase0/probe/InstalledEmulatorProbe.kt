package com.emusetup.app.phase0.probe

import android.content.pm.PackageManager
import com.emusetup.app.phase0.model.InstalledPackageRecord
import java.security.MessageDigest

data class ReferenceEmulatorDef(
    val id: String,
    val displayName: String,
    val packageName: String,
    val sharedPackageConflictNote: String? = null
)

object InstalledEmulatorProbe {

    val referenceEmulators: List<ReferenceEmulatorDef> = listOf(
        ReferenceEmulatorDef("azahar", "Azahar (3DS)", "io.github.lime3ds.android"),
        ReferenceEmulatorDef("banana", "Banana Native", "dev.bananative.android"),
        ReferenceEmulatorDef("eden", "Eden (Switch)", "dev.eden.eden_emulator"),
        ReferenceEmulatorDef("melonds", "melonDS Nightly", "me.magnum.melonds.nightly"),
        ReferenceEmulatorDef("nethersx2", "NetherSX2 (PS2)", "xyz.aethersx2.android"),
        ReferenceEmulatorDef("peanuts", "Peanuts Native", "dev.nxnative.android.peanuts"),
        ReferenceEmulatorDef("retroarch", "RetroArch 64-bit", "com.retroarch.aarch64"),
        ReferenceEmulatorDef(
            id = "cemu",
            displayName = "Cemu Dual Screen (Wii U)",
            packageName = "info.cemu.cemu",
            sharedPackageConflictNote = "Comparte packageId (info.cemu.cemu) con Cemu oficial; no pueden coexistir."
        ),
        ReferenceEmulatorDef("watermelonds", "WatermelonDS (Opcional)", "me.magnum.melonds")
    )

    fun captureInstalledEmulators(pm: PackageManager): List<InstalledPackageRecord> {
        return referenceEmulators.map { def ->
            inspectPackage(
                pm = pm,
                id = def.id,
                displayName = def.displayName,
                packageName = def.packageName,
                conflictNote = def.sharedPackageConflictNote
            )
        }
    }

    fun inspectPackage(
        pm: PackageManager,
        id: String,
        displayName: String,
        packageName: String,
        conflictNote: String? = null
    ): InstalledPackageRecord {
        return try {
            val info = pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
            val signers = info.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }?.map { sig -> sha256Hex(sig.toByteArray()) }.orEmpty()

            InstalledPackageRecord(
                id = id,
                displayName = displayName,
                packageName = packageName,
                installed = true,
                versionName = info.versionName,
                versionCode = info.longVersionCode,
                signingCertSha256 = signers,
                sharedPackageConflictNote = conflictNote,
                lastUpdateTimeMs = info.lastUpdateTime
            )
        } catch (_: PackageManager.NameNotFoundException) {
            InstalledPackageRecord(
                id = id,
                displayName = displayName,
                packageName = packageName,
                installed = false,
                versionName = null,
                versionCode = null,
                signingCertSha256 = emptyList(),
                sharedPackageConflictNote = conflictNote
            )
        }
    }

    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
