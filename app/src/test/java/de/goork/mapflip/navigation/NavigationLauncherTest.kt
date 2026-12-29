package de.goork.mapflip.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import de.goork.mapflip.data.PreferencesRepository
import de.goork.mapflip.parser.ParsedLocation
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationLauncherTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        private inner class Editor : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removed = mutableSetOf<String>()

            override fun putString(key: String, value: String?) = apply { pending[key] = value; removed.remove(key) }
            override fun putStringSet(key: String, values: Set<String>?) = this
            override fun putInt(key: String, value: Int) = apply { pending[key] = value; removed.remove(key) }
            override fun putLong(key: String, value: Long) = apply { pending[key] = value; removed.remove(key) }
            override fun putFloat(key: String, value: Float) = this
            override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value; removed.remove(key) }
            override fun remove(key: String) = apply { removed.add(key); pending.remove(key) }
            override fun clear() = apply { pending.clear(); data.clear() }
            override fun commit() = true.also { apply() }
            override fun apply() {
                removed.forEach { data.remove(it) }
                data.putAll(pending)
            }
        }

        override fun getAll(): MutableMap<String, *> = data
        override fun getString(key: String, defValue: String?): String? = (data[key] as? String) ?: defValue
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = null
        override fun getInt(key: String, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    private class FakeSystemLauncherPort(
        private val installedApps: Set<TargetNavigationApp> = setOf(TargetNavigationApp.GOOGLE_MAPS),
        private val hasExternalGeoHandlers: Boolean = false,
        private val defaultBrowserPackage: String? = "org.mozilla.firefox",
        private val throwOnFirstStart: Throwable? = null
    ) : SystemLauncherPort {
        val startedIntents = mutableListOf<Intent>()
        val toasts = mutableListOf<Pair<String, Boolean>>()
        private var startAttempts = 0

        override fun isAppInstalled(app: TargetNavigationApp): Boolean = app in installedApps

        override fun buildTargetIntent(location: ParsedLocation, targetApp: TargetNavigationApp): Intent {
            return NavigationIntentBuilder.buildIntent(location, targetApp, context = null)
        }

        override fun buildChooserIntent(location: ParsedLocation): Intent {
            return NavigationIntentBuilder.buildGenericGeoIntent(location, createChooser = true)
        }

        override fun startActivity(intent: Intent) {
            startAttempts++
            if (startAttempts == 1 && throwOnFirstStart != null) {
                throw throwOnFirstStart
            }
            startedIntents.add(intent)
        }

        override fun hasExternalGeoHandlers(geoUriString: String): Boolean = hasExternalGeoHandlers
        override fun resolveDefaultBrowserPackage(): String? = defaultBrowserPackage
        override fun showToast(message: String, longDuration: Boolean) {
            toasts.add(message to longDuration)
        }
    }

    @Test
    fun `redirect launches installed target app and increments flip count`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.ORGANIC_MAPS)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.ORGANIC_MAPS))
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, system) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple.com/?ll=52.52,13.405"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(TargetNavigationApp.ORGANIC_MAPS, result.effectiveTargetApp)
        assertEquals(1, repo.successfulFlipCount)
        assertEquals(1, system.startedIntents.size)
        assertEquals(1, system.toasts.size)
        assertTrue(events.any { it.first == "redirect_performed" && it.second["target_app"] == "organic_maps" })
    }

    @Test
    fun `redirect falls back to Google Maps when configured app is not installed`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS))
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, system) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple.com/?ll=52.52,13.405"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(TargetNavigationApp.GOOGLE_MAPS, result.effectiveTargetApp)
        assertTrue(events.any { it.first == "redirect_fallback" && it.second["fallback_app"] == "google_maps" })
        assertEquals(2, system.toasts.size) // fallback toast + redirect toast
    }

    @Test
    fun `redirect falls back to Waze web URL when Waze throws ActivityNotFoundException without geo handlers`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.WAZE),
            hasExternalGeoHandlers = false,
            throwOnFirstStart = ActivityNotFoundException()
        )
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple.com/?ll=52.52,13.405"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(1, system.startedIntents.size)
        val launched = system.startedIntents.single()
        assertTrue(launched.dataString?.startsWith("https://www.waze.com/ul") == true)
        assertEquals("org.mozilla.firefox", launched.`package`)
    }

    @Test
    fun `redirect passes native Mapy short links directly to Mapy Cz and unresolved foreign short links to browser`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.MAPY_CZ)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.MAPY_CZ),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        var resolverCalls = 0
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = {
                resolverCalls++
                null
            }
        ) { name, props -> events.add(name to props) }

        val mapyComShort = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://mapy.com/s/abc123"),
            isShareSheet = false
        )
        assertTrue(mapyComShort.launched)
        assertEquals(TargetNavigationApp.MAPY_CZ.packageName, system.startedIntents.last().`package`)
        assertEquals("https://mapy.com/s/abc123", system.startedIntents.last().dataString)

        val mapyCzShort = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://mapy.cz/s/abc123"),
            isShareSheet = false
        )
        assertTrue(mapyCzShort.launched)
        assertEquals(TargetNavigationApp.MAPY_CZ.packageName, system.startedIntents.last().`package`)
        assertEquals("https://mapy.cz/s/abc123", system.startedIntents.last().dataString)
        assertEquals(0, resolverCalls)

        val gooGlShort = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz"),
            isShareSheet = false
        )
        assertTrue(gooGlShort.launched)
        assertEquals(1, resolverCalls)
        assertEquals("org.mozilla.firefox", system.startedIntents.last().`package`)
        assertEquals("https://maps.app.goo.gl/xyz", system.startedIntents.last().dataString)
        assertTrue(events.any { it.first == "redirect_fallback" && it.second["reason"] == "web_fallback_browser" })
    }

    @Test
    fun `redirect forwards original URL to default browser when paused without incrementing flips`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            pauseIndefinitely()
        }
        val system = FakeSystemLauncherPort(defaultBrowserPackage = "org.mozilla.firefox")
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, system) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple.com/?ll=52.52,13.405"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(0, repo.successfulFlipCount)
        assertEquals("org.mozilla.firefox", system.startedIntents.single().`package`)
        assertEquals(listOf("redirect_paused"), events.map { it.first })
    }

    @Test
    fun `redirect rejects unsupported shared text and tracks failure`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences())
        val system = FakeSystemLauncherPort()
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, system) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = "Just a normal text message",
            incomingUri = null,
            isShareSheet = true
        )

        assertFalse(result.launched)
        assertEquals(0, system.startedIntents.size)
        assertEquals("unsupported_shared_text", events.single().second["reason"])
    }

    @Test
    fun `launchFromUi shows error toast when launch fails`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences())
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS),
            hasExternalGeoHandlers = false,
            defaultBrowserPackage = null,
            throwOnFirstStart = RuntimeException("boom")
        )
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.launchFromUi(
            url = "geo:52.52,13.405",
            configuredApp = TargetNavigationApp.GOOGLE_MAPS,
            eventName = "link_tester_used"
        )

        assertFalse(result.launched)
        assertEquals(1, system.toasts.size)
        assertFalse(system.toasts.single().second)
    }

    @Test
    fun `forwardOriginalUrl redacts raw non-web URI in warning log`() {
        ShadowLog.clear()
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            pauseIndefinitely()
        }
        val system = FakeSystemLauncherPort()
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("geo:52.52,13.405?q=SecretPlace"),
            isShareSheet = false
        )

        assertFalse(result.launched)
        val warnLogs = ShadowLog.getLogsForTag("MapFlip")
            .filter { it.type == android.util.Log.WARN }
            .map { it.msg }
        assertTrue("Expected warning log for refused scheme", warnLogs.any { it.contains("geo") })
        assertFalse("Raw coordinates must not be logged", warnLogs.any { it.contains("52.52") || it.contains("SecretPlace") })
    }

    @Test
    fun `redirect shows error toast when shared text is unsupported`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences())
        val system = FakeSystemLauncherPort()
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.redirect(
            rawInput = "Just some random text without map links",
            incomingUri = null,
            isShareSheet = true
        )

        assertFalse(result.launched)
        assertEquals(1, system.toasts.size)
        assertFalse(system.toasts.single().second)
    }

    @Test
    fun `redirect forwards opaque WebFallback short links to default browser when target app cannot resolve them natively`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.ORGANIC_MAPS)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.ORGANIC_MAPS),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, system) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(1, system.startedIntents.size)
        val launched = system.startedIntents.single()
        assertEquals("https://maps.app.goo.gl/xyz123", launched.dataString)
        assertEquals("org.mozilla.firefox", launched.`package`)
        assertTrue(events.any { it.first == "redirect_fallback" && it.second["reason"] == "web_fallback_browser" })
        assertTrue(events.any { it.first == "redirect_performed" })
    }

    @Test
    fun `redirect passes native Google short link directly to Google Maps and foreign short link to browser`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.GOOGLE_MAPS)
        }
        val systemGoogle = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        val launcherGoogle = NavigationLauncher(repo, systemGoogle) { _, _ -> }

        val nativeResult = launcherGoogle.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        )
        assertTrue(nativeResult.launched)
        assertEquals("https://maps.app.goo.gl/xyz123", systemGoogle.startedIntents.single().dataString)
        assertEquals(TargetNavigationApp.GOOGLE_MAPS.packageName, systemGoogle.startedIntents.single().`package`)

        val systemApple = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        val launcherApple = NavigationLauncher(repo, systemApple) { _, _ -> }
        val foreignResult = launcherApple.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple/p/dtcGHQZ--4bUSh"),
            isShareSheet = false
        )
        assertTrue(foreignResult.launched)
        assertEquals("https://maps.apple/p/dtcGHQZ--4bUSh", systemApple.startedIntents.single().dataString)
        assertEquals("org.mozilla.firefox", systemApple.startedIntents.single().`package`)
    }

    @Test
    fun `redirect fallback for Mapy Cz on native WebFallback ActivityNotFoundException skips geo chooser and opens browser`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.MAPY_CZ)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.MAPY_CZ),
            hasExternalGeoHandlers = true,
            defaultBrowserPackage = "org.mozilla.firefox",
            throwOnFirstStart = ActivityNotFoundException()
        )
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://mapy.com/s/abc123"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(1, system.startedIntents.size)
        val launched = system.startedIntents.single()
        assertEquals("https://mapy.com/s/abc123", launched.dataString)
        assertEquals("org.mozilla.firefox", launched.`package`)
    }

    @Test
    fun `redirect resolves foreign Google and Apple short links when target is Mapy Cz`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.MAPY_CZ)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.MAPY_CZ),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        var resolverCalls = 0
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = { url ->
                resolverCalls++
                when (url) {
                    "https://maps.app.goo.gl/xyz123" -> "https://maps.google.com/?q=50.0878,14.4205"
                    "https://maps.apple/p/abc123" -> "https://maps.apple.com/?ll=50.0878,14.4205&q=Prague"
                    else -> null
                }
            }
        ) { _, _ -> }

        val googleResult = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        )
        assertTrue(googleResult.launched)
        assertEquals(1, resolverCalls)
        assertEquals(TargetNavigationApp.MAPY_CZ.packageName, system.startedIntents.last().`package`)
        assertEquals("geo:50.087800,14.420500?q=50.087800,14.420500", system.startedIntents.last().dataString)

        val appleResult = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple/p/abc123"),
            isShareSheet = false
        )
        assertTrue(appleResult.launched)
        assertEquals(2, resolverCalls)
        assertEquals(TargetNavigationApp.MAPY_CZ.packageName, system.startedIntents.last().`package`)
        assertEquals("geo:50.087800,14.420500?q=Prague", system.startedIntents.last().dataString)
    }

    @Test
    fun `redirect normalizes scheme-less shared URL when paused so browser forwarding succeeds`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            pauseIndefinitely()
        }
        val system = FakeSystemLauncherPort(defaultBrowserPackage = "org.mozilla.firefox")
        val launcher = NavigationLauncher(repo, system) { _, _ -> }

        val result = launcher.redirect(
            rawInput = "maps.app.goo.gl/xyz123",
            incomingUri = null,
            isShareSheet = true
        )

        assertTrue(result.launched)
        assertEquals("https://maps.app.goo.gl/xyz123", system.startedIntents.single().dataString)
    }

    @Test
    fun `redirect tracks redirect_failed with target_launch_failed and omits redirect_performed when target and fallbacks all fail`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.GOOGLE_MAPS)
        }
        val alwaysFailingSystem = object : SystemLauncherPort {
            val toasts = mutableListOf<Pair<String, Boolean>>()
            override fun isAppInstalled(app: TargetNavigationApp): Boolean = app == TargetNavigationApp.GOOGLE_MAPS
            override fun buildTargetIntent(location: ParsedLocation, targetApp: TargetNavigationApp): Intent =
                NavigationIntentBuilder.buildIntent(location, targetApp, context = null)
            override fun buildChooserIntent(location: ParsedLocation): Intent =
                NavigationIntentBuilder.buildGenericGeoIntent(location, createChooser = true)
            override fun startActivity(intent: Intent) {
                throw ActivityNotFoundException("no handler")
            }
            override fun hasExternalGeoHandlers(geoUriString: String): Boolean = false
            override fun resolveDefaultBrowserPackage(): String? = null
            override fun showToast(message: String, longDuration: Boolean) {
                toasts.add(message to longDuration)
            }
        }
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val launcher = NavigationLauncher(repo, alwaysFailingSystem) { name, props -> events.add(name to props) }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("geo:52.52,13.405"),
            isShareSheet = false
        )

        assertFalse(result.launched)
        assertEquals(0, repo.successfulFlipCount)
        assertTrue(events.none { it.first == "redirect_performed" })
        assertTrue(events.any { it.first == "redirect_failed" && it.second["reason"] == "target_launch_failed" })
    }

    @Test
    fun `redirect resolves opaque Google short link to Waze coordinates`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.WAZE),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        val requestedUrls = mutableListOf<String>()
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = { url ->
                requestedUrls.add(url)
                "https://maps.google.com/?q=30.066040,31.523271&entry=gps"
            }
        ) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://goo.gl/maps/CC3nQwAdkRTWiFsx8"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(listOf("https://goo.gl/maps/CC3nQwAdkRTWiFsx8"), requestedUrls)
        val launched = system.startedIntents.single()
        assertEquals("waze://?ll=30.06604,31.523271&navigate=yes", launched.dataString)
        assertEquals(TargetNavigationApp.WAZE.packageName, launched.`package`)
        assertEquals(TargetNavigationApp.WAZE, result.effectiveTargetApp)
    }

    @Test
    fun `redirect resolves Google place short link to Waze search query`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.WAZE))
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = {
                "https://www.google.com/maps/place/Torre+de+El+Cairo,+Kasr+Al+Nile,+Zamalek,+Cairo+Governorate+4270024/data=!4m2!3m1!1s0x1458409aa81d58a5:0x6ce6bf7cd258d6fe!18m1!1e1?entry=gps"
            }
        ) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/zX4xo3h1eRKvRFCh9"),
            isShareSheet = true
        )

        assertTrue(result.launched)
        val launched = system.startedIntents.single()
        assertEquals(
            "waze://?q=Torre+de+El+Cairo%2C+Kasr+Al+Nile%2C+Zamalek%2C+Cairo+Governorate+4270024&navigate=yes",
            launched.dataString
        )
        assertEquals(TargetNavigationApp.WAZE.packageName, launched.`package`)
    }

    @Test
    fun `redirect passes opaque Google short link natively to Google Maps without resolving`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.GOOGLE_MAPS)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS))
        var resolverCalls = 0
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = {
                resolverCalls++
                "https://maps.google.com/?q=30.066040,31.523271"
            }
        ) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        assertEquals(0, resolverCalls)
        val launched = system.startedIntents.single()
        assertEquals("https://maps.app.goo.gl/xyz123", launched.dataString)
        assertEquals(TargetNavigationApp.GOOGLE_MAPS.packageName, launched.`package`)
    }

    @Test
    fun `redirect falls back to browser when opaque Google short link cannot be resolved`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.WAZE),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = { null }
        ) { _, _ -> }

        val result = launcher.redirect(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        )

        assertTrue(result.launched)
        val launched = system.startedIntents.single()
        assertEquals("https://maps.app.goo.gl/xyz123", launched.dataString)
        assertEquals("org.mozilla.firefox", launched.`package`)
    }

    @Test
    fun `launchFromUi resolves opaque Google short link before launching Waze`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences())
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.WAZE))
        var resolverCalls = 0
        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = {
                resolverCalls++
                "https://maps.google.com/?q=30.066040,31.523271"
            }
        ) { _, _ -> }

        val result = launcher.launchFromUi(
            url = "https://goo.gl/maps/CC3nQwAdkRTWiFsx8",
            configuredApp = TargetNavigationApp.WAZE,
            eventName = "link_tester_used"
        )

        assertTrue(result.launched)
        assertEquals(1, resolverCalls)
        val launched = system.startedIntents.single()
        assertEquals("waze://?ll=30.06604,31.523271&navigate=yes", launched.dataString)
        assertEquals(TargetNavigationApp.WAZE.packageName, launched.`package`)
    }

    @Test
    fun `redirectAsync dispatches short-link resolution asynchronously and completes via callback`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.WAZE))
        var asyncDispatchCalls = 0
        var callbackResult: NavigationLauncher.LaunchResult? = null

        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = { "https://maps.google.com/?q=30.066040,31.523271" },
            isShortLinkResolutionSupported = true,
            dispatchAsync = { work, onResult ->
                asyncDispatchCalls++
                onResult(work())
            },
            trackEvent = { _, _ -> }
        )

        launcher.redirectAsync(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        ) { callbackResult = it }

        assertEquals(1, asyncDispatchCalls)
        assertEquals(true, callbackResult?.launched)
        assertEquals(TargetNavigationApp.WAZE, callbackResult?.effectiveTargetApp)
        assertEquals("waze://?ll=30.06604,31.523271&navigate=yes", system.startedIntents.single().dataString)
    }

    @Test
    fun `redirectAsync skips async dispatch when short-link resolution is unsupported`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.WAZE)
        }
        val system = FakeSystemLauncherPort(
            installedApps = setOf(TargetNavigationApp.WAZE),
            defaultBrowserPackage = "org.mozilla.firefox"
        )
        var asyncDispatchCalls = 0
        var callbackResult: NavigationLauncher.LaunchResult? = null

        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = { error("Should not be called when unsupported") },
            isShortLinkResolutionSupported = false,
            dispatchAsync = { _, _ -> asyncDispatchCalls++ },
            trackEvent = { _, _ -> }
        )

        launcher.redirectAsync(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.app.goo.gl/xyz123"),
            isShareSheet = false
        ) { callbackResult = it }

        assertEquals(0, asyncDispatchCalls)
        assertEquals(true, callbackResult?.launched)
        assertEquals("org.mozilla.firefox", system.startedIntents.single().`package`)
    }

    @Test
    fun `redirectAsync resolves Apple Maps shortlinks before browser fallback`() {
        val repo = PreferencesRepository.createForTesting(InMemorySharedPreferences()).apply {
            setTargetApp(TargetNavigationApp.GOOGLE_MAPS)
        }
        val system = FakeSystemLauncherPort(installedApps = setOf(TargetNavigationApp.GOOGLE_MAPS))
        var resolverCalls = 0
        var callbackResult: NavigationLauncher.LaunchResult? = null

        val launcher = NavigationLauncher(
            repository = repo,
            system = system,
            resolveShortLink = {
                resolverCalls++
                "https://maps.apple.com/?ll=48.8584,2.2945&q=Eiffel+Tower"
            },
            isShortLinkResolutionSupported = true,
            dispatchAsync = { work, onResult -> onResult(work()) },
            trackEvent = { _, _ -> }
        )

        launcher.redirectAsync(
            rawInput = null,
            incomingUri = Uri.parse("https://maps.apple/p/abc123"),
            isShareSheet = false
        ) { callbackResult = it }

        assertEquals(1, resolverCalls)
        assertEquals(true, callbackResult?.launched)
        val launched = system.startedIntents.single()
        assertEquals("geo:48.858400,2.294500?q=Eiffel+Tower", launched.dataString)
        assertEquals(TargetNavigationApp.GOOGLE_MAPS.packageName, launched.`package`)
    }
}
