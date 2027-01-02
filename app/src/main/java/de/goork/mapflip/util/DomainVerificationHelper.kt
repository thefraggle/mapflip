package de.goork.mapflip.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

data class DomainStatusInfo(
    val totalHosts: Int,
    val enabledHosts: Int,
    val unverifiedHosts: List<String>,
    val isFullyEnabled: Boolean,
    val isPartiallyEnabled: Boolean
) {
    val hasEnabledLinks: Boolean get() = enabledHosts > 0
}

/**
 * Snapshot of Android's domain verification state decoupled from framework classes for testing.
 */
data class RawDomainUserState(
    val isLinkHandlingAllowed: Boolean,
    val hostToStateMap: Map<String, Int>
)

/**
 * Seam for reading Android domain verification state across production and in-memory test adapters.
 */
fun interface DomainVerificationPort {
    fun readUserState(packageName: String): RawDomainUserState?
}

internal class AndroidDomainVerificationPort(private val context: Context) : DomainVerificationPort {
    override fun readUserState(packageName: String): RawDomainUserState? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val manager = context.getSystemService(DomainVerificationManager::class.java) ?: return null
        val userState = manager.getDomainVerificationUserState(packageName) ?: return null
        return RawDomainUserState(
            isLinkHandlingAllowed = userState.isLinkHandlingAllowed,
            hostToStateMap = userState.hostToStateMap
        )
    }
}

/**
 * Evaluates domain link enablement and constructs ordered Android settings intent fallbacks.
 */
class DomainVerificationChecker(
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val port: DomainVerificationPort
) {
    fun getDomainStatus(packageName: String): DomainStatusInfo? {
        if (sdkInt < Build.VERSION_CODES.S) return null
        return try {
            val userState = port.readUserState(packageName) ?: return null
            val hostMap = userState.hostToStateMap
            val total = hostMap.size
            if (total == 0) return null

            if (!userState.isLinkHandlingAllowed) {
                return DomainStatusInfo(
                    totalHosts = total,
                    enabledHosts = 0,
                    unverifiedHosts = hostMap.keys.toList(),
                    isFullyEnabled = false,
                    isPartiallyEnabled = false
                )
            }

            val unverified = hostMap.filter { (_, state) ->
                state != DomainVerificationUserState.DOMAIN_STATE_SELECTED &&
                    state != DomainVerificationUserState.DOMAIN_STATE_VERIFIED
            }.keys.toList()

            val enabled = total - unverified.size
            DomainStatusInfo(
                totalHosts = total,
                enabledHosts = enabled,
                unverifiedHosts = unverified,
                isFullyEnabled = unverified.isEmpty(),
                isPartiallyEnabled = enabled > 0 && unverified.isNotEmpty()
            )
        } catch (e: Exception) {
            Log.w("MapFlip", "Failed to read domain verification user state", e)
            null
        }
    }

    fun checkLinksEnabled(packageName: String): Boolean? = getDomainStatus(packageName)?.hasEnabledLinks

    fun buildLinkSettingsIntents(packageName: String, newTask: Boolean = false): List<Intent> {
        val packageUri = Uri.parse("package:$packageName")
        val actions = if (sdkInt >= Build.VERSION_CODES.S) {
            listOf(
                Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            )
        } else {
            listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }
        return actions.map { action ->
            Intent(action, packageUri).apply {
                if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun openLinkSettings(context: Context): Boolean {
        val intents = buildLinkSettingsIntents(
            packageName = context.packageName,
            newTask = context !is Activity
        )
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return true
            } catch (e: Exception) {
                Log.w("MapFlip", "Failed to open settings intent ${intent.action}", e)
            }
        }
        return false
    }
}

object DomainVerificationHelper {
    fun create(context: Context): DomainVerificationChecker =
        DomainVerificationChecker(port = AndroidDomainVerificationPort(context))

    /**
     * Detailed status of supported web links on Android 12+ (API 31+).
     * Returns null on pre-Android 12 devices.
     */
    fun getDomainStatus(context: Context): DomainStatusInfo? =
        create(context).getDomainStatus(context.packageName)

    /**
     * Checks if the user has enabled supported web links for MapFlip in Android system settings.
     * Returns true if links are verified/selected, false if not, or null on pre-Android 12 devices.
     */
    fun checkLinksEnabled(context: Context): Boolean? =
        create(context).checkLinksEnabled(context.packageName)

    /**
     * Opens the app's Open-by-default settings (API 31+) with fallback to App Details settings.
     */
    fun openLinkSettings(context: Context): Boolean =
        create(context).openLinkSettings(context)
}
