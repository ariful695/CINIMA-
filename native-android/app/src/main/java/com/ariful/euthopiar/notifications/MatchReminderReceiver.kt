package com.ariful.euthopiar.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ariful.euthopiar.MainActivity
import com.ariful.euthopiar.NativePlayerActivity
import com.ariful.euthopiar.data.AppPreferences
import com.ariful.euthopiar.data.LiveEventItem
import kotlin.math.abs

class MatchReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getStringExtra(EXTRA_EVENT_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_EVENT_TITLE).orEmpty().ifBlank { "Live Match Starting Soon" }
        val league = intent.getStringExtra(EXTRA_EVENT_LEAGUE).orEmpty()
        val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
        val streamFormat = intent.getStringExtra(EXTRA_STREAM_FORMAT).orEmpty()
        val startMs = intent.getLongExtra(EXTRA_START_MS, 0L)

        // Clean up stored reminder flag once fired
        if (eventId.isNotBlank()) {
            runCatching { AppPreferences(context).removeRemindedMatchId(eventId) }
        }

        ensureChannel(context)

        val tapIntent = if (streamUrl.isNotBlank()) {
            Intent(context, NativePlayerActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("EXTRA_URL", streamUrl)
                putExtra("EXTRA_TITLE", title)
                putExtra("EXTRA_FORMAT", streamFormat)
                putExtra("EXTRA_IS_LIVE", true)
                putExtra("EXTRA_LIVE_EVENT_ID", eventId)
                putExtra("EXTRA_LIVE_LEAGUE", league)
                putExtra("EXTRA_LIVE_START_MS", startMs)
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_LIVE_TAB, true)
                putExtra(EXTRA_EVENT_ID, eventId)
            }
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentPi = PendingIntent.getActivity(
            context,
            requestCodeFor(eventId),
            tapIntent,
            pendingFlags
        )

        val minsLeft = if (startMs > System.currentTimeMillis()) {
            ((startMs - System.currentTimeMillis()) / 60_000L).coerceIn(1L, 60L)
        } else {
            0L
        }
        val bodyText = buildString {
            if (league.isNotBlank()) append("$league · ")
            if (minsLeft > 0L) append("Starts in ${minsLeft}m — tap to watch live")
            else append("Starting now — tap to watch live")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                NotificationManagerCompat.from(context).notify(requestCodeFor(eventId), notification)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "match_reminders"
        const val EXTRA_EVENT_ID = "reminder_event_id"
        const val EXTRA_EVENT_TITLE = "reminder_event_title"
        const val EXTRA_EVENT_LEAGUE = "reminder_event_league"
        const val EXTRA_STREAM_URL = "reminder_stream_url"
        const val EXTRA_STREAM_FORMAT = "reminder_stream_format"
        const val EXTRA_START_MS = "reminder_start_ms"
        const val EXTRA_OPEN_LIVE_TAB = "EXTRA_OPEN_LIVE_TAB"
        private const val LEAD_TIME_MS = 10L * 60L * 1000L

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Match Kickoff Reminders",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Alerts 10 minutes before your saved live matches start."
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        private fun requestCodeFor(eventId: String): Int =
            71_000 + (abs(eventId.hashCode()) % 20_000)

        /**
         * Schedules a local reminder 10 minutes before [event.startTimeMs].
         * Returns the epoch trigger millis if scheduled, or null if the match already started.
         */
        fun scheduleReminder(context: Context, event: LiveEventItem): Long? {
            if (event.id.isBlank() || event.startTimeMs <= 0L) return null
            val now = System.currentTimeMillis()
            if (event.startTimeMs <= now + 5_000L) return null

            ensureChannel(context)
            val triggerAtMs = (event.startTimeMs - LEAD_TIME_MS).coerceAtLeast(now + 10_000L)
            val primaryCh = event.channels.firstOrNull { it.streamUrl.isNotBlank() }
            val resolvedStreamUrl = primaryCh?.streamUrl?.takeIf { it.isNotBlank() } ?: event.streamUrl.orEmpty()

            val intent = Intent(context, MatchReminderReceiver::class.java).apply {
                putExtra(EXTRA_EVENT_ID, event.id)
                putExtra(EXTRA_EVENT_TITLE, event.title.ifBlank { "${event.teamA} vs ${event.teamB}".trim() })
                putExtra(EXTRA_EVENT_LEAGUE, event.league.ifBlank { event.category })
                putExtra(EXTRA_STREAM_URL, resolvedStreamUrl)
                putExtra(EXTRA_STREAM_FORMAT, primaryCh?.format.orEmpty())
                putExtra(EXTRA_START_MS, event.startTimeMs)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCodeFor(event.id),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }.onFailure {
                runCatching { am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi) }
            }
            return triggerAtMs
        }

        fun cancelReminder(context: Context, eventId: String) {
            if (eventId.isBlank()) return
            val intent = Intent(context, MatchReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                requestCodeFor(eventId),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                runCatching { am?.cancel(pi) }
                pi.cancel()
            }
        }
    }
}
