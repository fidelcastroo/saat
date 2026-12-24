package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmItem
import com.example.data.PomodoroMode
import com.example.data.RingKind
import com.example.receiver.AlarmReceiver
import java.time.ZonedDateTime

object AlarmScheduler {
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

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm)
            return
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
        setAlarmClockSafe(context, alarm.requestCode, triggerAtMillis, intent)
    }

    fun cancelAlarm(context: Context, alarm: AlarmItem) {
        cancelRequest(context, alarm.requestCode)
        cancelRequest(context, alarm.requestCode + SNOOZE_REQUEST_CODE_OFFSET)
    }

    fun scheduleSnooze(context: Context, alarm: AlarmItem, minutes: Int = 10) {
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
        setAlarmClockSafe(context, snoozeRequestCode, triggerAtMillis, intent)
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
        val subtitle = if (mode == PomodoroMode.FOCUS && taskName.isNotBlank()) {
            taskName
        } else {
            when (mode) {
                PomodoroMode.FOCUS -> "Odak modu"
                PomodoroMode.SHORT_BREAK -> "Kısa mola"
                PomodoroMode.LONG_BREAK -> "Uzun mola"
            }
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_KIND, kind.name)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_SUBTITLE, subtitle)
            putExtra(EXTRA_SOUND_URI, soundUri)
            putExtra(EXTRA_RING_ID, "pomodoro_${mode.name}")
        }
        setAlarmClockSafe(context, REQ_POMODORO, triggerAtWallMillis, intent)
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
        setAlarmClockSafe(context, REQ_TIMER, triggerAtWallMillis, intent)
    }

    fun cancelTimer(context: Context) {
        cancelRequest(context, REQ_TIMER)
    }

    private fun setAlarmClockSafe(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        receiverIntent: Intent,
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
        runCatching {
            am.setAlarmClock(clockInfo, pendingIntent)
        }.onFailure {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }.onFailure {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }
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
        }
    }
}
