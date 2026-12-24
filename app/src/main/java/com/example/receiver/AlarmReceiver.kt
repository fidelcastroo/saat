package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.data.RingKind
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.service.AlarmForegroundService
import com.example.system.AlarmScheduler
import com.example.system.FocusGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "saat:alarm_receiver_wakelock",
        )
        runCatching { wakeLock?.acquire(10_000L) }

        val kindName = intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: RingKind.ALARM.name
        val kind = runCatching { RingKind.valueOf(kindName) }.getOrDefault(RingKind.ALARM)
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE).orEmpty()
        val subtitle = intent.getStringExtra(AlarmScheduler.EXTRA_SUBTITLE).orEmpty()
        val soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI).orEmpty()
        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID)
        val ringId = intent.getStringExtra(AlarmScheduler.EXTRA_RING_ID) ?: "${kind.name}_${System.currentTimeMillis()}"
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

        // Rule 6: Only adjust DND if Pomodoro focus blocking is actually active right now.
        // Alarm, Timer, Stopwatch, and Breaks NEVER enable or modify DND on their own.
        if (FocusGuard.isFocusBlockActive(context)) {
            FocusGuard.allowAlarmsTemporarily(context)
        }

        val serviceIntent = Intent(context, AlarmForegroundService::class.java).apply {
            action = AlarmForegroundService.ACTION_TRIGGER
            putExtra(AlarmForegroundService.EXTRA_KIND, kind.name)
            putExtra(AlarmForegroundService.EXTRA_TITLE, title)
            putExtra(AlarmForegroundService.EXTRA_SUBTITLE, subtitle)
            putExtra(AlarmForegroundService.EXTRA_SOUND_URI, soundUri)
            putExtra(AlarmForegroundService.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmForegroundService.EXTRA_RING_ID, ringId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Direct-Boot safe: SaatRepository reads/writes DE mirror when locked.
                val repo = SaatRepository(context)
                val snap = repo.loadSnapshot()
                when (kind) {
                    RingKind.ALARM -> {
                        if (!isSnooze && !alarmId.isNullOrBlank()) {
                            val alarm = snap.alarms.find { it.id == alarmId }
                            if (alarm != null) {
                                if (alarm.daysOfWeek.isEmpty()) {
                                    val updated = snap.alarms.map {
                                        if (it.id == alarmId) it.copy(enabled = false) else it
                                    }
                                    repo.saveAlarms(updated)
                                } else {
                                    AlarmScheduler.scheduleAlarm(context, alarm)
                                }
                            }
                        }
                    }

                    RingKind.POMODORO_FOCUS, RingKind.POMODORO_BREAK -> {
                        repo.savePomodoro(
                            snap.pomodoro.copy(
                                status = RunStatus.RINGING,
                                remainingMillis = 0L,
                            )
                        )
                    }

                    RingKind.TIMER -> {
                        repo.saveTimer(
                            snap.timer.copy(
                                status = RunStatus.RINGING,
                                remainingMillis = 0L,
                            )
                        )
                    }
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }
}
