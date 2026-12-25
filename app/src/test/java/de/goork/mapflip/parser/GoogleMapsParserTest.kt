package de.goork.mapflip.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleMapsParserTest {

    @Test
    fun `parses query coordinates`() {
        val url = "https://maps.google.com/?q=52.520008,13.404954"
        assertTrue(GoogleMapsParser.canParse(url))
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520008, coords.latitude, 0.000001)
        assertEquals(13.404954, coords.longitude, 0.000001)
    }

    @Test
    fun `parses path coordinates with zoom`() {
        val url = "https://www.google.com/maps/@52.520008,13.404954,16z"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520008, coords.latitude, 0.000001)
        assertEquals(13.404954, coords.longitude, 0.000001)
    }

    @Test
    fun `parses place path with coordinates and name`() {
        val url = "https://www.google.com/maps/place/Brandenburg+Gate/@52.516275,13.377704,17z"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.516275, coords.latitude, 0.000001)
        assertEquals(13.377704, coords.longitude, 0.000001)
        assertEquals("Brandenburg Gate", coords.label)
    }

    @Test
    fun `parses directions with query params and mode`() {
        val url = "https://www.google.com/maps/dir/?api=1&origin=Berlin&destination=Munich&travelmode=transit"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Directions)
        val dirs = parsed as ParsedLocation.Directions
        assertEquals("Berlin", dirs.origin)
        assertEquals("Munich", dirs.destination)
        assertEquals(TravelMode.TRANSIT, dirs.mode)
    }

    @Test
    fun `parses path-based directions`() {
        val url = "https://www.google.com/maps/dir/Hamburg/Frankfurt"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Directions)
        val dirs = parsed as ParsedLocation.Directions
        assertEquals("Hamburg", dirs.origin)
        assertEquals("Frankfurt", dirs.destination)
    }

    @Test
    fun `parses search query`() {
        val url = "https://maps.google.com/?q=Reichstag+Building+Berlin"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.SearchQuery)
        val search = parsed as ParsedLocation.SearchQuery
        assertEquals("Reichstag Building Berlin", search.query)
    }

    @Test
    fun `extracts Google Maps URL from surrounding text`() {
        val message = "Schau mal hier: https://www.google.com/maps/@52.5200,13.4050,15z bis später!"
        val extracted = GoogleMapsParser.extractUrl(message)
        assertNotNull(extracted)
        assertTrue(extracted!!.startsWith("https://www.google.com/maps/@52.5200,13.4050,15z"))
    }

    @Test
    fun `extracts short goo gl link`() {
        val message = "Treffpunkt https://maps.app.goo.gl/xyz123 danke"
        val extracted = GoogleMapsParser.extractUrl(message)
        assertNotNull(extracted)
        assertEquals("https://maps.app.goo.gl/xyz123", extracted)
    }

    @Test
    fun `parses international Google ccTLDs correctly`() {
        val ukUrl = "https://www.google.co.uk/maps/@51.5074,-0.1278,14z"
        val esUrl = "https://www.google.es/maps/place/Sagrada+Familia/@41.4036,2.1744,17z"
        val frUrl = "https://google.fr/maps?q=Eiffel+Tower"

        assertTrue(GoogleMapsParser.canParse(ukUrl))
        assertTrue(GoogleMapsParser.canParse(esUrl))
        assertTrue(GoogleMapsParser.canParse(frUrl))

        val parsedUk = GoogleMapsParser.parse(ukUrl)
        assertTrue(parsedUk is ParsedLocation.Coordinates)
        assertEquals(51.5074, (parsedUk as ParsedLocation.Coordinates).latitude, 0.001)

        val parsedEs = GoogleMapsParser.parse(esUrl)
        assertTrue(parsedEs is ParsedLocation.Coordinates)
        assertEquals("Sagrada Familia", (parsedEs as ParsedLocation.Coordinates).label)

        val parsedFr = GoogleMapsParser.parse(frUrl)
        assertTrue(parsedFr is ParsedLocation.SearchQuery)
        assertEquals("Eiffel Tower", (parsedFr as ParsedLocation.SearchQuery).query)
    }

    @Test
    fun `detects opaque Google Maps short links`() {
        assertTrue(GoogleMapsParser.isShortLink("https://maps.app.goo.gl/xyz123"))
        assertTrue(GoogleMapsParser.isShortLink("https://goo.gl/maps/CC3nQwAdkRTWiFsx8"))
        assertTrue(GoogleMapsParser.isShortLink("goo.gl/maps/abc"))
        assertFalse(GoogleMapsParser.isShortLink("https://maps.google.com/?q=52.52,13.40"))
        assertFalse(GoogleMapsParser.isShortLink("https://www.google.com/maps/place/Brandenburg+Gate/@52.516275,13.377704,17z"))
        assertFalse(GoogleMapsParser.isShortLink("https://goo.gl/forms/abc"))
        assertFalse(GoogleMapsParser.isShortLink("https://maps.apple.com/?q=Berlin"))
    }

    @Test
    fun `rejects non Google URLs`() {
        assertNull(GoogleMapsParser.extractUrl("https://maps.apple.com/?q=Berlin"))
        assertNull(GoogleMapsParser.extractUrl("https://example.com"))
    }

    @Test
    fun `parses integer path coordinates without decimal point`() {
        val url = "https://www.google.com/maps/@52,13,15z"
        val parsed = GoogleMapsParser.parse(url)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.0, coords.latitude, 0.0001)
        assertEquals(13.0, coords.longitude, 0.0001)
    }

    @Test
    fun `extracts Google Maps URL without scheme`() {
        assertEquals(
            "maps.app.goo.gl/xyz123",
            GoogleMapsParser.extractUrl("maps.app.goo.gl/xyz123")
        )
        assertEquals(
            "maps.google.com/?q=52.52,13.40",
            GoogleMapsParser.extractUrl("Check maps.google.com/?q=52.52,13.40 please")
        )
        assertEquals(
            "www.google.com/maps/@52.52,13.40,15z",
            GoogleMapsParser.extractUrl("www.google.com/maps/@52.52,13.40,15z")
        )
    }
}
