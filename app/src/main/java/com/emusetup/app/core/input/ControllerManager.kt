package com.emusetup.app.core.input

import android.content.Context
import android.hardware.input.InputManager
import android.view.MotionEvent
import com.emusetup.app.phase0.model.InputDeviceRecord
import com.emusetup.app.phase0.model.InputHotplugEvent
import com.emusetup.app.phase0.probe.InputDeviceProbe
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class ResolvedControllerAxes(
    val leftX: Int = MotionEvent.AXIS_X,          // 0
    val leftY: Int = MotionEvent.AXIS_Y,          // 1
    val rightX: Int = MotionEvent.AXIS_Z,         // 11 (fallback AXIS_RX = 12)
    val rightY: Int = MotionEvent.AXIS_RZ,        // 14 (fallback AXIS_RY = 13)
    val hatX: Int? = MotionEvent.AXIS_HAT_X,      // 15
    val hatY: Int? = MotionEvent.AXIS_HAT_Y,      // 16
    val leftTriggerAxis: Int? = MotionEvent.AXIS_BRAKE,  // 23 (fallback AXIS_LTRIGGER = 17)
    val rightTriggerAxis: Int? = MotionEvent.AXIS_GAS    // 22 (fallback AXIS_RTRIGGER = 18)
)

data class ControllerProfile(
    val slotIndex: Int, // 0 = Player 1, 1 = Player 2
    val deviceId: Int,
    val name: String,
    val descriptor: String,
    val vendorId: Int,
    val productId: Int,
    val isExternal: Boolean,
    val edenGuid: String,
    val axes: ResolvedControllerAxes
)

data class ControllerRegistryState(
    val connectedGamepads: List<ControllerProfile> = emptyList(),
    val hotplugEvents: List<InputHotplugEvent> = emptyList()
) {
    val player1: ControllerProfile? get() = connectedGamepads.getOrNull(0)
    val player2: ControllerProfile? get() = connectedGamepads.getOrNull(1)
}

/**
 * Resolutor puro (testeable en JVM) de perfiles de mandos, ejes y slots Player 1 / Player 2 (RF-10).
 * Soporta 0, 1, 2+ mandos y reasignación limpia en caliente (hot-plug).
 */
object ControllerProfileAnalyzer {

    fun analyzeGamepads(
        devices: List<InputDeviceRecord>,
        preferredPlayer1Descriptor: String? = null
    ): List<ControllerProfile> {
        val gamepads = devices
            .filter { it.isGamepadOrJoystick && !it.isVirtual }
            .distinctBy { "${it.id}:${it.descriptor}" }

        val ordered = if (!preferredPlayer1Descriptor.isNullOrBlank()) {
            gamepads.sortedByDescending { it.descriptor == preferredPlayer1Descriptor }
        } else {
            gamepads.sortedBy { it.controllerNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
        }

        return ordered.mapIndexed { idx, dev ->
            toProfile(dev, slotIndex = idx)
        }
    }

    fun toProfile(dev: InputDeviceRecord, slotIndex: Int): ControllerProfile {
        val axisSet = dev.motionRanges.map { it.axis }.toSet()

        val rightX = when {
            MotionEvent.AXIS_Z in axisSet -> MotionEvent.AXIS_Z
            MotionEvent.AXIS_RX in axisSet -> MotionEvent.AXIS_RX
            else -> MotionEvent.AXIS_Z
        }
        val rightY = when {
            MotionEvent.AXIS_RZ in axisSet -> MotionEvent.AXIS_RZ
            MotionEvent.AXIS_RY in axisSet -> MotionEvent.AXIS_RY
            else -> MotionEvent.AXIS_RZ
        }
        val hatX = MotionEvent.AXIS_HAT_X.takeIf { it in axisSet }
        val hatY = MotionEvent.AXIS_HAT_Y.takeIf { it in axisSet }

        val lTrigger = when {
            MotionEvent.AXIS_BRAKE in axisSet -> MotionEvent.AXIS_BRAKE
            MotionEvent.AXIS_LTRIGGER in axisSet -> MotionEvent.AXIS_LTRIGGER
            else -> null
        }
        val rTrigger = when {
            MotionEvent.AXIS_GAS in axisSet -> MotionEvent.AXIS_GAS
            MotionEvent.AXIS_RTRIGGER in axisSet -> MotionEvent.AXIS_RTRIGGER
            else -> null
        }

        return ControllerProfile(
            slotIndex = slotIndex,
            deviceId = dev.id,
            name = dev.name.ifBlank { "Gamepad #${dev.id}" },
            descriptor = dev.descriptor,
            vendorId = dev.vendorId,
            productId = dev.productId,
            isExternal = dev.isExternal,
            edenGuid = buildEdenGuid(dev.vendorId, dev.productId),
            axes = ResolvedControllerAxes(
                leftX = MotionEvent.AXIS_X,
                leftY = MotionEvent.AXIS_Y,
                rightX = rightX,
                rightY = rightY,
                hatX = hatX,
                hatY = hatY,
                leftTriggerAxis = lTrigger,
                rightTriggerAxis = rTrigger
            )
        )
    }

    /**
     * Formato de GUID Android usado por Eden/Yuzu: 12 ceros + productId(4 hex) + 12 ceros + vendorId(4 hex).
     * Verificado en Fase 0 con Odin Controller (VID=0x2020, PID=0x0111 -> 00000000000001110000000000002020).
     */
    fun buildEdenGuid(vendorId: Int, productId: Int): String {
        val pid = (productId and 0xFFFF).toString(16).padStart(4, '0')
        val vid = (vendorId and 0xFFFF).toString(16).padStart(4, '0')
        return "000000000000${pid}000000000000${vid}"
    }
}

@Singleton
class ControllerManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _state = MutableStateFlow(ControllerRegistryState())
    val state: StateFlow<ControllerRegistryState> = _state.asStateFlow()

    private var preferredP1Descriptor: String? = null
    private var hotplugListener: InputManager.InputDeviceListener? = null

    init {
        refresh()
    }

    fun startObservingHotplug() {
        if (hotplugListener != null) return
        hotplugListener = InputDeviceProbe.registerHotplugListener(context) { ev ->
            val updated = ControllerProfileAnalyzer.analyzeGamepads(
                InputDeviceProbe.captureInputDevices(),
                preferredP1Descriptor
            )
            _state.update { s ->
                s.copy(
                    connectedGamepads = updated,
                    hotplugEvents = (listOf(ev) + s.hotplugEvents).take(40)
                )
            }
        }
    }

    fun stopObservingHotplug() {
        hotplugListener?.let { InputDeviceProbe.unregisterHotplugListener(context, it) }
        hotplugListener = null
    }

    fun refresh() {
        val updated = ControllerProfileAnalyzer.analyzeGamepads(
            InputDeviceProbe.captureInputDevices(),
            preferredP1Descriptor
        )
        _state.update { it.copy(connectedGamepads = updated) }
    }

    fun setPreferredPlayer1(descriptor: String?) {
        preferredP1Descriptor = descriptor
        refresh()
    }
}
