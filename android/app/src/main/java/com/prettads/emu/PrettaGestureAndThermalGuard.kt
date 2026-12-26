package com.prettads.emu

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.MotionEvent

object PrettaGestureAndThermalGuard {
    private var threeFingerTriggered = false

    // Detecta toque simultaneo con 3 dedos para abrir el Centro de Control en partida
    fun onTouchEvent(event: MotionEvent, onOpenMenu: () -> Unit): Boolean {
        if (event.pointerCount >= 3 && event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            if (!threeFingerTriggered) {
                threeFingerTriggered = true
                onOpenMenu()
                return true
            }
        } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            threeFingerTriggered = false
        }
        return false
    }

    // Proteccion termica automatica: si la bateria supera 44°C, ajusta escalado para evitar throttling
    fun checkThermalSafety(context: Context) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0f
        if (tempC >= 44.5f) {
            PrettaCoreBridge.nativeSet3dsResolutionScale(1)
            PrettaCoreBridge.nativeSetRunAheadFrames(0)
        }
    }
}
