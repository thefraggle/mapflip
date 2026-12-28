package de.goork.mapflip.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapyMapsParserTest {

    @Test
    fun `coordinates use longitude first on both domains`() {
        for (host in listOf("mapy.com", "www.mapy.com", "mapy.cz", "www.mapy.cz")) {
            assertEquals(
                ParsedLocation.Coordinates(50.1, 14.4),
                UniversalMapParser.parse("https://$host/cs/zakladni?x=14.4&y=50.1")
            )
            assertEquals("mapy", UniversalMapParser.detectSourceService("https://$host/s/abcdef"))
        }
    }

    @Test
    fun `marker wins over map viewport`() {
        assertEquals(
            ParsedLocation.Coordinates(49.5, 16.6),
            MapyMapsParser.parse("https://mapy.com/turisticka?source=coor&id=16.6%2C49.5&x=14&y=50")
        )
        assertEquals(
            ParsedLocation.Coordinates(50.1, 14.4),
            MapyMapsParser.parse("https://mapy.com/fnc/v1/showmap?center=14.4%2C50.1&marker=true")
        )
    }

    @Test
    fun `search wins over viewport and decodes unicode`() {
        assertEquals(
            ParsedLocation.SearchQuery("Český Krumlov"),
            UniversalMapParser.parse("https://mapy.com/fnc/v1/search?query=%C4%8Cesk%C3%BD+Krumlov&center=14,50")
        )
    }

    @Test
    fun `documented routes preserve origin destination and mode`() {
        assertEquals(
            ParsedLocation.Directions("50.1,14.4", "49.5,16.6", TravelMode.WALKING),
            MapyMapsParser.parse("https://mapy.cz/fnc/v1/route?start=14.4,50.1&end=16.6,49.5&routeType=foot_hiking")
        )
        assertEquals(
            ParsedLocation.Navigation("49.5,16.6", TravelMode.BICYCLING),
            MapyMapsParser.parse("https://mapy.com/fnc/v1/route?end=16.6,49.5&routeType=bike_road")
        )
    }

    @Test
    fun `unsupported objects and routes never use viewport as destination`() {
        for (suffix in listOf(
            "?source=base&id=123&x=14&y=50",
            "?rc=encoded&x=14&y=50",
            "?planovani-trasy&rc=9mR.HxU17l&rt=%7B%22t%22%3A132%7D&x=14&y=50",
            "?vlastni-body&dim=694995a9243bd284f44cbdf9&x=16.0359366&y=49.7071642&z=19",
            "?planovani-trasy&x=14&y=50",
            "?vlastni-body&x=14&y=50",
            "/fnc/v1/route?end=14,50&waypoints=invalid&x=14&y=50",
            "/s/abcdef?x=14&y=50"
        )) {
            val url = "https://mapy.com$suffix"
            assertEquals(ParsedLocation.WebFallback(url), MapyMapsParser.parse(url))
        }
    }

    @Test
    fun `malformed and out of range coordinates fall back`() {
        for (query in listOf(
            "x=181&y=50",
            "x=14&y=91",
            "x=NaN&y=50",
            "x=14",
            "center=14,Infinity",
            "source=coor&id=bad&x=14&y=50",
            "query=%ZZ"
        )) {
            val url = "https://mapy.com/?$query"
            assertEquals(ParsedLocation.WebFallback(url), MapyMapsParser.parse(url))
        }
    }

    @Test
    fun `extract share text and reject unrelated hosts`() {
        assertEquals("https://mapy.cz/s/abcdef", UniversalMapParser.extractMapUrl("Visit https://mapy.cz/s/abcdef."))
        assertEquals(
            "https://mapy.cz/fnc/v1/search?query=Museum+(Prag)",
            MapyMapsParser.extractUrl("(https://mapy.cz/fnc/v1/search?query=Museum+(Prag))")
        )
        for (url in listOf(
            "https://mapy.com.evil.test/s/foo",
            "https://evil.test/?url=https://mapy.com",
            "https://mapy.com@evil.test/",
            "ftp://mapy.com/",
            "https://mapy.com:1234/"
        )) {
            assertFalse(MapyMapsParser.canParse(url))
        }
    }

    @Test
    fun `pathless uris do not throw and parse coordinates`() {
        val result = MapyMapsParser.parse("https://mapy.cz?x=14.4&y=50.1")
        assertEquals(ParsedLocation.Coordinates(50.1, 14.4), result)
    }

    @Test
    fun `supports localized en and de mapy cz subdomains`() {
        val enShort = "Check https://en.mapy.cz/s/abcdef."
        assertEquals("https://en.mapy.cz/s/abcdef", UniversalMapParser.extractMapUrl(enShort))
        assertTrue(MapyMapsParser.canParse("https://en.mapy.cz/s/abcdef"))

        val deCoords = "https://de.mapy.cz/zakladni?x=14.4&y=50.1"
        assertTrue(MapyMapsParser.canParse(deCoords))
        assertEquals(ParsedLocation.Coordinates(50.1, 14.4), UniversalMapParser.parse(deCoords))
    }

    @Test
    fun `documented routes preserve intermediate waypoints`() {
        assertEquals(
            ParsedLocation.Directions(
                "50.1,14.4",
                "49.5,16.6",
                TravelMode.WALKING,
                listOf("49.8,15.0", "49.7,15.5")
            ),
            MapyMapsParser.parse(
                "https://mapy.com/fnc/v1/route?start=14.4,50.1&end=16.6,49.5&waypoints=15.0,49.8;%2015.5,49.7&routeType=foot_hiking"
            )
        )
        assertEquals(
            ParsedLocation.Navigation(
                "50.0,14.0",
                TravelMode.DRIVING,
                listOf("49.0,15.0")
            ),
            MapyMapsParser.parse("https://mapy.com/fnc/v1/route?end=14,50&waypoints=15,49")
        )
    }

    @Test
    fun `decodes encoded rc routes with travel mode and waypoints`() {
        assertEquals(
            ParsedLocation.Directions(
                "49.484556,16.644213",
                "49.349952,16.852954",
                TravelMode.WALKING
            ),
            MapyMapsParser.parse(
                "https://mapy.com/en/turisticka?planovani-trasy&rc=9mR.HxU17l9mw.Hx8m7L&rs=regi&rs=regi&ri=14&ri=14&mrp=%7B%22c%22%3A132%2C%22dt%22%3A%22%22%2C%22d%22%3Atrue%7D&x=11.38&y=48.55&z=7"
            )
        )
        assertEquals(
            ParsedLocation.Directions(
                "49.484556,16.644213",
                "50.08804,14.42076",
                TravelMode.BICYCLING,
                listOf("49.349952,16.852954")
            ),
            MapyMapsParser.parse(
                "https://mapy.cz/cyklisticka?planovani-trasy&rc=9mR.HxU17l9mw.Hx8m7L&rc=9hALBxXx-w&mrp=%7B%22c%22%3A121%7D"
            )
        )
        assertEquals(
            ParsedLocation.Directions(
                "49.484556,16.644213",
                "49.349952,16.852954",
                TravelMode.WALKING
            ),
            MapyMapsParser.parse("https://mapy.cz/?rc=9mR.HxU17l9mw.Hx8m7L&rp_c=22")
        )
        assertEquals(
            ParsedLocation.Directions(
                "49.484556,16.644213",
                "49.349952,16.852954",
                TravelMode.TRANSIT
            ),
            MapyMapsParser.parse(
                "https://mapy.com/?planovani-trasy&rc=9mR.HxU17l9mw.Hx8m7L&mrp=%7B%22c%22%3A191%7D"
            )
        )
    }

    @Test
    fun `coor source preserves optional title label`() {
        assertEquals(
            ParsedLocation.Coordinates(50.0347469, 15.7709867, label = "Xella CZ"),
            MapyMapsParser.parse("https://mapy.com/zakladni?source=coor&id=15.7709867,50.0347469&title=Xella+CZ")
        )
    }
}
