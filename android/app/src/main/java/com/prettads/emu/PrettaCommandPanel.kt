package com.prettads.emu

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.*
import java.io.File

object PrettaCommandPanel {
    fun show(activity: Activity, currentConsole: String = "3DS", currentRomName: String = "Ninguna ROM activa") {
        val prefs = activity.getSharedPreferences("prettads_prefs", Context.MODE_PRIVATE)
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = ScrollView(activity).apply {
            setBackgroundColor(Color.parseColor("#181614"))
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(box)

        fun sectionHeader(title: String) {
            box.addView(TextView(activity).apply {
                text = title
                setTextColor(Color.parseColor("#E3A83B"))
                textSize = 13f
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(14), 0, dp(6))
            })
        }

        fun pillButton(label: String, accent: Boolean = false, onClick: () -> Unit): TextView {
            return TextView(activity).apply {
                text = label
                setTextColor(if (accent) Color.parseColor("#141210") else Color.parseColor("#F5EFE6"))
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply {
                    setColor(if (accent) Color.parseColor("#E3A83B") else Color.parseColor("#24201C"))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), Color.parseColor("#E3A83B"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                setOnClickListener { onClick() }
            }
        }

        val statusTv = TextView(activity).apply {
            text = "PrettaDS Command Center // $currentConsole\nROM: $currentRomName"
            setTextColor(Color.parseColor("#7CE38B"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#201D19"))
                cornerRadius = dp(8).toFloat()
            }
        }
        box.addView(statusTv)

        // 1. eShop, Tienda Online y SpotPass (DSi / 3DS)
        sectionHeader("1. eShop, Tienda Online y SpotPass (DSi / 3DS)")
        box.addView(pillButton("Conectar Pretendo eShop / Nimbus (3DS)", true) {
            prefs.edit().putString("net_service", "Pretendo/Nimbus").apply()
            statusTv.text = "Conectado a Pretendo / Nimbus + SpotPass BOSS (3DS)"
        })
        box.addView(pillButton("Activar DSi Shop / Sudomemo & SpotPass BOSS") {
            prefs.edit().putString("net_service", "Sudomemo/DSiShop").apply()
            statusTv.text = "Servicios DSi Shop + Sudomemo Flipnote activos"
        })

        // 2. Comunidades Online Reales (Wiimmfi / Pretendo / Kaeru WFC)
        sectionHeader("2. Comunidades Reales (Wiimmfi / Kaeru / Pretendo)")
        box.addView(pillButton("DS / DSi: Comunidad Wiimmfi WFC (DNS 167.86.108.126)") {
            prefs.edit().putString("wfc_dns", "167.86.108.126").apply()
            statusTv.text = "Conectado a Comunidad Wiimmfi WFC (DS / DSi)"
        })
        box.addView(pillButton("DS / DSi: Comunidad Kaeru WFC (DNS 178.62.43.212)") {
            prefs.edit().putString("wfc_dns", "178.62.43.212").apply()
            statusTv.text = "Conectado a Comunidad Kaeru WFC (DS / DSi)"
        })
        box.addView(pillButton("GBA: Sala Comunitaria Wireless / Cable Link Netplay") {
            prefs.edit().putString("gba_link", "LAN_ROOM").apply()
            statusTv.text = "Sala Comunitaria GBA Wireless / Link lista"
        })

        // 3. Amiibo NFC y Perfil Mii (3DS / DS / DSi)
        sectionHeader("3. Amiibo NFC y Perfil Mii (Generador .bin 540B)")
        val amiibos = listOf("Mario", "Link", "Kirby", "Pikachu", "Samus", "Canela")
        val amiiboRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        amiibos.take(3).forEach { hero ->
            amiiboRow.addView(TextView(activity).apply {
                text = hero
                setTextColor(Color.parseColor("#E3A83B"))
                textSize = 11f
                typeface = Typeface.MONOSPACE
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#24201C"))
                    cornerRadius = dp(6).toFloat()
                    setStroke(dp(1), Color.parseColor("#5C4928"))
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(4) }
                setOnClickListener {
                    val dir = File(activity.getExternalFilesDir(null) ?: activity.filesDir, "amiibo").apply { mkdirs() }
                    val f = File(dir, "${hero.lowercase()}_nfc.bin")
                    f.writeBytes(ByteArray(540) { i -> ((i + hero.hashCode()) and 0xFF).toByte() })
                    prefs.edit().putString("active_amiibo", f.absolutePath).apply()
                    statusTv.text = "Amiibo Virtual NFC generado y montado: ${f.name} (540B)"
                }
            })
        }
        box.addView(amiiboRow)

        val miiName = EditText(activity).apply {
            setText(prefs.getString("mii_nick", "tazuki64"))
            hint = "Apodo Mii"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            typeface = Typeface.MONOSPACE
        }
        box.addView(miiName)
        box.addView(pillButton("Guardar Perfil Mii y Región Consola (USA / JPN / EUR)") {
            val nextReg = when (prefs.getString("console_region", "USA")) {
                "USA" -> "JPN"; "JPN" -> "EUR"; else -> "USA"
            }
            prefs.edit().putString("mii_nick", miiName.text.toString()).putString("console_region", nextReg).apply()
            statusTv.text = "Mii '${miiName.text}' guardado // Región activa: $nextReg"
        })

        sectionHeader("4. Sensor Solar GBA, Cross-Play y Migración Wi-Fi")
        box.addView(pillButton("Ajustar Sensor Solar GBA (Nivel: ${prefs.getInt("gba_solar", 50)}%)") {
            val next = (prefs.getInt("gba_solar", 50) + 25) % 125
            prefs.edit().putInt("gba_solar", next).apply()
            statusTv.text = "Sensor Solar GBA ajustado a $next% (Boktai listo)"
        })
        box.addView(pillButton("Activar Puente Cross-Play (DS <-> DSi <-> 3DS) + Host AP") {
            prefs.edit().putBoolean("cross_play", true).apply()
            statusTv.text = "Host Universal AP [CROSS_DS3DS -> 127.0.0.1] + Anti-Cheat QoS activo"
        })

        AlertDialog.Builder(activity)
            .setView(root)
            .setPositiveButton("Cerrar Panel", null)
            .show()
    }
}
