package de.goork.mapflip.parser

import java.net.HttpURLConnection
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
 * The blocking network request runs on a short-lived daemon worker thread; callers wait at
 * most [MAX_WAIT_MS] before falling back to the previous behavior. Only Google Maps short
 * link hosts are accepted.
 */
object GoogleMapsShortLinkResolver {

    private const val MAX_WAIT_MS = 4000L
    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 2500
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    fun resolve(url: String): String? {
        if (!GoogleMapsParser.isShortLink(url)) return null

        val latch = CountDownLatch(1)
        val resolved = AtomicReference<String?>(null)
        Thread({
            try {
                resolved.set(followRedirects(url.trim()))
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

    private fun followRedirects(startUrl: String): String? {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val connection = try {
                URL(currentUrl).openConnection() as? HttpURLConnection ?: return null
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
                    val scheme = nextUrl.protocol.lowercase(Locale.ROOT)
                    if (scheme != "http" && scheme != "https") return null
                    currentUrl = nextUrl.toString()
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
