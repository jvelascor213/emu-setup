package com.emusetup.app.phase0.probe

import android.content.Context
import android.hardware.display.DeviceProductInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DisplayHeuristicResult
import com.emusetup.app.phase0.model.DisplayHotplugEvent
import com.emusetup.app.phase0.model.DisplayModeRecord
import com.emusetup.app.phase0.model.DisplayProductInfoRecord
import com.emusetup.app.phase0.model.DisplayRecord
import com.emusetup.app.phase0.model.DualScreenClassification
import java.time.Instant

object DisplaySignalProbe {

    fun captureBuildInfo(): DeviceBuildInfo = DeviceBuildInfo(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        brand = Build.BRAND.orEmpty(),
        model = Build.MODEL.orEmpty(),
        device = Build.DEVICE.orEmpty(),
        product = Build.PRODUCT.orEmpty(),
        hardware = Build.HARDWARE.orEmpty(),
        board = Build.BOARD.orEmpty(),
        supportedAbis = Build.SUPPORTED_ABIS.toList(),
        androidRelease = Build.VERSION.RELEASE.orEmpty(),
        sdkInt = Build.VERSION.SDK_INT,
        securityPatch = Build.VERSION.SECURITY_PATCH.orEmpty()
    )

    fun captureDisplays(context: Context): List<DisplayRecord> {
        val dm = context.getSystemService(DisplayManager::class.java)
        val presentationIds = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .map { it.displayId }
            .toSet()

        return dm.displays.map { display ->
            val mode = display.mode
            val dpi = try {
                val displayContext = context.createDisplayContext(display)
                displayContext.resources.displayMetrics.densityDpi
            } catch (_: Throwable) {
                @Suppress("DEPRECATION")
                DisplayMetrics().also { display.getRealMetrics(it) }.densityDpi
            }

            val productInfo = display.deviceProductInfo?.let { info ->
                DisplayProductInfoRecord(
                    name = info.name,
                    manufacturerPnpId = info.manufacturerPnpId,
                    productId = info.productId,
                    modelYear = info.modelYear,
                    manufactureWeek = info.manufactureWeek,
                    manufactureYear = info.manufactureYear,
                    connectionToSinkType = info.connectionToSinkType,
                    connectionToSinkLabel = decodeSinkConnection(info.connectionToSinkType)
                )
            }

            DisplayRecord(
                displayId = display.displayId,
                name = display.name.orEmpty(),
                flags = display.flags,
                decodedFlags = decodeDisplayFlags(display.flags),
                inPresentationCategory = display.displayId in presentationIds,
                state = display.state,
                stateLabel = decodeDisplayState(display.state),
                rotation = display.rotation,
                isValid = display.isValid,
                activeMode = DisplayModeRecord(
                    modeId = mode.modeId,
                    physicalWidth = mode.physicalWidth,
                    physicalHeight = mode.physicalHeight,
                    refreshRate = mode.refreshRate
                ),
                supportedModesCount = display.supportedModes.size,
                densityDpi = dpi,
                deviceProductInfo = productInfo
            )
        }
    }

    fun registerHotplugListener(
        context: Context,
        onEvent: (DisplayHotplugEvent) -> Unit
    ): DisplayManager.DisplayListener {
        val dm = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                val name = dm.getDisplay(displayId)?.name
                onEvent(DisplayHotplugEvent(Instant.now().toString(), "ADDED", displayId, name))
            }

            override fun onDisplayRemoved(displayId: Int) {
                onEvent(DisplayHotplugEvent(Instant.now().toString(), "REMOVED", displayId, null))
            }

