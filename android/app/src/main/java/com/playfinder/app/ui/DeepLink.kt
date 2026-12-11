package com.playfinder.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

object DeepLink {
    const val BOOKING_URL = "https://www.lcsd.gov.hk/smartplay"

    fun bookingIntent(): Intent =
        Intent(Intent.ACTION_VIEW, BOOKING_URL.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun openInBrowser(context: Context) {
        // No browser installed must not crash the app.
        runCatching { context.startActivity(bookingIntent()) }
    }

    /** System share sheet (WhatsApp / Telegram / ...) for a text summary. */
    fun shareText(context: Context, text: String, chooserTitle: String) {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(share, chooserTitle))
        }
    }

    /** Copies [text] to the clipboard. Returns false if the platform refused. */
    fun copyText(context: Context, label: String, text: String): Boolean =
        runCatching {
            val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
}
