package com.example.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.PomodoroMode
import com.example.data.PomodoroState
import com.example.data.RunStatus
import com.example.system.currentBootCount
import com.example.system.formatMmSs
import com.example.system.resolveRemainingMillis
import com.example.ui.components.AggressiveModeBanner
import com.example.ui.components.PomodoroDurationDialog
import com.example.ui.components.SaatActionPill
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatConfirmDialog
import com.example.ui.components.SaatHeader
import com.example.ui.components.SaatPillChip
import com.example.ui.components.SaatProgressRing
import com.example.ui.components.SaatTextInputDialog
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatMuted

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PomodoroScreen(
    state: PomodoroState,
    onSelectMode: (PomodoroMode) -> Unit,
    onUpdateModeDuration: (PomodoroMode, Int) -> Unit,
    onPrimaryClick: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onUpdateTask: (String) -> Unit,
    onMidnightCheck: () -> Unit,
    showBatteryBanner: Boolean = false,
    onRequestBatteryExemption: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showTaskDialog by remember { mutableStateOf(false) }
    var showDeleteTaskConfirm by remember { mutableStateOf(false) }
    var editingDurationMode by remember { mutableStateOf<PomodoroMode?>(null) }
    val primaryLabel = when (state.status) {
        RunStatus.IDLE -> stringResource(R.string.pomodoro_start)
        RunStatus.RUNNING -> stringResource(R.string.pomodoro_pause)
        RunStatus.PAUSED -> stringResource(R.string.pomodoro_resume)
        RunStatus.RINGING -> stringResource(R.string.ring_complete)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val ringSize: Dp = (maxWidth * 0.74f).coerceIn(210.dp, 286.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 18.dp, bottom = 114.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SaatHeader(
                eyebrow = stringResource(R.string.pomodoro_eyebrow),
                title = stringResource(R.string.pomodoro_title),
            )

            if (showBatteryBanner) {
                Spacer(modifier = Modifier.height(14.dp))
                AggressiveModeBanner(onOpenClick = onRequestBatteryExemption)
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 3 mode selection pills (tap to switch mode, long-press to customize duration)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SaatPillChip(
                    label = stringResource(R.string.pomodoro_mode_focus, state.focusMinutes),
                    selected = state.mode == PomodoroMode.FOCUS,
                    onClick = { onSelectMode(PomodoroMode.FOCUS) },
                    onLongClick = { editingDurationMode = PomodoroMode.FOCUS },
                    modifier = Modifier.weight(1f),
                    testTag = "pomodoro_mode_focus",
                )
                SaatPillChip(
                    label = stringResource(R.string.pomodoro_mode_short, state.shortBreakMinutes),
                    selected = state.mode == PomodoroMode.SHORT_BREAK,
                    onClick = { onSelectMode(PomodoroMode.SHORT_BREAK) },
                    onLongClick = { editingDurationMode = PomodoroMode.SHORT_BREAK },
                    modifier = Modifier.weight(1f),
                    testTag = "pomodoro_mode_short",
                )
                SaatPillChip(
                    label = stringResource(R.string.pomodoro_mode_long, state.longBreakMinutes),
                    selected = state.mode == PomodoroMode.LONG_BREAK,
                    onClick = { onSelectMode(PomodoroMode.LONG_BREAK) },
                    onLongClick = { editingDurationMode = PomodoroMode.LONG_BREAK },
                    modifier = Modifier.weight(1f),
                    testTag = "pomodoro_mode_long",
                )
            }

            Spacer(modifier = Modifier.height(34.dp))

            PomodoroRingAndDigits(
                state = state,
                ringSize = ringSize,
                onRingClick = { editingDurationMode = state.mode },
                onMidnightCheck = onMidnightCheck,
                context = context,
                lifecycleOwner = lifecycleOwner,
            )

            Spacer(modifier = Modifier.height(34.dp))

            // 3 pill buttons: Sıfırla, Başlat/Duraklat (wider gold), Atla
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SaatActionPill(
                    label = stringResource(R.string.pomodoro_reset),
                    primary = false,
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                    height = 58.dp,
                    testTag = "pomodoro_reset_button",
                )
                SaatActionPill(
                    label = primaryLabel,
                    primary = true,
                    onClick = onPrimaryClick,
                    modifier = Modifier.weight(1.55f),
                    height = 58.dp,
                    testTag = "pomodoro_primary_button",
                )
                SaatActionPill(
                    label = stringResource(R.string.pomodoro_skip),
                    primary = false,
                    onClick = onSkip,
                    modifier = Modifier.weight(1f),
                    height = 58.dp,
                    testTag = "pomodoro_skip_button",
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Task card
            SaatCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .combinedClickable(
                        onClick = { showTaskDialog = true },
                        onLongClick = {
                            if (state.taskName.isNotBlank()) {
                                showDeleteTaskConfirm = true
                            }
                        },
                    )
                    .testTag("pomodoro_task_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.taskName.ifBlank { stringResource(R.string.pomodoro_task_empty) },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (state.taskName.isBlank()) SaatMuted else SaatCream,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.pomodoro_task_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SaatMuted,
                        )
                    }
                    Text(
                        text = "${state.sessionIndex}/4",
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 32.sp),
                        color = SaatCream,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Today's focus card
            SaatCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pomodoro_today_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SaatCream,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.pomodoro_today_sessions, state.todaySessions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SaatMuted,
                        )
                    }
                    Text(
                        text = stringResource(R.string.pomodoro_today_minutes, state.todayFocusMinutes),
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp),
                        color = SaatCream,
                    )
                }
            }
        }
    }

    if (showTaskDialog) {
        SaatTextInputDialog(
            title = stringResource(R.string.pomodoro_task_dialog_title),
            initialValue = state.taskName,
            placeholder = stringResource(R.string.pomodoro_task_dialog_hint),
            showClearButton = true,
            deleteButtonLabel = if (state.taskName.isNotBlank()) stringResource(R.string.pomodoro_task_delete) else null,
            onDelete = if (state.taskName.isNotBlank()) {
                {
                    onUpdateTask("")
                    showTaskDialog = false
                }
            } else {
                null
            },
            onConfirm = {
                onUpdateTask(it)
                showTaskDialog = false
            },
            onDismiss = { showTaskDialog = false },
        )
    }

    if (showDeleteTaskConfirm) {
        SaatConfirmDialog(
            title = stringResource(R.string.pomodoro_task_delete_confirm_title),
            message = stringResource(R.string.pomodoro_task_delete_confirm_msg),
            confirmLabel = stringResource(R.string.alarm_delete),
            dismissLabel = stringResource(R.string.alarm_cancel),
            destructive = true,
            onConfirm = {
                onUpdateTask("")
                showDeleteTaskConfirm = false
            },
            onDismiss = { showDeleteTaskConfirm = false },
        )
    }

    editingDurationMode?.let { targetMode ->
        val (titleRes, range, initialMinutes) = when (targetMode) {
            PomodoroMode.FOCUS -> Triple(R.string.pomodoro_duration_title_focus, 1..180, state.focusMinutes)
            PomodoroMode.SHORT_BREAK -> Triple(R.string.pomodoro_duration_title_short, 1..60, state.shortBreakMinutes)
            PomodoroMode.LONG_BREAK -> Triple(R.string.pomodoro_duration_title_long, 1..90, state.longBreakMinutes)
        }
        PomodoroDurationDialog(
            title = stringResource(titleRes),
            range = range,
            initialMinutes = initialMinutes,
            onConfirm = { mins ->
                onUpdateModeDuration(targetMode, mins)
                editingDurationMode = null
            },
            onDismiss = { editingDurationMode = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PomodoroRingAndDigits(
    state: PomodoroState,
    ringSize: Dp,
    onRingClick: () -> Unit,
    onMidnightCheck: () -> Unit,
    context: android.content.Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
) {
    // Single stable MutableLongState instance across Composable lifetime so derivedStateOf never detaches.
    val liveRemainingMs = remember { mutableLongStateOf(state.remainingMillis) }

    LaunchedEffect(
        lifecycleOwner,
        state.status,
        state.targetEndElapsedMillis,
        state.targetEndWallMillis,
        state.remainingMillis,
        state.durationMillis,
    ) {
        if (state.status != RunStatus.RUNNING) {
            liveRemainingMs.longValue = state.remainingMillis
            return@LaunchedEffect
        }
        val boot = currentBootCount(context)
        var lastMidnightCheckMs = 0L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val nowWall = System.currentTimeMillis()
                liveRemainingMs.longValue = resolveRemainingMillis(
                    remainingWhenPaused = state.remainingMillis,
                    targetEndElapsedMillis = state.targetEndElapsedMillis,
                    targetEndWallMillis = state.targetEndWallMillis,
                    savedBootCount = state.bootCount,
                    nowElapsedMillis = nowElapsed,
                    nowWallMillis = nowWall,
                    currentBootCount = boot,
                )
                if (nowElapsed - lastMidnightCheckMs > 30_000L) {
                    lastMidnightCheckMs = nowElapsed
                    onMidnightCheck()
                }
                delay(33L)
            }
        }
    }

    val total = state.durationMillis.coerceAtLeast(1L)
    val displaySecond by remember {
        derivedStateOf { (liveRemainingMs.longValue.coerceAtLeast(0L) + 999L) / 1000L }
    }

    SaatProgressRing(
        progressProvider = {
            (liveRemainingMs.longValue.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        },
        size = ringSize,
        strokeWidth = 8.dp,
        animating = state.status == RunStatus.RUNNING,
        modifier = Modifier
            .clip(RoundedCornerShape(ringSize / 2))
            .combinedClickable(onClick = onRingClick)
            .testTag("pomodoro_ring_duration"),
    ) {
        Text(
            text = formatMmSs(displaySecond * 1000L),
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = if (displaySecond >= 3600L) 46.sp else 62.sp,
            ),
            color = SaatCream,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.pomodoro_session_progress, state.sessionIndex),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = SaatMuted,
        )
    }
}
