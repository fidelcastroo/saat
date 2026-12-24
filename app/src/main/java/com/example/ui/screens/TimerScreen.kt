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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.example.ui.components.CustomTimerDialog
import com.example.ui.components.SaatActionPill
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatHeader
import com.example.ui.components.SaatPillChip
import com.example.ui.components.SaatProgressRing
import com.example.ui.components.SoundPickerSheet
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatMuted
import kotlinx.coroutines.delay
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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var liveRemaining by remember(state.status, state.remainingMillis, state.targetEndElapsedMillis) {
        mutableLongStateOf(state.remainingMillis)
    }
    var showCustomDialog by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }

    LaunchedEffect(lifecycleOwner, state.status, state.targetEndElapsedMillis, state.targetEndWallMillis) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                liveRemaining = if (state.status == RunStatus.RUNNING) {
                    resolveRemainingMillis(
                        remainingWhenPaused = state.remainingMillis,
                        targetEndElapsedMillis = state.targetEndElapsedMillis,
                        targetEndWallMillis = state.targetEndWallMillis,
                        savedBootCount = state.bootCount,
                        nowElapsedMillis = SystemClock.elapsedRealtime(),
                        nowWallMillis = System.currentTimeMillis(),
                        currentBootCount = currentBootCount(context),
                    )
                } else {
                    state.remainingMillis
                }
                delay(if (state.status == RunStatus.RUNNING) 120L else 1_000L)
            }
        }
    }

    val total = state.selectedDurationMillis.coerceAtLeast(1L)
    val progress = if (state.selectedDurationMillis <= 0L) 0f else (liveRemaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    val presets = listOf(
        1 * 60_000L to stringResource(R.string.timer_preset_1),
        5 * 60_000L to stringResource(R.string.timer_preset_5),
        10 * 60_000L to stringResource(R.string.timer_preset_10),
        30 * 60_000L to stringResource(R.string.timer_preset_30),
    )

    val primaryLabel = when (state.status) {
        RunStatus.IDLE -> stringResource(R.string.pomodoro_start)
        RunStatus.RUNNING -> stringResource(R.string.pomodoro_pause)
        RunStatus.PAUSED -> stringResource(R.string.pomodoro_resume)
        RunStatus.RINGING -> stringResource(R.string.ring_complete)
    }

    val ringSubtitle = when (state.status) {
        RunStatus.RUNNING -> {
            val endInstant = Instant.ofEpochMilli(System.currentTimeMillis() + liveRemaining)
            val endTime = ZonedDateTime.ofInstant(endInstant, ZoneId.systemDefault())
            stringResource(R.string.timer_end_at, formatTimeHHmm(endTime))
        }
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
                .padding(top = 18.dp, bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SaatHeader(
                eyebrow = stringResource(R.string.timer_eyebrow),
                title = stringResource(R.string.timer_title),
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 4 quick preset chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { (millis, label) ->
                    SaatPillChip(
                        label = label,
                        selected = state.selectedDurationMillis == millis,
                        onClick = { onSelectDuration(millis) },
                        modifier = Modifier.weight(1f),
                        testTag = "timer_preset_${millis / 60_000L}",
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            SaatProgressRing(
                progress = progress,
                size = ringSize,
                strokeWidth = 8.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(ringSize / 2))
                    .clickable(enabled = state.status != RunStatus.RUNNING) {
                        showCustomDialog = true
                    }
                    .testTag("timer_ring_custom"),
            ) {
                Text(
                    text = formatMmSs(liveRemaining),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = if (liveRemaining >= 3600_000L) 46.sp else 62.sp,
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
