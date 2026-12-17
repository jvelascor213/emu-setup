package com.emusetup.app.core.manifest

import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DisplayHeuristicResult
import com.emusetup.app.phase0.model.DisplayRecord
import com.emusetup.app.phase0.model.DualScreenClassification
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.probe.DeviceProfileMatcher
import com.emusetup.app.phase0.probe.DisplayDualScreenHeuristic

data class ResolvedDeviceProfile(
    val profile: DeviceProfileEntry,
    val effectiveIsDualScreen: Boolean,
    val heuristic: DisplayHeuristicResult,
    val userOverrideApplied: Boolean,
    val matchReason: String
)

/**
 * Resuelve el perfil de dispositivo de forma 100% genérica desde el manifiesto (RF-02).
 * Nunca contiene lógica hardcodeada de la AYN Thor: todo sale de `manifest.deviceProfiles`
 * + señales públicas de `DisplayManager` + confirmación/corrección obligatoria del usuario.
 */
object DeviceProfileResolver {

    fun resolve(
        build: DeviceBuildInfo,
        displays: List<DisplayRecord>,
        profiles: List<DeviceProfileEntry>,
        userDualConfirmation: TriState = TriState.UNKNOWN
    ): ResolvedDeviceProfile {
        val dualMatchers = profiles
            .filter { !it.isFallbackGeneric && it.screenMode == "dual" }
            .mapNotNull { p ->
                val m = p.matchers.manufacturerRegex ?: return@mapNotNull null
                val model = p.matchers.modelRegex ?: return@mapNotNull null
                DeviceProfileMatcher(p.id, m, model)
            }

        val heuristic = DisplayDualScreenHeuristic.evaluate(
            build = build,
            displays = displays,
            knownDualProfiles = dualMatchers
        )

        val heuristicIsDual = heuristic.classification == DualScreenClassification.DUAL_PHYSICAL_LIKELY
        val effectiveIsDual = when (userDualConfirmation) {
            TriState.YES -> true
            TriState.NO -> false
            else -> heuristicIsDual
        }
        val userOverride = userDualConfirmation == TriState.YES || userDualConfirmation == TriState.NO
        val desiredScreenMode = if (effectiveIsDual) "dual" else "single"

        // 1. Buscar perfil específico que coincida en Build.* y modo de pantalla efectivo
        val specificMatch = profiles
            .filter { !it.isFallbackGeneric && it.screenMode == desiredScreenMode }
            .firstOrNull { profile -> matchesBuild(profile.matchers, build) }

        if (specificMatch != null) {
            return ResolvedDeviceProfile(
                profile = specificMatch,
                effectiveIsDualScreen = effectiveIsDual,
                heuristic = heuristic,
                userOverrideApplied = userOverride,
                matchReason = "Coincidencia exacta con perfil '${specificMatch.id}' (${build.manufacturer} ${build.model})."
            )
        }

        // 2. Fallback genérico para el modo de pantalla efectivo
        val genericFallback = profiles.firstOrNull { it.isFallbackGeneric && it.screenMode == desiredScreenMode }
            ?: profiles.first { it.screenMode == desiredScreenMode }

        return ResolvedDeviceProfile(
            profile = genericFallback,
            effectiveIsDualScreen = effectiveIsDual,
            heuristic = heuristic,
            userOverrideApplied = userOverride,
            matchReason = if (userOverride) {
                "Perfil genérico '${genericFallback.id}' seleccionado según confirmación del usuario ($desiredScreenMode)."
            } else {
                "Perfil genérico '${genericFallback.id}' seleccionado por heurística (${heuristic.classification})."
            }
        )
    }

    private fun matchesBuild(matchers: DeviceProfileMatchers, build: DeviceBuildInfo): Boolean {
        val mOk = matchers.manufacturerRegex?.let {
            Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(build.manufacturer)
        } ?: true
        val modelOk = matchers.modelRegex?.let {
            Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(build.model)
        } ?: true
        val devOk = matchers.deviceRegex?.let {
            Regex(it, RegexOption.IGNORE_CASE).containsMatchIn(build.device)
        } ?: true
        return mOk && modelOk && devOk
    }
}
