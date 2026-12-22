package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern

object HereMapsParser : MapUrlParser {

    override val serviceName: String = "HERE WeGo"
    override val analyticsId: String = "here"
    override val supportedHosts: List<String> = listOf("wego.here.com", "share.here.com", "maps.here.com", "here.com", "www.here.com")

    private val URL_PATTERN = Pattern.compile(
        """https?://(?:(?:wego|share|maps)\.here\.com(?=[/?#\s),.;!\]>]|$)|(?:www\.)?here\.com/[^\s<>"']+)[^\s<>"']*""",
        Pattern.CASE_INSENSITIVE
    )

    private val SHARE_COORD_PATTERN = Pattern.compile(
        """/(?:l|r|location)/(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""",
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
            when (host) {
                "wego.here.com", "share.here.com", "maps.here.com" -> true
                "here.com", "www.here.com" -> !uri.path.isNullOrEmpty() && uri.path != "/"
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
            val rawPath = uri.rawPath ?: uri.path ?: ""
            val params = parseQueryParams(uri.rawQuery ?: "")

            val queryMode = params["m"]?.lowercase()
            val queryTravelMode = when (queryMode) {
                "walk", "pedestrian" -> TravelMode.WALKING
                "bicycle", "bike" -> TravelMode.BICYCLING
                "publictransport", "public-transport", "transit" -> TravelMode.TRANSIT
                "drive", "car" -> TravelMode.DRIVING
                else -> null
            }

            // 1. Path-based coordinates e.g. /l/52.5200,13.4050,16,Berlin or /r/52.52,13.40
            val pathCoordMatcher = SHARE_COORD_PATTERN.matcher(rawPath)
            if (pathCoordMatcher.find()) {
                val lat = pathCoordMatcher.group(1)?.toDoubleOrNull()
                val lon = pathCoordMatcher.group(2)?.toDoubleOrNull()
                if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                    val label = params["msg"] ?: params["q"]
                    return ParsedLocation.Coordinates(lat, lon, label = label, mode = queryTravelMode)
                }
            }

            // 2. Query/Param map=lat,lon or map=lat,lon,zoom,type
            val mapParam = params["map"]
            if (!mapParam.isNullOrBlank()) {
                val parts = mapParam.split(",")
                if (parts.size >= 2) {
                    val lat = parts[0].toDoubleOrNull()
                    val lon = parts[1].toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        val label = params["msg"] ?: params["q"]
                        return ParsedLocation.Coordinates(lat, lon, label = label, mode = queryTravelMode)
                    }
                }
            }

            // 3. Directions in path e.g. /directions/drive/Origin/Destination or /directions/mix/Origin/Destination
            if (rawPath.contains("/directions/")) {
                val segments = rawPath.split("/").filter { it.isNotBlank() }
                val dirIndex = segments.indexOfFirst { it.equals("directions", ignoreCase = true) }
                if (dirIndex != -1 && segments.size >= dirIndex + 3) {
                    val modePart = segments.getOrNull(dirIndex + 1)?.lowercase()
                    val origin = decodePathSegment(segments[dirIndex + 2])
                    val destination = if (segments.size >= dirIndex + 4) decodePathSegment(segments[dirIndex + 3]) else null
                    val travelMode = when (modePart) {
                        "walk", "pedestrian" -> TravelMode.WALKING
                        "bicycle", "bike" -> TravelMode.BICYCLING
                        "publictransport", "public-transport", "transit" -> TravelMode.TRANSIT
                        "drive", "car" -> TravelMode.DRIVING
                        else -> null
                    }
                    if (destination != null) {
                        return ParsedLocation.Directions(origin = origin, destination = destination, mode = travelMode)
                    } else {
                        return ParsedLocation.Navigation(destination = origin, mode = travelMode)
                    }
                }
            }

            // 4. Search query in path e.g. /search/Berlin
            if (rawPath.contains("/search/")) {
                val queryPart = rawPath.substringAfter("/search/").substringBefore("/")
                if (queryPart.isNotBlank()) {
                    return ParsedLocation.SearchQuery(decodePathSegment(queryPart))
                }
            }

            // 5. Query parameter q
            val query = params["q"] ?: params["search"]
            if (!query.isNullOrBlank()) {
                return ParsedLocation.SearchQuery(query)
            }

            ParsedLocation.WebFallback(normalizedUrl)
        } catch (_: Exception) {
            ParsedLocation.WebFallback(normalizedUrl)
        }
    }

    private fun decodePathSegment(segment: String): String {
        return try {
            URLDecoder.decode(segment, "UTF-8")
        } catch (_: Exception) {
            segment
        }
    }
}