            override fun onDisplayChanged(displayId: Int) {
                val name = dm.getDisplay(displayId)?.name
                onEvent(DisplayHotplugEvent(Instant.now().toString(), "CHANGED", displayId, name))
            }
        }
        dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        return listener
    }

    fun unregisterHotplugListener(context: Context, listener: DisplayManager.DisplayListener) {
        val dm = context.getSystemService(DisplayManager::class.java)
        dm.unregisterDisplayListener(listener)
    }

    internal fun decodeDisplayFlags(flags: Int): List<String> {
        val result = mutableListOf<String>()
        if ((flags and Display.FLAG_SUPPORTS_PROTECTED_BUFFERS) != 0) result += "FLAG_SUPPORTS_PROTECTED_BUFFERS"
        if ((flags and Display.FLAG_SECURE) != 0) result += "FLAG_SECURE"
        if ((flags and Display.FLAG_PRIVATE) != 0) result += "FLAG_PRIVATE"
        if ((flags and Display.FLAG_PRESENTATION) != 0) result += "FLAG_PRESENTATION"
        if ((flags and Display.FLAG_ROUND) != 0) result += "FLAG_ROUND"
        return result
    }

    internal fun decodeDisplayState(state: Int): String = when (state) {
        Display.STATE_OFF -> "STATE_OFF"
        Display.STATE_ON -> "STATE_ON"
        Display.STATE_DOZE -> "STATE_DOZE"
        Display.STATE_DOZE_SUSPEND -> "STATE_DOZE_SUSPEND"
        Display.STATE_VR -> "STATE_VR"
        Display.STATE_ON_SUSPEND -> "STATE_ON_SUSPEND"
        else -> "STATE_UNKNOWN($state)"
    }

    internal fun decodeSinkConnection(type: Int): String = when (type) {
        DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN -> "BUILT_IN"
        DeviceProductInfo.CONNECTION_TO_SINK_DIRECT -> "DIRECT"
        DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE -> "TRANSITIVE"
        DeviceProductInfo.CONNECTION_TO_SINK_UNKNOWN -> "UNKNOWN"
        else -> "OTHER($type)"
    }
}

/**
 * Heurística preliminar de Fase 0 (pura en JVM para pruebas con fixtures).
 * No tiene lógica exclusiva de un fabricante concreto: combina señales públicas de DisplayManager
 * y permite confirmar/corregir siempre por el usuario (RF-02).
 *
 * Los perfiles conocidos del manifiesto (en Fase 1+) podrán aportar reglas declarativas adicionales.
 */
object DisplayDualScreenHeuristic {

    private val externalNameHints = listOf(
        "hdmi", "displayport", "dp-", "miracast", "wfd", "wifi", "cast",
        "chromecast", "scrcpy", "virtual", "overlay", "simulated", "usb-c", "mhl"
    )

    private val builtInNameHints = listOf(
        "built-in", "builtin", "internal", "dsi", "panel", "secondary"
    )

