package com.example.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.RunStatus
import com.example.data.SoundOption
import com.example.data.TimerState
import com.example.system.currentBootCount
import com.example.system.formatMmSs
import com.example.system.formatTimeHHmm
import com.example.system.resolveRemainingMillis
import com.example.ui.components.AggressiveModeBanner
import com.example.ui.components.CustomTimerDialog
import com.example.ui.components.SaatActionPill
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatHeader
import com.example.ui.components.SaatPillChip
import com.example.ui.components.SaatProgressRing
import com.example.ui.components.SoundPickerSheet
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatMuted
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun TimerScreen(
    state: TimerState,
    deviceSounds: List<SoundOption>,
    onLoadSounds: () -> Unit,
    onSelectDuration: (Long) -> Unit,
    onPrimaryClick: () -> Unit,
    onCancel: () -> Unit,
    onSelectSound: (SoundOption) -> Unit,
    showBatteryBanner: Boolean = false,
    onRequestBatteryExemption: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCustomDialog by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }

    val presets = remember {
        listOf(
            1 * 60_000L to R.string.timer_preset_1,
            5 * 60_000L to R.string.timer_preset_5,
            10 * 60_000L to R.string.timer_preset_10,
            30 * 60_000L to R.string.timer_preset_30,
        )
    }

    val primaryLabel = when (state.status) {
        RunStatus.IDLE -> stringResource(R.string.pomodoro_start)
        RunStatus.RUNNING -> stringResource(R.string.pomodoro_pause)
        RunStatus.PAUSED -> stringResource(R.string.pomodoro_resume)
        RunStatus.RINGING -> stringResource(R.string.ring_complete)
    }

    // Compute end time text only once per minute / targetEnd change instead of every frame.
    val endAtFormatted = remember(state.status, state.targetEndWallMillis) {
        if (state.status == RunStatus.RUNNING && state.targetEndWallMillis > 0L) {
            val endTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(state.targetEndWallMillis), ZoneId.systemDefault())
            formatTimeHHmm(endTime)
        } else {
            ""
        }
    }
    val ringSubtitle = when (state.status) {
        RunStatus.RUNNING -> if (endAtFormatted.isNotEmpty()) stringResource(R.string.timer_end_at, endAtFormatted) else ""
        RunStatus.PAUSED -> stringResource(R.string.timer_paused)
        else -> ""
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
                eyebrow = stringResource(R.string.timer_eyebrow),
                title = stringResource(R.string.timer_title),
            )

            if (showBatteryBanner) {
                Spacer(modifier = Modifier.height(14.dp))
                AggressiveModeBanner(onOpenClick = onRequestBatteryExemption)
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 4 quick preset chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { (millis, labelRes) ->
                    SaatPillChip(
                        label = stringResource(labelRes),
                        selected = state.selectedDurationMillis == millis,
                        onClick = { onSelectDuration(millis) },
                        modifier = Modifier.weight(1f),
                        testTag = "timer_preset_${millis / 60_000L}",
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            TimerRingAndDigits(
                state = state,
                ringSize = ringSize,
                ringSubtitle = ringSubtitle,
                onRingClick = { showCustomDialog = true },
                context = context,
                lifecycleOwner = lifecycleOwner,
            )

            Spacer(modifier = Modifier.height(34.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SaatActionPill(
                    label = stringResource(R.string.timer_cancel),
                    primary = false,
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    height = 58.dp,
                    testTag = "timer_cancel_button",
                )
                SaatActionPill(
                    label = primaryLabel,
                    primary = true,
                    onClick = onPrimaryClick,
                    enabled = state.selectedDurationMillis > 0L || state.status == RunStatus.RINGING,
                    modifier = Modifier.weight(1.35f),
                    height = 58.dp,
                    testTag = "timer_primary_button",
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            SaatCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .clickable {
                        onLoadSounds()
                        showSoundPicker = true
                    }
                    .testTag("timer_sound_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.timer_sound_label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SaatMuted,
                    )
                    Text(
                        text = state.soundTitle.ifBlank { stringResource(R.string.sound_default_alarm) },
                        style = MaterialTheme.typography.bodyLarge,
                        color = SaatCream,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomTimerDialog(
            initialMillis = state.selectedDurationMillis,
            onConfirm = { millis ->
                onSelectDuration(millis)
                showCustomDialog = false
            },
            onDismiss = { showCustomDialog = false },
        )
    }

    if (showSoundPicker) {
        SoundPickerSheet(
            sounds = deviceSounds,
            selectedUri = state.soundUri,
            onSelect = onSelectSound,
            onDismiss = { showSoundPicker = false },
        )
    }
}

@Composable
private fun TimerRingAndDigits(
    state: TimerState,
    ringSize: Dp,
    ringSubtitle: String,
    onRingClick: () -> Unit,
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
        state.selectedDurationMillis,
    ) {
        if (state.status != RunStatus.RUNNING) {
            liveRemainingMs.longValue = state.remainingMillis
            return@LaunchedEffect
        }
        val boot = currentBootCount(context)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                liveRemainingMs.longValue = resolveRemainingMillis(
                    remainingWhenPaused = state.remainingMillis,
                    targetEndElapsedMillis = state.targetEndElapsedMillis,
                    targetEndWallMillis = state.targetEndWallMillis,
                    savedBootCount = state.bootCount,
                    nowElapsedMillis = SystemClock.elapsedRealtime(),
                    nowWallMillis = System.currentTimeMillis(),
                    currentBootCount = boot,
                )
                delay(33L)
            }
        }
    }

    val total = state.selectedDurationMillis.coerceAtLeast(1L)
    val displaySecond by remember {
        derivedStateOf { (liveRemainingMs.longValue.coerceAtLeast(0L) + 999L) / 1000L }
    }

    SaatProgressRing(
        progressProvider = {
            if (state.selectedDurationMillis <= 0L) 0f
            else (liveRemainingMs.longValue.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        },
        size = ringSize,
        strokeWidth = 8.dp,
        animating = state.status == RunStatus.RUNNING,
        modifier = Modifier
            .clip(RoundedCornerShape(ringSize / 2))
            .clickable(enabled = state.status != RunStatus.RUNNING, onClick = onRingClick)
            .testTag("timer_ring_custom"),
    ) {
        Text(
            text = formatMmSs(displaySecond * 1000L),
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = if (displaySecond >= 3600L) 46.sp else 62.sp,
            ),
            color = SaatCream,
        )
        if (ringSubtitle.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = ringSubtitle,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = SaatMuted,
            )
        }
    }
}
