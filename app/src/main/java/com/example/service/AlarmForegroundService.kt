package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.FullScreenAlarmActivity
import com.example.R
import com.example.data.PomodoroMode
import com.example.data.RingKind
import com.example.data.RingQueueEntry
import com.example.data.RunStatus
import com.example.data.SaatRepository
import com.example.data.SyncPrefs
import com.example.system.AlarmScheduler
import com.example.system.FocusGuard
import com.example.system.currentDateKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class AlarmForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: SaatRepository

    private var serviceWakeLock: PowerManager.WakeLock? = null
    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var playbackJob: Job? = null
    private var playbackCancelFlag: AtomicBoolean? = null
    private var fallbackToneJob: Job? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var activeRingId: String? = null
    private var latestStartId: Int = 0

    override fun onCreate() {
        super.onCreate()
        repository = SaatRepository(this)
        ensureNotificationChannel(this)
        Log.i(TAG, "Service onCreate")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        // Seamless WakeLock handoff: acquire service lock FIRST, then release receiver handoff lock.
        acquireServiceWakeLock()
        releaseHandoffWakeLock()

        // Android 17 (targetSdk = 37) rule: ALWAYS call startForeground() first before
        // any DND/audio/volume/vibration work.
        val currentQueue = SyncPrefs.getActiveRings(this)
        val previewEntry = intent?.let(::extractEntryOrNull) ?: currentQueue.firstOrNull()
        startForegroundCompat(buildNotification(previewEntry))
        Log.i(TAG, "onStartCommand action=${intent?.action} startId=$startId queueSize=${currentQueue.size}")

        when (intent?.action) {
            ACTION_TRIGGER -> {
                val entry = extractEntryOrNull(intent)
                if (entry != null) {
                    enqueueAndStart(entry)
                } else {
                    refreshQueueState(SyncPrefs.getActiveRings(this))
                }
            }

            ACTION_DISMISS -> {
                val ringId = intent.getStringExtra(EXTRA_RING_ID)
                dismissRing(ringId)
            }

            ACTION_DISMISS_BY_ALARM_ID -> {
                val alarmId = intent.getStringExtra(EXTRA_ALARM_ID)
                dismissByAlarmId(alarmId)
            }

            ACTION_SNOOZE -> {
                val ringId = intent.getStringExtra(EXTRA_RING_ID)
                snoozeRing(ringId)
            }

            else -> {
                if (currentQueue.isNotEmpty()) {
                    _activeRings.value = currentQueue
                    startAlarmPlaybackIfNeeded(currentQueue.first())
                } else {
                    stopAllAndSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun acquireServiceWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        synchronized(wakeLockMonitor) {
            if (serviceWakeLock == null) {
                serviceWakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "saat:alarm_service_wakelock",
                ).apply { setReferenceCounted(false) }
            }
            if (serviceWakeLock?.isHeld != true) {
                runCatching { serviceWakeLock?.acquire(MAX_SERVICE_WAKELOCK_MS) }
                Log.i(TAG, "serviceWakeLock acquired")
            }
        }
    }

    private fun releaseServiceWakeLock() {
        synchronized(wakeLockMonitor) {
            runCatching {
                if (serviceWakeLock?.isHeld == true) {
                    serviceWakeLock?.release()
                    Log.i(TAG, "serviceWakeLock released")
                }
            }
        }
    }

    private fun extractEntryOrNull(intent: Intent): RingQueueEntry? {
        val ringId = intent.getStringExtra(EXTRA_RING_ID) ?: return null
        val kindName = intent.getStringExtra(EXTRA_KIND) ?: return null
        val kind = runCatching { RingKind.valueOf(kindName) }.getOrDefault(RingKind.ALARM)
        return RingQueueEntry(
            ringId = ringId,
            kind = kind,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty(),
            soundUri = intent.getStringExtra(EXTRA_SOUND_URI).orEmpty(),
            alarmId = intent.getStringExtra(EXTRA_ALARM_ID)?.takeIf { it.isNotBlank() },
        )
    }

    private fun enqueueAndStart(entry: RingQueueEntry) {
        val existing = SyncPrefs.getActiveRings(this).toMutableList()
        val wasEmpty = existing.isEmpty()
        if (existing.none { it.ringId == entry.ringId }) {
            existing.add(entry)
        }
        SyncPrefs.setActiveRings(this, existing)
        _activeRings.value = existing

        // Run FocusGuard.allowAlarmsTemporarily AFTER startForeground() and BEFORE MediaPlayer.start().
        // Wrapped in try/catch so revoked DND permission never aborts alarm playback.
        if (wasEmpty) {
            try {
                if (FocusGuard.isFocusBlockActive(this)) {
                    FocusGuard.allowAlarmsTemporarily(this)
                    Log.i(TAG, "FocusGuard.allowAlarmsTemporarily applied for ringId=${entry.ringId}")
                }
            } catch (err: Throwable) {
                Log.w(TAG, "FocusGuard.allowAlarmsTemporarily failed (continuing alarm): ${err.message}")
            }
            saveAndBoostAlarmVolume()
        }

        val active = existing.first()
        updateNotification(active)
        startAlarmPlaybackIfNeeded(active)
        launchFullScreenActivity()
    }

    private fun dismissRing(ringId: String?) {
        val queue = SyncPrefs.getActiveRings(this).toMutableList()
        val removed = if (ringId != null) {
            val idx = queue.indexOfFirst { it.ringId == ringId }
            if (idx >= 0) queue.removeAt(idx) else null
        } else {
            queue.removeFirstOrNull()
        }

        Log.i(TAG, "dismissRing ringId=$ringId removed=${removed?.ringId} remaining=${queue.size}")
        refreshQueueState(queue)

        if (removed != null) {
            val appCtx = applicationContext
            persistenceScope.launch {
                val repo = SaatRepository(appCtx)
                when (removed.kind) {
                    RingKind.POMODORO_FOCUS, RingKind.POMODORO_BREAK -> {
                        completePomodoroAfterRing(appCtx, repo, removed.kind)
                    }
                    RingKind.TIMER -> {
                        val timer = repo.loadSnapshot().timer
                        if (timer.status == RunStatus.RINGING) {
                            repo.saveTimer(
                                timer.copy(
                                    status = RunStatus.IDLE,
                                    remainingMillis = timer.selectedDurationMillis,
                                    targetEndElapsedMillis = 0L,
                                    targetEndWallMillis = 0L,
                                )
                            )
                        }
                    }
                    RingKind.ALARM -> Unit
                }
                _stateRevision.value += 1
            }
        }
    }

    private fun dismissByAlarmId(alarmId: String?) {
        if (alarmId.isNullOrBlank()) return
        val queue = SyncPrefs.getActiveRings(this).filterNot { it.alarmId == alarmId }
        refreshQueueState(queue)
    }

    private fun snoozeRing(ringId: String?) {
        val queue = SyncPrefs.getActiveRings(this).toMutableList()
        val idx = if (ringId != null) queue.indexOfFirst { it.ringId == ringId } else 0
        val removed = if (idx in queue.indices) queue.removeAt(idx) else null
        val appCtx = applicationContext
        refreshQueueState(queue)

        if (removed?.alarmId != null) {
            persistenceScope.launch {
                val alarm = SaatRepository(appCtx).loadSnapshot().alarms.find { it.id == removed.alarmId }
                if (alarm != null) {
                    AlarmScheduler.scheduleSnooze(appCtx, alarm, 10)
                }
            }
        }
    }

    private suspend fun completePomodoroAfterRing(appCtx: Context, repo: SaatRepository, kind: RingKind) {
        val snap = repo.loadSnapshot()
        val p = snap.pomodoro
        val today = currentDateKey()
        val baseSessions = if (p.todayDateKey == today) p.todaySessions else 0
        val baseMinutes = if (p.todayDateKey == today) p.todayFocusMinutes else 0

        val isFocusDone = kind == RingKind.POMODORO_FOCUS
        val completedMinutes = p.minutesFor(PomodoroMode.FOCUS)
        val (nextMode, nextSessionIndex) = when (p.mode) {
            PomodoroMode.FOCUS -> {
                if (p.sessionIndex >= 4) {
                    PomodoroMode.LONG_BREAK to 4
                } else {
                    PomodoroMode.SHORT_BREAK to p.sessionIndex
                }
            }
            PomodoroMode.SHORT_BREAK -> PomodoroMode.FOCUS to (p.sessionIndex + 1).coerceIn(1, 4)
            PomodoroMode.LONG_BREAK -> PomodoroMode.FOCUS to 1
        }
        val nextDuration = p.durationMillisFor(nextMode)

        if (isFocusDone || FocusGuard.isFocusBlockActive(appCtx)) {
            FocusGuard.disableFocusSilence(appCtx)
        }
        repo.savePomodoro(
            p.copy(
                mode = nextMode,
                status = RunStatus.IDLE,
                sessionIndex = nextSessionIndex,
                durationMillis = nextDuration,
                remainingMillis = nextDuration,
                targetEndElapsedMillis = 0L,
                targetEndWallMillis = 0L,
                todayDateKey = today,
                todaySessions = if (isFocusDone) baseSessions + 1 else baseSessions,
                todayFocusMinutes = if (isFocusDone) baseMinutes + completedMinutes else baseMinutes,
                keepBlockingWhenPaused = false,
                focusBlockActive = false,
            )
        )
    }

    private fun refreshQueueState(queue: List<RingQueueEntry>) {
        SyncPrefs.setActiveRings(this, queue)
        _activeRings.value = queue
        if (queue.isEmpty()) {
            stopAllAndSelf()
        } else {
            val head = queue.first()
            updateNotification(head)
            startAlarmPlaybackIfNeeded(head)
        }
    }

    private fun saveAndBoostAlarmVolume() {
        val am = getSystemService(AudioManager::class.java) ?: return
        runCatching {
            if (SyncPrefs.getSavedAlarmVolume(this) == SyncPrefs.UNSET_INT) {
                SyncPrefs.setSavedAlarmVolume(this, am.getStreamVolume(AudioManager.STREAM_ALARM))
            }
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
        }.onFailure {
            Log.w(TAG, "AudioHardening: setStreamVolume ignored/failed: ${it.message}")
        }
    }

    private fun restoreAlarmVolume() {
        val saved = SyncPrefs.getSavedAlarmVolume(this)
        if (saved == SyncPrefs.UNSET_INT) return
        val am = getSystemService(AudioManager::class.java)
        runCatching {
            am?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        }
        SyncPrefs.clearSavedAlarmVolume(this)
    }

    private fun startAlarmPlaybackIfNeeded(entry: RingQueueEntry) {
        if (activeRingId == entry.ringId && (mediaPlayer != null || fallbackToneJob?.isActive == true || playbackJob?.isActive == true)) {
            return
        }
        cancelCurrentPlaybackJobAndPlayers()
        activeRingId = entry.ringId
        requestAudioFocusBestEffort()
        startVibration()

        // Direct Boot: never stall waiting for CE ringtone URIs when device is locked.
        if (!SyncPrefs.isUserUnlocked(this)) {
            Log.i(TAG, "Direct Boot locked state: falling back immediately to built-in tone for ringId=${entry.ringId}")
            startFallbackToneLoop(entry.ringId)
            return
        }

        val cancelFlag = AtomicBoolean(false)
        playbackCancelFlag = cancelFlag
        val targetRingId = entry.ringId
        val candidates = buildList {
            if (entry.soundUri.isNotBlank()) add(Uri.parse(entry.soundUri))
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let(::add)
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let(::add)
        }.distinct()

        playbackJob = scope.launch(Dispatchers.IO) {
            var started = false
            for (uri in candidates) {
                if (cancelFlag.get() || !isRingStillActive(targetRingId)) {
                    Log.i(TAG, "Playback cancelled before trying uri=$uri ringId=$targetRingId")
                    return@launch
                }
                if (tryPrepareAndStartWithTimeout(uri, targetRingId, cancelFlag)) {
                    started = true
                    break
                }
            }
            if (!started && !cancelFlag.get() && isRingStillActive(targetRingId)) {
                Log.w(TAG, "All MediaPlayer candidates failed/timed out; starting fallback tone for ringId=$targetRingId")
                withContext(Dispatchers.Main.immediate) {
                    if (!cancelFlag.get() && isRingStillActive(targetRingId)) {
                        startFallbackToneLoop(targetRingId)
                    }
                }
            }
        }
    }

    private fun isRingStillActive(ringId: String): Boolean =
        SyncPrefs.getActiveRings(this).any { it.ringId == ringId }

    private fun tryPrepareAndStartWithTimeout(
        uri: Uri,
        ringId: String,
        outerCancelFlag: AtomicBoolean,
    ): Boolean {
        val attemptCancelled = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val preparedOk = AtomicBoolean(false)
        val candidatePlayer = MediaPlayer()

        val prepareThread = Thread {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                candidatePlayer.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                candidatePlayer.setAudioAttributes(attrs)
                candidatePlayer.setDataSource(this@AlarmForegroundService, uri)
                candidatePlayer.isLooping = true
                candidatePlayer.setVolume(1f, 1f)
                candidatePlayer.prepare()
                if (!attemptCancelled.get() && !outerCancelFlag.get() && isRingStillActive(ringId)) {
                    preparedOk.set(true)
                } else {
                    safeReleasePlayer(candidatePlayer)
                }
            } catch (err: Throwable) {
                Log.w(TAG, "MediaPlayer prepare failed for uri=$uri: ${err.message}")
                safeReleasePlayer(candidatePlayer)
            } finally {
                latch.countDown()
            }
        }.apply {
            name = "saat-mp-prepare"
            isDaemon = true
            start()
        }

        val finishedInTime = runCatching {
            latch.await(PREPARE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }.getOrDefault(false)

        if (!finishedInTime || !preparedOk.get() || outerCancelFlag.get() || !isRingStillActive(ringId)) {
            attemptCancelled.set(true)
            prepareThread.interrupt()
            if (!finishedInTime) {
                Log.w(TAG, "MediaPlayer prepare TIMED OUT (${PREPARE_TIMEOUT_MS}ms) for uri=$uri")
            }
            // If prepareThread already finished and didn't release yet, release safely here.
            if (preparedOk.get()) {
                safeReleasePlayer(candidatePlayer)
            }
            return false
        }

        synchronized(playerLock) {
            if (outerCancelFlag.get() || !isRingStillActive(ringId)) {
                safeReleasePlayer(candidatePlayer)
                return false
            }
            stopMediaPlayerLocked()
            return try {
                candidatePlayer.start()
                mediaPlayer = candidatePlayer
                Log.i(TAG, "MediaPlayer started successfully for uri=$uri ringId=$ringId")
                true
            } catch (err: Throwable) {
                Log.e(TAG, "MediaPlayer start failed for uri=$uri: ${err.message}")
                safeReleasePlayer(candidatePlayer)
                false
            }
        }
    }

    private fun safeReleasePlayer(player: MediaPlayer) {
        runCatching { player.stop() }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    private fun startFallbackToneLoop(ringId: String) {
        fallbackToneJob?.cancel()
        fallbackToneJob = scope.launch(Dispatchers.IO) {
            val toneGen = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull()
            try {
                while (isActive && isRingStillActive(ringId)) {
                    runCatching { toneGen?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 650) }
                    delay(900L)
                }
            } finally {
                runCatching { toneGen?.release() }
            }
        }
    }

    private fun requestAudioFocusBestEffort() {
        val am = getSystemService(AudioManager::class.java) ?: return
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener { /* Never stop alarm on focus loss. */ }
                .build()
            audioFocusRequest = req
            // Android 17 AudioHardening: proceed with playback even if AUDIOFOCUS_REQUEST_FAILED.
            val result = am.requestAudioFocus(req)
            Log.i(TAG, "AudioHardening: requestAudioFocus result=$result")
        }
    }

    private fun abandonAudioFocus() {
        val am = getSystemService(AudioManager::class.java) ?: return
        audioFocusRequest?.let { req ->
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
    }

    private fun startVibration() {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            } ?: return
            vibrator = vib
            if (!vib.hasVibrator()) return
            val pattern = longArrayOf(0L, 600L, 350L, 600L, 500L)
            val effect = VibrationEffect.createWaveform(pattern, 0)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()
            @Suppress("DEPRECATION")
            vib.vibrate(effect, attrs)
        }
    }

    private fun stopMediaPlayerLocked() {
        mediaPlayer?.let(::safeReleasePlayer)
        mediaPlayer = null
    }

    private fun cancelCurrentPlaybackJobAndPlayers() {
        playbackCancelFlag?.set(true)
        playbackCancelFlag = null
        playbackJob?.cancel()
        playbackJob = null
        fallbackToneJob?.cancel()
        fallbackToneJob = null
        synchronized(playerLock) {
            stopMediaPlayerLocked()
        }
    }

    private fun stopAllPlayback() {
        activeRingId = null
        cancelCurrentPlaybackJobAndPlayers()
        runCatching { vibrator?.cancel() }
        vibrator = null
        abandonAudioFocus()
        restoreAlarmVolume()
    }

    private fun stopAllAndSelf() {
        if (SyncPrefs.getActiveRings(this).isNotEmpty()) {
            Log.i(TAG, "stopAllAndSelf aborted: activeRings no longer empty")
            return
        }
        try {
            stopAllPlayback()
            // If focusBlockActive is still true (e.g. a normal alarm rang during Pomodoro focus),
            // return to full focus silence without turning off call blocking!
            FocusGuard.restoreFocusSilenceIfNeeded(this)
        } finally {
            releaseServiceWakeLock()
            releaseHandoffWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            val stopped = stopSelfResult(latestStartId)
            Log.i(TAG, "stopSelfResult($latestStartId)=$stopped")
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(entry: RingQueueEntry) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(entry))
    }

    private fun buildNotification(entry: RingQueueEntry?): Notification {
        val fullScreenIntent = Intent(this, FullScreenAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            900_001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = entry?.title?.ifBlank { getString(R.string.ring_alarm_default) }
            ?: getString(R.string.ring_alarm_default)
        val rawSubtitle = entry?.subtitle.orEmpty()
        val subtitle = when {
            rawSubtitle.isNotBlank() && rawSubtitle != title -> rawSubtitle
            entry?.kind == RingKind.POMODORO_FOCUS -> getString(R.string.ring_pomodoro_focus_done)
            else -> ""
        }

        val dismissIntent = Intent(this, AlarmForegroundService::class.java).apply {
            action = ACTION_DISMISS
            entry?.ringId?.let { putExtra(EXTRA_RING_ID, it) }
        }
        val dismissPi = PendingIntent.getService(
            this,
            900_002,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val actionLabel = if (entry?.kind == RingKind.ALARM) {
            getString(R.string.ring_dismiss)
        } else {
            getString(R.string.ring_complete)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(0, actionLabel, dismissPi)

        if (entry?.kind == RingKind.ALARM && entry.alarmId != null) {
            val snoozeIntent = Intent(this, AlarmForegroundService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_RING_ID, entry.ringId)
            }
            val snoozePi = PendingIntent.getService(
                this,
                900_003,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, getString(R.string.ring_snooze_10), snoozePi)
        }
        return builder.build()
    }

    private fun launchFullScreenActivity() {
        val nm = getSystemService(NotificationManager::class.java)
        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }
        Log.i(TAG, "launchFullScreenActivity canUseFullScreenIntent=$canFullScreen")
        runCatching {
            val intent = Intent(this, FullScreenAlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
        }
    }

    override fun onDestroy() {
        try {
            stopAllPlayback()
        } finally {
            releaseServiceWakeLock()
            releaseHandoffWakeLock()
            scope.cancel()
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmRing"
        private const val LEGACY_CHANNEL_ID = "saat_alarm_channel"
        const val CHANNEL_ID = "saat_alarm_channel_v2"
        const val NOTIFICATION_ID = 4201
        private const val HANDOFF_WAKELOCK_MS = 60_000L
        private const val MAX_SERVICE_WAKELOCK_MS = 10 * 60_000L
        private const val PREPARE_TIMEOUT_MS = 2_500L

        const val ACTION_TRIGGER = "com.example.action.TRIGGER_RING"
        const val ACTION_DISMISS = "com.example.action.DISMISS_RING"
        const val ACTION_DISMISS_BY_ALARM_ID = "com.example.action.DISMISS_BY_ALARM_ID"
        const val ACTION_SNOOZE = "com.example.action.SNOOZE_RING"

        const val EXTRA_RING_ID = AlarmScheduler.EXTRA_RING_ID
        const val EXTRA_KIND = AlarmScheduler.EXTRA_KIND
        const val EXTRA_TITLE = AlarmScheduler.EXTRA_TITLE
        const val EXTRA_SUBTITLE = AlarmScheduler.EXTRA_SUBTITLE
        const val EXTRA_SOUND_URI = AlarmScheduler.EXTRA_SOUND_URI
        const val EXTRA_ALARM_ID = AlarmScheduler.EXTRA_ALARM_ID

        private val wakeLockMonitor = Any()
        private var handoffWakeLock: PowerManager.WakeLock? = null

        private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _activeRings = MutableStateFlow<List<RingQueueEntry>>(emptyList())
        val activeRingsFlow: StateFlow<List<RingQueueEntry>> = _activeRings.asStateFlow()

        private val _stateRevision = MutableStateFlow(0L)
        val stateRevisionFlow: StateFlow<Long> = _stateRevision.asStateFlow()

        fun acquireHandoffWakeLock(context: Context) {
            val pm = context.applicationContext.getSystemService(PowerManager::class.java) ?: return
            synchronized(wakeLockMonitor) {
                if (handoffWakeLock == null) {
                    handoffWakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "saat:alarm_handoff_wakelock",
                    ).apply { setReferenceCounted(false) }
                }
                runCatching { handoffWakeLock?.acquire(HANDOFF_WAKELOCK_MS) }
                Log.i(TAG, "handoffWakeLock acquired (${HANDOFF_WAKELOCK_MS}ms)")
            }
        }

        fun releaseHandoffWakeLock() {
            synchronized(wakeLockMonitor) {
                runCatching {
                    if (handoffWakeLock?.isHeld == true) {
                        handoffWakeLock?.release()
                        Log.i(TAG, "handoffWakeLock released")
                    }
                }
            }
        }

        fun ensureNotificationChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            runCatching {
                if (nm.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
                    nm.deleteNotificationChannel(LEGACY_CHANNEL_ID)
                }
            }
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_alarm),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                // Single audio source: keep channel silent so MediaPlayer never double-rings.
                setSound(null, null)
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        fun sendDismiss(context: Context, ringId: String) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = ACTION_DISMISS
                putExtra(EXTRA_RING_ID, ringId)
            }
            runCatching { context.startService(intent) }
        }

        fun sendDismissByAlarmId(context: Context, alarmId: String) {
            if (SyncPrefs.getActiveRings(context).none { it.alarmId == alarmId }) return
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = ACTION_DISMISS_BY_ALARM_ID
                putExtra(EXTRA_ALARM_ID, alarmId)
            }
            runCatching { context.startService(intent) }
        }

        fun sendSnooze(context: Context, ringId: String) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_RING_ID, ringId)
            }
            runCatching { context.startService(intent) }
        }
    }
}
