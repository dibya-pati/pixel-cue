package com.pixelcue.app.amazon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AmazonAsinResolverTest {

    @Test
    fun `extractAmazonAsinsFromHtml extracts trackAsin and albumAsin from album trackAsin URL`() {
        val html = """
            <html><body>
            <a href="https://music.amazon.com/albums/B073LPZ7VV?trackAsin=B073SZV9YT">Listen on Amazon Music</a>
            </body></html>
        """.trimIndent()

        val result = AmazonAsinResolver.extractAmazonAsinsFromHtml(html)

        assertNotNull(result)
        assertEquals("B073SZV9YT", result?.first)
        assertEquals("B073LPZ7VV", result?.second)
    }

    @Test
    fun `extractAmazonAsinsFromHtml handles extra query params and regional amazon domains`() {
        val html = """
            <a data-platform="amazonMusic" href="https://music.amazon.co.uk/albums/B073LPZ7VV?marketplaceId=A1F83G8C2ARO7P&amp;trackAsin=B073SZV9YT&amp;do=play">Play</a>
        """.trimIndent()

        val result = AmazonAsinResolver.extractAmazonAsinsFromHtml(html)

        assertNotNull(result)
        assertEquals("B073SZV9YT", result?.first)
        assertEquals("B073LPZ7VV", result?.second)
    }

    @Test
    fun `extractAmazonAsinsFromHtml extracts trackAsin from tracks URL when albumAsin is absent`() {
        val html = """
            <div class="links">
              <a href="https://music.amazon.com/tracks/B073SZV9YT?do=play">Amazon Music</a>
            </div>
        """.trimIndent()

        val result = AmazonAsinResolver.extractAmazonAsinsFromHtml(html)

        assertNotNull(result)
        assertEquals("B073SZV9YT", result?.first)
        assertNull(result?.second)
    }

    @Test
    fun `extractAmazonAsinsFromHtml prefers album plus trackAsin match over tracks-only match`() {
        val html = """
            <a href="https://music.amazon.com/tracks/B073SZV9YT">Track</a>
            <script>window.__DATA__={"url":"https://music.amazon.com/albums/B073LPZ7VV?trackAsin=B073SZV9YT"};</script>
        """.trimIndent()

        val result = AmazonAsinResolver.extractAmazonAsinsFromHtml(html)

        assertNotNull(result)
        assertEquals("B073SZV9YT", result?.first)
        assertEquals("B073LPZ7VV", result?.second)
    }

    @Test
    fun `extractAmazonAsinsFromHtml handles escaped JSON URLs`() {
        val html = """
            <script>{"amazonMusic":{"url":"https:\/\/music.amazon.com\/albums\/B073LPZ7VV?foo=1\u0026trackAsin=B073SZV9YT"}}</script>
        """.trimIndent()

        val result = AmazonAsinResolver.extractAmazonAsinsFromHtml(html)

        assertNotNull(result)
        assertEquals("B073SZV9YT", result?.first)
        assertEquals("B073LPZ7VV", result?.second)
    }

    @Test
    fun `extractAmazonAsinsFromHtml returns null for blank or non-matching HTML`() {
        assertNull(AmazonAsinResolver.extractAmazonAsinsFromHtml(""))
        assertNull(AmazonAsinResolver.extractAmazonAsinsFromHtml("   "))
        assertNull(
            AmazonAsinResolver.extractAmazonAsinsFromHtml(
                "<a href=\"https://open.spotify.com/track/12345\">Spotify</a>"
            )
        )
    }
}
