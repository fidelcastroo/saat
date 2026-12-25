package com.example.ui

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FullScreenAlarmActivity
import com.example.data.AlarmItem
import com.example.data.AppSnapshot
import com.example.data.LapEntry
import com.example.data.PomodoroMode
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.data.SaatTab
import com.example.data.SoundOption
import com.example.data.SyncPrefs
import com.example.data.WorldCity
import com.example.service.AlarmForegroundService
import com.example.system.AlarmScheduler
import com.example.system.FocusGuard
import com.example.system.FocusPermissionStatus
import com.example.R
import com.example.system.calculateStableAlarmRequestCode
import com.example.system.currentBootCount
import com.example.system.currentDateKey
import com.example.system.formatRemainingUntil
import com.example.system.listDeviceSounds
import com.example.system.resolveRemainingMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class ClockUiState(
    val selectedTab: SaatTab = SaatTab.CLOCK,
    val loaded: Boolean = false,
    val snapshot: AppSnapshot = AppSnapshot(),
    val showPauseBlockingDialog: Boolean = false,
    val showPermissionsDialog: Boolean = false,
    val permissionStatus: FocusPermissionStatus = FocusPermissionStatus(
        notificationsGranted = true,
        dndPolicyGranted = true,
        callScreeningRoleHeld = true,
        contactsGranted = true,
        fullScreenIntentGranted = true,
        exactAlarmGranted = true,
        batteryUnrestricted = true,
    ),
    val deviceSounds: List<SoundOption> = emptyList(),
)

class ClockViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val repository = SaatRepository(appContext)

    private val _uiState = MutableStateFlow(ClockUiState())
    val uiState: StateFlow<ClockUiState> = _uiState.asStateFlow()

    private val alarmMessageEvents = Channel<String>(Channel.CONFLATED)
    val alarmMessages = alarmMessageEvents.receiveAsFlow()

    private val latestMutationToken = AtomicLong(0L)

    init {
        AlarmForegroundService.ensureNotificationChannel(appContext)
        reloadFromStorage(reconcileFocus = true)
        observeServiceChanges()
    }

    private fun observeServiceChanges() {
        viewModelScope.launch {
            AlarmForegroundService.stateRevisionFlow.collect { rev ->
                if (rev > 0L) {
                    reloadFromStorage(reconcileFocus = false)
                }
            }
        }
    }

    fun reloadFromStorage(reconcileFocus: Boolean = false) {
        val tokenBeforeRead = latestMutationToken.get()
        viewModelScope.launch(Dispatchers.IO) {
            val snap = repository.loadSnapshot()
            if (latestMutationToken.get() != tokenBeforeRead) {
                // Skip stale disk snapshot so newer in-memory selections (custom duration, cleared task) are never overwritten.
                return@launch
            }
            val p = snap.pomodoro
            val shouldStayBlocked = (p.status == RunStatus.RINGING && p.mode == PomodoroMode.FOCUS) ||
                (p.status == RunStatus.RUNNING && p.mode == PomodoroMode.FOCUS) ||
                (p.status == RunStatus.PAUSED && p.mode == PomodoroMode.FOCUS && p.keepBlockingWhenPaused)

            if (reconcileFocus) {
                FocusGuard.reconcileOnAppStart(appContext, shouldStayBlocked)
                if (p.status == RunStatus.RINGING && SyncPrefs.getActiveRings(appContext).isNotEmpty()) {
                    val fullIntent = Intent(appContext, FullScreenAlarmActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    runCatching { appContext.startActivity(fullIntent) }
                }
            }

            // Reconcile stopwatch safely if device rebooted while running.
            val nowBoot = currentBootCount(appContext)
            var sw = snap.stopwatch
            if (sw.status == RunStatus.RUNNING && sw.bootCount != nowBoot) {
                val delta = (System.currentTimeMillis() - sw.runStartWallMillis).coerceAtLeast(0L)
                sw = sw.copy(
                    status = RunStatus.PAUSED,
                    accumulatedMillis = sw.accumulatedMillis + delta,
                    runStartElapsedMillis = 0L,
                    runStartWallMillis = 0L,
                    bootCount = nowBoot,
                )
                repository.saveStopwatch(sw)
            }

            val updatedSnap = snap.copy(
                pomodoro = snap.pomodoro.copy(focusBlockActive = SyncPrefs.getFocusBlockActive(appContext)),
                stopwatch = sw,
            )
            _uiState.update {
                it.copy(
                    loaded = true,
                    snapshot = updatedSnap,
                    permissionStatus = FocusGuard.checkPermissions(appContext),
                )
            }
        }
    }

    fun refreshPermissions() {
        _uiState.update { it.copy(permissionStatus = FocusGuard.checkPermissions(appContext)) }
    }

    fun checkMidnightRollover() {
        val current = _uiState.value.snapshot.pomodoro
        val today = currentDateKey()
        if (current.todayDateKey.isNotEmpty() && current.todayDateKey != today) {
            latestMutationToken.incrementAndGet()
            val rolled = current.copy(todayDateKey = today, todaySessions = 0, todayFocusMinutes = 0)
            _uiState.update { it.copy(snapshot = it.snapshot.copy(pomodoro = rolled)) }
            viewModelScope.launch(Dispatchers.IO) { repository.savePomodoro(rolled) }
        }
    }

    fun selectTab(tab: SaatTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    // --- World Clock ---
    fun replaceWorldCity(index: Int, city: WorldCity) {
        latestMutationToken.incrementAndGet()
        val current = _uiState.value.snapshot.worldCities.toMutableList()
        if (index !in current.indices) return
        current[index] = city.copy(id = "${city.id}_$index")
        _uiState.update { it.copy(snapshot = it.snapshot.copy(worldCities = current)) }
        viewModelScope.launch(Dispatchers.IO) { repository.saveWorldCities(current) }
    }

    // --- Alarms ---
    fun saveAlarm(existingId: String?, hour: Int, minute: Int, label: String, daysOfWeek: Set<Int>, sound: SoundOption) {
        latestMutationToken.incrementAndGet()
        val current = _uiState.value.snapshot.alarms.toMutableList()
        val id = existingId ?: UUID.randomUUID().toString()
        val requestCode = existingId?.let { oldId ->
            current.find { it.id == oldId }?.requestCode
        } ?: calculateStableAlarmRequestCode(id)

        val item = AlarmItem(
            id = id,
            requestCode = requestCode,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            label = label.trim(),
            daysOfWeek = daysOfWeek,
            enabled = true,
            soundUri = sound.uri,
            soundTitle = sound.title,
        )

        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = item
        } else {
            current.add(item)
        }
        val sorted = current.sortedWith(compareBy({ it.hour }, { it.minute }))
        _uiState.update { it.copy(snapshot = it.snapshot.copy(alarms = sorted)) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveAlarms(sorted)
            val triggerAt = AlarmScheduler.scheduleAlarm(appContext, item)
            if (triggerAt != null) {
                val msg = appContext.getString(
                    R.string.alarm_toast_scheduled,
                    formatRemainingUntil(triggerAt).longText,
                )
                alarmMessageEvents.trySend(msg)
            }
        }
    }

    fun toggleAlarm(alarmId: String, enabled: Boolean) {
        latestMutationToken.incrementAndGet()
        val current = _uiState.value.snapshot.alarms.map {
            if (it.id == alarmId) it.copy(enabled = enabled) else it
        }
        _uiState.update { it.copy(snapshot = it.snapshot.copy(alarms = current)) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveAlarms(current)
            val target = current.find { it.id == alarmId } ?: return@launch
            if (enabled) {
                val triggerAt = AlarmScheduler.scheduleAlarm(appContext, target)
                if (triggerAt != null) {
                    val msg = appContext.getString(
                        R.string.alarm_toast_scheduled,
                        formatRemainingUntil(triggerAt).longText,
                    )
                    alarmMessageEvents.trySend(msg)
                }
            } else {
                AlarmScheduler.cancelAlarm(appContext, target)
                AlarmForegroundService.sendDismissByAlarmId(appContext, alarmId)
            }
        }
    }

    fun deleteAlarm(alarmId: String) {
        latestMutationToken.incrementAndGet()
        val target = _uiState.value.snapshot.alarms.find { it.id == alarmId }
        val remaining = _uiState.value.snapshot.alarms.filterNot { it.id == alarmId }
        _uiState.update { it.copy(snapshot = it.snapshot.copy(alarms = remaining)) }
        viewModelScope.launch(Dispatchers.IO) {
            if (target != null) {
                AlarmScheduler.cancelAlarm(appContext, target)
                AlarmForegroundService.sendDismissByAlarmId(appContext, alarmId)
            }
            repository.saveAlarms(remaining)
        }
    }

    // --- Pomodoro ---
    fun selectPomodoroMode(mode: PomodoroMode) {
        val p = _uiState.value.snapshot.pomodoro
        if (p.mode == mode && p.status == RunStatus.IDLE) return
        latestMutationToken.incrementAndGet()
        AlarmScheduler.cancelPomodoro(appContext)
        if (p.focusBlockActive || SyncPrefs.getFocusBlockActive(appContext)) {
            FocusGuard.disableFocusSilence(appContext)
        }
        val modeDuration = p.durationMillisFor(mode)
        val updated = p.copy(
            mode = mode,
            status = RunStatus.IDLE,
            durationMillis = modeDuration,
            remainingMillis = modeDuration,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
            keepBlockingWhenPaused = false,
            focusBlockActive = false,
        )
        _uiState.update {
            it.copy(
                snapshot = it.snapshot.copy(pomodoro = updated),
                showPauseBlockingDialog = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePomodoro(updated) }
    }

    fun updatePomodoroModeDuration(mode: PomodoroMode, minutes: Int) {
        latestMutationToken.incrementAndGet()
        val range = when (mode) {
            PomodoroMode.FOCUS -> 1..180
            PomodoroMode.SHORT_BREAK -> 1..60
            PomodoroMode.LONG_BREAK -> 1..90
        }
        val safeMinutes = minutes.coerceIn(range)
        val p = _uiState.value.snapshot.pomodoro
        val withNewDefault = when (mode) {
            PomodoroMode.FOCUS -> p.copy(focusMinutes = safeMinutes)
            PomodoroMode.SHORT_BREAK -> p.copy(shortBreakMinutes = safeMinutes)
            PomodoroMode.LONG_BREAK -> p.copy(longBreakMinutes = safeMinutes)
        }

        val newDurationMillis = safeMinutes * 60_000L
        val updated: com.example.data.PomodoroState
        var rescheduleEndWall: Long? = null

        if (p.mode == mode) {
            when (p.status) {
                RunStatus.IDLE -> {
                    updated = withNewDefault.copy(
                        durationMillis = newDurationMillis,
                        remainingMillis = newDurationMillis,
                    )
                }

                RunStatus.PAUSED -> {
                    // Critical rule: NEVER schedule AlarmManager.setAlarmClock() while PAUSED.
                    // Only save the new remaining duration; schedule when user presses Devam.
                    updated = withNewDefault.copy(
                        durationMillis = newDurationMillis,
                        remainingMillis = newDurationMillis,
                        targetEndElapsedMillis = 0L,
                        targetEndWallMillis = 0L,
                    )
                }

                RunStatus.RUNNING -> {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val nowWall = System.currentTimeMillis()
                    val endElapsed = nowElapsed + newDurationMillis
                    val endWall = nowWall + newDurationMillis
                    rescheduleEndWall = endWall
                    updated = withNewDefault.copy(
                        durationMillis = newDurationMillis,
                        remainingMillis = newDurationMillis,
                        targetEndElapsedMillis = endElapsed,
                        targetEndWallMillis = endWall,
                        bootCount = currentBootCount(appContext),
                    )
                }

                RunStatus.RINGING -> {
                    updated = withNewDefault
                }
            }
        } else {
            updated = withNewDefault
        }

        _uiState.update { it.copy(snapshot = it.snapshot.copy(pomodoro = updated)) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.savePomodoro(updated)
            if (rescheduleEndWall != null) {
                AlarmScheduler.schedulePomodoro(
                    context = appContext,
                    mode = updated.mode,
                    triggerAtWallMillis = rescheduleEndWall,
                    taskName = updated.taskName,
                    soundUri = updated.soundUri,
                )
            }
        }
    }

    fun updatePomodoroTask(taskName: String) {
        latestMutationToken.incrementAndGet()
        val cleaned = taskName.trim()
        val updated = _uiState.value.snapshot.pomodoro.copy(taskName = cleaned)
        _uiState.update { it.copy(snapshot = it.snapshot.copy(pomodoro = updated)) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.savePomodoro(updated)
            if (
                updated.status == RunStatus.RUNNING &&
                updated.mode == PomodoroMode.FOCUS &&
                updated.targetEndWallMillis > System.currentTimeMillis()
            ) {
                AlarmScheduler.schedulePomodoro(
                    context = appContext,
                    mode = updated.mode,
                    triggerAtWallMillis = updated.targetEndWallMillis,
                    taskName = updated.taskName,
                    soundUri = updated.soundUri,
                )
            }
        }
    }

    fun onPomodoroPrimaryClick() {
        val p = _uiState.value.snapshot.pomodoro
        when (p.status) {
            RunStatus.IDLE, RunStatus.PAUSED -> {
                if (p.mode == PomodoroMode.FOCUS) {
                    val perms = FocusGuard.checkPermissions(appContext)
                    _uiState.update { it.copy(permissionStatus = perms) }
                    if (!perms.allRequiredGranted) {
                        _uiState.update { it.copy(showPermissionsDialog = true) }
                        return
                    }
                }
                startPomodoroInternal()
            }

            RunStatus.RUNNING -> {
                if (p.mode == PomodoroMode.FOCUS) {
                    _uiState.update { it.copy(showPauseBlockingDialog = true) }
                } else {
                    pausePomodoro(keepBlocking = false)
                }
            }

            RunStatus.RINGING -> {
                AlarmForegroundService.sendDismiss(appContext, "pomodoro_${p.mode.name}")
            }
        }
    }

    fun dismissPermissionsDialog() {
        _uiState.update { it.copy(showPermissionsDialog = false) }
    }

    fun continuePomodoroAfterPermissions() {
        _uiState.update { it.copy(showPermissionsDialog = false) }
        val perms = FocusGuard.checkPermissions(appContext)
        _uiState.update { it.copy(permissionStatus = perms) }
        startPomodoroInternal()
    }

    private fun startPomodoroInternal() {
        latestMutationToken.incrementAndGet()
        val p = _uiState.value.snapshot.pomodoro
        val modeDuration = p.durationMillisFor(p.mode)
        val remaining = if (p.status == RunStatus.PAUSED && p.remainingMillis > 0L) {
            p.remainingMillis
        } else {
            modeDuration
        }
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val endElapsed = nowElapsed + remaining
        val endWall = nowWall + remaining
        val boot = currentBootCount(appContext)

        // Rule 6: DND & call blocking ONLY during Pomodoro FOCUS.
        val enableBlocking = p.mode == PomodoroMode.FOCUS
        if (enableBlocking) {
            FocusGuard.enableFocusSilence(appContext)
        } else if (p.focusBlockActive || SyncPrefs.getFocusBlockActive(appContext)) {
            FocusGuard.disableFocusSilence(appContext)
        }

        val updated = p.copy(
            status = RunStatus.RUNNING,
            durationMillis = modeDuration,
            remainingMillis = remaining,
            targetEndElapsedMillis = endElapsed,
            targetEndWallMillis = endWall,
            bootCount = boot,
            keepBlockingWhenPaused = false,
            focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
        )
        _uiState.update { it.copy(snapshot = it.snapshot.copy(pomodoro = updated)) }
        viewModelScope.launch(Dispatchers.IO) {
            repository.savePomodoro(updated)
            AlarmScheduler.schedulePomodoro(
                context = appContext,
                mode = updated.mode,
                triggerAtWallMillis = endWall,
                taskName = updated.taskName,
                soundUri = updated.soundUri,
            )
        }
    }

    fun pausePomodoro(keepBlocking: Boolean) {
        latestMutationToken.incrementAndGet()
        val p = _uiState.value.snapshot.pomodoro
        val remaining = resolveRemainingMillis(
            remainingWhenPaused = p.remainingMillis,
            targetEndElapsedMillis = p.targetEndElapsedMillis,
            targetEndWallMillis = p.targetEndWallMillis,
            savedBootCount = p.bootCount,
            nowElapsedMillis = SystemClock.elapsedRealtime(),
            nowWallMillis = System.currentTimeMillis(),
            currentBootCount = currentBootCount(appContext),
        )
        AlarmScheduler.cancelPomodoro(appContext)
        if (!keepBlocking && (p.focusBlockActive || SyncPrefs.getFocusBlockActive(appContext))) {
            FocusGuard.disableFocusSilence(appContext)
        }
        val updated = p.copy(
            status = RunStatus.PAUSED,
            remainingMillis = remaining,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
            keepBlockingWhenPaused = keepBlocking,
            focusBlockActive = SyncPrefs.getFocusBlockActive(appContext),
        )
        _uiState.update {
            it.copy(
                snapshot = it.snapshot.copy(pomodoro = updated),
                showPauseBlockingDialog = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePomodoro(updated) }
    }

    fun dismissPauseDialog() {
        _uiState.update { it.copy(showPauseBlockingDialog = false) }
    }

    fun resetPomodoro() {
        latestMutationToken.incrementAndGet()
        val p = _uiState.value.snapshot.pomodoro
        AlarmScheduler.cancelPomodoro(appContext)
        if (p.focusBlockActive || SyncPrefs.getFocusBlockActive(appContext)) {
            FocusGuard.disableFocusSilence(appContext)
        }
        val modeDuration = p.durationMillisFor(p.mode)
        val updated = p.copy(
            status = RunStatus.IDLE,
            durationMillis = modeDuration,
            remainingMillis = modeDuration,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
            keepBlockingWhenPaused = false,
            focusBlockActive = false,
        )
        _uiState.update {
            it.copy(
                snapshot = it.snapshot.copy(pomodoro = updated),
                showPauseBlockingDialog = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePomodoro(updated) }
    }

    fun skipPomodoro() {
        latestMutationToken.incrementAndGet()
        val p = _uiState.value.snapshot.pomodoro
        AlarmScheduler.cancelPomodoro(appContext)
        if (p.focusBlockActive || SyncPrefs.getFocusBlockActive(appContext)) {
            FocusGuard.disableFocusSilence(appContext)
        }
        val (nextMode, nextSessionIndex) = when (p.mode) {
            PomodoroMode.FOCUS -> {
                if (p.sessionIndex >= 4) PomodoroMode.LONG_BREAK to 4
                else PomodoroMode.SHORT_BREAK to p.sessionIndex
            }
            PomodoroMode.SHORT_BREAK -> PomodoroMode.FOCUS to (p.sessionIndex + 1).coerceIn(1, 4)
            PomodoroMode.LONG_BREAK -> PomodoroMode.FOCUS to 1
        }
        val nextDuration = p.durationMillisFor(nextMode)
        // Skipped focus sessions do NOT add to today's focus stats.
        val updated = p.copy(
            mode = nextMode,
            status = RunStatus.IDLE,
            sessionIndex = nextSessionIndex,
            durationMillis = nextDuration,
            remainingMillis = nextDuration,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
            keepBlockingWhenPaused = false,
            focusBlockActive = false,
        )
        _uiState.update {
            it.copy(
                snapshot = it.snapshot.copy(pomodoro = updated),
                showPauseBlockingDialog = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePomodoro(updated) }
    }

    // --- Timer ---
    fun selectTimerDuration(millis: Long) {
        latestMutationToken.incrementAndGet()
        val safe = millis.coerceAtLeast(0L)
        AlarmScheduler.cancelTimer(appContext)
        val updated = _uiState.value.snapshot.timer.copy(
            selectedDurationMillis = safe,
            status = RunStatus.IDLE,
            remainingMillis = safe,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
        )
        _uiState.update { it.copy(snapshot = it.snapshot.copy(timer = updated)) }
        viewModelScope.launch(Dispatchers.IO) { repository.saveTimer(updated) }
    }

    fun onTimerPrimaryClick() {
        val t = _uiState.value.snapshot.timer
        when (t.status) {
            RunStatus.IDLE, RunStatus.PAUSED -> {
                val remaining = if (t.status == RunStatus.PAUSED) t.remainingMillis else t.selectedDurationMillis
                if (remaining <= 0L) return
                latestMutationToken.incrementAndGet()
                val endElapsed = SystemClock.elapsedRealtime() + remaining
                val endWall = System.currentTimeMillis() + remaining
                val updated = t.copy(
                    status = RunStatus.RUNNING,
                    remainingMillis = remaining,
                    targetEndElapsedMillis = endElapsed,
                    targetEndWallMillis = endWall,
                    bootCount = currentBootCount(appContext),
                )
                _uiState.update { it.copy(snapshot = it.snapshot.copy(timer = updated)) }
                viewModelScope.launch(Dispatchers.IO) {
                    repository.saveTimer(updated)
                    AlarmScheduler.scheduleTimer(appContext, endWall, updated.soundUri)
                }
            }

            RunStatus.RUNNING -> {
                latestMutationToken.incrementAndGet()
                val remaining = resolveRemainingMillis(
                    remainingWhenPaused = t.remainingMillis,
                    targetEndElapsedMillis = t.targetEndElapsedMillis,
                    targetEndWallMillis = t.targetEndWallMillis,
                    savedBootCount = t.bootCount,
                    nowElapsedMillis = SystemClock.elapsedRealtime(),
                    nowWallMillis = System.currentTimeMillis(),
                    currentBootCount = currentBootCount(appContext),
                )
                AlarmScheduler.cancelTimer(appContext)
                val updated = t.copy(
                    status = RunStatus.PAUSED,
                    remainingMillis = remaining,
                    targetEndElapsedMillis = 0L,
                    targetEndWallMillis = 0L,
                )
                _uiState.update { it.copy(snapshot = it.snapshot.copy(timer = updated)) }
                viewModelScope.launch(Dispatchers.IO) { repository.saveTimer(updated) }
            }

            RunStatus.RINGING -> {
                AlarmForegroundService.sendDismiss(appContext, "timer_main")
            }
        }
    }

    fun cancelTimer() {
        latestMutationToken.incrementAndGet()
        val t = _uiState.value.snapshot.timer
        AlarmScheduler.cancelTimer(appContext)
        val updated = t.copy(
            status = RunStatus.IDLE,
            remainingMillis = t.selectedDurationMillis,
            targetEndElapsedMillis = 0L,
            targetEndWallMillis = 0L,
        )
        _uiState.update { it.copy(snapshot = it.snapshot.copy(timer = updated)) }
        viewModelScope.launch(Dispatchers.IO) { repository.saveTimer(updated) }
    }

    fun selectTimerSound(option: SoundOption) {
        latestMutationToken.incrementAndGet()
        val updated = _uiState.value.snapshot.timer.copy(
            soundUri = option.uri,
            soundTitle = option.title,
        )
        _uiState.update { it.copy(snapshot = it.snapshot.copy(timer = updated)) }
        viewModelScope.launch(Dispatchers.IO) { repository.saveTimer(updated) }
    }

    fun loadSounds(includeNotifications: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val sounds = listDeviceSounds(appContext, includeNotifications)
            _uiState.update { it.copy(deviceSounds = sounds) }
        }
    }

    // --- Stopwatch ---
    fun currentStopwatchElapsedMillis(): Long {
        val sw = _uiState.value.snapshot.stopwatch
        return if (sw.status == RunStatus.RUNNING) {
            val boot = currentBootCount(appContext)
            val delta = if (sw.bootCount == boot && sw.runStartElapsedMillis > 0L) {
                (SystemClock.elapsedRealtime() - sw.runStartElapsedMillis).coerceAtLeast(0L)
            } else {
                (System.currentTimeMillis() - sw.runStartWallMillis).coerceAtLeast(0L)
            }
            sw.accumulatedMillis + delta
        } else {
            sw.accumulatedMillis
        }
    }

    fun onStopwatchPrimaryClick() {
        latestMutationToken.incrementAndGet()
        val sw = _uiState.value.snapshot.stopwatch
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val boot = currentBootCount(appContext)

        val updated = if (sw.status == RunStatus.RUNNING) {
            val total = currentStopwatchElapsedMillis()
            sw.copy(
                status = RunStatus.PAUSED,
                accumulatedMillis = total,
                runStartElapsedMillis = 0L,
                runStartWallMillis = 0L,
                bootCount = boot,
            )
        } else {
            sw.copy(
                status = RunStatus.RUNNING,
                runStartElapsedMillis = nowElapsed,
                runStartWallMillis = nowWall,
                bootCount = boot,
            )
        }
        _uiState.update { it.copy(snapshot = it.snapshot.copy(stopwatch = updated)) }
        viewModelScope.launch(Dispatchers.IO) { repository.saveStopwatch(updated) }
    }

    fun onStopwatchSecondaryClick() {
        val sw = _uiState.value.snapshot.stopwatch
        when (sw.status) {
            RunStatus.RUNNING -> {
                latestMutationToken.incrementAndGet()
                val total = currentStopwatchElapsedMillis()
                val prevTotal = sw.laps.firstOrNull()?.totalMillis ?: 0L
                val split = (total - prevTotal).coerceAtLeast(0L)
                val newLap = LapEntry(
                    lapNumber = sw.laps.size + 1,
                    splitMillis = split,
                    totalMillis = total,
                )
                val updated = sw.copy(laps = listOf(newLap) + sw.laps)
                _uiState.update { it.copy(snapshot = it.snapshot.copy(stopwatch = updated)) }
                viewModelScope.launch(Dispatchers.IO) { repository.saveStopwatch(updated) }
            }

            RunStatus.PAUSED -> {
                latestMutationToken.incrementAndGet()
                val updated = sw.copy(
                    status = RunStatus.IDLE,
                    accumulatedMillis = 0L,
                    runStartElapsedMillis = 0L,
                    runStartWallMillis = 0L,
                    laps = emptyList(),
                )
                _uiState.update { it.copy(snapshot = it.snapshot.copy(stopwatch = updated)) }
                viewModelScope.launch(Dispatchers.IO) { repository.saveStopwatch(updated) }
            }

            RunStatus.IDLE, RunStatus.RINGING -> Unit
        }
    }
}
