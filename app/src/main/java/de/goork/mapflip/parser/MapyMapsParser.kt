package de.goork.mapflip.parser

import java.net.URI
import java.net.URLDecoder
import kotlin.math.round

/**
 * Parser for Mapy.com / Mapy.cz URLs.
 *
 * Important: In Mapy URLs, coordinate pairs use longitude first (x=lon, y=lat or lon,lat).
 * Written by Martin Malec (brozkeff) and integrated into upstream MapFlip.
 */
object MapyMapsParser : MapUrlParser {
    override val serviceName = "Mapy.com"
    override val analyticsId = "mapy"
    override val supportedHosts = listOf("mapy.com", "www.mapy.com", "mapy.cz", "www.mapy.cz", "en.mapy.cz", "de.mapy.cz")
    private val urlPattern = Regex("""https?://(?:(?:www|en|de)\.)?mapy\.(?:com|cz)(?=[/\s?#),.;!\]>]|$)[^\s<>"']*""", RegexOption.IGNORE_CASE)

    override fun canParse(url: String): Boolean = try {
        val uri = URI(url.trim().replace(" ", "%20"))
        uri.scheme?.lowercase() in listOf("http", "https") &&
            uri.host?.lowercase() in supportedHosts && uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == 443 || uri.port == 80)
    } catch (_: Exception) { false }

    override fun extractUrl(text: String?): String? = text?.let {
        urlPattern.find(it)?.value?.let { match -> trimExtractedUrl(match) }
    }

    override fun parse(url: String): ParsedLocation {
        val extracted = extractUrl(url) ?: url.trim()
        val fallback = ParsedLocation.WebFallback(extracted)
        if (!canParse(extracted)) return fallback
        return try {
            val uri = URI(extracted.replace(" ", "%20"))
            val params = parseQueryParams(uri.rawQuery ?: "")
            val path = uri.path ?: ""
            // Short links cannot be resolved offline: preserve the original URL for web fallback.
            if (path.startsWith("/s/")) return fallback
            if (path.endsWith("/route")) {
                val waypointsRaw = params["waypoints"]
                val waypoints = if (!waypointsRaw.isNullOrBlank()) {
                    val segments = waypointsRaw.split(';').map { it.trim() }.filter { it.isNotEmpty() }
                    if (segments.isEmpty()) return fallback
                    segments.map { segment -> (coordinates(segment) ?: return fallback).latLonString }
                } else {
                    emptyList()
                }
                val end = coordinates(params["end"]) ?: return fallback
                val routeType = params["routetype"] ?: params["routeType"]
                val mode = when {
                    routeType?.startsWith("foot_") == true -> TravelMode.WALKING
                    routeType?.startsWith("bike_") == true -> TravelMode.BICYCLING
                    else -> TravelMode.DRIVING
                }
                val start = coordinates(params["start"])
                if (!params["start"].isNullOrBlank() && start == null) return fallback
                return if (start == null) ParsedLocation.Navigation(end.latLonString, mode, waypoints)
                else ParsedLocation.Directions(start.latLonString, end.latLonString, mode, waypoints)
            }
            // Server-stored or media objects cannot be resolved offline without network lookup.
            if (params.keys.any { it in listOf("dim", "vlastni-body", "pano", "pid", "gallery") }) return fallback
            // One-point round trips ("rt") have no separate destination; preserve original link.
            if (!params["rt"].isNullOrBlank()) return fallback
            if (params.containsKey("rc")) {
                val rcValues = extractAllQueryValues(uri.rawQuery, "rc")
                val points = decodeRouteCoordinates(rcValues.joinToString(""))
                if (points == null || points.size < 2) return fallback
                val mode = parsePlannerTravelMode(params["mrp"], params["rp_c"])
                val waypoints = if (points.size > 2) {
                    points.subList(1, points.size - 1).map { it.latLonString }
                } else {
                    emptyList()
                }
                return ParsedLocation.Directions(
                    origin = points.first().latLonString,
                    destination = points.last().latLonString,
                    mode = mode,
                    waypoints = waypoints
                )
            }
            if (params.containsKey("planovani-trasy")) return fallback
            if (params["source"] == "coor") {
                val label = params["title"]?.takeIf { it.isNotBlank() }
                return coordinates(params["id"], label = label) ?: fallback
            }
            if (!params["source"].isNullOrBlank() || !params["id"].isNullOrBlank()) return fallback
            val query = params["query"] ?: params["q"]
            if (!query.isNullOrBlank()) return ParsedLocation.SearchQuery(query)
            if (params.containsKey("center")) return coordinates(params["center"]) ?: fallback
            if (params.containsKey("x") || params.containsKey("y")) {
                return coordinates("${params["x"]},${params["y"]}") ?: fallback
            }
            fallback
        } catch (_: Exception) { fallback }
    }

    fun isShortLink(url: String): Boolean {
        val extracted = extractUrl(url) ?: url.trim()
        if (!canParse(extracted)) return false
        return parse(extracted) is ParsedLocation.WebFallback
    }

    private fun coordinates(value: String?, label: String? = null): ParsedLocation.Coordinates? {
        val parts = value?.split(',') ?: return null
        if (parts.size != 2) return null
        val lon = parts[0].trim().toDoubleOrNull() ?: return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        return if (isValidLatLon(lat, lon)) ParsedLocation.Coordinates(lat, lon, label = label) else null
    }

    private fun extractAllQueryValues(rawQuery: String?, key: String): List<String> {
        if (rawQuery.isNullOrBlank()) return emptyList()
        return rawQuery.split('&').mapNotNull { param ->
            if (param.isBlank()) return@mapNotNull null
            val parts = param.split('=', limit = 2)
            try {
                val decodedKey = URLDecoder.decode(parts[0], "UTF-8").lowercase().trim()
                if (decodedKey != key) return@mapNotNull null
                if (parts.size > 1) URLDecoder.decode(parts[1], "UTF-8").trim() else ""
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Decodes Mapy.com's 6-bit delta-encoded coordinate string (`rc=` parameter).
     * Returns null on malformed input or if a delta appears before an absolute coordinate.
     */
    private fun decodeRouteCoordinates(encoded: String): List<ParsedLocation.Coordinates>? {
        val trimmed = encoded.trim()
        if (trimmed.isEmpty()) return null

        val coords = LongArray(2)
        val hasAbsolute = BooleanArray(2)
        val results = mutableListOf<ParsedLocation.Coordinates>()
        var coordIndex = 0
        var idx = 0
        val length = trimmed.length

        fun parseNumber(count: Int): Long? {
            var res = 0L
            var remaining = count
            while (remaining > 0) {
                if (idx >= length) return null
                val ch = trimmed[idx++]
                if (ch == ' ') continue
                val pos = RC_ALPHABET.indexOf(ch)
                if (pos == -1) return null
                res = (res shl 6) + pos.toLong()
                remaining--
            }
            return res
        }

        while (idx < length) {
            val header = parseNumber(1)?.toInt() ?: return null
            if ((header and RC_FIVE_CHARS) == RC_FIVE_CHARS) {
                val rest = parseNumber(4) ?: return null
                val value = (((header - RC_FIVE_CHARS) and 15).toLong() shl 24) + rest
                coords[coordIndex] = value
                hasAbsolute[coordIndex] = true
            } else if ((header and RC_THREE_CHARS) == RC_THREE_CHARS) {
                if (!hasAbsolute[coordIndex]) return null
                val rest = parseNumber(2) ?: return null
                val delta = (((header and 15).toLong() shl 12) + rest) - (1L shl 15)
                coords[coordIndex] += delta
            } else {
                if (!hasAbsolute[coordIndex]) return null
                val rest = parseNumber(1) ?: return null
                val delta = (((header and 31).toLong() shl 6) + rest) - (1L shl 10)
                coords[coordIndex] += delta
            }

            if (coordIndex == 1) {
                val rawLon = (coords[0].toDouble() * 360.0) / (1L shl 28).toDouble() - 180.0
                val rawLat = (coords[1].toDouble() * 180.0) / (1L shl 28).toDouble() - 90.0
                val lat = normalizeRoundedCoord(rawLat)
                val lon = normalizeRoundedCoord(rawLon)
                if (!isValidLatLon(lat, lon)) return null
                results.add(ParsedLocation.Coordinates(lat, lon))
            }
            coordIndex = (coordIndex + 1) % 2
        }

        return if (coordIndex == 0 && results.isNotEmpty()) results else null
    }

    private fun normalizeRoundedCoord(value: Double): Double {
        val rounded = round(value * 1_000_000.0) / 1_000_000.0
        return if (rounded == -0.0) 0.0 else rounded
    }

    private fun parsePlannerTravelMode(mrp: String?, legacyRpc: String?): TravelMode {
        val criterion = mrp?.let {
            MRP_CRITERION_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
        } ?: legacyRpc?.trim()?.toIntOrNull()

        return when (criterion) {
            131, 132, 21, 22, 32, 31, 41, 43, in 130..149 -> TravelMode.WALKING
            121, 122, 123, 11, 12, 13, 24, in 120..129 -> TravelMode.BICYCLING
            191, in 190..199 -> TravelMode.TRANSIT
            else -> TravelMode.DRIVING
        }
    }

    private const val RC_ALPHABET =
        "0ABCD2EFGH4IJKLMN6OPQRST8UVWXYZ-1abcd3efgh5ijklmn7opqrst9uvwxyz."
    private const val RC_FIVE_CHARS = 48
    private const val RC_THREE_CHARS = 32
    private val MRP_CRITERION_REGEX = Regex(""""c"\s*:\s*(\d+)""")
}
