package de.goork.mapflip.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import de.goork.mapflip.MainActivity
import de.goork.mapflip.analytics.Analytics
import de.goork.mapflip.data.PreferencesRepository
import de.goork.mapflip.ui.Strings
import de.goork.mapflip.util.DomainVerificationChecker
import de.goork.mapflip.util.DomainVerificationHelper

class MapFlipTileService : TileService() {

    private val repository by lazy { PreferencesRepository.getInstance(applicationContext) }
    internal var domainCheckerProvider: (Context) -> DomainVerificationChecker = {
        DomainVerificationHelper.create(it)
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val checker = domainCheckerProvider(this)
        val linksEnabled = checker.checkLinksEnabled(packageName)

        if (linksEnabled == false) {
            Analytics.trackEvent("tile_clicked", mapOf("action" to "open_settings_setup"))
            val mainFallback = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val candidates = checker.buildLinkSettingsIntents(packageName, newTask = true) + mainFallback
            candidates.firstOrNull { launchIntent(it) }
            return
        }

        val currentlyPaused = repository.isCurrentlyPaused()
        if (currentlyPaused) {
            Analytics.trackEvent("tile_clicked", mapOf("action" to "unpause"))
            repository.unpause()
            updateTileState()
        } else {
            Analytics.trackEvent("tile_clicked", mapOf("action" to "open_pause_dialog"))
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("show_pause_dialog", true)
            }
            launchIntent(intent)
        }
    }

    private fun launchIntent(intent: Intent): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                @SuppressLint("StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(intent)
            }
            true
        } catch (e: Exception) {
            Log.w("MapFlip", "Failed to launch intent from QS tile", e)
            false
        }
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val currentlyPaused = repository.isCurrentlyPaused()
        val langPref = repository.getLanguage()
        val langCode = Strings.resolveLanguage(langPref)
        val s = Strings.getStrings(langCode)
        val linksEnabled = domainCheckerProvider(this).checkLinksEnabled(packageName)

        tile.label = s.headline

        if (linksEnabled == false) {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = s.tileSetupRequired
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tile.stateDescription = s.tileSetupRequired
            }
        } else if (currentlyPaused) {
            tile.state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val pausedUntil = repository.preferences.value.pausedUntilTimestamp
                if (pausedUntil > 0L) {
                    val timeStr = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(pausedUntil))
                    tile.subtitle = "${s.statusPaused} ($timeStr)"
                } else {
                    tile.subtitle = s.statusPaused
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tile.stateDescription = s.statusPaused
            }
        } else {
            tile.state = Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = s.statusActive
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tile.stateDescription = s.statusActive
            }
        }
        tile.updateTile()
    }
}
