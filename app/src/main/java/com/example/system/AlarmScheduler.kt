package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmItem
import com.example.data.PomodoroMode
import com.example.data.RingKind
import com.example.data.SaatTab
import com.example.receiver.AlarmReceiver
import java.time.ZonedDateTime

object AlarmScheduler {
    private const val TAG = "AlarmRing"

    const val REQ_POMODORO = 200_001
    const val REQ_TIMER = 200_002
    // Dedicated offset so snoozing never overwrites a repeating alarm's PendingIntent.
    const val SNOOZE_REQUEST_CODE_OFFSET = 100_000

    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_SUBTITLE = "extra_subtitle"
    const val EXTRA_SOUND_URI = "extra_sound_uri"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_RING_ID = "extra_ring_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"

    /**
     * Schedules an alarm strictly via AlarmManager.setAlarmClock().
     * Returns the exact triggerAtWallMillis used for setAlarmClock() or null if disabled/failed.
     */
    fun scheduleAlarm(context: Context, alarm: AlarmItem): Long? {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm)
            return null
        }
        val triggerAtMillis = computeNextAlarmTrigger(alarm, ZonedDateTime.now()).toInstant().toEpochMilli()
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_KIND, RingKind.ALARM.name)
            putExtra(EXTRA_TITLE, alarm.label.ifBlank { context.getString(R.string.alarm_default_label) })
            putExtra(EXTRA_SUBTITLE, formatAlarmTime(alarm.hour, alarm.minute))
            putExtra(EXTRA_SOUND_URI, alarm.soundUri)
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_RING_ID, "alarm_${alarm.id}")
            putExtra(EXTRA_IS_SNOOZE, false)
        }
        val ok = setAlarmClockOnly(context, alarm.requestCode, triggerAtMillis, intent, SaatTab.ALARM)
        return if (ok) triggerAtMillis else null
    }

    fun cancelAlarm(context: Context, alarm: AlarmItem) {
        cancelRequest(context, alarm.requestCode)
        cancelRequest(context, alarm.requestCode + SNOOZE_REQUEST_CODE_OFFSET)
    }

    fun scheduleSnooze(context: Context, alarm: AlarmItem, minutes: Int = 10): Long? {
        val triggerAtMillis = System.currentTimeMillis() + minutes * 60_000L
        val snoozeRequestCode = alarm.requestCode + SNOOZE_REQUEST_CODE_OFFSET
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_KIND, RingKind.ALARM.name)
            putExtra(EXTRA_TITLE, alarm.label.ifBlank { context.getString(R.string.alarm_default_label) })
            putExtra(EXTRA_SUBTITLE, "Ertelendi ($minutes dk)")
            putExtra(EXTRA_SOUND_URI, alarm.soundUri)
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_RING_ID, "snooze_${alarm.id}")
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val ok = setAlarmClockOnly(context, snoozeRequestCode, triggerAtMillis, intent, SaatTab.ALARM)
        return if (ok) triggerAtMillis else null
    }

    fun schedulePomodoro(
        context: Context,
        mode: PomodoroMode,
        triggerAtWallMillis: Long,
        taskName: String,
        soundUri: String,
    ) {
        val (kind, title) = when (mode) {
            PomodoroMode.FOCUS -> RingKind.POMODORO_FOCUS to context.getString(R.string.ring_pomodoro_focus_done)
            PomodoroMode.SHORT_BREAK -> RingKind.POMODORO_BREAK to context.getString(R.string.ring_pomodoro_short_done)
            PomodoroMode.LONG_BREAK -> RingKind.POMODORO_BREAK to context.getString(R.string.ring_pomodoro_long_done)
        }
        // When task note is empty/deleted, show "Odak oturumu tamamlandı" instead of blank text.
        val subtitle = when (mode) {
            PomodoroMode.FOCUS -> taskName.trim().ifBlank { context.getString(R.string.ring_pomodoro_focus_done) }
            PomodoroMode.SHORT_BREAK -> "Kısa mola"
            PomodoroMode.LONG_BREAK -> "Uzun mola"
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_KIND, kind.name)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SUBTITLE, subtitle)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_RING_ID, "pomodoro_${mode.name}")
        }
        setAlarmClockOnly(context, REQ_POMODORO, triggerAtWallMillis, intent, SaatTab.POMODORO)
    }

    fun cancelPomodoro(context: Context) {
        cancelRequest(context, REQ_POMODORO)
    }

    fun scheduleTimer(context: Context, triggerAtWallMillis: Long, soundUri: String) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_KIND, RingKind.TIMER.name)
            putExtra(EXTRA_TITLE, context.getString(R.string.ring_timer_done))
            putExtra(EXTRA_SUBTITLE, context.getString(R.string.timer_title))
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_RING_ID, "timer_main")
        }
        setAlarmClockOnly(context, REQ_TIMER, triggerAtWallMillis, intent, SaatTab.TIMER)
    }

    fun cancelTimer(context: Context) {
        cancelRequest(context, REQ_TIMER)
    }

    private fun setAlarmClockOnly(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        receiverIntent: Intent,
        targetTab: SaatTab,
    ): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showActivityIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, targetTab.name)
        }
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            showActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
        return runCatching {
            am.setAlarmClock(clockInfo, pendingIntent)
            Log.i(TAG, "setAlarmClock scheduled req=$requestCode tab=$targetTab at=$triggerAtMillis")
            true
        }.onFailure { err ->
            Log.e(TAG, "setAlarmClock FAILED req=$requestCode tab=$targetTab: ${err.message}", err)
        }.getOrDefault(false)
    }

    private fun cancelRequest(context: Context, requestCode: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            am.cancel(pendingIntent)
            pendingIntent.cancel()
            Log.i(TAG, "Alarm cancelled req=$requestCode")
        }
    }
}
