package com.prettads.emu

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice

object PrettaPhysicalControllerWatcher : InputManager.InputDeviceListener {
    private var inputManager: InputManager? = null
    private var onVisibilityChanged: ((Boolean) -> Unit)? = null

    fun attach(context: Context, onToggleTouchOverlay: (showTouch: Boolean) -> Unit) {
        onVisibilityChanged = onToggleTouchOverlay
        inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
        inputManager?.registerInputDeviceListener(this, null)
        evaluateDevices()
    }

    fun detach() {
        inputManager?.unregisterInputDeviceListener(this)
        onVisibilityChanged = null
    }

    fun hasPhysicalController(): Boolean {
        for (id in InputDevice.getDeviceIds()) {
            val dev = InputDevice.getDevice(id) ?: continue
            if (dev.isVirtual) continue
            val src = dev.sources
            val isPad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            val isJoy = (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            val isKbd = (src and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                    dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            if (isPad || isJoy || isKbd) return true
        }
        return false
    }

    fun evaluateDevices() {
        onVisibilityChanged?.invoke(!hasPhysicalController())
    }

    override fun onInputDeviceAdded(deviceId: Int) = evaluateDevices()
    override fun onInputDeviceRemoved(deviceId: Int) = evaluateDevices()
    override fun onInputDeviceChanged(deviceId: Int) = evaluateDevices()
}
