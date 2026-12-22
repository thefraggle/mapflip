package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern

object DuckDuckGoParser : MapUrlParser {

    override val serviceName: String = "DuckDuckGo Maps"
    override val analyticsId: String = "duckduckgo"
    override val supportedHosts: List<String> = listOf("duckduckgo.com", "www.duckduckgo.com")

    private val URL_PATTERN = Pattern.compile(
        """https?://(?:www\.)?duckduckgo\.com[^\s<>"']*""",
        Pattern.CASE_INSENSITIVE
    )

    private val COORD_PATTERN = Pattern.compile(
        """^([+-]?\d+(?:\.\d+)?)[,\s]+([+-]?\d+(?:\.\d+)?)$"""
    )

    override fun canParse(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val hasWebScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        if (!hasWebScheme && trimmed.contains(' ')) return false
        val normalized = if (!hasWebScheme) "https://$trimmed" else trimmed
        val isDdgHost = try {
            val host = URI(normalized.substringBefore('?').substringBefore('#').replace(" ", "%20")).host?.lowercase()
            host in supportedHosts
        } catch (_: Exception) {
            false
        }
        if (!isDdgHost) return false

        // Only intercept when it's explicitly a maps, places or directions query
        val lower = trimmed.lowercase()
        return lower.contains("iaxm=maps") ||
            lower.contains("ia=maps") ||
            lower.contains("iaxm=places") ||
            lower.contains("ia=places") ||
            lower.contains("iaxm=directions") ||
            lower.contains("ia=directions")
    }

    override fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val matcher = URL_PATTERN.matcher(text)
        while (matcher.find()) {
            var candidate = trimExtractedUrl(matcher.group())
            if (canParse(candidate)) {
                return candidate
            }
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

            val query = params["q"]
            val isDirections = params["iaxm"]?.equals("directions", ignoreCase = true) == true ||
                params["ia"]?.equals("directions", ignoreCase = true) == true

            val transportParam = params["transport"]?.lowercase()
            val travelMode = when (transportParam) {
                "walk", "walking", "foot" -> TravelMode.WALKING
                "bike", "bicycle", "cycling" -> TravelMode.BICYCLING
                "transit", "bus", "train" -> TravelMode.TRANSIT
                "drive", "car", "driving" -> TravelMode.DRIVING
                else -> null
            }

            if (!query.isNullOrBlank()) {
                val coordMatcher = COORD_PATTERN.matcher(query.trim())
                if (coordMatcher.matches()) {
                    val lat = coordMatcher.group(1)?.toDoubleOrNull()
                    val lon = coordMatcher.group(2)?.toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        return ParsedLocation.Coordinates(latitude = lat, longitude = lon, mode = travelMode)
                    }
                }

                return if (isDirections) {
                    ParsedLocation.Navigation(destination = query, mode = travelMode)
                } else {
                    ParsedLocation.SearchQuery(query = query)
                }
            }

            ParsedLocation.Home
        } catch (_: Exception) {
            ParsedLocation.WebFallback(normalizedUrl)
        }
    }
}
