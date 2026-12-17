package com.emusetup.app.core.config

enum class ExternalLayoutMode {
    APPLIED_IN_SHARED_CONFIG,
    MANUAL_INSTRUCTIONS,
    NOT_APPLICABLE
}

data class ExternalDisplayLayoutPlan(
    val mode: ExternalLayoutMode,
    val summary: String,
    val iniOverrides: Map<String, String> = emptyMap(),
    val manualInstructions: List<String> = emptyList()
)

/**
 * Política de layouts ("layers") de pantalla externa por emulador (RF-09).
 * Solo aplica escritura directa donde el emulador lee su config de almacenamiento compartido (Azahar);
 * en el resto entrega instrucciones manuales exactas según perfil dual vs single screen.
 */
object ExternalDisplayLayoutPolicy {

    fun planFor(emulatorId: String, isDualScreen: Boolean): ExternalDisplayLayoutPlan {
        return when (emulatorId) {
            "azahar" -> if (isDualScreen) {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.APPLIED_IN_SHARED_CONFIG,
                    summary = "Layout Dual Screen aplicado en Azahar config.ini (superior en pantalla principal, inferior en pantalla secundaria).",
                    iniOverrides = mapOf(
                        "layout_option" to "1",
                        "screen_orientation" to "2",
                        "secondary_display_layout" to "2"
                    )
                )
            } else {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.APPLIED_IN_SHARED_CONFIG,
                    summary = "Layout Single Screen aplicado en Azahar config.ini (Large Screen, sin pantalla secundaria).",
                    iniOverrides = mapOf(
                        "layout_option" to "2",
                        "screen_orientation" to "2",
                        "secondary_display_layout" to "0"
                    )
                )
            }

            "cemu" -> if (isDualScreen) {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.MANUAL_INSTRUCTIONS,
                    summary = "Cemu guarda ajustes de pantalla en Android/data (inaccesible): configurar layout Dual Screen dentro de la app.",
                    manualInstructions = listOf(
                        "Abre Cemu Dual Screen -> Ajustes de pantalla secundaria.",
                        "Asigna TV a la pantalla principal y Wii U GamePad a la pantalla secundaria."
                    )
                )
            } else {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.NOT_APPLICABLE,
                    summary = "Single screen: modo estándar en una sola pantalla."
                )
            }

            "melonds", "watermelonds" -> if (isDualScreen) {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.MANUAL_INSTRUCTIONS,
                    summary = "Preferencias en /data/data (inaccesible): configurar layout Dual Screen manualmente.",
                    manualInstructions = listOf(
                        "Abre Ajustes -> Diseños (Layouts) -> Crear o seleccionar diseño Dual Screen.",
                        "Asigna pantalla superior DS a la pantalla principal y pantalla táctil inferior a la pantalla secundaria."
                    )
                )
            } else {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.MANUAL_INSTRUCTIONS,
                    summary = "Single screen: elegir diseño Lado a lado o Híbrido dentro de Ajustes -> Diseños.",
                    manualInstructions = listOf(
                        "Abre Ajustes -> Diseños y elige el layout preferido para 1 pantalla."
                    )
                )
            }

            "peanuts" -> if (isDualScreen) {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.MANUAL_INSTRUCTIONS,
                    summary = "Peanuts gestiona sus packs Dual Screen dentro de Android/data: importar o activar desde la app.",
                    manualInstructions = listOf(
                        "Abre Peanuts Native y activa los packs Dual Screen (SuperMarioWonderDS / MarioKart8DeluxeDS) para la pantalla secundaria."
                    )
                )
            } else {
                ExternalDisplayLayoutPlan(
                    mode = ExternalLayoutMode.NOT_APPLICABLE,
                    summary = "Sin layout dual aplicable en perfil single screen."
                )
            }

            else -> ExternalDisplayLayoutPlan(
                mode = ExternalLayoutMode.NOT_APPLICABLE,
                summary = "Emulador de pantalla única (sin layout de pantalla secundaria requerido)."
            )
        }
    }
}
