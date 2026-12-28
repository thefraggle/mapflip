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

    @Test
    fun `resolves Apple Maps shortlinks via 302 Location or 200 OK HTML metadata`() {
        val applePlaceTarget = "https://maps.apple.com/place?coordinate=48.8584,2.2945&name=Eiffel+Tower"
        val resolved302 = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.apple/p/abc123",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = applePlaceTarget
                )
            }
        )
        assertEquals(applePlaceTarget, resolved302)

        val html200 = """
            <html><head>
            <meta property="place:location:latitude" content="52.51627">
            <meta property="place:location:longitude" content="13.37770">
            <meta property="og:title" content="Brandenburger Tor">
            </head></html>
        """.trimIndent()
        val resolved200 = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.apple/p/abc123",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 200,
                    locationHeader = null,
                    body = html200
                )
            }
        )
        assertEquals("https://maps.apple.com/?ll=52.51627,13.37770&q=Brandenburger+Tor", resolved200)
    }

    @Test
    fun `resolves Mapy shortlinks via 302 and enforces strict per-ecosystem host isolation`() {
        val mapyTarget = "https://mapy.com/zakladni?x=14.42076&y=50.08804&z=15"
        val resolvedMapy = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://mapy.cz/s/fuzebakova",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = mapyTarget
                )
            }
        )
        assertEquals(mapyTarget, resolvedMapy)

        // Cross-ecosystem redirect (Apple -> Google) must be rejected
        val crossEcosystem = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://maps.apple/p/abc",
            openConnection = { url ->
                FakeHttpURLConnection(
                    url = URL(url),
                    statusCode = 302,
                    locationHeader = "https://www.google.com/maps?q=48.8584,2.2945"
                )
            }
        )
        assertNull(crossEcosystem)
    }

    @Test
    fun `resolves direct Mapy place ID URLs and shortlinks redirecting to place IDs via SSR`() {
        // Case A: Direct place ID URL fetches _escaped_fragment_ in 1 request
        val requestedUrlsA = mutableListOf<String>()
        val firmHtml = """
            <html><head>
            <meta property="og:title" content="Xella CZ (Building supplies) • Mapy.com">
            </head><body>
            <p class="coordinates-para">50.0347469N, 15.7709867E</p>
            </body></html>
        """.trimIndent()
        val resolvedDirect = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://mapy.com/en/zakladni?source=firm&id=13322595&x=14&y=50",
            openConnection = { url ->
                requestedUrlsA.add(url)
                FakeHttpURLConnection(url = URL(url), statusCode = 200, locationHeader = null, body = firmHtml)
            }
        )
        assertEquals(
            listOf("https://mapy.com/en/zakladni?source=firm&id=13322595&x=14&y=50&_escaped_fragment_="),
            requestedUrlsA
        )
        assertEquals(
            "https://mapy.com/zakladni?source=coor&id=15.7709867,50.0347469&title=Xella+CZ+%28Building+supplies%29",
            resolvedDirect
        )
        assertEquals(
            ParsedLocation.Coordinates(50.0347469, 15.7709867, label = "Xella CZ (Building supplies)"),
            UniversalMapParser.parse(resolvedDirect!!)
        )

        // Case B: Shortlink -> 301 Place ID -> 200 OK JSON-LD / S&W coordinates in 2 requests
        val requestedUrlsB = mutableListOf<String>()
        val placeTarget = "https://mapy.com/en/zakladni?source=base&id=1702612&x=14&y=50"
        val jsonLdHtml = """
            <html><head>
            <meta property="og:title" content="Southern &amp; Western Spot • Mapy.cz">
            <script type="application/ld+json">{"@type":"Geocoordinates","latitude":-33.8567844,"longitude":-74.0060152}</script>
            </head></html>
        """.trimIndent()
        val resolvedShortPlace = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://mapy.cz/s/poi123",
            openConnection = { url ->
                requestedUrlsB.add(url)
                if (url.contains("/s/poi123")) {
                    FakeHttpURLConnection(url = URL(url), statusCode = 301, locationHeader = placeTarget)
                } else {
                    FakeHttpURLConnection(url = URL(url), statusCode = 200, locationHeader = null, body = jsonLdHtml)
                }
            }
        )
        assertEquals(
            listOf(
                "https://mapy.cz/s/poi123",
                "https://mapy.com/en/zakladni?source=base&id=1702612&x=14&y=50&_escaped_fragment_="
            ),
            requestedUrlsB
        )
        assertEquals(
            "https://mapy.com/zakladni?source=coor&id=-74.0060152,-33.8567844&title=Southern+%26+Western+Spot",
            resolvedShortPlace
        )

        // Case C: Shortlink -> 301 encoded rc route stops immediately at 301 early-exit in 1 request
        val requestedUrlsC = mutableListOf<String>()
        val rcTarget = "https://mapy.com/en/turisticka?planovani-trasy&rc=9mR.HxU17l9mw.Hx8m7L&mrp=%7B%22c%22%3A132%7D"
        val resolvedRcShort = GoogleMapsShortLinkResolver.followRedirects(
            startUrl = "https://mapy.com/s/mukekodezu",
            openConnection = { url ->
                requestedUrlsC.add(url)
                FakeHttpURLConnection(url = URL(url), statusCode = 301, locationHeader = rcTarget)
            }
        )
        assertEquals(listOf("https://mapy.com/s/mukekodezu"), requestedUrlsC)
        assertEquals(rcTarget, resolvedRcShort)
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val statusCode: Int,
        private val locationHeader: String?,
        private val body: String = ""
    ) : HttpURLConnection(url) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = statusCode
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", ignoreCase = true)) locationHeader else null
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
    }
}
