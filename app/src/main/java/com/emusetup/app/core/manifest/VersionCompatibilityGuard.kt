package com.emusetup.app.core.manifest

enum class VersionCompatibilityStatus {
    UP_TO_DATE,
    UPDATE_AVAILABLE_COMPATIBLE,
    UPDATE_INCOMPATIBLE_REQUIRES_WARNING,
    NOT_INSTALLED
}

data class VersionCompatibilityCheck(
    val status: VersionCompatibilityStatus,
    val installedVersion: String?,
    val candidateVersion: String,
    val message: String
)

/**
 * Guardia de compatibilidad de versiones (RF-14):
 * avisa de nuevas versiones y bloquea la aplicación automática si el esquema de configuración
 * o el rango de versión compatible cambió respecto a la versión fijada/actual.
 */
object VersionCompatibilityGuard {

    fun evaluate(
        installedVersion: String?,
        installedSchemaVersion: String?,
        targetVariant: EmulatorVariantEntry,
        candidateVersion: String = targetVariant.source.pinnedVersion
    ): VersionCompatibilityCheck {
        if (installedVersion.isNullOrBlank()) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.NOT_INSTALLED,
                installedVersion = null,
                candidateVersion = candidateVersion,
                message = "No instalado. Se instalará versión fijada $candidateVersion."
            )
        }

        val normInstalled = normalizeVersion(installedVersion)
        val normCandidate = normalizeVersion(candidateVersion)

        if (normInstalled == normCandidate) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UP_TO_DATE,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Ya está en la versión fijada ($installedVersion)."
            )
        }

        val schemaChanged = installedSchemaVersion != null &&
            installedSchemaVersion != targetVariant.configSchemaVersion

        val outsideMax = targetVariant.maxCompatibleVersion?.let { max ->
            compareSemverLike(normCandidate, normalizeVersion(max)) > 0
        } ?: false

        val outsideMin = targetVariant.minCompatibleVersion?.let { min ->
            compareSemverLike(normCandidate, normalizeVersion(min)) < 0
        } ?: false

        return if (schemaChanged || outsideMax || outsideMin) {
            VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Actualización $installedVersion -> $candidateVersion incompatible con el esquema de configuración actual " +
                    "(${installedSchemaVersion ?: "actual"} vs ${targetVariant.configSchemaVersion}). No se aplicará sin tu confirmación."
            )
        } else {
            VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Nueva versión disponible compatible: $installedVersion -> $candidateVersion."
            )
        }
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    internal fun compareSemverLike(a: String, b: String): Int {
        val partsA = a.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toLongOrNull() }
        val partsB = b.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toLongOrNull() }
        if (partsA.isEmpty() || partsB.isEmpty()) return a.compareTo(b)
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0L }
            val vb = partsB.getOrElse(i) { 0L }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
