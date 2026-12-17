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
 * - Compara versiones reales (SemVer/numéricas + versionCode si está disponible) para evitar falsos
 *   avisos de actualización o intentos de downgrade (ej. `2127.1.1-googleplay` vs `2127.1.1` o instalada > disponible).
 * - Avisa de nuevas versiones y bloquea la aplicación automática si el esquema de configuración
 *   o el rango compatible cambió.
 */
object VersionCompatibilityGuard {

    private val dottedNumericRegex = Regex("""^\d+(?:\.\d+)+""")

    fun evaluate(
        installedVersion: String?,
        installedSchemaVersion: String?,
        targetVariant: EmulatorVariantEntry,
        candidateVersion: String = targetVariant.source.pinnedVersion,
        installedVersionCode: Long? = null,
        candidateVersionCode: Long? = null,
        installedReleaseTag: String? = null,
        recordedInstalledVersionCode: Long? = null
    ): VersionCompatibilityCheck {
        if (installedVersion.isNullOrBlank()) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.NOT_INSTALLED,
                installedVersion = null,
                candidateVersion = candidateVersion,
                message = "No instalado. Disponible versión $candidateVersion."
            )
        }

        // 0) Coincidencia por tag de release instalado previamente (resuelve Eden 1f6734c <-> v0.2.1 y melonDS Beta 1.10.0 <-> nightly-release)
        if (!installedReleaseTag.isNullOrBlank()) {
            val normTag = normalizeVersion(installedReleaseTag)
            val normCandTag = normalizeVersion(candidateVersion)
            val codeStillCurrent = recordedInstalledVersionCode == null ||
                installedVersionCode == null ||
                installedVersionCode >= recordedInstalledVersionCode
            if (codeStillCurrent) {
                if (normTag.equals(normCandTag, ignoreCase = true)) {
                    return VersionCompatibilityCheck(
                        status = VersionCompatibilityStatus.UP_TO_DATE,
                        installedVersion = installedVersion,
                        candidateVersion = candidateVersion,
                        message = "Al día (instalada $installedVersion · release $installedReleaseTag)."
                    )
                }
                val numTag = extractNumericCore(normTag)
                val numCand = extractNumericCore(normCandTag)
                if (numTag != null && numCand != null && compareSemverLike(numTag, numCand) >= 0) {
                    return VersionCompatibilityCheck(
                        status = VersionCompatibilityStatus.UP_TO_DATE,
                        installedVersion = installedVersion,
                        candidateVersion = candidateVersion,
                        message = "Al día (instalada $installedVersion · release $installedReleaseTag)."
                    )
                }
            }
        }

        // 1) Si ambos versionCode están disponibles, Android manda: nunca permitir downgrade.
        if (installedVersionCode != null && candidateVersionCode != null) {
            if (installedVersionCode > candidateVersionCode) {
                return VersionCompatibilityCheck(
                    status = VersionCompatibilityStatus.UP_TO_DATE,
                    installedVersion = installedVersion,
                    candidateVersion = candidateVersion,
                    message = "Al día: la versión instalada ($installedVersion, code $installedVersionCode) es más reciente que la disponible ($candidateVersion, code $candidateVersionCode)."
                )
            }
            if (installedVersionCode == candidateVersionCode) {
                return VersionCompatibilityCheck(
                    status = VersionCompatibilityStatus.UP_TO_DATE,
                    installedVersion = installedVersion,
                    candidateVersion = candidateVersion,
                    message = "Al día (instalada $installedVersion)."
                )
            }
        }

        val normInstalled = normalizeVersion(installedVersion)
        val normCandidate = normalizeVersion(candidateVersion)

        if (normInstalled.equals(normCandidate, ignoreCase = true)) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UP_TO_DATE,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Al día (instalada $installedVersion)."
            )
        }

        // 2) Si ambas cadenas contienen versión numérica comparable (ej. 2127.1.1-googleplay vs 2127.1.1 o 1.22.1_GIT vs 1.22.1)
        val numericInst = extractNumericCore(normInstalled)
        val numericCand = extractNumericCore(normCandidate)
        if (numericInst != null && numericCand != null) {
            val cmp = compareSemverLike(numericInst, numericCand)
            if (cmp == 0) {
                return VersionCompatibilityCheck(
                    status = VersionCompatibilityStatus.UP_TO_DATE,
                    installedVersion = installedVersion,
                    candidateVersion = candidateVersion,
                    message = "Al día (instalada $installedVersion)."
                )
            }
            if (cmp > 0) {
                return VersionCompatibilityCheck(
                    status = VersionCompatibilityStatus.UP_TO_DATE,
                    installedVersion = installedVersion,
                    candidateVersion = candidateVersion,
                    message = "Al día: la versión instalada ($installedVersion) es más reciente que la disponible ($candidateVersion)."
                )
            }
        }

        val schemaChanged = installedSchemaVersion != null &&
            installedSchemaVersion != targetVariant.configSchemaVersion

        val outsideMax = targetVariant.maxCompatibleVersion?.let { max ->
            compareSemverLike(numericCand ?: normCandidate, extractNumericCore(normalizeVersion(max)) ?: normalizeVersion(max)) > 0
        } ?: false

        val outsideMin = targetVariant.minCompatibleVersion?.let { min ->
            compareSemverLike(numericCand ?: normCandidate, extractNumericCore(normalizeVersion(min)) ?: normalizeVersion(min)) < 0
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
                message = "Nueva versión disponible: $installedVersion -> $candidateVersion."
            )
        }
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    /**
     * Extrae la base numérica (ej. "2127.1.1-googleplay" -> "2127.1.1", "Beta 1.10.0" -> "1.10.0", "1.22.1_GIT" -> "1.22.1").
     * Devuelve null para hashes git como "768c84e" o etiquetas sin versión punteada ("nightly-release").
     */
    internal fun extractNumericCore(normalized: String): String? {
        val cleaned = normalized.replace(Regex("^(?i)(beta|alpha|rc|release|ver)\\s*"), "")
        return dottedNumericRegex.find(cleaned)?.value
    }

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
