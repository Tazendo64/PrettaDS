package com.prettads.emu

import android.content.Context
import org.json.JSONObject

object PrettaUniversalLayoutManager {
    data class ButtonSpec(
        val id: String,
        val label: String,
        var xRatio: Float,
        var yRatio: Float,
        var scale: Float = 1.0f,
        var alpha: Float = 0.75f,
        var visible: Boolean = true
    )

    val ALL_CONTROLS = listOf(
        "DPAD" to "Cruceta (D-Pad)",
        "CIRCLE_PAD" to "Circle Pad (3DS)",
        "C_STICK" to "C-Stick (New 3DS)",
        "BTN_A" to "Botón A",
        "BTN_B" to "Botón B",
        "BTN_X" to "Botón X",
        "BTN_Y" to "Botón Y",
        "BTN_L" to "Gatillo L",
        "BTN_R" to "Gatillo R",
        "BTN_ZL" to "Gatillo ZL (New 3DS)",
        "BTN_ZR" to "Gatillo ZR (New 3DS)",
        "BTN_START" to "Start",
        "BTN_SELECT" to "Select",
        "BTN_HOME" to "Botón HOME (3DS)",
        "BTN_MIC_BLOW" to "Soplar Micrófono (DS/3DS)",
        "BTN_LID" to "Cerrar/Abrir Tapa (Modo Espera)"
    )

    fun saveControl(context: Context, consoleTag: String, spec: ButtonSpec) {
        val prefs = context.getSharedPreferences("prettads_layouts_v2", Context.MODE_PRIVATE)
        val json = JSONObject().apply {
            put("x", spec.xRatio.toDouble())
            put("y", spec.yRatio.toDouble())
            put("scale", spec.scale.toDouble())
            put("alpha", spec.alpha.toDouble())
            put("visible", spec.visible)
        }
        prefs.edit().putString("${consoleTag}_${spec.id}", json.toString()).apply()
    }

    fun loadControl(context: Context, consoleTag: String, id: String, defX: Float, defY: Float): ButtonSpec {
        val prefs = context.getSharedPreferences("prettads_layouts_v2", Context.MODE_PRIVATE)
        val raw = prefs.getString("${consoleTag}_$id", null)
        val label = ALL_CONTROLS.firstOrNull { it.first == id }?.second ?: id
        if (raw == null) return ButtonSpec(id, label, defX, defY)
        return try {
            val j = JSONObject(raw)
            ButtonSpec(
                id = id,
                label = label,
                xRatio = j.optDouble("x", defX.toDouble()).toFloat(),
                yRatio = j.optDouble("y", defY.toDouble()).toFloat(),
                scale = j.optDouble("scale", 1.0).toFloat(),
                alpha = j.optDouble("alpha", 0.75).toFloat(),
                visible = j.optBoolean("visible", true)
            )
        } catch (_: Exception) {
            ButtonSpec(id, label, defX, defY)
        }
    }
}
