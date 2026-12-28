package de.goork.mapflip.navigation

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import de.goork.mapflip.RedirectActivity
import de.goork.mapflip.analytics.Analytics
import de.goork.mapflip.data.PreferencesRepository
import de.goork.mapflip.parser.AppleMapsParser
import de.goork.mapflip.parser.GoogleMapsParser
import de.goork.mapflip.parser.GoogleMapsShortLinkResolver
import de.goork.mapflip.parser.MapyMapsParser
import de.goork.mapflip.parser.ParsedLocation
import de.goork.mapflip.parser.UniversalMapParser
import de.goork.mapflip.ui.Strings

/**
 * Seam for Android platform operations (package checks, activity launching, browser resolution, toasts).
 * Enables testing [NavigationLauncher] orchestration directly with an in-memory adapter.
 */
interface SystemLauncherPort {
    fun isAppInstalled(app: TargetNavigationApp): Boolean
    fun buildTargetIntent(location: ParsedLocation, targetApp: TargetNavigationApp): Intent
    fun buildChooserIntent(location: ParsedLocation): Intent
    fun startActivity(intent: Intent)
    fun hasExternalGeoHandlers(geoUriString: String): Boolean
    fun resolveDefaultBrowserPackage(): String?
    fun showToast(message: String, longDuration: Boolean)
}

internal class AndroidSystemLauncherPort(private val context: Context) : SystemLauncherPort {

    override fun isAppInstalled(app: TargetNavigationApp): Boolean = app.isInstalled(context)

    override fun buildTargetIntent(location: ParsedLocation, targetApp: TargetNavigationApp): Intent {
        if (targetApp == TargetNavigationApp.SYSTEM_PICKER) {
            return buildChooserIntent(location)
        }
        return NavigationIntentBuilder.buildIntent(location, targetApp, context).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    override fun buildChooserIntent(location: ParsedLocation): Intent {
        return NavigationIntentBuilder.buildGenericGeoIntent(location, createChooser = true).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                putExtra(
                    Intent.EXTRA_EXCLUDE_COMPONENTS,
                    arrayOf(ComponentName(context, RedirectActivity::class.java))
                )
            }
        }
    }

    override fun startActivity(intent: Intent) {
        context.startActivity(intent)
    }

    override fun hasExternalGeoHandlers(geoUriString: String): Boolean {
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUriString))
        val handlers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                geoIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(geoIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return handlers.any { it.activityInfo.packageName != context.packageName }
    }

    override fun resolveDefaultBrowserPackage(): String? {
        val genericWebIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val pm = context.packageManager
        return try {
            val defaultBrowser = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(
                    genericWebIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(genericWebIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }?.activityInfo?.packageName
                ?.takeIf { it != context.packageName && it != "android" }

            defaultBrowser
                ?: queryBrowserPackages(pm, genericWebIntent, PackageManager.MATCH_DEFAULT_ONLY)
                    .firstOrNull { it != context.packageName && it != "android" }
                ?: queryBrowserPackages(pm, genericWebIntent, 0)
                    .firstOrNull { it != context.packageName && it != "android" }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query browser activities", e)
            null
        }
    }

    private fun queryBrowserPackages(pm: PackageManager, intent: Intent, flags: Int): List<String> {
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, flags)
        }
        return activities.map { it.activityInfo.packageName }
    }

    override fun showToast(message: String, longDuration: Boolean) {
        try {
            val duration = if (longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            Toast.makeText(context.applicationContext, message, duration).show()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to show toast", e)
        }
    }

    private companion object {
        const val TAG = "MapFlip"
    }
}

/**
 * Deep coordinator for map URL parsing, pause/unsupported forwarding, target resolution,
 * fallback handling, toast feedback, and telemetry across RedirectActivity, ClipboardBanner, and LinkTesterCard.
 */
