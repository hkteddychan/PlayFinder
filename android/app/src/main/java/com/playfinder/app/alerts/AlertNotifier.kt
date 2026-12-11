package com.playfinder.app.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.playfinder.app.MainActivity
import com.playfinder.app.R
import com.playfinder.app.ui.DeepLink
import com.playfinder.app.ui.DeepLinkContract

object AlertNotifier {
    private const val CHANNEL_ID = "playfinder_alerts"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = ctx.getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "放場通知", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    /**
     * Posts the notification. Returns false when it could not be posted (no
     * notification permission on API 33+, or the platform refused it), so the
     * caller can keep the release event instead of losing it.
     *
     * Tapping the notification deep-links into the home tab filtered to
     * [venue] (and [sport] when known); the action button opens the official
     * booking page directly. If the venue has since disappeared, the home
     * screen simply shows its empty state with a clear-filters action.
     */
    fun notifyRelease(
        ctx: Context,
        id: Int,
        title: String,
        text: String,
        venue: String? = null,
        sport: String? = null
    ): Boolean {
        ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return false

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val openApp = Intent(ctx, MainActivity::class.java).apply {
            // CLEAR_TOP + SINGLE_TOP deliver the extras to the running
            // activity via onNewIntent instead of stacking a second copy.
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(DeepLinkContract.EXTRA_TAB, DeepLinkContract.TAB_HOME)
            venue?.takeIf { it.isNotBlank() }
                ?.let { putExtra(DeepLinkContract.EXTRA_VENUE, it) }
            sport?.takeIf { it.isNotBlank() }
                ?.let { putExtra(DeepLinkContract.EXTRA_SPORT, it) }
        }
        // Request code is the per-session notification id: PendingIntent
        // identity ignores extras, so distinct sessions need distinct codes
        // or a later notification would reuse the first one's venue.
        val contentIntent = PendingIntent.getActivity(ctx, id, openApp, flags)
        val bookingIntent =
            PendingIntent.getActivity(ctx, id, DeepLink.bookingIntent(), flags)

        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, ctx.getString(R.string.action_open_booking), bookingIntent)
            .build()
        return runCatching {
            NotificationManagerCompat.from(ctx).notify(id, n)
            true
        }.getOrDefault(false)
    }
}
