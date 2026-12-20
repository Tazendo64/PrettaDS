package com.prettads.emu

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {
    private var subPage = -1

    private val biosPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) PrettaStore.setStr(this, "bios_uri", uri.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderSettings()
    }

    private fun renderSettings() {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#141619")
        val cardCol = if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#1E2025")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCol) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 20, 24, 20) }
        top.addView(TextView(this).apply {
            text = "←"; textSize = 22f; setTextColor(textCol); setPadding(16, 8, 28, 8)
            setOnClickListener { if (subPage >= 0) { subPage = -1; renderSettings() } else finish() }
        })
        val titles = listOf("Video", "Screens", "On-screen controls", "Physical controller", "Audio", "DS / 3DS / GBA System & BIOS", "Saves & States", "Advanced, Drive & WiFi", "RetroAchievements", "Credits & Licenses")
        top.addView(TextView(this).apply {
            text = if (subPage < 0) "Settings • PrettaDS" else titles[subPage]
            textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(textCol)
        })
        root.addView(top)

        val scroll = ScrollView(this).apply { setPadding(32, 8, 32, 24); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun switchCard(key: String, title: String, sub: String, def: Boolean = false) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(28, 22, 24, 22)
                background = GradientDrawable().apply { cornerRadius = 24f; setColor(cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
            }
            val tCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@SettingsActivity).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                addView(TextView(this@SettingsActivity).apply { text = sub; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
            }
            val sw = MaterialSwitch(this).apply {
                isChecked = PrettaStore.getBool(this@SettingsActivity, key, def)
                setOnCheckedChangeListener { _, chk -> PrettaStore.setBool(this@SettingsActivity, key, chk) }
            }
            row.addView(tCol); row.addView(sw); listBox.addView(row)
        }

        fun choiceCard(title: String, sub: String, valTxt: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(28, 22, 24, 22)
                background = GradientDrawable().apply { cornerRadius = 24f; setColor(cardCol) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
                setOnClickListener { onClick(); renderSettings() }
            }
            val tCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@SettingsActivity).apply { text = title; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                addView(TextView(this@SettingsActivity).apply { text = sub; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
            }
            row.addView(tCol)
            row.addView(TextView(this).apply { text = "$valTxt >"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.parseColor("#3EB85A")) })
            listBox.addView(row)
        }

        if (subPage < 0) {
            val subs = listOf("Frameskip, fast-forward, 3D render, FPS", "Layouts, screen presets, filter & TV output", "Touch behavior, vibration & Pretta style", "Button mapping, rumble, sticks, triggers", "Volume, latency, device microphone", "Mandatory BIOS/Firmware, nickname, language, RTC", "Autosave, autoload, confirmations, .sav format", "Performance, cheats, ZIP auto-extract, Wiimmfi / Pretendo", "Login, achievements, notifications, encore mode", "Owner Tazendo64, Pretta, Citra, melonDS, My Boy!")
            for (i in titles.indices) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(24, 22, 24, 22)
                    background = GradientDrawable().apply { cornerRadius = 24f; setColor(cardCol) }
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
                    setOnClickListener { subPage = i; renderSettings() }
                }
                val dot = TextView(this).apply {
                    text = "${i + 1}"; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor(if (i % 2 == 0) "#3EB85A" else "#E65548")) }
                    layoutParams = LinearLayout.LayoutParams(72, 72)
                }
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(22, 0, 12, 0); layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(this@SettingsActivity).apply { text = titles[i]; textSize = 15f; setTypeface(null, Typeface.BOLD); setTextColor(textCol) })
                    addView(TextView(this@SettingsActivity).apply { text = subs[i]; textSize = 12f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
                }
                card.addView(dot); card.addView(col); card.addView(TextView(this).apply { text = ">"; textSize = 16f; setTextColor(subCol) })
                listBox.addView(card)
            }
        } else if (subPage == 0) {
            val rOpts = listOf("1x Nativo", "2x HD", "3x Full HD", "4x Ultra HD"); val cur = PrettaStore.getInt(this, "res_3d", 1)
            choiceCard("Internal 3D resolution", "Renders 3D above native", rOpts[cur]) { PrettaStore.setInt(this, "res_3d", (cur + 1) % 4) }
            switchCard("safe_fskip", "Safe frameskip", "Avoids visual glitches", true)
            switchCard("mt_3d", "Multi-threaded 3D render", "Spreads 3D across CPU cores", true)
            switchCard("show_fps", "Show FPS", "Shows speed counter on screen", false)
        } else if (subPage == 1) {
            val st = listOf("Pretta Edition", "Seedless Dark", "Citra Orange"); val cur = PrettaStore.getInt(this, "pad_style", 0)
            choiceCard("Pad style", "Visual theme of touch buttons", st[cur]) { PrettaStore.setInt(this, "pad_style", (cur + 1) % 3) }
            val ly = listOf("Horizontal", "Vertical", "Single Screen"); val cL = PrettaStore.getInt(this, "scr_layout", 0)
            choiceCard("Screen presets", "Display layout", ly[cL]) { PrettaStore.setInt(this, "scr_layout", (cL + 1) % 3) }
        } else if (subPage == 2) {
            switchCard("touch_vis", "Show on-screen controls", "Display D-pad and A/B/X/Y", true)
            switchCard("touch_vib", "Vibrate on press", "Haptic feedback on touch", true)
            switchCard("low_lat", "Low input latency", "Reduces touch delay", true)
        } else if (subPage == 3) {
            switchCard("analog_trig", "Analog triggers", "Uses L2/R2 as L/R", true)
            switchCard("rumble_en", "Controller rumble", "Enable gamepad vibration", true)
        } else if (subPage == 4) {
            switchCard("sound_en", "Sound enabled", "Enables or mutes audio", true)
            switchCard("dev_mic", "Use device microphone", "Uses real mic for DS/3DS", true)
        } else if (subPage == 5) {
            val bU = PrettaStore.getStr(this, "bios_uri", "")
            choiceCard("Install Mandatory BIOS / Firmware", "bios7.bin, firmware.bin, dsi_nand.bin, aes_keys.txt", if (bU.isEmpty()) "Select File" else "Installed") { biosPicker.launch("*/*") }
            choiceCard("Nickname", "Firmware user name", "Pretta") {}
            switchCard("rtc_clock", "Use system time (RTC)", "Uses device real-time clock", true)
        } else if (subPage == 6) {
switchCard("auto_save", "Autosave", "Periodic automatic savestates", true)
switchCard("auto_load", "Autoload last game", "Loads last saved state on start", false)
switchCard("raw_sav", "Raw .sav format", "Saves .sav without extra header", false)
} else if (subPage == 7) {
switchCard("unzip_rom", "Unzip ZIP to file", "Extracts zipped ROMs automatically", true)
switchCard("auto_trim", "ROM auto-trim", "Trims ROM padding", false)
switchCard("cheats_en", "Enable cheats", "Enable Action Replay / GameShark", true)
            switchCard("show_extra_add_btns", "Mostrar botones ADD FILE / + ADD ROMS", "Barra secundaria en pantalla principal", true)
choiceCard("Online Communities", "Wiimmfi • Kaeru WFC • Sudomemo • Pretendo", "Active") {}
} else if (subPage == 8) {
switchCard("ra_en", "Enable RetroAchievements", "Tracks achievements during play", true)
switchCard("ra_notif", "Notification on unlock", "Shows banner on unlock", true)
switchCard("ra_hardcore", "Hardcore mode", "Disables save states for ranked play", false)
} else {
val credits = listOf("PrettaDS — Owner & Creator: Tazendo64", "Pretta Mascot Edition", "Citra Team (3DS)", "Arisotura / melonDS (DS/DSi)", "My Boy! Developers (GBA)", "seedlessDS Mobile UI")
for (c in credits) choiceCard(c, "Acknowledgements", "★") {}
}
scroll.addView(listBox); root.addView(scroll); setContentView(root)
}
}
