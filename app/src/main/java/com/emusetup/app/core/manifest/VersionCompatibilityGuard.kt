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
 * - Compara versiones reales (SemVer/numéricas + versionCode + tag instalado + `known_apk_version_name`
 *   + fecha de publicación del release vs `lastUpdateTime` del paquete instalado).
 * - Evita falsos avisos de actualización y bloquea *downgrades* en emuladores que usan hashes git
 *   (p. ej. Eden `1f6734c` = `v0.2.1`) o tags móviles (`nightly-release` de melonDS).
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
        recordedInstalledVersionCode: Long? = null,
        installedLastUpdateTimeMs: Long? = null,
        releasePublishedAtMs: Long? = null
    ): VersionCompatibilityCheck {
        if (installedVersion.isNullOrBlank()) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.NOT_INSTALLED,
                installedVersion = null,
                candidateVersion = candidateVersion,
                message = "No instalado. Disponible versión $candidateVersion."
            )
        }

        val normInstalled = normalizeVersion(installedVersion)
        val normCandidate = normalizeVersion(candidateVersion)
        val normPinned = normalizeVersion(targetVariant.source.pinnedVersion)

        // 0) Match directo contra `known_apk_version_name` verificado del release fijado (ej. Eden 1f6734c == v0.2.1)
        val knownApkVer = targetVariant.source.knownApkVersionName
        if (!knownApkVer.isNullOrBlank() &&
            normCandidate.equals(normPinned, ignoreCase = true) &&
            normInstalled.equals(normalizeVersion(knownApkVer), ignoreCase = true)
        ) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UP_TO_DATE,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Al día (instalada $installedVersion · release $candidateVersion)."
            )
        }

        // 1) Coincidencia por tag de release instalado previamente desde Emu Setup
        if (!installedReleaseTag.isNullOrBlank()) {
            val normTag = normalizeVersion(installedReleaseTag)
            val codeStillCurrent = recordedInstalledVersionCode == null ||
                installedVersionCode == null ||
                installedVersionCode >= recordedInstalledVersionCode
            if (codeStillCurrent) {
                if (normTag.equals(normCandidate, ignoreCase = true)) {
                    // Para tags móviles (ej. nightly-release): solo hay actualización si la API devolvió una fecha posterior a la instalación
                    val hasNewerRollingBuild = releasePublishedAtMs != null &&
                        installedLastUpdateTimeMs != null &&
                        releasePublishedAtMs > installedLastUpdateTimeMs + 60_000L
                    if (!hasNewerRollingBuild) {
                        return VersionCompatibilityCheck(
                            status = VersionCompatibilityStatus.UP_TO_DATE,
                            installedVersion = installedVersion,
                            candidateVersion = candidateVersion,
                            message = "Al día (instalada $installedVersion · release $installedReleaseTag)."
                        )
                    }
                }
                val numTag = extractNumericCore(normTag)
                val numCand = extractNumericCore(normCandidate)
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

        // 2) Si ambos versionCode están disponibles, Android manda: nunca permitir downgrade.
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

        if (normInstalled.equals(normCandidate, ignoreCase = true)) {
            return VersionCompatibilityCheck(
                status = VersionCompatibilityStatus.UP_TO_DATE,
                installedVersion = installedVersion,
                candidateVersion = candidateVersion,
                message = "Al día (instalada $installedVersion)."
            )
        }

        // 3) Comparación numérica real (ej. 2127.1.1-googleplay vs 2127.1.1, 1.22.1_GIT vs 1.22.1)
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

        // 4) Para tags no numéricos (ej. "nightly-release" de melonDS) o hashes git (ej. "1f6734c") sin número comparable:
        //    - Si ya consultamos la API (releasePublishedAtMs != null) y la app se instaló DESPUÉS de publicarse ese asset -> Al día.
        //    - Si el tag candidato NO es numérico (rolling tag) y todavía no hay evidencia de compilación más reciente -> Al día (no asumir update).
        val nonComparableVersions = numericInst == null || numericCand == null
        if (nonComparableVersions) {
            if (releasePublishedAtMs != null && installedLastUpdateTimeMs != null) {
                if (installedLastUpdateTimeMs >= releasePublishedAtMs - 60_000L) {
                    return VersionCompatibilityCheck(
                        status = VersionCompatibilityStatus.UP_TO_DATE,
                        installedVersion = installedVersion,
                        candidateVersion = candidateVersion,
                        message = "Al día (instalada $installedVersion · actualizada tras la publicación de $candidateVersion)."
                    )
                }
            } else if (numericCand == null) {
                return VersionCompatibilityCheck(
                    status = VersionCompatibilityStatus.UP_TO_DATE,
                    installedVersion = installedVersion,
                    candidateVersion = candidateVersion,
                    message = "Instalada ($installedVersion). Pulsa \"Buscar nueva (API)\" para comprobar si hay una compilación más reciente en $candidateVersion."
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
     * Devuelve null para hashes git como "768c84e" / "1f6734c" o etiquetas sin versión punteada ("nightly-release").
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
