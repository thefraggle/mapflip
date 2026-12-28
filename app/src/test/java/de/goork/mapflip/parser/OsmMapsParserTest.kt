package de.goork.mapflip.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OsmMapsParserTest {

    @Test
    fun `canParse detects openstreetmap and osm dot org`() {
        assertTrue(OpenStreetMapParser.canParse("https://www.openstreetmap.org/?mlat=52.5&mlon=13.4"))
        assertTrue(OpenStreetMapParser.canParse("https://osm.org/#map=16/48.8584/2.2945"))
        assertTrue(OpenStreetMapParser.canParse("http://openstreetmap.org/search?query=Berlin"))
        assertFalse(OpenStreetMapParser.canParse("https://google.com/maps"))
        assertFalse(OpenStreetMapParser.canParse("https://osm.com"))
        assertFalse(OpenStreetMapParser.canParse("https://microcosm.org/foo"))
        assertFalse(OpenStreetMapParser.canParse("https://cosm.org/bar"))
    }

    @Test
    fun `extractUrl extracts osm links from text`() {
        val text = "Map link: https://www.openstreetmap.org/#map=16/48.8584/2.2945!"
        assertEquals("https://www.openstreetmap.org/#map=16/48.8584/2.2945", OpenStreetMapParser.extractUrl(text))
    }

    @Test
    fun `parse converts marker coordinates with mlat and mlon`() {
        val parsed = OpenStreetMapParser.parse("https://www.openstreetmap.org/?mlat=52.5200&mlon=13.4050")
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.5200, coords.latitude, 0.0001)
        assertEquals(13.4050, coords.longitude, 0.0001)
    }

    @Test
    fun `parse converts map hash fragment`() {
        val parsed = OpenStreetMapParser.parse("https://www.openstreetmap.org/#map=16/48.8584/2.2945")
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(48.8584, coords.latitude, 0.0001)
        assertEquals(2.2945, coords.longitude, 0.0001)
    }

    @Test
    fun `parse converts map query parameter`() {
        val parsed = OpenStreetMapParser.parse("https://www.openstreetmap.org/?map=14/53.5511/9.9937")
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(53.5511, coords.latitude, 0.0001)
        assertEquals(9.9937, coords.longitude, 0.0001)
    }

    @Test
    fun `parse converts route with engines`() {
        val foot = OpenStreetMapParser.parse("https://www.openstreetmap.org/directions?engine=fossgis_osrm_foot&route=52.52,13.40;52.51,13.41")
        assertEquals(ParsedLocation.Directions(origin = "52.52,13.40", destination = "52.51,13.41", mode = TravelMode.WALKING), foot)

        val bike = OpenStreetMapParser.parse("https://www.openstreetmap.org/directions?engine=graphhopper_bicycle&route=52.52,13.40;52.51,13.41")
        assertEquals(ParsedLocation.Directions(origin = "52.52,13.40", destination = "52.51,13.41", mode = TravelMode.BICYCLING), bike)

        val car = OpenStreetMapParser.parse("https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=52.52,13.40;52.51,13.41")
        assertEquals(ParsedLocation.Directions(origin = "52.52,13.40", destination = "52.51,13.41", mode = TravelMode.DRIVING), car)

        val emptyOrigin = OpenStreetMapParser.parse("https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=;52.51,13.41")
        assertEquals(ParsedLocation.Navigation("52.51,13.41", mode = TravelMode.DRIVING), emptyOrigin)
    }

    @Test
    fun `parse converts query parameter`() {
        val parsedQuery = OpenStreetMapParser.parse("https://www.openstreetmap.org/search?query=K%C3%B6lner+Dom")
        assertEquals(ParsedLocation.SearchQuery("Kölner Dom"), parsedQuery)

        val parsedQ = OpenStreetMapParser.parse("https://www.openstreetmap.org/?q=Hamburg+Rathaus")
        assertEquals(ParsedLocation.SearchQuery("Hamburg Rathaus"), parsedQ)
    }

    @Test
    fun `parse handles unicode and cyrillic`() {
        val parsedCyrillic = OpenStreetMapParser.parse("https://www.openstreetmap.org/search?query=%D0%9C%D0%BE%D1%81%D0%BA%D0%B2%D0%B0")
        assertEquals(ParsedLocation.SearchQuery("Москва"), parsedCyrillic)

        val parsedArabic = OpenStreetMapParser.parse("https://www.openstreetmap.org/search?query=%D8%A7%D9%84%D9%82%D8%A7%D9%87%D8%B1%D8%A9")
        assertEquals(ParsedLocation.SearchQuery("القاهرة"), parsedArabic)
    }

    @Test
    fun `parse handles null island 0,0`() {
        val parsed = OpenStreetMapParser.parse("https://www.openstreetmap.org/?mlat=0.0&mlon=0.0")
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(0.0, coords.latitude, 0.00001)
        assertEquals(0.0, coords.longitude, 0.00001)
    }

    @Test
    fun `parse rejects out-of-bounds coordinates`() {
        val outOfBoundsLat = OpenStreetMapParser.parse("https://www.openstreetmap.org/?mlat=95.0&mlon=13.4")
        assertTrue(outOfBoundsLat is ParsedLocation.WebFallback)

        val outOfBoundsLon = OpenStreetMapParser.parse("https://www.openstreetmap.org/?mlat=52.5&mlon=190.0")
        assertTrue(outOfBoundsLon is ParsedLocation.WebFallback)

        val hashOutOfBounds = OpenStreetMapParser.parse("https://www.openstreetmap.org/#map=16/95.0/13.4")
        assertTrue(hashOutOfBounds is ParsedLocation.WebFallback)
    }

    @Test
    fun `parse handles malformed URLs safely`() {
        assertEquals(ParsedLocation.Home, OpenStreetMapParser.parse(""))
        assertEquals(ParsedLocation.Home, OpenStreetMapParser.parse("  "))

        val malformed = OpenStreetMapParser.parse("https://www.openstreetmap.org/?query=%2")
        assertTrue(malformed is ParsedLocation.WebFallback)

        val incomplete = OpenStreetMapParser.parse("https://www.openstreetmap.org/")
        assertTrue(incomplete is ParsedLocation.WebFallback)
    }

    @Test
    fun `parse decodes osm org go shortlinks offline`() {
        // osm.org/go/0MbFgXWs encodes Berlin (~52.52, 13.405)
        val parsed = OpenStreetMapParser.parse("https://osm.org/go/0MbFgXWs")
        assertTrue("Expected Coordinates for osm.org/go shortlink, got $parsed", parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.52, coords.latitude, 0.001)
        assertEquals(13.405, coords.longitude, 0.001)
    }

    @Test
    fun `parse converts map fragment with layers suffix or leading layers param`() {
        val trailingLayers = OpenStreetMapParser.parse("https://www.openstreetmap.org/#map=17/52.51627/13.37770&layers=N")
        assertTrue(trailingLayers is ParsedLocation.Coordinates)
        val c1 = trailingLayers as ParsedLocation.Coordinates
        assertEquals(52.51627, c1.latitude, 0.0001)
        assertEquals(13.37770, c1.longitude, 0.0001)

        val leadingLayers = OpenStreetMapParser.parse("https://www.openstreetmap.org/#layers=C&map=16/48.8584/2.2945")
        assertTrue(leadingLayers is ParsedLocation.Coordinates)
        val c2 = leadingLayers as ParsedLocation.Coordinates
        assertEquals(48.8584, c2.latitude, 0.0001)
        assertEquals(2.2945, c2.longitude, 0.0001)
    }

    @Test
    fun `parse converts lat lon query parameters and embed marker parameter`() {
        val latLon = OpenStreetMapParser.parse("https://www.openstreetmap.org/?lat=52.5200&lon=13.4050&zoom=15")
        assertTrue(latLon is ParsedLocation.Coordinates)
        val c1 = latLon as ParsedLocation.Coordinates
        assertEquals(52.5200, c1.latitude, 0.0001)
        assertEquals(13.4050, c1.longitude, 0.0001)

        val marker = OpenStreetMapParser.parse("https://www.openstreetmap.org/export/embed.html?bbox=13.37,52.51,13.38,52.52&layer=mapnik&marker=52.51627,13.37770")
        assertTrue(marker is ParsedLocation.Coordinates)
        val c2 = marker as ParsedLocation.Coordinates
        assertEquals(52.51627, c2.latitude, 0.0001)
        assertEquals(13.37770, c2.longitude, 0.0001)
    }
}
