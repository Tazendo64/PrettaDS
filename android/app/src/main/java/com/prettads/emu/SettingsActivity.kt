            switchCard("dev_mic", "Use device microphone", "Uses real mic for DS/3DS games", true)
        } else if (subPage == 5) {
            val bUri = PrettaStore.getStr(this, "bios_uri", "")
            choiceCard("Install Mandatory BIOS / Firmware", "bios7.bin, firmware.bin, dsi_nand.bin, aes_keys.txt", if (bUri.isEmpty()) "Select File" else "Installed") { biosPicker.launch("*/*") }
            choiceCard("Nickname", "Firmware user name", "Pretta") {}
            switchCard("rtc_clock", "Use system time (RTC)", "Uses device real-time clock", true)
        } else if (subPage == 6) {
            switchCard("auto_save", "Autosave", "Creates automatic savestates periodically", true)
            switchCard("auto_load", "Autoload last game", "Loads last saved state on start", false)
            switchCard("raw_sav", "Raw .sav format", "Saves .sav without extra header", false)
        } else if (subPage == 7) {
            switchCard("unzip_rom", "Unzip ZIP to file", "Extracts zipped ROMs automatically", true)
            switchCard("auto_trim", "ROM auto-trim", "Trims ROM padding to save storage", false)
            switchCard("cheats_en", "Enable cheats", "Enable Action Replay / GameShark codes", true)
            choiceCard("Online Communities", "Wiimmfi • Kaeru WFC • Sudomemo • Pretendo", "Active") {}
        } else if (subPage == 8) {
            switchCard("ra_en", "Enable RetroAchievements", "Tracks achievements during gameplay", true)
            switchCard("ra_notif", "Notification on unlock", "Shows banner when unlocking achievements", true)
            switchCard("ra_hardcore", "Hardcore mode", "Disables save states for ranked achievements", false)
        } else {
            val credits = listOf("PrettaDS — Owner & Creator: Tazendo64", "Pretta Mascot Edition", "Citra Team (3DS)", "Arisotura / melonDS (DS/DSi)", "My Boy! Developers (GBA)", "seedlessDS Mobile UI")
            for (c in credits) choiceCard(c, "Acknowledgements", "★") {}
        }
        scroll.addView(listBox); root.addView(scroll); setContentView(root)
    }
}
