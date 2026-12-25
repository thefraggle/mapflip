package de.goork.mapflip.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class GoogleMapsShortLinkResolverTest {

    @Test
    fun `normalizeShortLinkUrl adds https and upgrades http`() {
        assertEquals(
            "https://goo.gl/maps/abc",
            GoogleMapsShortLinkResolver.normalizeShortLinkUrl("  goo.gl/maps/abc  ")
        )
        assertEquals(
            "https://maps.app.goo.gl/xyz",
            GoogleMapsShortLinkResolver.normalizeShortLinkUrl("http://maps.app.goo.gl/xyz")
        )
        assertEquals(
            "https://maps.app.goo.gl/xyz",
            GoogleMapsShortLinkResolver.normalizeShortLinkUrl("https://maps.app.goo.gl/xyz")
        )
        assertNull(GoogleMapsShortLinkResolver.normalizeShortLinkUrl("   "))
    }

    @Test
    fun `isAllowedRedirectHost restricts to Google domains`() {
        assertTrue(GoogleMapsShortLinkResolver.isAllowedRedirectHost("maps.app.goo.gl"))
        assertTrue(GoogleMapsShortLinkResolver.isAllowedRedirectHost("goo.gl"))
        assertTrue(GoogleMapsShortLinkResolver.isAllowedRedirectHost("www.google.com"))
        assertTrue(GoogleMapsShortLinkResolver.isAllowedRedirectHost("maps.google.com"))
        assertFalse(GoogleMapsShortLinkResolver.isAllowedRedirectHost("evil.example.com"))
        assertFalse(GoogleMapsShortLinkResolver.isAllowedRedirectHost("localhost"))
        assertFalse(GoogleMapsShortLinkResolver.isAllowedRedirectHost("127.0.0.1"))
        assertFalse(GoogleMapsShortLinkResolver.isAllowedRedirectHost(null))
    }

    @Test
    fun `followRedirects stops immediately on 3xx when Location is parseable`() {
        val requestedUrls = mutableListOf<String>()
        val targetPlaceUrl = "https://www.google.com/maps/place/30.045494,31.224195/data=!3d30.045494!4d31.224195"

        val resolved = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.app.goo.gl/53bcGUefMpoTxdfL9",
            openConnection = { url ->
                requestedUrls.add(url)
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = targetPlaceUrl
                )
            }
        )

        assertEquals(targetPlaceUrl, resolved)
        assertEquals(listOf("https://maps.app.goo.gl/53bcGUefMpoTxdfL9"), requestedUrls)
    }

    @Test
    fun `followRedirects rejects non-https or non-Google redirect targets`() {
        val httpTarget = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.app.goo.gl/xyz",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = "http://maps.google.com/?q=30.0,31.0"
                )
            }
        )
        assertNull(httpTarget)

        val foreignTarget = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.app.goo.gl/xyz",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = "https://evil.example.com/phish"
                )
            }
        )
        assertNull(foreignTarget)
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val statusCode: Int,
        private val locationHeader: String?
    ) : HttpURLConnection(url) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = statusCode
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", ignoreCase = true)) locationHeader else null
        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))
    }
}
