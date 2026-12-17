package com.emusetup.app.phase0.export

import com.emusetup.app.phase0.model.Phase0Report

/**
 * Sanitiza salidas y reportes exportables (RF-15 y requisitos de privacidad):
 * elimina eden_token, citra_token, network_token, cheevos_token, serial_battery, serial_unit,
 * device_name personal, rutas con nombre de usuario de escritorio y, opcionalmente, UUIDs de microSD.
 */
object ReportSanitizer {

    private val secretKeyLineRegex = Regex(
        pattern = """(?im)^(\s*(?:eden_token|citra_token|network_token|cheevos_token|cheevos_password|serial_battery|serial_unit|device_name)\s*=\s*)(.+)$"""
    )

    private val userHomePathRegex = Regex(
        pattern = """(?i)((?:[A-Z]:\\Users\\|/Users/|/home/)[^\\/\s"']+)"""
    )

    // Patrón típico de UUID FAT32/exFAT en Android (/storage/XXXX-XXXX)
    private val sdCardUuidPathRegex = Regex(
        pattern = """(/storage/)([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})\b"""
    )

    private val standaloneSdUuidRegex = Regex(
        pattern = """^[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}$"""
    )

    fun sanitizeText(input: String, redactSdUuid: Boolean = true): String {
        var out = secretKeyLineRegex.replace(input) { m -> "${m.groupValues[1]}[REDACTED]" }
        out = userHomePathRegex.replace(out) { m ->
            val matched = m.groupValues[1]
            when {
                matched.contains("\\Users\\", ignoreCase = true) -> matched.substringBefore("\\Users\\") + "\\Users\\[REDACTED_USER]"
                matched.startsWith("/Users/") -> "/Users/[REDACTED_USER]"
                matched.startsWith("/home/") -> "/home/[REDACTED_USER]"
                else -> "[REDACTED_USER_PATH]"
            }
        }
        if (redactSdUuid) {
            out = sdCardUuidPathRegex.replace(out) { m -> "${m.groupValues[1]}[REDACTED_SD_UUID]" }
        }
        return out
    }

    fun sanitizeUuidValue(uuid: String?, redactSdUuid: Boolean): String? {
        if (uuid == null || !redactSdUuid) return uuid
        return if (standaloneSdUuidRegex.matches(uuid)) "[REDACTED_SD_UUID]" else "[REDACTED_VOLUME_UUID]"
    }

    fun sanitizeMediaStoreVolumeName(name: String?, redactSdUuid: Boolean): String? {
        if (name == null || !redactSdUuid) return name
        if (name == "external_primary") return name
        return if (standaloneSdUuidRegex.matches(name)) "[REDACTED_SD_UUID]" else name
    }

    fun sanitizeReport(report: Phase0Report, redactSdUuid: Boolean = true): Phase0Report {
        return report.copy(
            sanitizedSdUuid = redactSdUuid,
            storageVolumes = report.storageVolumes.map { vol ->
                vol.copy(
                    uuid = sanitizeUuidValue(vol.uuid, redactSdUuid),
                    mediaStoreVolumeName = sanitizeMediaStoreVolumeName(vol.mediaStoreVolumeName, redactSdUuid),
                    directoryPath = vol.directoryPath?.let { sanitizeText(it, redactSdUuid) },
                    detectedKnownDirs = vol.detectedKnownDirs.map { sanitizeText(it, redactSdUuid) }
                )
            },
            directStorageProbes = report.directStorageProbes.map { p ->
                p.copy(
                    targetPath = sanitizeText(p.targetPath, redactSdUuid),
                    errorMessage = p.errorMessage?.let { sanitizeText(it, redactSdUuid) }
                )
            },
            safProbes = report.safProbes.map { p ->
                p.copy(
                    requestedInitialPath = sanitizeText(p.requestedInitialPath, redactSdUuid),
                    returnedTreeUri = p.returnedTreeUri?.let { sanitizeText(it, redactSdUuid) },
                    errorMessage = p.errorMessage?.let { sanitizeText(it, redactSdUuid) }
                )
            },
            sharedStorageProbes = report.sharedStorageProbes.map { p ->
                p.copy(
                    targetPath = sanitizeText(p.targetPath, redactSdUuid),
                    errorMessage = p.errorMessage?.let { sanitizeText(it, redactSdUuid) }
                )
            },
            capabilityMatrix = report.capabilityMatrix.map { entry ->
                entry.copy(
                    observedConfigPaths = sanitizeText(entry.observedConfigPaths, redactSdUuid),
                    notes = sanitizeText(entry.notes, redactSdUuid)
                )
            }
        )
    }
}
