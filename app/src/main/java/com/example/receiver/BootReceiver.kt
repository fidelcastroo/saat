package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.system.AlarmScheduler
import com.example.system.FocusGuard
import com.example.system.currentBootCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reschedules valid future alarms and reconciles timers safely across reboot,
 * package update, time/timezone changes, and exact-alarm permission changes.
 * Never starts a foreground service or forces ringing from boot context.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SaatRepository(context)
                val snap = repo.loadSnapshot()
                val nowWall = System.currentTimeMillis()
                val bootCount = currentBootCount(context)

                // Always reschedule enabled alarms cleanly for the next future occurrence.
                snap.alarms.filter { it.enabled }.forEach { alarm ->
                    AlarmScheduler.scheduleAlarm(context, alarm)
                }

                // Pomodoro: reschedule if still in the future; otherwise reset safely without forcing audio on boot.
                val p = snap.pomodoro
                if (p.status == RunStatus.RUNNING) {
                    if (p.targetEndWallMillis > nowWall + 1_000L) {
                        AlarmScheduler.schedulePomodoro(
                            context = context,
                            mode = p.mode,
                            triggerAtWallMillis = p.targetEndWallMillis,
                            taskName = p.taskName,
                            soundUri = p.soundUri,
                        )
                    } else {
                        FocusGuard.disableFocusSilence(context)
                        repo.savePomodoro(
                            p.copy(
                                status = RunStatus.IDLE,
                                remainingMillis = p.durationMillis,
                                targetEndElapsedMillis = 0L,
                                targetEndWallMillis = 0L,
                                keepBlockingWhenPaused = false,
                                focusBlockActive = false,
                            )
                        )
                    }
                } else if (p.status == RunStatus.IDLE || (p.status == RunStatus.PAUSED && !p.keepBlockingWhenPaused)) {
                    FocusGuard.disableFocusSilence(context)
                }

                // Timer: reschedule if still in the future; otherwise reset cleanly without forcing audio on boot.
                val t = snap.timer
                if (t.status == RunStatus.RUNNING) {
                    if (t.targetEndWallMillis > nowWall + 1_000L) {
                        AlarmScheduler.scheduleTimer(context, t.targetEndWallMillis, t.soundUri)
                    } else {
                        repo.saveTimer(
                            t.copy(
                                status = RunStatus.IDLE,
                                remainingMillis = t.selectedDurationMillis,
                                targetEndElapsedMillis = 0L,
                                targetEndWallMillis = 0L,
                            )
                        )
                    }
                }

                // Stopwatch: pause cleanly if device rebooted while running so negative values never appear.
                val sw = snap.stopwatch
                if (sw.status == RunStatus.RUNNING && sw.bootCount != bootCount) {
                    val delta = (nowWall - sw.runStartWallMillis).coerceAtLeast(0L)
                    repo.saveStopwatch(
                        sw.copy(
                            status = RunStatus.PAUSED,
                            accumulatedMillis = sw.accumulatedMillis + delta,
                            runStartElapsedMillis = 0L,
                            runStartWallMillis = 0L,
                            bootCount = bootCount,
                        )
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
