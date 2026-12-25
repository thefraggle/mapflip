package de.goork.mapflip.parser

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Play Store flavor short-link resolver.
 *
 * Google Maps share links (`maps.app.goo.gl/...`, `goo.gl/maps/...`) are opaque: the place
 * coordinates or name only appear after following the HTTP redirect. Navigation apps like
 * Waze cannot resolve them on their own, so this helper follows the redirect chain and
 * returns the final URL for [de.goork.mapflip.parser.UniversalMapParser] to parse.
 *
 * Only HTTPS requests to Google-owned redirect hosts are permitted, and resolution stops
 * immediately as soon as a `Location` header already parses into coordinates, search query,
 * navigation, or directions—avoiding an unnecessary GET on the final Google Maps page.
 */
object GoogleMapsShortLinkResolver {

    const val isSupported: Boolean = true

    private const val MAX_WAIT_MS = 3500L
    private const val CONNECT_TIMEOUT_MS = 2000
    private const val READ_TIMEOUT_MS = 2000
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    fun resolve(url: String): String? {
        if (!GoogleMapsParser.isShortLink(url)) return null
        val startUrl = normalizeShortLinkUrl(url) ?: return null

        val latch = CountDownLatch(1)
        val resolved = AtomicReference<String?>(null)
        Thread({
            try {
                resolved.set(followRedirects(startUrl))
            } finally {
                latch.countDown()
            }
        }, "MapFlipShortLinkResolver").apply {
            isDaemon = true
            start()
        }

        return try {
            if (latch.await(MAX_WAIT_MS, TimeUnit.MILLISECONDS)) resolved.get() else null
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
    }

    internal fun normalizeShortLinkUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val withHttps = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
            else -> "https://$trimmed"
        }
        return withHttps.replace(" ", "%20")
    }

    internal fun isAllowedRedirectHost(host: String?): Boolean {
        val lower = host?.lowercase(Locale.ROOT) ?: return false
        return lower == "goo.gl" ||
            lower.endsWith(".goo.gl") ||
            lower == "google.com" ||
            lower.endsWith(".google.com")
    }

    internal fun followRedirects(
        startUrl: String,
        openConnection: (String) -> HttpURLConnection? = { target ->
            URL(target).openConnection() as? HttpURLConnection
        }
    ): String? {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val currentUri = runCatching { URI(currentUrl) }.getOrNull() ?: return null
            if (currentUri.scheme?.lowercase(Locale.ROOT) != "https") return null
            if (!isAllowedRedirectHost(currentUri.host)) return null

            val connection = try {
                openConnection(currentUrl) ?: return null
            } catch (_: Exception) {
                return null
            }
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "GET"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")

                val responseCode = connection.responseCode
                val location = connection.getHeaderField("Location")
                if (responseCode in 300..399 && !location.isNullOrBlank()) {
                    val nextUrl = URL(URL(currentUrl), location)
                    if (nextUrl.protocol.lowercase(Locale.ROOT) != "https") return null
                    if (!isAllowedRedirectHost(nextUrl.host)) return null
                    val nextUrlString = nextUrl.toString()

                    // Early exit: Location header already contains a parseable map destination,
                    // so we do not need to fetch the heavy Google Maps HTML page.
                    val reparsed = UniversalMapParser.resolve(nextUrlString)
                    if (reparsed.isSupported && reparsed.location !is ParsedLocation.WebFallback) {
                        return nextUrlString
                    }

                    currentUrl = nextUrlString
                    return@repeat
                }
                val finalUrl = connection.url.toString()
                return if (responseCode in 200..299 && finalUrl != startUrl) finalUrl else null
            } catch (_: Exception) {
                return null
            } finally {
                connection.disconnect()
            }
        }
        return null
    }
}
