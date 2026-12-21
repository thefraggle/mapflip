package de.goork.mapflip.parser

object UniversalMapParser {

    private val parsers: List<MapUrlParser> = listOf(
        MapyMapsParser,
        AppleMapsParser,
        BingMapsParser,
        OpenStreetMapParser,
        YandexMapsParser,
        HereMapsParser,
        WazeMapsParser,
        GoogleMapsParser,
        DuckDuckGoParser,
        PlusCodeParser,
        GeoCoordinateParser
    )

    fun canParse(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val extracted = extractMapUrl(url) ?: url
        return parsers.any { it.canParse(extracted) }
    }

    fun extractMapUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        for (parser in parsers) {
            val url = parser.extractUrl(text)
            if (url != null && parser.canParse(url)) return url
        }
        return null
    }

    fun parse(url: String?): ParsedLocation = resolve(url).location

    fun resolve(url: String?): ResolvedMapUrl {
        if (url.isNullOrBlank()) {
            return ResolvedMapUrl(
                extractedUrl = null,
                location = ParsedLocation.Home,
                serviceName = null,
                analyticsId = "unknown",
                isSupported = false
            )
        }
        for (parser in parsers) {
            val extracted = parser.extractUrl(url)
            if (extracted != null && parser.canParse(extracted)) {
                return ResolvedMapUrl(
                    extractedUrl = extracted,
                    location = parser.parse(extracted),
                    serviceName = parser.serviceName,
                    analyticsId = parser.analyticsId,
                    isSupported = true
                )
            }
        }
        val directParser = parsers.firstOrNull { it.canParse(url) }
        if (directParser != null) {
            return ResolvedMapUrl(
                extractedUrl = url,
                location = directParser.parse(url),
                serviceName = directParser.serviceName,
                analyticsId = directParser.analyticsId,
                isSupported = true
            )
        }
        // Fallback default: If valid web URL, return WebFallback; otherwise Home
        val fallbackLocation = try {
            val uri = java.net.URI(url.trim().replace(" ", "%20"))
            if (uri.scheme?.startsWith("http", ignoreCase = true) == true && uri.host != null) {
                ParsedLocation.WebFallback(url)
            } else {
                ParsedLocation.Home
            }
        } catch (_: Exception) {
            ParsedLocation.Home
        }
        return ResolvedMapUrl(
            extractedUrl = null,
            location = fallbackLocation,
            serviceName = null,
            analyticsId = "other",
            isSupported = false
        )
    }

    fun detectParser(url: String?): MapUrlParser? {
        if (url.isNullOrBlank()) return null
        val extracted = extractMapUrl(url) ?: url
        return parsers.firstOrNull { it.canParse(extracted) }
    }

    fun detectSourceService(url: String?): String {
        if (url.isNullOrBlank()) return "unknown"
        return detectParser(url)?.analyticsId ?: "other"
    }
}
