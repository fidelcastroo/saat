package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.WorldCity
import com.example.system.formatClockDiff
import com.example.system.formatTimeHHmm
import com.example.system.localCityLabel
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatHeader
import com.example.ui.components.WorldCityPickerSheet
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatSurface
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ClockScreen(
    worldCities: List<WorldCity>,
    onReplaceCity: (index: Int, city: WorldCity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    // Update analog dial smoothly ONLY while lifecycle is STARTED.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = ZonedDateTime.now()
                delay(50L)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val dialSize: Dp = (maxWidth * 0.72f).coerceIn(200.dp, 286.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 18.dp, bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SaatHeader(
                eyebrow = localCityLabel(now.zone),
                title = stringResource(R.string.clock_title),
            )

            Spacer(modifier = Modifier.height(22.dp))

            MinimalAnalogClock(
                time = now,
                size = dialSize,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = formatTimeHHmm(now),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                color = SaatCream,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                worldCities.forEachIndexed { index, city ->
                    val zoned = now.withZoneSameInstant(
                        runCatching { ZoneId.of(city.zoneId) }.getOrDefault(now.zone)
                    )
                    SaatCard(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { editingSlotIndex = index }
                            .testTag("world_clock_card_$index"),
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
                                    text = city.cityName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SaatCream,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatClockDiff(context, city.zoneId, now),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SaatMuted,
                                )
                            }
                            Text(
                                text = formatTimeHHmm(zoned),
                                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 32.sp),
                                color = SaatCream,
                            )
                        }
                    }
                }
            }
        }
    }

    editingSlotIndex?.let { index ->
        WorldCityPickerSheet(
            context = context,
            onSelect = { city -> onReplaceCity(index, city) },
            onDismiss = { editingSlotIndex = null },
        )
    }
}

@Composable
private fun MinimalAnalogClock(
    time: ZonedDateTime,
    size: Dp,
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Subtle dark face + thin outer hairline border
            drawCircle(
                color = SaatSurface.copy(alpha = 0.45f),
                radius = radius - 1.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = SaatBorder,
                radius = radius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // 60 radial tick marks (every 5th tick longer)
            val tickOuter = radius - 8.dp.toPx()
            for (i in 0 until 60) {
                val angleRad = Math.toRadians((i * 6 - 90).toDouble())
                val isMajor = i % 5 == 0
                val tickLength = if (isMajor) 14.dp.toPx() else 6.dp.toPx()
                val tickInner = tickOuter - tickLength
                val start = Offset(
                    center.x + (cos(angleRad) * tickInner).toFloat(),
                    center.y + (sin(angleRad) * tickInner).toFloat(),
                )
                val end = Offset(
                    center.x + (cos(angleRad) * tickOuter).toFloat(),
                    center.y + (sin(angleRad) * tickOuter).toFloat(),
                )
                drawLine(
                    color = if (isMajor) SaatMuted else SaatMuted.copy(alpha = 0.65f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Smooth interpolated hands
            val secWithFrac = time.second + time.nano / 1_000_000_000.0
            val minWithFrac = time.minute + secWithFrac / 60.0
            val hourWithFrac = (time.hour % 12) + minWithFrac / 60.0

            val hourAngle = Math.toRadians(hourWithFrac * 30.0 - 90.0)
            val minuteAngle = Math.toRadians(minWithFrac * 6.0 - 90.0)
            val secondAngle = Math.toRadians(secWithFrac * 6.0 - 90.0)

            // Hour hand (thick cream)
            drawLine(
                color = SaatCream,
                start = center,
                end = Offset(
                    center.x + (cos(hourAngle) * radius * 0.46f).toFloat(),
                    center.y + (sin(hourAngle) * radius * 0.46f).toFloat(),
                ),
                strokeWidth = 6.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Minute hand (medium-thick cream)
            drawLine(
                color = SaatCream,
                start = center,
                end = Offset(
                    center.x + (cos(minuteAngle) * radius * 0.66f).toFloat(),
                    center.y + (sin(minuteAngle) * radius * 0.66f).toFloat(),
                ),
                strokeWidth = 4.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Second hand (thin champagne gold with small tail)
            val tailLen = radius * 0.14f
            drawLine(
                color = SaatGold,
                start = Offset(
                    center.x - (cos(secondAngle) * tailLen).toFloat(),
                    center.y - (sin(secondAngle) * tailLen).toFloat(),
                ),
                end = Offset(
                    center.x + (cos(secondAngle) * radius * 0.74f).toFloat(),
                    center.y + (sin(secondAngle) * radius * 0.74f).toFloat(),
                ),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Center gold cap dot
            drawCircle(
                color = SaatGold,
                radius = 5.dp.toPx(),
                center = center,
            )
        }
    }
}
