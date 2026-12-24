package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.data.SyncPrefs
import com.example.system.AlarmScheduler
import com.example.system.FocusGuard
import com.example.system.currentBootCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Direct-Boot aware receiver handling LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, USER_UNLOCKED,
 * MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED, and exact-alarm state changes.
 * Never touches CE DataStore while locked, never starts a foreground service, and never
 * forces ringing for expired timers on boot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val action = intent.action

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SaatRepository(context)
                if (action == Intent.ACTION_USER_UNLOCKED) {
                    repo.flushPendingDeChangesIfAny()
                }

                val snap = repo.loadSnapshot()
                val nowWall = System.currentTimeMillis()
                val bootCount = currentBootCount(context)

                // Always reschedule enabled alarms cleanly for the next future occurrence.
                snap.alarms.filter { it.enabled }.forEach { alarm ->
                    AlarmScheduler.scheduleAlarm(context, alarm)
                }

                // Pomodoro: reschedule if still in the future; otherwise reset safely.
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
                        if (FocusGuard.isFocusBlockActive(context)) {
                            FocusGuard.disableFocusSilence(context)
                        }
                        val nextDur = p.durationMillisFor(p.mode)
                        repo.savePomodoro(
                            p.copy(
                                status = RunStatus.IDLE,
                                durationMillis = nextDur,
                                remainingMillis = nextDur,
                                targetEndElapsedMillis = 0L,
                                targetEndWallMillis = 0L,
                                keepBlockingWhenPaused = false,
                                focusBlockActive = false,
                            )
                        )
                    }
                } else if (
                    (p.status == RunStatus.IDLE || (p.status == RunStatus.PAUSED && !p.keepBlockingWhenPaused)) &&
                    FocusGuard.isFocusBlockActive(context)
                ) {
                    FocusGuard.disableFocusSilence(context)
                }

                // Timer: reschedule if still in the future; otherwise reset cleanly without ringing.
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

                // Stopwatch: CE storage only (skipped safely while locked).
                if (SyncPrefs.isUserUnlocked(context)) {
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
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
