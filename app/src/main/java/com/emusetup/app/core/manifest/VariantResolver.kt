package com.emusetup.app.core.manifest

sealed interface VariantResolution {
    data class Selected(
        val emulatorId: String,
        val variant: EmulatorVariantEntry,
        val reason: String
    ) : VariantResolution

    data class NoVariantForProfile(
        val emulatorId: String,
        val reason: String
    ) : VariantResolution
}

/**
 * Resuelve qué variante de cada emulador corresponde al perfil de dispositivo (RF-03).
 * Nunca inventa alternativas single-screen: si el manifiesto declara NO_SEPARATE_VARIANT sin use_variant,
 * informa explícitamente que no existe variante para ese perfil.
 */
object VariantResolver {

    fun resolve(
        emulator: EmulatorManifestEntry,
        profile: DeviceProfileEntry,
        useAltVariant: Boolean = false
    ): VariantResolution {
        return when (profile.variantPreference) {
            "dual" -> {
                if (useAltVariant && emulator.variants.altDual != null) {
                    VariantResolution.Selected(
                        emulatorId = emulator.id,
                        variant = emulator.variants.altDual,
                        reason = "Variante alternativa '${emulator.variants.altDual.variantId}' elegida por el usuario para perfil dual."
                    )
                } else {
                    val dual = emulator.variants.dual
                    if (dual != null) {
                        VariantResolution.Selected(
                            emulatorId = emulator.id,
                            variant = dual,
                            reason = "Variante '${dual.variantId}' definida en el manifiesto para perfil dual."
                        )
                    } else {
                        VariantResolution.NoVariantForProfile(
                            emulatorId = emulator.id,
                            reason = "El manifiesto no define variante dual para ${emulator.name}."
                        )
                    }
                }
            }
            "single" -> {
                val explicitSingle = emulator.variants.singleVariant
                if (explicitSingle != null) {
                    VariantResolution.Selected(
                        emulatorId = emulator.id,
                        variant = explicitSingle,
                        reason = "Variante '${explicitSingle.variantId}' dedicada a single screen."
                    )
                } else {
                    val fb = emulator.variants.singleFallback
                    if (fb != null && fb.useVariant == "dual" && emulator.variants.dual != null) {
                        val chosen = if (useAltVariant && emulator.variants.altDual != null) {
                            emulator.variants.altDual
                        } else {
                            emulator.variants.dual
                        }
                        VariantResolution.Selected(
                            emulatorId = emulator.id,
                            variant = chosen,
                            reason = fb.reason
                        )
                    } else {
                        VariantResolution.NoVariantForProfile(
                            emulatorId = emulator.id,
                            reason = fb?.reason ?: "Sin variante single-screen definida en el manifiesto."
                        )
                    }
                }
            }
            else -> VariantResolution.NoVariantForProfile(
                emulatorId = emulator.id,
                reason = "Preferencia de variante desconocida: ${profile.variantPreference}"
            )
        }
    }
}
