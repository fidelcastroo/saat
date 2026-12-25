package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.RingKind
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.service.AlarmForegroundService
import com.example.system.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        // Acquire shared 60s handoff WakeLock immediately; AlarmForegroundService releases it
        // ONLY after acquiring its own serviceWakeLock so CPU never sleeps in between.
        AlarmForegroundService.acquireHandoffWakeLock(context)

        val kindName = intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: RingKind.ALARM.name
        val kind = runCatching { RingKind.valueOf(kindName) }.getOrDefault(RingKind.ALARM)
        val title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE).orEmpty()
        val subtitle = intent.getStringExtra(AlarmScheduler.EXTRA_SUBTITLE).orEmpty()
        val soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_SOUND_URI).orEmpty()
        val alarmId = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_ID)
        val ringId = intent.getStringExtra(AlarmScheduler.EXTRA_RING_ID) ?: "${kind.name}_${System.currentTimeMillis()}"
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

        Log.i(TAG, "onReceive kind=$kind ringId=$ringId alarmId=$alarmId isSnooze=$isSnooze")

        val appCtx = context.applicationContext
        try {
            val serviceIntent = Intent(appCtx, AlarmForegroundService::class.java).apply {
                action = AlarmForegroundService.ACTION_TRIGGER
                putExtra(AlarmForegroundService.EXTRA_KIND, kind.name)
                putExtra(AlarmForegroundService.EXTRA_TITLE, title)
                putExtra(AlarmForegroundService.EXTRA_SUBTITLE, subtitle)
                putExtra(AlarmForegroundService.EXTRA_SOUND_URI, soundUri)
                putExtra(AlarmForegroundService.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmForegroundService.EXTRA_RING_ID, ringId)
            }
            // Start foreground service directly; FocusGuard.allowAlarmsTemporarily runs inside
            // AlarmForegroundService AFTER startForeground() and BEFORE MediaPlayer.start().
            ContextCompat.startForegroundService(appCtx, serviceIntent)
            Log.i(TAG, "startForegroundService requested for ringId=$ringId")
        } catch (err: Throwable) {
            Log.e(TAG, "startForegroundService FAILED for ringId=$ringId: ${err.message}", err)
            AlarmForegroundService.releaseHandoffWakeLock()
        } finally {
            // Finish goAsync() immediately after startForegroundService() to avoid ANR risk.
            pendingResult.finish()
        }

        // Persist one-shot disable / repeating reschedule / RINGING state asynchronously
        // under a brief scoped WakeLock so receiver never blocks or risks ANR.
        val pm = appCtx.getSystemService(PowerManager::class.java)
        val ioLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "saat:alarm_receiver_io")
        runCatching { ioLock?.acquire(10_000L) }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Direct-Boot safe: SaatRepository reads/writes DE mirror when locked.
                val repo = SaatRepository(appCtx)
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
                                    AlarmScheduler.scheduleAlarm(appCtx, alarm)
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
            } catch (err: Throwable) {
                Log.w(TAG, "Async receiver persistence failed: ${err.message}")
            } finally {
                runCatching {
                    if (ioLock?.isHeld == true) ioLock.release()
                }
            }
        }
    }

    companion object {
        private const val TAG = "AlarmRing"
    }
}
