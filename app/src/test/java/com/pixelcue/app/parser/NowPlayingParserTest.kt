package com.pixelcue.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingParserTest {

    @Test
    fun `parseSharedText splits on last by when title contains by`() {
        val parsed = NowPlayingParser.parseSharedText("Stand by Me by Ben E. King")

        assertNotNull(parsed)
        assertEquals("Stand by Me", parsed?.title)
        assertEquals("Ben E. King", parsed?.artist)
    }

    @Test
    fun `parseNotification splits on last by when title contains by`() {
        val parsed = NowPlayingParser.parseNotification(
            packageName = "com.google.android.as",
            channelId = "ambient_music",
            titleExtra = "Stand by Me by Ben E. King",
            textExtra = "Tap to see song history"
        )

        assertNotNull(parsed)
        assertEquals("Stand by Me", parsed?.title)
        assertEquals("Ben E. King", parsed?.artist)
    }

    @Test
    fun `parseSharedText strips quotes and trailing Google search URL`() {
        val input = "\"Bohemian Rhapsody\" by Queen https://www.google.com/search?q=Bohemian+Rhapsody+by+Queen"
        val parsed = NowPlayingParser.parseSharedText(input)

        assertNotNull(parsed)
        assertEquals("Bohemian Rhapsody", parsed?.title)
        assertEquals("Queen", parsed?.artist)
    }

    @Test
    fun `parseSharedText handles smart quotes prefix and hashtags`() {
        val input = "Now Playing: “Midnight City” by M83 #NowPlaying https://music.youtube.com/watch?v=abc"
        val parsed = NowPlayingParser.parseSharedText(input)

        assertNotNull(parsed)
        assertEquals("Midnight City", parsed?.title)
        assertEquals("M83", parsed?.artist)
    }

    @Test
    fun `parseSharedText handles bullet dash and newline formats`() {
        val bullet = NowPlayingParser.parseSharedText("Starboy • The Weeknd")
        assertNotNull(bullet)
        assertEquals("Starboy", bullet?.title)
        assertEquals("The Weeknd", bullet?.artist)

        val emDash = NowPlayingParser.parseSharedText("Instant Crush — Daft Punk")
        assertNotNull(emDash)
        assertEquals("Instant Crush", emDash?.title)
        assertEquals("Daft Punk", emDash?.artist)

        val enDash = NowPlayingParser.parseSharedText("Dreams – Fleetwood Mac")
        assertNotNull(enDash)
        assertEquals("Dreams", enDash?.title)
        assertEquals("Fleetwood Mac", enDash?.artist)

        val newline = NowPlayingParser.parseSharedText("Time\nPink Floyd")
        assertNotNull(newline)
        assertEquals("Time", newline?.title)
        assertEquals("Pink Floyd", newline?.artist)
    }

    @Test
    fun `parseSharedText falls back to title query when no separator exists`() {
        val parsed = NowPlayingParser.parseSharedText("Daft Punk Instant Crush")

        assertNotNull(parsed)
        assertEquals("Daft Punk Instant Crush", parsed?.title)
        assertEquals("", parsed?.artist)
    }

    @Test
    fun `parseSharedText rejects blank URL-only or garbage text`() {
        assertNull(NowPlayingParser.parseSharedText(null))
        assertNull(NowPlayingParser.parseSharedText("   "))
        assertNull(NowPlayingParser.parseSharedText("https://www.google.com/search?q=test"))
        assertNull(NowPlayingParser.parseSharedText("Identifying song..."))
    }

    @Test
    fun `parseNotification handles two-field format on Android System Intelligence`() {
        val parsed = NowPlayingParser.parseNotification(
            packageName = "com.google.android.as",
            channelId = "ambient_music",
            titleExtra = "Lose Yourself",
            textExtra = "Eminem"
        )

        assertNotNull(parsed)
        assertEquals("Lose Yourself", parsed?.title)
        assertEquals("Eminem", parsed?.artist)
    }

    @Test
    fun `parseNotification handles single-field format on Google Intelligence Sense`() {
        val parsed = NowPlayingParser.parseNotification(
            packageName = "com.google.intelligence.sense",
            channelId = null,
            titleExtra = " Karma Police by Radiohead",
            textExtra = "Tap to see history"
        )

        assertNotNull(parsed)
        assertEquals("Karma Police", parsed?.title)
        assertEquals("Radiohead", parsed?.artist)
    }

    @Test
    fun `parseNotification handles standalone Pixel Now Playing app`() {
        val parsed = NowPlayingParser.parseNotification(
            packageName = "com.google.android.apps.pixel.nowplaying",
            channelId = "now_playing_channel",
            titleExtra = "Everything In Its Right Place",
            textExtra = "Radiohead"
        )

        assertNotNull(parsed)
        assertEquals("Everything In Its Right Place", parsed?.title)
        assertEquals("Radiohead", parsed?.artist)
    }

    @Test
    fun `parseNotification handles generic header with combined textExtra`() {
        val parsed = NowPlayingParser.parseNotification(
            packageName = "com.google.android.apps.pixel.nowplaying",
            channelId = "recognized_song",
            titleExtra = "Now Playing",
            textExtra = "Midnight City • M83"
        )

        assertNotNull(parsed)
        assertEquals("Midnight City", parsed?.title)
        assertEquals("M83", parsed?.artist)
    }

    @Test
    fun `parseNotification rejects unrelated Android System Intelligence channels and prompts`() {
        assertFalse(NowPlayingParser.isNowPlayingNotification("com.google.android.as", "live_caption"))
        assertFalse(NowPlayingParser.isNowPlayingNotification("com.google.android.as", "smartspace_channel"))
        assertFalse(NowPlayingParser.isNowPlayingNotification("com.google.android.as", "clipboard_suggestions"))

        assertNull(
            NowPlayingParser.parseNotification(
                packageName = "com.google.android.as",
                channelId = "live_caption",
                titleExtra = "Hello world",
                textExtra = "Speaker 1"
            )
        )

        assertNull(
            NowPlayingParser.parseNotification(
                packageName = "com.google.android.as",
                channelId = "smartspace",
                titleExtra = "Flight departs in 2h",
                textExtra = "Terminal B"
            )
        )

        assertNull(
            NowPlayingParser.parseNotification(
                packageName = "com.google.android.as",
                channelId = "ambient_music",
                titleExtra = "Identifying song...",
                textExtra = null
            )
        )

        assertNull(
            NowPlayingParser.parseNotification(
                packageName = "com.google.android.as",
                channelId = "ambient_music",
                titleExtra = "Now Playing is on",
                textExtra = "Downloading music database..."
            )
        )
    }

    @Test
    fun `parseNotification rejects non-Now-Playing packages and dedicated download channels`() {
        assertFalse(NowPlayingParser.isNowPlayingNotification("com.whatsapp", "messages"))
        assertNull(
            NowPlayingParser.parseNotification(
                packageName = "com.whatsapp",
                channelId = "messages",
                titleExtra = "Alice",
                textExtra = "Stand by Me by Ben E. King"
            )
        )

        assertFalse(
            NowPlayingParser.isNowPlayingNotification(
                "com.kieronquinn.app.ambientmusicmod",
                "database_download"
            )
        )
        assertTrue(
            NowPlayingParser.isNowPlayingNotification(
                "com.kieronquinn.app.ambientmusicmod",
                "recognized_music"
            )
        )
    }

    @Test
    fun `parseNotification enforces strict matching when com google android as has blank channelId`() {
        // Combined format still succeeds
        val valid = NowPlayingParser.parseNotification(
            packageName = "com.google.android.as",
            channelId = null,
            titleExtra = "Midnight City by M83",
            textExtra = "Tap to see song history"
        )
        assertNotNull(valid)
        assertEquals("Midnight City", valid?.title)
        assertEquals("M83", valid?.artist)

        // Single unseparated text with generic subtext is rejected in strict mode
        val rejected = NowPlayingParser.parseNotification(
            packageName = "com.google.android.as",
            channelId = null,
            titleExtra = "Some System Status",
            textExtra = "Tap for more info"
        )
        assertNull(rejected)
    }

    @Test
    fun `parseBatchSharedTracks parses multi-track shares across explicit separators`() {
        val raw = """
            Stand by Me by Ben E. King https://www.google.com/search?q=stand+by+me
            Starboy • The Weeknd #NowPlaying
            Instant Crush — Daft Punk
            Dreams – Fleetwood Mac
            Midnight City - M83
            Karma Police | Radiohead
        """.trimIndent()

        val tracks = NowPlayingParser.parseBatchSharedTracks(raw)

        assertEquals(6, tracks.size)
        assertEquals(ParsedTrack("Stand by Me", "Ben E. King", "Stand by Me by Ben E. King"), tracks[0])
        assertEquals(ParsedTrack("Starboy", "The Weeknd", "Starboy • The Weeknd"), tracks[1])
        assertEquals(ParsedTrack("Instant Crush", "Daft Punk", "Instant Crush — Daft Punk"), tracks[2])
        assertEquals(ParsedTrack("Dreams", "Fleetwood Mac", "Dreams – Fleetwood Mac"), tracks[3])
        assertEquals(ParsedTrack("Midnight City", "M83", "Midnight City - M83"), tracks[4])
        assertEquals(ParsedTrack("Karma Police", "Radiohead", "Karma Police | Radiohead"), tracks[5])
    }

    @Test
    fun `parseBatchSharedTracks preserves single two-line Title and Artist share`() {
        val tracks = NowPlayingParser.parseBatchSharedTracks("Time\nPink Floyd")

        assertEquals(1, tracks.size)
        assertEquals("Time", tracks[0].title)
        assertEquals("Pink Floyd", tracks[0].artist)
    }

    @Test
    fun `parseBatchSharedTracks returns empty list for blank or garbage input`() {
        assertTrue(NowPlayingParser.parseBatchSharedTracks(null).isEmpty())
        assertTrue(NowPlayingParser.parseBatchSharedTracks("   \n  ").isEmpty())
        assertTrue(NowPlayingParser.parseBatchSharedTracks("https://www.google.com/search?q=test").isEmpty())
        assertTrue(NowPlayingParser.parseBatchSharedTracks("Identifying song...").isEmpty())
    }
}
