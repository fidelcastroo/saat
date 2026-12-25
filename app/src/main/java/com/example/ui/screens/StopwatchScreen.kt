package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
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
import com.example.data.StopwatchState
import com.example.system.formatStopwatchFull
import com.example.system.formatStopwatchParts
import com.example.ui.components.SaatActionPill
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatHeader
import com.example.ui.components.SaatProgressRing
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted

@Composable
fun StopwatchScreen(
    state: StopwatchState,
    elapsedProvider: () -> Long,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    val secondaryLabel = when (state.status) {
        RunStatus.RUNNING -> stringResource(R.string.stopwatch_lap)
        else -> stringResource(R.string.stopwatch_reset)
    }
    val secondaryEnabled = state.status != RunStatus.IDLE

    val primaryLabel = when (state.status) {
        RunStatus.IDLE -> stringResource(R.string.stopwatch_start)
        RunStatus.RUNNING -> stringResource(R.string.stopwatch_stop)
        RunStatus.PAUSED -> stringResource(R.string.stopwatch_resume)
        RunStatus.RINGING -> stringResource(R.string.stopwatch_stop)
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
                eyebrow = stringResource(R.string.stopwatch_eyebrow, state.laps.size + 1),
                title = stringResource(R.string.stopwatch_title),
            )

            Spacer(modifier = Modifier.height(34.dp))

            StopwatchRingAndDigits(
                state = state,
                ringSize = ringSize,
                elapsedProvider = elapsedProvider,
                lifecycleOwner = lifecycleOwner,
            )

            Spacer(modifier = Modifier.height(34.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SaatActionPill(
                    label = secondaryLabel,
                    primary = false,
                    onClick = onSecondaryClick,
                    enabled = secondaryEnabled,
                    modifier = Modifier.weight(1f),
                    height = 58.dp,
                    testTag = "stopwatch_secondary_button",
                )
                SaatActionPill(
                    label = primaryLabel,
                    primary = true,
                    onClick = onPrimaryClick,
                    modifier = Modifier.weight(1.35f),
                    height = 58.dp,
                    testTag = "stopwatch_primary_button",
                )
            }

            if (state.laps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(26.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.laps.forEach { lap ->
                        SaatCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.stopwatch_lap_item, lap.lapNumber),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = SaatMuted,
                                )
                                Text(
                                    text = formatStopwatchFull(lap.splitMillis),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 17.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = SaatCream,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated composable holding a single stable MutableLongState across its lifetime so
 * centisecond updates never recompose buttons/header/lap cards and derivedStateOf never detaches.
 */
@Composable
private fun StopwatchRingAndDigits(
    state: StopwatchState,
    ringSize: Dp,
    elapsedProvider: () -> Long,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
) {
    val liveElapsedMs = remember { mutableLongStateOf(elapsedProvider()) }

    LaunchedEffect(
        lifecycleOwner,
        state.status,
        state.runStartElapsedMillis,
        state.accumulatedMillis,
    ) {
        if (state.status != RunStatus.RUNNING) {
            liveElapsedMs.longValue = elapsedProvider()
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                liveElapsedMs.longValue = elapsedProvider()
                delay(16L)
            }
        }
    }

    SaatProgressRing(
        progressProvider = {
            ((liveElapsedMs.longValue % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f)
        },
        size = ringSize,
        strokeWidth = 8.dp,
        animating = state.status == RunStatus.RUNNING,
    ) {
        StopwatchDigitsReadout(liveElapsedMs = liveElapsedMs)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.stopwatch_total_label),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = SaatMuted,
        )
    }
}

@Composable
private fun StopwatchDigitsReadout(liveElapsedMs: androidx.compose.runtime.MutableLongState) {
    val centiTick by remember(liveElapsedMs) {
        derivedStateOf { liveElapsedMs.longValue.coerceAtLeast(0L) / 10L }
    }
    val millis = centiTick * 10L
    val (mainDigits, subCentis) = formatStopwatchParts(millis)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = mainDigits,
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = if (millis >= 3600_000L) 44.sp else 58.sp,
            ),
            color = SaatCream,
        )
        Text(
            text = subCentis,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraLight,
            ),
            color = SaatGold,
            modifier = Modifier.padding(bottom = 8.dp, start = 2.dp),
        )
    }
}
