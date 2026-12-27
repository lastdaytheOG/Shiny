package com.shiny.music.shinymusic.updater

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNoticeTest {
    private val json = """{"id":"a1","title":"Hello","text":"Update from the site.","button":"Download","link":"https://shinymusic.in/download","from":160,"to":166}"""

    @Test
    fun aNoticeShowsOnceAndOnlyToTheVersionsItIsFor() {
        val notice = AppNotice("a1", "Hello", "Update from the site.", "Download", "https://shinymusic.in/download")
        assertEquals(notice, readNotice(json, 166, null))
        assertEquals(notice, readNotice(json, 160, "older"))
        assertNull(readNotice(json, 166, "a1"))
        assertNull(readNotice(json, 167, null))
        assertNull(readNotice(json, 159, null))
    }

    @Test
    fun anEmptyOrBrokenFileShowsNothing() {
        listOf("", "{}", "[]", "<html></html>", """{"id":"a","title":"","text":"b"}""", """{"id":"a","title":{},"text":"b"}""")
            .forEach { assertNull(it, readNotice(it, 166, null)) }
    }

    @Test
    fun theButtonOnlyOpensShinysOwnPages() {
        assertTrue(isShinyLink("https://shinymusic.in/download"))
        assertTrue(isShinyLink("https://github.com/lastdaytheOG/Shiny/releases/latest"))
        listOf(
            "http://shinymusic.in/download",
            "https://shinymusic.in.example.com/",
            "https://shinymusic.in@example.com/",
            "https://github.com/someone/else",
            "https://github.com/lastdaytheOG/Shiny/../../someone/else",
            "intent://shinymusic.in",
            "not a link",
        ).forEach { assertFalse(it, isShinyLink(it)) }
        val moved = readNotice(json.replace("https://shinymusic.in/download", "https://example.com/x.apk"), 166, null)
        assertEquals("https://shinymusic.in/download", moved?.link)
    }

    @Test
    fun theNoticeOnTheSiteIsReadable() {
        val file = listOf(File("../server/site/notice.json"), File("server/site/notice.json")).first(File::exists)
        val text = file.readText()
        assertTrue(text.trim() == "{}" || (160..1_000).any { readNotice(text, it, null) != null })
    }
}
