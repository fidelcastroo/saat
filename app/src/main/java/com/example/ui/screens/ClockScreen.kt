package com.example.ui.screens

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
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
import com.example.ui.components.AggressiveModeBanner
import com.example.ui.components.SaatCard
import com.example.ui.components.SaatHeader
import com.example.ui.components.WorldCityPickerSheet
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatSurface
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ClockScreen(
    worldCities: List<WorldCity>,
    onReplaceCity: (index: Int, city: WorldCity) -> Unit,
    showBatteryBanner: Boolean = false,
    onRequestBatteryExemption: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val nowWallMillis = remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }

    // Recompose text labels & world clock cards ONLY once per minute.
    val currentMinuteEpoch by remember {
        derivedStateOf { nowWallMillis.longValue / 60_000L }
    }
    val zoneId = remember(currentMinuteEpoch) { ZoneId.systemDefault() }
    val displayTime = remember(currentMinuteEpoch, zoneId) {
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(currentMinuteEpoch * 60_000L), zoneId)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val dialSize: Dp = (maxWidth * 0.72f).coerceIn(200.dp, 286.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 18.dp, bottom = 114.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SaatHeader(
                eyebrow = localCityLabel(zoneId),
                title = stringResource(R.string.clock_title),
            )

            if (showBatteryBanner) {
                Spacer(modifier = Modifier.height(14.dp))
                AggressiveModeBanner(onOpenClick = onRequestBatteryExemption)
            }

            Spacer(modifier = Modifier.height(20.dp))

            MinimalAnalogClock(
                nowWallMillis = nowWallMillis,
                lifecycleOwner = lifecycleOwner,
                zoneId = zoneId,
                size = dialSize,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = formatTimeHHmm(displayTime),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                color = SaatCream,
            )

            Spacer(modifier = Modifier.height(24.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                worldCities.forEachIndexed { index, city ->
                    val zoned = displayTime.withZoneSameInstant(
                        runCatching { ZoneId.of(city.zoneId) }.getOrDefault(zoneId),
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
                                    text = formatClockDiff(context, city.zoneId, displayTime),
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
    nowWallMillis: androidx.compose.runtime.MutableLongState,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    zoneId: ZoneId,
    size: Dp,
) {
    // Drive smooth sweep using delay(16L) instead of withFrameNanos so Animator scale 0x never freezes hands.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowWallMillis.longValue = System.currentTimeMillis()
                delay(16L)
            }
        }
    }

    val nowWallMillisProvider: () -> Long = { nowWallMillis.longValue }

    Box(
        modifier = Modifier
            .size(size)
            .preferredFrameRate(FrameRateCategory.High)
            .drawWithCache {
                val radius = this.size.minDimension / 2f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val borderStroke = Stroke(width = 1.2.dp.toPx())
                val faceRadius = radius - 1.dp.toPx()
                val faceColor = SaatSurface.copy(alpha = 0.45f)
                val minorTickColor = SaatMuted.copy(alpha = 0.65f)
                val majorTickStrokePx = 1.6.dp.toPx()
                val minorTickStrokePx = 1.2.dp.toPx()
                val hourStrokePx = 6.2.dp.toPx()
                val minStrokePx = 4.2.dp.toPx()
                val secStrokePx = 1.8.dp.toPx()
                val capRadiusPx = 5.dp.toPx()
                val hourLen = radius * 0.46f
                val minLen = radius * 0.66f
                val secLen = radius * 0.74f
                val tailLen = radius * 0.14f

                // Pre-compute all 60 radial tick endpoints once per size change.
                val tickOuter = radius - 8.dp.toPx()
                val majorLen = 14.dp.toPx()
                val minorLen = 6.dp.toPx()
                val tickStartX = FloatArray(60)
                val tickStartY = FloatArray(60)
                val tickEndX = FloatArray(60)
                val tickEndY = FloatArray(60)
                for (i in 0 until 60) {
                    val angleRad = Math.toRadians((i * 6 - 90).toDouble())
                    val c = cos(angleRad).toFloat()
                    val s = sin(angleRad).toFloat()
                    val tickInner = tickOuter - if (i % 5 == 0) majorLen else minorLen
                    tickStartX[i] = center.x + c * tickInner
                    tickStartY[i] = center.y + s * tickInner
                    tickEndX[i] = center.x + c * tickOuter
                    tickEndY[i] = center.y + s * tickOuter
                }

                // Cache zone offset per minute inside draw cache (zero Instant/ZonedDateTime alloc per frame).
                var cachedEpochMinute = Long.MIN_VALUE
                var cachedOffsetMillis = 0L

                onDrawBehind {
                    drawCircle(color = faceColor, radius = faceRadius, center = center)
                    drawCircle(color = SaatBorder, radius = faceRadius, center = center, style = borderStroke)

                    for (i in 0 until 60) {
                        val isMajor = i % 5 == 0
                        drawLine(
                            color = if (isMajor) SaatMuted else minorTickColor,
                            start = Offset(tickStartX[i], tickStartY[i]),
                            end = Offset(tickEndX[i], tickEndY[i]),
                            strokeWidth = if (isMajor) majorTickStrokePx else minorTickStrokePx,
                            cap = StrokeCap.Round,
                        )
                    }

                    val wallMillis = nowWallMillisProvider()
                    val epochMin = wallMillis / 60_000L
                    if (epochMin != cachedEpochMinute) {
                        cachedEpochMinute = epochMin
                        cachedOffsetMillis = zoneId.rules.getOffset(Instant.ofEpochMilli(wallMillis)).totalSeconds * 1000L
                    }

                    val localMillis = wallMillis + cachedOffsetMillis
                    val millisIn12Hours = ((localMillis % 43_200_000L) + 43_200_000L) % 43_200_000L
                    val secWithFrac = (millisIn12Hours % 60_000L) / 1000.0
                    val minWithFrac = (millisIn12Hours % 3_600_000L) / 60_000.0
                    val hourWithFrac = millisIn12Hours / 3_600_000.0

                    val hourAngle = Math.toRadians(hourWithFrac * 30.0 - 90.0)
                    val minuteAngle = Math.toRadians(minWithFrac * 6.0 - 90.0)
                    val secondAngle = Math.toRadians(secWithFrac * 6.0 - 90.0)

                    drawLine(
                        color = SaatCream,
                        start = center,
                        end = Offset(
                            center.x + cos(hourAngle).toFloat() * hourLen,
                            center.y + sin(hourAngle).toFloat() * hourLen,
                        ),
                        strokeWidth = hourStrokePx,
                        cap = StrokeCap.Round,
                    )

                    drawLine(
                        color = SaatCream,
                        start = center,
                        end = Offset(
                            center.x + cos(minuteAngle).toFloat() * minLen,
                            center.y + sin(minuteAngle).toFloat() * minLen,
                        ),
                        strokeWidth = minStrokePx,
                        cap = StrokeCap.Round,
                    )

                    val secCos = cos(secondAngle).toFloat()
                    val secSin = sin(secondAngle).toFloat()
                    drawLine(
                        color = SaatGold,
                        start = Offset(center.x - secCos * tailLen, center.y - secSin * tailLen),
                        end = Offset(center.x + secCos * secLen, center.y + secSin * secLen),
                        strokeWidth = secStrokePx,
                        cap = StrokeCap.Round,
                    )

                    drawCircle(color = SaatGold, radius = capRadiusPx, center = center)
                }
            },
    )
}
