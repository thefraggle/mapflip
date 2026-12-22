package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern

object BingMapsParser : MapUrlParser {

    override val serviceName: String = "Bing Maps"
    override val analyticsId: String = "bing"
    override val supportedHosts: List<String> = listOf("bing.com", "www.bing.com", "maps.bing.com")

    private val URL_PATTERN = Pattern.compile(
        """https?://(?:maps\.bing\.com|(?:www\.)?bing\.com/maps)[^\s<>"']*""",
        Pattern.CASE_INSENSITIVE
    )

    override fun canParse(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val hasWebScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        if (!hasWebScheme && trimmed.contains(' ')) return false
        val normalized = if (!hasWebScheme) "https://$trimmed" else trimmed
        return try {
            val uri = URI(normalized.substringBefore('?').substringBefore('#').replace(" ", "%20"))
            val host = uri.host?.lowercase() ?: return false
            val path = uri.path ?: ""
            when (host) {
                "maps.bing.com" -> true
                "bing.com", "www.bing.com" -> path == "/maps" || path.startsWith("/maps/")
                else -> false
            }
        } catch (_: Exception) {
            URL_PATTERN.matcher(trimmed).matches()
        }
    }

    override fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val matcher = URL_PATTERN.matcher(text)
        if (matcher.find()) {
            var url = trimExtractedUrl(matcher.group())
            return url
        }
        return null
    }

    override fun parse(url: String): ParsedLocation {
        if (url.isBlank()) return ParsedLocation.Home

        val extracted = extractUrl(url) ?: url
        val normalizedUrl = if (!extracted.startsWith("http://", ignoreCase = true) && !extracted.startsWith("https://", ignoreCase = true)) {
            "https://$extracted"
        } else extracted

        return try {
            val uri = URI(normalizedUrl.replace(" ", "%20"))
            val params = parseQueryParams(uri.rawQuery ?: "")

            val modeParam = params["mode"]?.lowercase()
            val travelMode = when (modeParam) {
                "w", "walking" -> TravelMode.WALKING
                "t", "transit" -> TravelMode.TRANSIT
                "d", "driving" -> TravelMode.DRIVING
                else -> null
            }

            // 1. Directions (rtp=pos.lat_lon~pos.lat_lon or rtp=adr.A~adr.B)
            val rtp = params["rtp"]
            if (!rtp.isNullOrBlank()) {
                val legs = rtp.split("~").filter { it.isNotBlank() }
                if (legs.size >= 2) {
                    val origin = cleanRtpPoint(legs.first())
                    val destination = cleanRtpPoint(legs.last())
                    return ParsedLocation.Directions(origin = origin, destination = destination, mode = travelMode)
                }
            }

            // 2. Center point coordinates (cp=lat~lon or cp=lat_lon)
            val cp = params["cp"]
            if (!cp.isNullOrBlank()) {
                val coords = cp.replace("~", ",").replace("_", ",").replace(" ", "")
                val parts = coords.split(",")
                if (parts.size == 2) {
                    val lat = parts[0].toDoubleOrNull()
                    val lon = parts[1].toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        val searchQuery = params["q"] ?: params["where1"]
                        return ParsedLocation.Coordinates(lat, lon, label = searchQuery, mode = travelMode)
                    }
                }
            }

            // 3. Search query / where1
            val query = params["q"] ?: params["where1"] ?: params["q1"]
            if (!query.isNullOrBlank()) {
                return ParsedLocation.SearchQuery(query)
            }

            ParsedLocation.WebFallback(normalizedUrl)
        } catch (_: Exception) {
            ParsedLocation.WebFallback(normalizedUrl)
        }
    }

    private fun cleanRtpPoint(point: String): String {
        var clean = point
        if (clean.startsWith("pos.", ignoreCase = true) || clean.startsWith("adr.", ignoreCase = true)) {
            clean = clean.substring(4)
        }
        return clean.replace("_", ", ")
    }
}
