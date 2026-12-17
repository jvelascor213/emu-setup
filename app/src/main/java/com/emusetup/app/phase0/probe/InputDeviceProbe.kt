package com.emusetup.app.phase0.probe

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.emusetup.app.phase0.model.InputDeviceRecord
import com.emusetup.app.phase0.model.InputHotplugEvent
import com.emusetup.app.phase0.model.MotionRangeRecord
import java.time.Instant

object InputDeviceProbe {

    private val gamepadProbeKeys: List<Pair<String, Int>> = listOf(
        "BUTTON_A" to KeyEvent.KEYCODE_BUTTON_A,
        "BUTTON_B" to KeyEvent.KEYCODE_BUTTON_B,
        "BUTTON_X" to KeyEvent.KEYCODE_BUTTON_X,
        "BUTTON_Y" to KeyEvent.KEYCODE_BUTTON_Y,
        "BUTTON_L1" to KeyEvent.KEYCODE_BUTTON_L1,
        "BUTTON_R1" to KeyEvent.KEYCODE_BUTTON_R1,
        "BUTTON_L2" to KeyEvent.KEYCODE_BUTTON_L2,
        "BUTTON_R2" to KeyEvent.KEYCODE_BUTTON_R2,
        "BUTTON_THUMBL" to KeyEvent.KEYCODE_BUTTON_THUMBL,
        "BUTTON_THUMBR" to KeyEvent.KEYCODE_BUTTON_THUMBR,
        "BUTTON_START" to KeyEvent.KEYCODE_BUTTON_START,
        "BUTTON_SELECT" to KeyEvent.KEYCODE_BUTTON_SELECT,
        "BUTTON_MODE" to KeyEvent.KEYCODE_BUTTON_MODE,
        "DPAD_UP" to KeyEvent.KEYCODE_DPAD_UP,
        "DPAD_DOWN" to KeyEvent.KEYCODE_DPAD_DOWN,
        "DPAD_LEFT" to KeyEvent.KEYCODE_DPAD_LEFT,
        "DPAD_RIGHT" to KeyEvent.KEYCODE_DPAD_RIGHT
    )

    fun captureInputDevices(): List<InputDeviceRecord> {
        val ids = InputDevice.getDeviceIds()
        return ids.toList().mapNotNull { id ->
            val device = InputDevice.getDevice(id) ?: return@mapNotNull null
            val sources = device.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

            val keyCodes = gamepadProbeKeys.map { it.second }.toIntArray()
            val hasKeysResult = device.hasKeys(*keyCodes)
            val keyMap = gamepadProbeKeys.mapIndexed { idx, pair ->
                pair.first to (hasKeysResult.getOrNull(idx) ?: false)
            }.toMap()

            val motionRanges = device.motionRanges.map { r ->
                MotionRangeRecord(
                    axis = r.axis,
                    axisName = MotionEvent.axisToString(r.axis),
                    source = r.source,
                    min = r.min,
                    max = r.max,
                    flat = r.flat,
                    fuzz = r.fuzz
                )
            }

            InputDeviceRecord(
                id = device.id,
                name = device.name.orEmpty(),
                descriptor = device.descriptor.orEmpty(),
                vendorId = device.vendorId,
                productId = device.productId,
                controllerNumber = device.controllerNumber,
                isExternal = device.isExternal,
                isVirtual = device.isVirtual,
                sources = sources,
                decodedSources = decodeSources(sources),
                isGamepadOrJoystick = isGamepad,
                vibratorCount = device.vibratorManager.vibratorIds.size,
                supportedGamepadKeys = keyMap,
                motionRanges = motionRanges
            )
        }
    }

    fun registerHotplugListener(
        context: Context,
        onEvent: (InputHotplugEvent) -> Unit
    ): InputManager.InputDeviceListener {
        val im = context.getSystemService(InputManager::class.java)
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                val name = InputDevice.getDevice(deviceId)?.name
                onEvent(InputHotplugEvent(Instant.now().toString(), "ADDED", deviceId, name))
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                onEvent(InputHotplugEvent(Instant.now().toString(), "REMOVED", deviceId, null))
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                val name = InputDevice.getDevice(deviceId)?.name
                onEvent(InputHotplugEvent(Instant.now().toString(), "CHANGED", deviceId, name))
            }
        }
        im.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
        return listener
    }

    fun unregisterHotplugListener(context: Context, listener: InputManager.InputDeviceListener) {
        val im = context.getSystemService(InputManager::class.java)
        im.unregisterInputDeviceListener(listener)
    }

    internal fun decodeSources(sources: Int): List<String> {
        val result = mutableListOf<String>()
        if ((sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) result += "SOURCE_GAMEPAD"
        if ((sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) result += "SOURCE_JOYSTICK"
        if ((sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) result += "SOURCE_DPAD"
        if ((sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) result += "SOURCE_KEYBOARD"
        if ((sources and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN) result += "SOURCE_TOUCHSCREEN"
        if ((sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) result += "SOURCE_MOUSE"
        if ((sources and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS) result += "SOURCE_STYLUS"
        if ((sources and InputDevice.SOURCE_ROTARY_ENCODER) == InputDevice.SOURCE_ROTARY_ENCODER) result += "SOURCE_ROTARY_ENCODER"
        return result
    }
}
