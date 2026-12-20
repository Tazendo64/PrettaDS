package com.prettads.emu

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch

class GameDetailActivity : AppCompatActivity() {
    private var tabIdx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val romId = intent.getStringExtra("rom_id") ?: ""
        val rom = PrettaStore.games.find { it.id == romId } ?: run { finish(); return }
        renderUi(rom)
    }

    private fun renderUi(rom: GameRom) {
        val light = PrettaStore.isLightTheme(this)
        val bgCol = if (light) Color.parseColor("#F2EFE8") else Color.parseColor("#1E1E20")
        val textCol = if (light) Color.parseColor("#191C20") else Color.parseColor("#F2F4F8")
        val subCol = Color.parseColor("#9095A0")

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bgCol) }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(20, 20, 24, 20)
            setBackgroundColor(if (light) Color.parseColor("#E6E3DC") else Color.parseColor("#252528"))
        }
        topBar.addView(TextView(this).apply {
            text = "←"; textSize = 22f; setTextColor(textCol); setPadding(16, 8, 28, 8)
            setOnClickListener { finish() }
        })
        topBar.addView(TextView(this).apply {
            text = rom.title; textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(textCol)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(this).apply {
            text = "JUGAR"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            setPadding(36, 16, 36, 16)
            background = GradientDrawable().apply { cornerRadius = 18f; setColor(Color.parseColor("#E04848")) }
            setOnClickListener {
                startActivity(Intent(this@GameDetailActivity, GamePlayActivity::class.java).apply {
                    putExtra("rom_title", rom.title); putExtra("rom_tag", rom.consoleTag); putExtra("rom_uri", rom.uriString)
                })
            }
        })
        root.addView(topBar)

        // Pestañas planas CONFIGURACION | RETRO ACHIEVEMENTS con indicador inferior
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun makeTab(label: String, idx: Int): LinearLayout {
            val active = (tabIdx == idx)
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@GameDetailActivity).apply {
                    text = label; textSize = 13f; setTypeface(null, Typeface.BOLD)
                    setTextColor(if (active) Color.parseColor("#E05548") else subCol)
                    setPadding(0, 24, 0, 20); gravity = Gravity.CENTER
                })
                addView(View(this@GameDetailActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 6)
                    setBackgroundColor(if (active) Color.parseColor("#E05548") else Color.TRANSPARENT)
                })
                setOnClickListener { tabIdx = idx; renderUi(rom) }
            }
        }
        tabRow.addView(makeTab("CONFIGURACIÓN", 0))
        tabRow.addView(makeTab("RETRO ACHIEVEMENTS", 1))
        root.addView(tabRow)

        val scroll = ScrollView(this).apply { setPadding(36, 20, 36, 24) }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun rowItem(t: String, s: String, onClick: () -> Unit) {
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(16, 22, 16, 22)
                addView(TextView(this@GameDetailActivity).apply { text = t; textSize = 15f; setTextColor(textCol) })
                addView(TextView(this@GameDetailActivity).apply { text = s; textSize = 13f; setTextColor(subCol); setPadding(0, 4, 0, 0) })
                setOnClickListener { onClick(); renderUi(rom) }
            })
        }

        if (tabIdx == 0) {
            val boots = listOf("Por defecto", "Nintendo DS", "Nintendo DSi", "Nintendo 3DS", "Game Boy Advance")
            rowItem("Sistema de arranque", rom.bootMode) { rom.bootMode = boots[(boots.indexOf(rom.bootMode) + 1) % boots.size] }
            val mics = listOf("Por defecto", "Micrófono del dispositivo", "Soplido virtual")
            rowItem("Fuente de micrófono", rom.micSource) { rom.micSource = mics[(mics.indexOf(rom.micSource) + 1) % mics.size] }
            val pads = listOf("Usar diseño global", "Pretta Edition", "Citra 3DS", "melonDS")
            rowItem("Disposición del controlador", rom.padLayout) { rom.padLayout = pads[(pads.indexOf(rom.padLayout) + 1) % pads.size] }
            rowItem("GBA slot", rom.gbaSlot) { rom.gbaSlot = if (rom.gbaSlot == "None") "GBA Cartridge" else "None" }

            val favRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16, 20, 16, 20) }
            favRow.addView(TextView(this).apply {
                text = "Marcar como Favorito"; textSize = 15f; setTextColor(textCol)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            favRow.addView(MaterialSwitch(this).apply {
                isChecked = rom.isFavorite
                setOnCheckedChangeListener { _, _ -> PrettaStore.toggleFavorite(this@GameDetailActivity, rom) }
            })
            body.addView(favRow)
        } else {
            rowItem("Estado RetroAchievements", "Conectado a PrettaDS Bridge") {}
            rowItem("Modo Hardcore", if (PrettaStore.getBool(this, "ra_hardcore")) "Activado" else "Desactivado") {
                PrettaStore.setBool(this, "ra_hardcore", !PrettaStore.getBool(this, "ra_hardcore"))
            }
        }

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
    }
}
