package com.music.innertube

import com.music.innertube.models.SectionListRenderer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySectionsTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private fun parse(body: String) = YouTube.parseLibrarySections(
        json.decodeFromString<SectionListRenderer>("""{"contents":[$body]}""")
    )

    @Test fun noticesDoNotReplaceLocalContent() {
        val page = parse("""{"itemSectionRenderer":{"contents":[{"messageRenderer":{"text":{}}}]}}""")
        assertTrue(page.noticeOnly)
        assertTrue(page.items.isEmpty())
    }

    @Test fun checksSectionsAfterTheFirst() {
        val page = parse("""{},{"gridRenderer":{"items":[],"continuations":[{"nextContinuationData":{"continuation":"next"}}]}}""")
        assertFalse(page.noticeOnly)
        assertEquals("next", page.continuation)
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsUnknownSections() {
        parse("""{"itemSectionRenderer":{"contents":[{"unknownRenderer":{}}]}}""")
    }
}