    fun evaluate(
        build: DeviceBuildInfo,
        displays: List<DisplayRecord>,
        knownDualProfiles: List<DeviceProfileMatcher> = emptyList()
    ): DisplayHeuristicResult {
        val reasons = mutableListOf<String>()

        val matchedProfile = knownDualProfiles.firstOrNull { it.matches(build) }
        if (matchedProfile != null) {
            reasons += "Coincide con perfil de manifiesto '${matchedProfile.profileId}' (${build.manufacturer} ${build.model})."
        }

        val validDisplays = displays.filter { it.isValid }
        val nonDefaultDisplays = validDisplays.filter { it.displayId != Display.DEFAULT_DISPLAY }

        if (nonDefaultDisplays.isEmpty()) {
            reasons += "Solo se detecta la pantalla principal (displayId=0)."
            return if (matchedProfile != null) {
                DisplayHeuristicResult(
                    classification = DualScreenClassification.AMBIGUOUS_NEEDS_CONFIRMATION,
                    confidence = "LOW",
                    reasons = reasons + "El perfil indica hardware dual, pero la segunda pantalla no está activa/expuesta actualmente.",
                    secondaryDisplayIds = emptyList(),
                    externalDisplayIds = emptyList()
                )
            } else {
                DisplayHeuristicResult(
                    classification = DualScreenClassification.SINGLE_PHYSICAL,
                    confidence = "HIGH",
                    reasons = reasons,
                    secondaryDisplayIds = emptyList(),
                    externalDisplayIds = emptyList()
                )
            }
        }

        val primaryDisplay = validDisplays.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
        val primaryPnp = primaryDisplay?.deviceProductInfo?.manufacturerPnpId?.takeIf { it.isNotBlank() }
        val primaryProdId = primaryDisplay?.deviceProductInfo?.productId?.takeIf { it.isNotBlank() }

        val builtInSecondary = mutableListOf<Int>()
        val externalSecondary = mutableListOf<Int>()
        val unknownSecondary = mutableListOf<Int>()

        for (d in nonDefaultDisplays) {
            val lowerName = d.name.lowercase()
            val sink = d.deviceProductInfo?.connectionToSinkLabel
            val isPrivate = "FLAG_PRIVATE" in d.decodedFlags
            val looksExternalByName = externalNameHints.any { it in lowerName }
            val looksBuiltInByName = builtInNameHints.any { it in lowerName }
            val hasInternalProtectedFlags = "FLAG_SECURE" in d.decodedFlags &&
                "FLAG_SUPPORTS_PROTECTED_BUFFERS" in d.decodedFlags
            val sharesPrimarySocPanelEdid = primaryPnp != null &&
                primaryProdId != null &&
                d.deviceProductInfo?.manufacturerPnpId == primaryPnp &&
                d.deviceProductInfo.productId == primaryProdId &&
                (sink == null || sink == "UNKNOWN")

            when {
                isPrivate -> {
                    reasons += "Display #${d.displayId} ('${d.name}') es FLAG_PRIVATE: se ignora como pantalla física secundaria."
                }
                sink == "BUILT_IN" -> {
                    builtInSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') reporta DeviceProductInfo.connectionToSinkType=BUILT_IN."
                }
                sink == "DIRECT" || sink == "TRANSITIVE" -> {
                    externalSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') reporta conexión externa ($sink): tratado como monitor HDMI/DP/externo."
                }
                looksExternalByName -> {
                    externalSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') coincide con patrón de display externo/virtual."
                }
                sharesPrimarySocPanelEdid && hasInternalProtectedFlags -> {
                    builtInSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') comparte EDID interno del SoC con la pantalla principal ($primaryPnp/$primaryProdId) y banderas de panel protegido (FLAG_SECURE + FLAG_SUPPORTS_PROTECTED_BUFFERS)."
                }
                looksBuiltInByName && !looksExternalByName -> {
                    builtInSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') tiene nombre de panel integrado (sin DeviceProductInfo explícito)."
                }
                else -> {
                    unknownSecondary += d.displayId
                    reasons += "Display #${d.displayId} ('${d.name}') sin señal concluyente de integrado vs externo (sink=${sink ?: "null"}, presentation=${d.inPresentationCategory})."
                }
            }
        }

        return when {
            builtInSecondary.isNotEmpty() -> DisplayHeuristicResult(
                classification = DualScreenClassification.DUAL_PHYSICAL_LIKELY,
                confidence = if (matchedProfile != null) "HIGH" else "MEDIUM",
                reasons = reasons,
                secondaryDisplayIds = builtInSecondary,
                externalDisplayIds = externalSecondary
            )
            unknownSecondary.isNotEmpty() && matchedProfile != null -> DisplayHeuristicResult(
                classification = DualScreenClassification.DUAL_PHYSICAL_LIKELY,
                confidence = "MEDIUM",
                reasons = reasons + "Display secundario no clasificado respaldado por perfil del manifiesto.",
                secondaryDisplayIds = unknownSecondary,
                externalDisplayIds = externalSecondary
            )
            unknownSecondary.isNotEmpty() -> DisplayHeuristicResult(
                classification = DualScreenClassification.AMBIGUOUS_NEEDS_CONFIRMATION,
                confidence = "LOW",
                reasons = reasons + "Se requiere confirmación del usuario para distinguir pantalla física integrada de monitor externo.",
                secondaryDisplayIds = unknownSecondary,
                externalDisplayIds = externalSecondary
            )
            externalSecondary.isNotEmpty() -> DisplayHeuristicResult(
                classification = DualScreenClassification.SINGLE_WITH_EXTERNAL_DISPLAY,
                confidence = "HIGH",
                reasons = reasons + "Los displays adicionales son externos (HDMI/Miracast/virtual): el dispositivo sigue clasificándose como single screen.",
                secondaryDisplayIds = emptyList(),
                externalDisplayIds = externalSecondary
            )
            else -> DisplayHeuristicResult(
                classification = DualScreenClassification.SINGLE_PHYSICAL,
                confidence = "HIGH",
                reasons = reasons,
                secondaryDisplayIds = emptyList(),
                externalDisplayIds = emptyList()
            )
        }
    }
}

data class DeviceProfileMatcher(
    val profileId: String,
    val manufacturerRegex: String,
    val modelRegex: String
) {
    fun matches(build: DeviceBuildInfo): Boolean {
        val mOk = Regex(manufacturerRegex, RegexOption.IGNORE_CASE).containsMatchIn(build.manufacturer)
        val modelOk = Regex(modelRegex, RegexOption.IGNORE_CASE).containsMatchIn(build.model)
        return mOk && modelOk
    }
}
