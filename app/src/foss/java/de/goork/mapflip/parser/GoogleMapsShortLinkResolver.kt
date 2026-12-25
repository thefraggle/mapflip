package de.goork.mapflip.parser

/**
 * FOSS flavor resolver stub: intentionally offline.
 *
 * The FOSS build ships without `android.permission.INTERNET`, so opaque Google Maps
 * short links (`maps.app.goo.gl/...`, `goo.gl/maps/...`) cannot be resolved here.
 * They keep the existing default-browser fallback when the selected navigation app
 * cannot resolve them natively.
 */
object GoogleMapsShortLinkResolver {
    const val isSupported: Boolean = false

    fun resolve(url: String): String? = null
}
