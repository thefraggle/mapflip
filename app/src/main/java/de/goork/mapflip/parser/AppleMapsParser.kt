package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern

object AppleMapsParser : MapUrlParser {

    override val serviceName: String = "Apple Maps"
    override val analyticsId: String = "apple"
    override val supportedHosts: List<String> = listOf("maps.apple.com", "beta.maps.apple.com", "maps.apple")

    private val ALLOWED_HOSTS = setOf("maps.apple.com", "www.maps.apple.com", "beta.maps.apple.com", "maps.apple")

    private val URL_PATTERN = Pattern.compile(
        """(?:https?://(?:(?:www|beta)\.)?maps\.apple(?:\.com)?(?=[/?#\s),.;!\]>]|$)|applemaps://|(?:(?:www|beta)\.)?maps\.apple\.com(?=[/?#\s),.;!\]>]|$)|maps\.apple/)[^\s<>"']*""",
        Pattern.CASE_INSENSITIVE
    )

    override fun canParse(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.startsWith("applemaps://", ignoreCase = true)) return true
        val hasWebScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        if (!hasWebScheme && trimmed.contains(' ')) return false
        return try {
            val normalized = normalizeUrl(trimmed).substringBefore('?').substringBefore('#')
            val uri = URI(normalized)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            (scheme == "http" || scheme == "https") && host in ALLOWED_HOSTS
        } catch (_: Exception) {
            URL_PATTERN.matcher(trimmed).matches()
        }
    }

    override fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val matcher = URL_PATTERN.matcher(text)
        if (matcher.find()) {
            var url = matcher.group()
            url = trimExtractedUrl(url)
            if (canParse(url)) {
                return url
            }
        }
        return null
    }

    override fun parse(url: String): ParsedLocation {
        if (url.isBlank()) return ParsedLocation.Home

        val extracted = extractUrl(url) ?: url
        val normalizedUrl = normalizeUrl(extracted)
        if (!canParse(extracted) && !canParse(normalizedUrl)) return ParsedLocation.Home

        return try {
            val uri = URI(normalizedUrl)
            val params = parseQueryParams(uri.rawQuery ?: "")

            val saddr = params["saddr"]
            val daddr = params["daddr"]
            val dirflg = params["dirflg"]?.lowercase()

            val travelMode = when (dirflg) {
                "w" -> TravelMode.WALKING
                "r" -> TravelMode.TRANSIT
                "b" -> TravelMode.BICYCLING
                "d" -> TravelMode.DRIVING
                else -> null
            }

            // 1. Directions with both origin and destination
            if (!saddr.isNullOrBlank() && !daddr.isNullOrBlank()) {
                return ParsedLocation.Directions(origin = saddr, destination = daddr, mode = travelMode)
            }

            // 2. Navigation to destination only
            if (!daddr.isNullOrBlank()) {
                return ParsedLocation.Navigation(destination = daddr, mode = travelMode)
            }

            // 3. Start address only
            if (!saddr.isNullOrBlank()) {
                return ParsedLocation.SearchQuery(saddr)
            }

            // 4. Coordinates (ll, pt, coordinate, center, sll)
            val rawCoords = params["ll"] ?: params["pt"] ?: params["coordinate"] ?: params["center"] ?: params["sll"]
            val coords = rawCoords?.replace(" ", "")
            if (!coords.isNullOrBlank()) {
                val parts = coords.split(",")
                if (parts.size == 2) {
                    val lat = parts[0].toDoubleOrNull()
                    val lon = parts[1].toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        val searchQuery = params["q"] ?: params["address"] ?: params["near"] ?: params["name"]
                        return ParsedLocation.Coordinates(lat, lon, label = searchQuery, mode = travelMode)
                    }
                }
            }

            // 5. Search, address, near, place name, auid
            val searchQuery = params["q"] ?: params["address"] ?: params["near"] ?: params["name"] ?: params["auid"]
            if (!searchQuery.isNullOrBlank()) {
                return ParsedLocation.SearchQuery(searchQuery)
            }

            // 6. Short links, Place paths, Guides, or any non-root path
            val path = uri.path ?: ""
            if (path.isNotBlank() && path != "/") {
                return ParsedLocation.WebFallback(normalizedUrl)
            }

            // 7. Fallback: raw query
            if (!uri.rawQuery.isNullOrBlank()) {
                ParsedLocation.WebFallback(normalizedUrl)
            } else {
                ParsedLocation.Home
            }
        } catch (_: Exception) {
            ParsedLocation.WebFallback(normalizedUrl)
        }
    }

    fun isShortLink(url: String): Boolean {
        val extracted = extractUrl(url) ?: url.trim()
        if (!canParse(extracted)) return false
        return parse(extracted) is ParsedLocation.WebFallback
    }

    private fun normalizeUrl(url: String): String {
        var trimmed = url.trim()
        if (trimmed.startsWith("applemaps://", ignoreCase = true)) {
            val rest = trimmed.substring("applemaps://".length)
            trimmed = if (rest.isEmpty() || rest.startsWith("/") || rest.startsWith("?")) {
                "https://maps.apple.com/" + rest.trimStart('/')
            } else {
                "https://$rest"
            }
        }
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed = "https://$trimmed"
        }
        return trimmed.replace(" ", "%20")
    }
}
