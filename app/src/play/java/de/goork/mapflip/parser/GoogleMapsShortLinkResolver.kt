package de.goork.mapflip.parser

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.regex.Pattern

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

    private const val MAX_WAIT_MS = 4000L
    private const val CONNECT_TIMEOUT_MS = 2000
    private const val READ_TIMEOUT_MS = 2500
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    private const val MAX_HTML_BYTES = 32 * 1024
    private const val MAX_MAPY_HTML_BYTES = 384 * 1024
    private val META_LAT_PATTERN = Pattern.compile(
        """<meta[^>]+(?:property|name)=["']place:location:latitude["'][^>]+content=["']([^"']+)["']""",
        Pattern.CASE_INSENSITIVE
    )
    private val META_LON_PATTERN = Pattern.compile(
        """<meta[^>]+(?:property|name)=["']place:location:longitude["'][^>]+content=["']([^"']+)["']""",
        Pattern.CASE_INSENSITIVE
    )
    private val META_OG_TITLE_PATTERN = Pattern.compile(
        """<meta[^>]+(?:property|name)=["']og:title["'][^>]+content=["']([^"']+)["']""",
        Pattern.CASE_INSENSITIVE
    )
    private val META_OG_TITLE_REVERSED_PATTERN = Pattern.compile(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']og:title["']""",
        Pattern.CASE_INSENSITIVE
    )
    private val MAPY_COORDS_PARA_PATTERN = Pattern.compile(
        """class=["']coordinates-para["']>\s*([0-9]{1,2}(?:\.[0-9]+)?)\s*([NS])\s*,\s*([0-9]{1,3}(?:\.[0-9]+)?)\s*([EW])\s*<""",
        Pattern.CASE_INSENSITIVE
    )
    private val MAPY_SCHEMA_GEO_PATTERN = Pattern.compile(
        """"@type"\s*:\s*"Geo[Cc]oordinates"\s*,\s*"latitude"\s*:\s*(-?[0-9]+(?:\.[0-9]+)?)\s*,\s*"longitude"\s*:\s*(-?[0-9]+(?:\.[0-9]+)?)"""
    )
    private val MAPY_TITLE_SUFFIX_REGEX = Regex("""\s*[•\-–|]\s*Mapy\.(?:com|cz)\s*$""", RegexOption.IGNORE_CASE)
    private val MAPY_NON_PLACE_PARAMS = setOf("rc", "dim", "vlastni-body", "pano", "pid", "gallery")

    private enum class Ecosystem { GOOGLE, APPLE, MAPY }

    fun isResolvableShortLink(url: String): Boolean {
        return GoogleMapsParser.isShortLink(url) ||
            AppleMapsParser.isShortLink(url) ||
            MapyMapsParser.isShortLink(url)
    }

    fun resolve(url: String): String? {
        if (!isResolvableShortLink(url)) return null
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

    private fun detectEcosystem(host: String?): Ecosystem? {
        val lower = host?.lowercase(Locale.ROOT) ?: return null
        return when {
            isAllowedRedirectHost(lower) -> Ecosystem.GOOGLE
            isAllowedAppleHost(lower) -> Ecosystem.APPLE
            isAllowedMapyHost(lower) -> Ecosystem.MAPY
            else -> null
        }
    }

    internal fun isAllowedRedirectHost(host: String?): Boolean {
        val lower = host?.lowercase(Locale.ROOT) ?: return false
        return lower == "goo.gl" ||
            lower.endsWith(".goo.gl") ||
            lower == "google.com" ||
            lower.endsWith(".google.com")
    }

    private fun isAllowedAppleHost(host: String): Boolean {
        return host == "maps.apple" ||
            host == "maps.apple.com" ||
            host == "www.maps.apple.com" ||
            host == "beta.maps.apple.com"
    }

    private fun isAllowedMapyHost(host: String): Boolean {
        return host == "mapy.cz" ||
            host.endsWith(".mapy.cz") ||
            host == "mapy.com" ||
            host.endsWith(".mapy.com")
    }

    private fun isHostAllowedForEcosystem(host: String?, ecosystem: Ecosystem): Boolean {
        val lower = host?.lowercase(Locale.ROOT) ?: return false
        return when (ecosystem) {
            Ecosystem.GOOGLE -> isAllowedRedirectHost(lower)
            Ecosystem.APPLE -> isAllowedAppleHost(lower)
            Ecosystem.MAPY -> isAllowedMapyHost(lower)
        }
    }

    internal fun followRedirects(
        startUrl: String,
        openConnection: (String) -> HttpURLConnection? = { target ->
            URL(target).openConnection() as? HttpURLConnection
        }
    ): String? {
        val startUri = runCatching { URI(startUrl) }.getOrNull() ?: return null
        val ecosystem = detectEcosystem(startUri.host) ?: return null
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (ecosystem == Ecosystem.MAPY) {
                currentUrl = rewriteMapyPlaceSsrUrl(currentUrl)
            }
            val currentUri = runCatching { URI(currentUrl) }.getOrNull() ?: return null
            if (currentUri.scheme?.lowercase(Locale.ROOT) != "https") return null
            if (!isHostAllowedForEcosystem(currentUri.host, ecosystem)) return null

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
                    if (!isHostAllowedForEcosystem(nextUrl.host, ecosystem)) return null
                    val nextUrlString = nextUrl.toString()

                    // Early exit: Location header already contains a parseable map destination,
                    // so we do not need to fetch the heavy Maps HTML page.
                    val reparsed = UniversalMapParser.resolve(nextUrlString)
                    if (reparsed.isSupported && reparsed.location !is ParsedLocation.WebFallback) {
                        return nextUrlString
                    }

                    currentUrl = nextUrlString
                    return@repeat
                }
                val finalUrl = connection.url.toString()
                if (responseCode in 200..299) {
                    if (ecosystem == Ecosystem.APPLE) {
                        val reparsedFinal = UniversalMapParser.resolve(finalUrl)
                        if (reparsedFinal.isSupported && reparsedFinal.location !is ParsedLocation.WebFallback) {
                            return finalUrl
                        }
                        val extractedAppleUrl = extractAppleMetaUrl(connection)
                        if (extractedAppleUrl != null) return extractedAppleUrl
                    }
                    if (ecosystem == Ecosystem.MAPY) {
                        val reparsedFinal = UniversalMapParser.resolve(finalUrl)
                        if (reparsedFinal.isSupported && reparsedFinal.location !is ParsedLocation.WebFallback) {
                            return finalUrl
                        }
                        return extractMapyPlaceUrl(connection)
                    }
                    return if (finalUrl != startUrl) finalUrl else null
                }
                return null
            } catch (_: Exception) {
                return null
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun extractAppleMetaUrl(connection: HttpURLConnection): String? {
        val html = try {
            val buf = ByteArray(MAX_HTML_BYTES)
            val stream = connection.inputStream
            var total = 0
            while (total < MAX_HTML_BYTES) {
                val n = stream.read(buf, total, MAX_HTML_BYTES - total)
                if (n <= 0) break
                total += n
            }
            String(buf, 0, total, Charsets.UTF_8)
        } catch (_: Exception) {
            return null
        }
        if (html.isBlank()) return null

        val latMatch = META_LAT_PATTERN.matcher(html)
        val lonMatch = META_LON_PATTERN.matcher(html)
        if (!latMatch.find() || !lonMatch.find()) return null

        val latStr = latMatch.group(1)?.trim() ?: return null
        val lonStr = lonMatch.group(1)?.trim() ?: return null
        val lat = latStr.toDoubleOrNull() ?: return null
        val lon = lonStr.toDoubleOrNull() ?: return null
        if (!isValidLatLon(lat, lon)) return null

        val rawTitle = META_OG_TITLE_PATTERN.matcher(html).let {
            if (it.find()) it.group(1)?.trim() else null
        }?.takeIf { it.isNotEmpty() && !it.equals("Apple Maps", ignoreCase = true) }

        return if (rawTitle != null) {
            "https://maps.apple.com/?ll=$latStr,$lonStr&q=${URLEncoder.encode(rawTitle, "UTF-8")}"
        } else {
            "https://maps.apple.com/?ll=$latStr,$lonStr"
        }
    }

    internal fun rewriteMapyPlaceSsrUrl(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase(Locale.ROOT) ?: return url
        if (!isAllowedMapyHost(host)) return url
        val path = uri.path ?: ""
        if (path.startsWith("/s/")) return url
        val params = parseQueryParams(uri.rawQuery ?: "")
        if (params.containsKey("_escaped_fragment_")) return url
        val source = params["source"]
        if (source.isNullOrBlank() || source.equals("coor", ignoreCase = true)) return url
        if (params["id"].isNullOrBlank()) return url
        if (params.keys.any { it in MAPY_NON_PLACE_PARAMS }) return url

        val fragmentIndex = url.indexOf('#')
        val base = if (fragmentIndex >= 0) url.substring(0, fragmentIndex) else url
        val fragment = if (fragmentIndex >= 0) url.substring(fragmentIndex) else ""
        val separator = if (base.contains('?')) '&' else '?'
        return "${base}${separator}_escaped_fragment_=$fragment"
    }

    private fun extractMapyPlaceUrl(connection: HttpURLConnection): String? {
        val html = try {
            val stream = connection.inputStream
            val buffer = ByteArray(8 * 1024)
            val collected = java.io.ByteArrayOutputStream()
            var total = 0
            while (total < MAX_MAPY_HTML_BYTES) {
                val maxRead = minOf(buffer.size, MAX_MAPY_HTML_BYTES - total)
                val n = stream.read(buffer, 0, maxRead)
                if (n <= 0) break
                collected.write(buffer, 0, n)
                total += n
                val currentText = collected.toString(Charsets.UTF_8.name())
                if (currentText.contains("og:title") &&
                    (currentText.contains("coordinates-para") ||
                        currentText.contains("Geocoordinates", ignoreCase = true))
                ) {
                    break
                }
            }
            collected.toString(Charsets.UTF_8.name())
        } catch (_: Exception) {
            return null
        }
        if (html.isBlank()) return null

        val coords = extractMapyCoords(html) ?: return null
        val (lat, lon) = coords
        if (!isValidLatLon(lat, lon)) return null

        val latStr = formatMapyCoord(lat)
        val lonStr = formatMapyCoord(lon)
        val title = extractMapyTitle(html)

        return if (title != null) {
            "https://mapy.com/zakladni?source=coor&id=$lonStr,$latStr&title=${URLEncoder.encode(title, "UTF-8")}"
        } else {
            "https://mapy.com/zakladni?source=coor&id=$lonStr,$latStr"
        }
    }

    private fun extractMapyCoords(html: String): Pair<Double, Double>? {
        val paraMatcher = MAPY_COORDS_PARA_PATTERN.matcher(html)
        if (paraMatcher.find()) {
            val latVal = paraMatcher.group(1)?.toDoubleOrNull()
            val latDir = paraMatcher.group(2)?.uppercase(Locale.ROOT)
            val lonVal = paraMatcher.group(3)?.toDoubleOrNull()
            val lonDir = paraMatcher.group(4)?.uppercase(Locale.ROOT)
            if (latVal != null && lonVal != null) {
                val lat = if (latDir == "S") -latVal else latVal
                val lon = if (lonDir == "W") -lonVal else lonVal
                return lat to lon
            }
        }
        val schemaMatcher = MAPY_SCHEMA_GEO_PATTERN.matcher(html)
        if (schemaMatcher.find()) {
            val lat = schemaMatcher.group(1)?.toDoubleOrNull()
            val lon = schemaMatcher.group(2)?.toDoubleOrNull()
            if (lat != null && lon != null) return lat to lon
        }
        return null
    }

    private fun extractMapyTitle(html: String): String? {
        val raw = META_OG_TITLE_PATTERN.matcher(html).let { if (it.find()) it.group(1) else null }
            ?: META_OG_TITLE_REVERSED_PATTERN.matcher(html).let { if (it.find()) it.group(1) else null }
            ?: return null
        val decoded = raw.trim()
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        val cleaned = MAPY_TITLE_SUFFIX_REGEX.replace(decoded, "").trim()
        return cleaned.takeIf {
            it.isNotEmpty() && !it.equals("Mapy.com", ignoreCase = true) && !it.equals("Mapy.cz", ignoreCase = true)
        }
    }

    private fun formatMapyCoord(value: Double): String {
        val normalized = if (value == -0.0 || (value > -1e-9 && value < 1e-9)) 0.0 else value
        return "%.7f".format(Locale.US, normalized).trimEnd('0').trimEnd('.')
    }
}
