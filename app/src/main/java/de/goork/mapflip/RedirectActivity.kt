package de.goork.mapflip

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import de.goork.mapflip.navigation.NavigationLauncher
import de.goork.mapflip.parser.UniversalMapParser

/**
 * Transparent activity that silently intercepts and redirects supported map links,
 * coordinates, and Plus Codes to the user's preferred navigation app.
 *
 * If MapFlip is paused by the user, it forwards the original URL directly to a web browser.
 */
class RedirectActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val incomingUri = intent?.data
        val isShareSheet = intent?.action == Intent.ACTION_SEND
        val sharedText = if (isShareSheet) extractSharedText(intent) else null

        NavigationLauncher.create(this).redirectAsync(
            rawInput = sharedText,
            incomingUri = incomingUri,
            isShareSheet = isShareSheet
        ) {
            if (!isFinishing && !isDestroyed) {
                finish()
                suppressTransitionAnimation()
            }
        }
    }

    /**
     * Extracts shared text or non-local URIs from ACTION_SEND intents, including SpannableString
     * CharSequences and ClipData fallbacks used by browsers, mail clients, and messengers.
     */
    internal fun extractSharedText(intent: Intent?): String? {
        if (intent == null) return null
        val candidates = mutableListOf<String>()

        intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let { candidates.add(it) }

        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                val item = clip.getItemAt(i) ?: continue
                item.text?.toString()?.let { candidates.add(it) }
                item.uri?.takeIf { it.scheme?.lowercase() !in LOCAL_URI_SCHEMES }
                    ?.toString()?.let { candidates.add(it) }
            }
        }

        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        streamUri?.takeIf { it.scheme?.lowercase() !in LOCAL_URI_SCHEMES }
            ?.toString()?.let { candidates.add(it) }

        intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()?.let { candidates.add(it) }

        val nonBlank = candidates.map { it.trim() }.filter { it.isNotBlank() }
        return nonBlank.firstOrNull { UniversalMapParser.canParse(it) } ?: nonBlank.firstOrNull()
    }

    /** Suppress enter/exit animation so the redirect is invisible. */
    private fun suppressTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private companion object {
        val LOCAL_URI_SCHEMES = setOf("content", "file")
    }
}
