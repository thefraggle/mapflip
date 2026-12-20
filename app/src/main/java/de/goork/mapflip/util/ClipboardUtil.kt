package de.goork.mapflip.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log

object ClipboardUtil {
    fun getClipboardTextSafely(context: Context): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = clipboard?.takeIf { it.hasPrimaryClip() }?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val item = clip.getItemAt(0) ?: return null
                item.text?.toString()?.takeIf { it.isNotBlank() }
                    ?: item.uri?.toString()?.takeIf { it.isNotBlank() }
                    ?: item.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } catch (e: Exception) {
            Log.d("MapFlip", "Clipboard read unavailable", e)
            null
        }
    }

    fun copyToClipboard(context: Context, text: String, label: String = "MapFlip"): Boolean {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText(label, text)
            clipboard?.setPrimaryClip(clip)
            true
        } catch (e: Exception) {
            Log.d("MapFlip", "Clipboard write unavailable", e)
            false
        }
    }
}
