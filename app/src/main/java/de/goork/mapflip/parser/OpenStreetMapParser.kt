package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import java.util.regex.Pattern

object OpenStreetMapParser : MapUrlParser {

    override val serviceName: String = "OpenStreetMap"
    override val analyticsId: String = "osm"
    override val supportedHosts: List<String> = listOf("openstreetmap.org", "www.openstreetmap.org", "osm.org")

    private val URL_PATTERN = Pattern.compile(
        """https?://(?:www\.)?(?:openstreetmap\.org|osm\.org)[^\s<>"']*""",
        Pattern.CASE_INSENSITIVE
    )

    override fun canParse(url: String): Boolean {
        val lower = url.lowercase().trim()
        val normalized = if (!lower.startsWith("http://") && !lower.startsWith("https://")) "https://$lower" else lower
        return try {
            val host = URI(normalized).host?.lowercase() ?: ""
            host == "openstreetmap.org" || host == "www.openstreetmap.org" || host == "osm.org" || host == "www.osm.org"
        } catch (_: Exception) {
            URL_PATTERN.matcher(url).find()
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

            // 0. Directions (route=lat1,lon1;lat2,lon2)
            val route = params["route"]
            val engine = params["engine"]?.lowercase() ?: ""
            val travelMode = when {
                engine.contains("foot") || engine.contains("walk") -> TravelMode.WALKING
                engine.contains("bike") || engine.contains("bicycle") -> TravelMode.BICYCLING
                engine.contains("car") || engine.contains("driving") -> TravelMode.DRIVING
                else -> null
            }
            if (!route.isNullOrBlank()) {
                val legs = route.split(";")
                if (legs.size >= 2) {
                    val origin = legs.first().trim()
                    val destination = legs.last().trim()
                    if (origin.isEmpty() && destination.isNotEmpty()) {
                        return ParsedLocation.Navigation(destination = destination, mode = travelMode)
                    } else if (origin.isNotEmpty() && destination.isNotEmpty()) {
                        return ParsedLocation.Directions(origin = origin, destination = destination, mode = travelMode)
                    }
                }
            }

            // 1. Direct Marker coordinates (mlat=lat&mlon=lon, lat=lat&lon=lon, or marker=lat,lon)
            val mlat = (params["mlat"] ?: params["lat"])?.toDoubleOrNull()
            val mlon = (params["mlon"] ?: params["lon"])?.toDoubleOrNull()
            if (mlat != null && mlon != null && isValidLatLon(mlat, mlon)) {
                val query = params["query"]
                return ParsedLocation.Coordinates(mlat, mlon, label = query)
            }

            val marker = params["marker"]
            if (!marker.isNullOrBlank()) {
                val markerParts = marker.split(",")
                if (markerParts.size == 2) {
                    val lat = markerParts[0].trim().toDoubleOrNull()
                    val lon = markerParts[1].trim().toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        return ParsedLocation.Coordinates(lat, lon, label = params["query"])
                    }
                }
            }

            // 2. Query parameter
            val query = params["query"] ?: params["q"]
            if (!query.isNullOrBlank()) {
                return ParsedLocation.SearchQuery(query)
            }

            // 3. Map fragment or parameter: #map=zoom/lat/lon&layers=N or #layers=C&map=zoom/lat/lon
            val rawFragment = uri.rawFragment ?: ""
            val fragmentParams = parseQueryParams(rawFragment)
            val mapStr = fragmentParams["map"]
                ?: if (rawFragment.startsWith("map=", ignoreCase = true)) rawFragment.substring(4).substringBefore("&")
                else params["map"]?.substringBefore("&")
            if (!mapStr.isNullOrBlank()) {
                val parts = mapStr.split("/")
                if (parts.size >= 3) {
                    val lat = parts[1].toDoubleOrNull()
                    val lon = parts[2].substringBefore("&").toDoubleOrNull()
                    if (lat != null && lon != null && isValidLatLon(lat, lon)) {
                        return ParsedLocation.Coordinates(lat, lon, label = null)
                    }
                }
            }

            // 4. Shortlinks: osm.org/go/<shortCode>
            val path = uri.path ?: ""
            if (path.startsWith("/go/")) {
                val shortCode = path.removePrefix("/go/").trimEnd('/')
                val coords = decodeShortCode(shortCode)
                if (coords != null && isValidLatLon(coords.first, coords.second)) {
                    return ParsedLocation.Coordinates(coords.first, coords.second, label = query)
                }
            }

            ParsedLocation.WebFallback(normalizedUrl)
        } catch (_: Exception) {
            ParsedLocation.WebFallback(normalizedUrl)
        }
    }

    private const val SHORTLINK_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_~"

    /**
     * Decodes an OpenStreetMap shortlink code (osm.org/go/<code>) offline via bit-interleaving.
     */
    private fun decodeShortCode(code: String): Pair<Double, Double>? {
        val clean = code.trimEnd('-')
        if (clean.isEmpty()) return null

        var minLat = -90.0
        var maxLat = 90.0
        var minLon = -180.0
        var maxLon = 180.0
        var isLonBit = true

        for (rawChar in clean) {
            val ch = if (rawChar == '@') '~' else rawChar
            val digit = SHORTLINK_ALPHABET.indexOf(ch)
            if (digit < 0) return null

            for (bitPos in 5 downTo 0) {
                val bit = (digit shr bitPos) and 1
                if (isLonBit) {
                    val mid = (minLon + maxLon) / 2.0
                    if (bit == 1) minLon = mid else maxLon = mid
                } else {
                    val mid = (minLat + maxLat) / 2.0
                    if (bit == 1) minLat = mid else maxLat = mid
                }
                isLonBit = !isLonBit
            }
        }

        val lat = (minLat + maxLat) / 2.0
        val lon = (minLon + maxLon) / 2.0
        return Pair(lat, lon)
    }
}
