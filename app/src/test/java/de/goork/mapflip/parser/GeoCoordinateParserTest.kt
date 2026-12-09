package de.goork.mapflip.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoCoordinateParserTest {

    @Test
    fun `parses standard geo URIs`() {
        val uri = "geo:52.520008,13.404954"
        assertTrue(GeoCoordinateParser.canParse(uri))
        val parsed = GeoCoordinateParser.parse(uri)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520008, coords.latitude, 0.000001)
        assertEquals(13.404954, coords.longitude, 0.000001)
        assertNull(coords.label)
    }

    @Test
    fun `parses geo URIs with query label`() {
        val uri = "geo:0,0?q=52.520008,13.404954(Berlin+Center)"
        val parsed = GeoCoordinateParser.parse(uri)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520008, coords.latitude, 0.000001)
        assertEquals(13.404954, coords.longitude, 0.000001)
        assertEquals("Berlin Center", coords.label)
    }

    @Test
    fun `extractUrl preserves balanced closing parenthesis in geo URI label`() {
        val text = "Treffpunkt: geo:0,0?q=52.520008,13.404954(Berlin+Center)."
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertEquals("geo:0,0?q=52.520008,13.404954(Berlin+Center)", extracted)
        val parsed = GeoCoordinateParser.parse(extracted!!)
        assertTrue(parsed is ParsedLocation.Coordinates)
        assertEquals("Berlin Center", (parsed as ParsedLocation.Coordinates).label)
    }

    @Test
    fun `extractUrl strips unmatched surrounding closing parenthesis`() {
        val text = "Siehe (geo:52.520008,13.404954) für Details"
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertEquals("geo:52.520008,13.404954", extracted)
    }

    @Test
    fun `parses geo URIs with text search query`() {
        val uri = "geo:0,0?q=Brandenburger+Tor"
        val parsed = GeoCoordinateParser.parse(uri)
        assertTrue(parsed is ParsedLocation.SearchQuery)
        val search = parsed as ParsedLocation.SearchQuery
        assertEquals("Brandenburger Tor", search.query)
    }

    @Test
    fun `parses raw decimal degree coordinates from text`() {
        val text = "Treffpunkt ist bei 52.520008, 13.404954 vor Ort"
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertNotNull(extracted)
        assertEquals("geo:52.520008,13.404954", extracted)

        val parsed = GeoCoordinateParser.parse(extracted!!)
        assertTrue(parsed is ParsedLocation.Coordinates)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520008, coords.latitude, 0.000001)
        assertEquals(13.404954, coords.longitude, 0.000001)
    }

    @Test
    fun `parses negative coordinates and southern western hemispheres`() {
        val text = "-33.868820, 151.209296" // Sydney
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertNotNull(extracted)

        val parsed = GeoCoordinateParser.parse(extracted!!)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(-33.868820, coords.latitude, 0.000001)
        assertEquals(151.209296, coords.longitude, 0.000001)
    }

    @Test
    fun `parses directional coordinates`() {
        val text = "Standort: 52.5200° N, 13.4050° E"
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertNotNull(extracted)

        val parsed = GeoCoordinateParser.parse(extracted!!)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.5200, coords.latitude, 0.0001)
        assertEquals(13.4050, coords.longitude, 0.0001)
    }

    @Test
    fun `parses DMS coordinates`() {
        val text = """Koordinaten: 52°31'12.5"N, 13°24'18.2"E"""
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertNotNull(extracted)

        val parsed = GeoCoordinateParser.parse(extracted!!)
        val coords = parsed as ParsedLocation.Coordinates
        // 52 + 31/60 + 12.5/3600 = 52.520138
        assertEquals(52.520138, coords.latitude, 0.0001)
        // 13 + 24/60 + 18.2/3600 = 13.405055
        assertEquals(13.405055, coords.longitude, 0.0001)
    }

    @Test
    fun `rejects non-coordinate texts and numbers to prevent false positives`() {
        assertNull(GeoCoordinateParser.extractUrl(null))
        assertNull(GeoCoordinateParser.extractUrl(""))
        assertNull(GeoCoordinateParser.extractUrl("Version 1.2.19"))
        assertNull(GeoCoordinateParser.extractUrl("Datum 06.09.2026"))
        assertNull(GeoCoordinateParser.extractUrl("https://example.com/test"))
    }

    @Test
    fun `parses DMS coordinates with spaces between components`() {
        val text = """52° 31' 12.5" N 13° 24' 18.2" E"""
        val extracted = GeoCoordinateParser.extractUrl(text)
        assertNotNull(extracted)
        val parsed = GeoCoordinateParser.parse(extracted!!)
        val coords = parsed as ParsedLocation.Coordinates
        assertEquals(52.520138, coords.latitude, 0.0001)
        assertEquals(13.405055, coords.longitude, 0.0001)
    }

    @Test(timeout = 500)
    fun `DMS regex evaluates pathological input quickly without ReDoS`() {
        // Pathological whitespace string designed to trigger ReDoS on overlapping whitespace regexes
        val evil = "52 " + "   ".repeat(100) + "31 " + "   ".repeat(100) + "12 " + "   ".repeat(100) + "X"
        assertNull(GeoCoordinateParser.extractUrl(evil))
    }

    @Test
    fun `isValidLatLon validates coordinate boundaries correctly`() {
        assertTrue(isValidLatLon(0.0, 0.0))
        assertTrue(isValidLatLon(90.0, 180.0))
        assertTrue(isValidLatLon(-90.0, -180.0))
        assertTrue(isValidLatLon(48.8584, 2.2945))

        org.junit.Assert.assertFalse(isValidLatLon(90.0001, 0.0))
        org.junit.Assert.assertFalse(isValidLatLon(-90.0001, 0.0))
        org.junit.Assert.assertFalse(isValidLatLon(0.0, 180.0001))
        org.junit.Assert.assertFalse(isValidLatLon(0.0, -180.0001))
        org.junit.Assert.assertFalse(isValidLatLon(Double.NaN, 0.0))
        org.junit.Assert.assertFalse(isValidLatLon(0.0, Double.NaN))
        org.junit.Assert.assertFalse(isValidLatLon(Double.POSITIVE_INFINITY, 0.0))
        org.junit.Assert.assertFalse(isValidLatLon(0.0, Double.NEGATIVE_INFINITY))
    }

    @Test
    fun `parses high precision coordinates with more than 10 decimal places`() {
        val input = "52.52000659999999, 13.40495399999999"
        assertTrue(GeoCoordinateParser.canParse(input))
        val parsed = GeoCoordinateParser.parse(input) as ParsedLocation.Coordinates
        assertEquals(52.5200066, parsed.latitude, 0.000001)
        assertEquals(13.4049540, parsed.longitude, 0.000001)
    }

    @Test
    fun `parses degrees and decimal minutes format`() {
        val input = "52° 31.208' N, 13° 24.303' E"
        assertTrue(GeoCoordinateParser.canParse(input))
        val parsed = GeoCoordinateParser.parse(input) as ParsedLocation.Coordinates
        assertEquals(52.520133, parsed.latitude, 0.0001)
        assertEquals(13.405050, parsed.longitude, 0.0001)
    }

    @Test
    fun `parses space separated decimal coordinates`() {
        val input = "52.520008 13.404954"
        assertTrue(GeoCoordinateParser.canParse(input))
        val parsed = GeoCoordinateParser.parse(input) as ParsedLocation.Coordinates
        assertEquals(52.520008, parsed.latitude, 0.000001)
        assertEquals(13.404954, parsed.longitude, 0.000001)
    }
}