class NavigationLauncher internal constructor(
    private val repository: PreferencesRepository,
    private val system: SystemLauncherPort,
    private val resolveShortLink: (String) -> String? = { null },
    private val isShortLinkResolutionSupported: Boolean = true,
    private val dispatchAsync: (work: () -> String?, onResult: (String?) -> Unit) -> Unit = { work, onResult ->
        onResult(work())
    },
    private val trackEvent: (String, Map<String, Any>) -> Unit = Analytics::trackEvent
) {

    data class LaunchResult(
        val launched: Boolean,
        val effectiveTargetApp: TargetNavigationApp
    )

    fun redirect(
        rawInput: String?,
        incomingUri: Uri?,
        isShareSheet: Boolean
    ): LaunchResult {
        var syncResult: LaunchResult? = null
        redirectInternal(
            rawInput = rawInput,
            incomingUri = incomingUri,
            isShareSheet = isShareSheet,
            allowAsync = false
        ) { syncResult = it }
        return syncResult ?: LaunchResult(launched = false, effectiveTargetApp = TargetNavigationApp.SYSTEM_PICKER)
    }

    fun redirectAsync(
        rawInput: String?,
        incomingUri: Uri?,
        isShareSheet: Boolean,
        onComplete: (LaunchResult) -> Unit
    ) {
        redirectInternal(
            rawInput = rawInput,
            incomingUri = incomingUri,
            isShareSheet = isShareSheet,
            allowAsync = true,
            onComplete = onComplete
        )
    }

    private fun redirectInternal(
        rawInput: String?,
        incomingUri: Uri?,
        isShareSheet: Boolean,
        allowAsync: Boolean,
        onComplete: (LaunchResult) -> Unit
    ) {
        val mapUrl = when {
            incomingUri != null -> incomingUri.toString()
            !rawInput.isNullOrBlank() -> UniversalMapParser.extractMapUrl(rawInput) ?: rawInput.trim()
            else -> null
        }

        if (mapUrl == null) {
            trackEvent("redirect_failed", mapOf(
                "reason" to "no_url_found",
                "is_share_sheet" to isShareSheet
            ))
            system.showToast(currentStrings().targetAppOpenError, longDuration = false)
            onComplete(LaunchResult(launched = false, effectiveTargetApp = TargetNavigationApp.SYSTEM_PICKER))
            return
        }

        val resolved = UniversalMapParser.resolve(mapUrl)
        val sourceService = resolved.analyticsId
        val dataUri = incomingUri ?: run {
            val normalized = if (
                resolved.isSupported &&
                !mapUrl.contains("://") &&
                !mapUrl.startsWith("geo:", ignoreCase = true)
            ) {
                "https://$mapUrl"
            } else {
                mapUrl
            }
            Uri.parse(normalized)
        }

        if (!resolved.isSupported) {
            if (incomingUri != null) {
                val forwarded = forwardOriginalUrl(dataUri)
                if (!forwarded) {
                    trackEvent("redirect_failed", mapOf(
                        "reason" to "unsupported_uri_forward_failed",
                        "is_share_sheet" to isShareSheet
                    ))
                    system.showToast(currentStrings().targetAppOpenError, longDuration = false)
                }
                onComplete(LaunchResult(launched = forwarded, effectiveTargetApp = TargetNavigationApp.SYSTEM_PICKER))
            } else {
                trackEvent("redirect_failed", mapOf(
                    "reason" to "unsupported_shared_text",
                    "is_share_sheet" to isShareSheet
                ))
                system.showToast(currentStrings().targetAppOpenError, longDuration = false)
                onComplete(LaunchResult(launched = false, effectiveTargetApp = TargetNavigationApp.SYSTEM_PICKER))
            }
            return
        }

        if (repository.isCurrentlyPaused()) {
            trackEvent("redirect_paused", mapOf("source_service" to sourceService))
            val forwarded = forwardOriginalUrl(dataUri)
            if (!forwarded) {
                system.showToast(currentStrings().targetAppOpenError, longDuration = false)
            }
            onComplete(LaunchResult(launched = forwarded, effectiveTargetApp = TargetNavigationApp.SYSTEM_PICKER))
            return
        }

        val resolvedLocation = resolved.location
        val configuredApp = repository.getTargetApp()
        val effectiveTargetApp = resolveEffectiveTargetApp(
            configuredApp = configuredApp,
            sourceService = sourceService,
            showToastOnFallback = true
        )

        fun finishWithLocation(parsedLocation: ParsedLocation) {
            val result = launchWithFallback(
                parsedLocation = parsedLocation,
                effectiveTargetApp = effectiveTargetApp,
                sourceUri = dataUri,
                sourceService = sourceService,
                showSuccessToast = true
            )
            if (result.launched) {
                trackEvent("redirect_performed", mapOf(
                    "target_app" to effectiveTargetApp.name.lowercase(),
                    "source_service" to sourceService,
                    "location_type" to locationTypeName(parsedLocation),
                    "is_share_sheet" to isShareSheet
                ))
                repository.incrementSuccessfulFlips()
            } else {
                trackEvent("redirect_failed", mapOf(
                    "reason" to "target_launch_failed",
                    "target_app" to effectiveTargetApp.name.lowercase(),
                    "source_service" to sourceService,
                    "location_type" to locationTypeName(parsedLocation),
                    "is_share_sheet" to isShareSheet
                ))
                system.showToast(currentStrings().targetAppOpenError, longDuration = false)
            }
            onComplete(result)
        }

        val shortLinkUrl = shortLinkToResolve(resolvedLocation, effectiveTargetApp)
        if (shortLinkUrl != null && allowAsync) {
            dispatchAsync(
                { resolveShortLink(shortLinkUrl) },
                { resolvedUrl -> finishWithLocation(applyResolvedShortLink(resolvedLocation, resolvedUrl)) }
            )
        } else {
            val parsedLocation = if (shortLinkUrl != null) {
                applyResolvedShortLink(resolvedLocation, resolveShortLink(shortLinkUrl))
            } else {
                resolvedLocation
            }
            finishWithLocation(parsedLocation)
        }
    }

    fun launchFromUi(
        url: String,
        configuredApp: TargetNavigationApp,
        eventName: String,
        showErrorToast: Boolean = true
    ): LaunchResult {
        var syncResult: LaunchResult? = null
        launchFromUiInternal(
            url = url,
            configuredApp = configuredApp,
            eventName = eventName,
            showErrorToast = showErrorToast,
            allowAsync = false
        ) { syncResult = it }
        return syncResult ?: LaunchResult(launched = false, effectiveTargetApp = configuredApp)
    }

    fun launchFromUiAsync(
        url: String,
        configuredApp: TargetNavigationApp,
        eventName: String,
        showErrorToast: Boolean = true,
        onComplete: (LaunchResult) -> Unit = {}
    ) {
        launchFromUiInternal(
            url = url,
            configuredApp = configuredApp,
            eventName = eventName,
            showErrorToast = showErrorToast,
            allowAsync = true,
            onComplete = onComplete
        )
    }

    private fun launchFromUiInternal(
        url: String,
        configuredApp: TargetNavigationApp,
        eventName: String,
        showErrorToast: Boolean,
        allowAsync: Boolean,
        onComplete: (LaunchResult) -> Unit
    ) {
        val resolved = UniversalMapParser.resolve(url)
        val sourceService = resolved.analyticsId
        val effectiveTarget = resolveEffectiveTargetApp(
            configuredApp = configuredApp,
            sourceService = sourceService,
            showToastOnFallback = true
        )

        fun finishWithLocation(parsed: ParsedLocation) {
            trackEvent(eventName, mapOf(
                "source_service" to sourceService,
                "target_app" to effectiveTarget.name.lowercase()
            ))

            val sourceUri = runCatching { Uri.parse(url.trim()) }.getOrNull()
            val result = launchWithFallback(
                parsedLocation = parsed,
                effectiveTargetApp = effectiveTarget,
                sourceUri = sourceUri,
                sourceService = sourceService,
                showSuccessToast = false
            )

            if (!result.launched && showErrorToast) {
                system.showToast(currentStrings().targetAppOpenError, longDuration = false)
            }
            onComplete(result)
        }

        val shortLinkUrl = shortLinkToResolve(resolved.location, effectiveTarget)
        if (shortLinkUrl != null && allowAsync) {
            dispatchAsync(
                { resolveShortLink(shortLinkUrl) },
                { resolvedUrl -> finishWithLocation(applyResolvedShortLink(resolved.location, resolvedUrl)) }
            )
        } else {
            val parsed = if (shortLinkUrl != null) {
                applyResolvedShortLink(resolved.location, resolveShortLink(shortLinkUrl))
            } else {
                resolved.location
            }
            finishWithLocation(parsed)
        }
    }

    private fun shortLinkToResolve(
        location: ParsedLocation,
        effectiveTargetApp: TargetNavigationApp
    ): String? {
        if (!isShortLinkResolutionSupported) return null
        if (location !is ParsedLocation.WebFallback) return null
        val isResolvableShortLink = GoogleMapsParser.isShortLink(location.fallbackUrl) ||
            AppleMapsParser.isShortLink(location.fallbackUrl) ||
            MapyMapsParser.isShortLink(location.fallbackUrl)
        if (!isResolvableShortLink) return null
        if (NavigationIntentBuilder.canTargetResolveWebFallbackNatively(effectiveTargetApp, location.fallbackUrl)) {
            return null
        }
        return location.fallbackUrl
    }

    /**
     * Re-parses a resolved short-link destination into coordinates, search query, navigation,
     * or directions. Falls back to [originalLocation] when resolution failed or yielded no
     * structured destination.
     */
    private fun applyResolvedShortLink(
        originalLocation: ParsedLocation,
        resolvedUrl: String?
    ): ParsedLocation {
        if (resolvedUrl == null) return originalLocation
        val reparsed = UniversalMapParser.resolve(resolvedUrl)
        if (!reparsed.isSupported) return originalLocation

        return when (val resolvedLocation = reparsed.location) {
            is ParsedLocation.Coordinates,
            is ParsedLocation.SearchQuery,
            is ParsedLocation.Navigation,
            is ParsedLocation.Directions -> resolvedLocation
            else -> originalLocation
        }
    }

    private fun resolveEffectiveTargetApp(
        configuredApp: TargetNavigationApp,
        sourceService: String?,
        showToastOnFallback: Boolean
    ): TargetNavigationApp {
        if (system.isAppInstalled(configuredApp)) {
            return configuredApp
        }

        val fallback = if (system.isAppInstalled(TargetNavigationApp.GOOGLE_MAPS)) {
            TargetNavigationApp.GOOGLE_MAPS
        } else {
            TargetNavigationApp.SYSTEM_PICKER
        }

        if (showToastOnFallback) {
            showFallbackToast(configuredApp, fallback)
        }

        if (sourceService != null) {
            trackEvent("redirect_fallback", mapOf(
                "configured_app" to configuredApp.name.lowercase(),
                "fallback_app" to fallback.name.lowercase(),
                "source_service" to sourceService,
                "reason" to "configured_app_not_installed"
            ))
        }
        return fallback
    }

    private fun launchWithFallback(
        parsedLocation: ParsedLocation,
        effectiveTargetApp: TargetNavigationApp,
        sourceUri: Uri?,
        sourceService: String?,
        showSuccessToast: Boolean
    ): LaunchResult {
        if (parsedLocation is ParsedLocation.WebFallback &&
            !NavigationIntentBuilder.canTargetResolveWebFallbackNatively(effectiveTargetApp, parsedLocation.fallbackUrl)
        ) {
            if (sourceService != null) {
                trackEvent("redirect_fallback", mapOf(
                    "target_app" to effectiveTargetApp.name.lowercase(),
                    "source_service" to sourceService,
                    "reason" to "web_fallback_browser"
                ))
            }
            val webUri = runCatching { Uri.parse(parsedLocation.fallbackUrl) }.getOrNull() ?: sourceUri
            val forwarded = if (webUri != null) forwardOriginalUrl(webUri) else false
            return LaunchResult(launched = forwarded, effectiveTargetApp = effectiveTargetApp)
        }

        val targetIntent = system.buildTargetIntent(parsedLocation, effectiveTargetApp)

        return try {
            system.startActivity(targetIntent)
            if (showSuccessToast) {
                showRedirectToast(effectiveTargetApp)
            }
            LaunchResult(launched = true, effectiveTargetApp = effectiveTargetApp)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Target app activity not found for ${effectiveTargetApp.name}", e)
            if (sourceService != null) {
                trackEvent("redirect_fallback", mapOf(
                    "target_app" to effectiveTargetApp.name.lowercase(),
                    "source_service" to sourceService,
                    "reason" to "app_not_installed"
                ))
            }
            val fallbackLaunched = handleTargetNotFoundFallback(effectiveTargetApp, sourceUri, parsedLocation)
            LaunchResult(launched = fallbackLaunched, effectiveTargetApp = effectiveTargetApp)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch target intent for ${effectiveTargetApp.name}", e)
            if (sourceService != null) {
                trackEvent("redirect_fallback", mapOf(
                    "target_app" to effectiveTargetApp.name.lowercase(),
                    "source_service" to sourceService,
                    "reason" to e.javaClass.simpleName
                ))
            }
            val forwarded = if (sourceUri != null) forwardOriginalUrl(sourceUri) else false
            LaunchResult(launched = forwarded, effectiveTargetApp = effectiveTargetApp)
        }
    }

    private fun handleTargetNotFoundFallback(
        targetApp: TargetNavigationApp,
        dataUri: Uri?,
        parsedLocation: ParsedLocation
    ): Boolean {
        if (parsedLocation !is ParsedLocation.WebFallback) {
            try {
                val geoUriString = NavigationIntentBuilder.buildGenericGeoUriString(parsedLocation)
                if (system.hasExternalGeoHandlers(geoUriString)) {
                    system.startActivity(system.buildChooserIntent(parsedLocation))
                    return true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to launch generic chooser intent", e)
            }

            if (targetApp == TargetNavigationApp.WAZE) {
                try {
                    val wazeWebUri = Uri.parse(NavigationIntentBuilder.buildWazeWebFallbackUriString(parsedLocation))
                    if (forwardOriginalUrl(wazeWebUri)) {
                        return true
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to launch Waze web fallback", e)
                }
            }
        }

        val fallbackUri = (parsedLocation as? ParsedLocation.WebFallback)
            ?.let { runCatching { Uri.parse(it.fallbackUrl) }.getOrNull() }
            ?: dataUri
        return if (fallbackUri != null) forwardOriginalUrl(fallbackUri) else false
    }

    private fun forwardOriginalUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            Log.w(TAG, "Refusing to forward non-web URI with scheme: ${uri.scheme}")
            return false
        }

        val browserPackage = system.resolveDefaultBrowserPackage()
        if (browserPackage != null) {
            val targetIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                setPackage(browserPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                system.startActivity(targetIntent)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to launch browser with package $browserPackage", e)
            }
        }

        return try {
            val selectorIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_BROWSER)
            }
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                selector = selectorIntent
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            system.startActivity(browserIntent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch browser selector intent", e)
            false
        }
    }

    private fun currentStrings(): Strings.AppStrings {
        val langCode = Strings.resolveLanguage(repository.preferences.value.language)
        return Strings.getStrings(langCode)
    }

    private fun showFallbackToast(
        configuredApp: TargetNavigationApp,
        fallbackApp: TargetNavigationApp
    ) {
        val s = currentStrings()
        val fallbackName = if (fallbackApp.isSystemPicker) s.targetAppAlwaysAsk else fallbackApp.displayName
        val msg = s.targetAppFallbackOpened.format(configuredApp.displayName, fallbackName)
        system.showToast(msg, longDuration = true)
    }

    private fun showRedirectToast(targetApp: TargetNavigationApp) {
        val s = currentStrings()
        val appName = if (targetApp.isSystemPicker) s.targetAppAlwaysAsk else targetApp.displayName
        val msg = s.redirectingToApp.format(appName)
        system.showToast(msg, longDuration = false)
    }

    private fun locationTypeName(location: ParsedLocation): String = when (location) {
        is ParsedLocation.Coordinates -> "coordinates"
        is ParsedLocation.SearchQuery -> "search_query"
        is ParsedLocation.Navigation -> "navigation"
        is ParsedLocation.Directions -> "directions"
        is ParsedLocation.WebFallback -> "web_fallback"
        is ParsedLocation.Home -> "home"
    }

    companion object {
        private const val TAG = "MapFlip"

        fun create(context: Context): NavigationLauncher {
            val mainHandler = Handler(Looper.getMainLooper())
            return NavigationLauncher(
                repository = PreferencesRepository.getInstance(context),
                system = AndroidSystemLauncherPort(context),
                resolveShortLink = GoogleMapsShortLinkResolver::resolve,
                isShortLinkResolutionSupported = GoogleMapsShortLinkResolver.isSupported,
                dispatchAsync = { work, onResult ->
                    Thread({
                        val result = work()
                        mainHandler.post { onResult(result) }
                    }, "MapFlipShortLinkDispatch").apply {
                        isDaemon = true
                        start()
                    }
                }
            )
        }
    }
}
