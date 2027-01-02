package com.shiny.music.ui.settings

import com.shiny.music.ui.liquid.settings.SettingsVisibility
import com.shiny.music.ui.liquid.settings.search
import com.shiny.music.ui.liquid.settings.settingsCatalog
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hidden settings must not come back through search: a result would open a page without the row. */
class SettingsCatalogTest {
    private val catalog = settingsCatalog()

    @Test
    fun visibleSearchFindsHistoryAndReorderingAcrossWords() {
        val visible = com.shiny.music.ui.liquid.settings.visibleCatalog(catalog)
        assertTrue(visible.search("pause search history").first().route == "settings/privacy")
        assertTrue(visible.search("reorder home").first().route == "settings/customize")
        assertTrue(visible.search("device folders").any { it.route == "settings/library/sources" })
    }

    @Test
    fun `hidden lyrics options are not searchable`() {
        if (SettingsVisibility.LYRICS) return
        assertTrue(catalog.search("lyrics").none { it.route == "settings/lyrics" || it.route == "settings/content/romanization" })
        assertTrue(catalog.none { it.route == "settings/lyrics" || it.route == "settings/content/romanization" })
    }

    @Test
    fun `hidden playback logs are not searchable`() {
        if (SettingsVisibility.PLAYBACK_LOGS) return
        assertTrue(catalog.none { it.title == "Playback logs" })
    }

    @Test
    fun `hidden advanced page is not searchable`() {
        if (SettingsVisibility.ADVANCED) return
        assertTrue(catalog.none { it.route == "settings/advanced" })
    }

    @Test
    fun `the rest of Content is still searchable`() {
        assertTrue(catalog.search("proxy").any { it.route == "settings/content" })
    }

    @Test
    fun `everything about sound is found under Audio`() {
        val sound = listOf(
            "Prefer lossless", "Online lossless", "Lossless sources", "JioSaavn 320 kbps", "Volume levelling",
            "Skip silence", "Crossfade", "Crossfade length", "Keep album tracks gapless", "Audio offload",
            "Bit-perfect USB output", "Pause when muted", "Resume when Bluetooth connects", "Equaliser", "Effects",
        )
        for (title in sound) assertTrue(title, catalog.filter { it.title == title }.let { it.size == 1 && it[0].page == "Audio" })
        assertTrue(catalog.none { it.page == "Playback" && "audio" in it.keywords })
    }
}
