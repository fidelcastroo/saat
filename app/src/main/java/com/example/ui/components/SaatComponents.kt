package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SaatTab
import com.example.ui.theme.SaatBorder
import com.example.ui.theme.SaatCream
import com.example.ui.theme.SaatGold
import com.example.ui.theme.SaatMuted
import com.example.ui.theme.SaatOnGold
import com.example.ui.theme.SaatSurface

@Composable
fun SaatHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = SaatGold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = SaatCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Matches the user's attached bottom navigation bar screenshot 100%:
 * - Dark floating rounded pill container (#17181D + #2A2B31 hairline border)
 * - 5 custom lightweight ImageVector line icons above single-line Turkish labels
 * - Wide champagne-gold squircle (#D9B77A) active highlight covering both icon & text
 * - Safe on 320-360dp narrow screens (no wrapping/clipping)
 */
@Composable
fun SaatFloatingBottomBar(
    selectedTab: SaatTab,
    onSelectTab: (SaatTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember {
        listOf(
            Triple(SaatTab.CLOCK, R.string.tab_clock, SaatIcons.Clock),
            Triple(SaatTab.ALARM, R.string.tab_alarm, SaatIcons.Alarm),
            Triple(SaatTab.POMODORO, R.string.tab_pomodoro, SaatIcons.Pomodoro),
            Triple(SaatTab.TIMER, R.string.tab_timer, SaatIcons.Timer),
            Triple(SaatTab.STOPWATCH, R.string.tab_stopwatch, SaatIcons.Stopwatch),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(38.dp),
            color = SaatSurface,
            border = BorderStroke(1.dp, SaatBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { (tab, labelRes, icon) ->
                    val isSelected = tab == selectedTab
                    val label = stringResource(labelRes)
                    val weight = when (tab) {
                        SaatTab.CLOCK -> 0.85f
                        SaatTab.ALARM -> 0.88f
                        SaatTab.POMODORO -> 1.04f
                        SaatTab.TIMER -> 1.15f
                        SaatTab.STOPWATCH -> 1.12f
                    }
                    val contentColor = if (isSelected) SaatOnGold else SaatMuted

                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(30.dp))
                            .background(if (isSelected) SaatGold else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = if (isSelected) SaatOnGold else SaatGold),
                                onClick = { onSelectTab(tab) },
                            )
                            .padding(horizontal = 2.dp)
                            .testTag("nav_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = label,
                                color = contentColor,
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AggressiveModeBanner(
    onOpenClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenClick)
            .testTag("aggressive_mode_banner"),
        shape = RoundedCornerShape(16.dp),
        color = SaatSurface,
        border = BorderStroke(1.dp, SaatGold.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.aggressive_banner_text),
                color = SaatCream,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Text(
                text = stringResource(R.string.aggressive_banner_action),
                color = SaatGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SaatCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = SaatSurface,
        border = BorderStroke(1.dp, SaatBorder),
        content = content,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SaatPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    testTag: String? = null,
) {
    val borderColor = if (selected) SaatGold else SaatBorder
    val textColor = if (selected) SaatGold else SaatMuted

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(24.dp),
        color = SaatSurface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SaatActionPill(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 58.dp,
    testTag: String? = null,
) {
    val bgColor = when {
        primary && enabled -> SaatGold
        primary && !enabled -> SaatGold.copy(alpha = 0.35f)
        else -> SaatSurface
    }
    val textColor = when {
        primary && enabled -> SaatOnGold
        primary && !enabled -> SaatOnGold.copy(alpha = 0.6f)
        !enabled -> SaatMuted.copy(alpha = 0.5f)
        else -> SaatCream
    }
    val border = if (primary) null else BorderStroke(1.dp, SaatBorder)

    Surface(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(height / 2),
        color = bgColor,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SaatToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val trackColor = if (checked) SaatGold else SaatBorder
    val thumbColor = if (checked) SaatOnGold else SaatMuted
    val thumbOffsetX = if (checked) 24.dp else 4.dp

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) },
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

/**
 * Draw-phase only progress ring (zero allocations in onDraw).
 * Requests FrameRateCategory.High only while actively animating.
 */
@Composable
fun SaatProgressRing(
    progressProvider: () -> Float,
    size: Dp,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 8.dp,
    animating: Boolean = false,
    content: @Composable () -> Unit,
) {
    val frameRateMod = if (animating) Modifier.preferredFrameRate(FrameRateCategory.High) else Modifier
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(frameRateMod)
                .drawWithCache {
                    val strokePx = strokeWidth.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                    val topLeft = Offset(inset, inset)
                    val trackStroke = Stroke(width = strokePx)
                    val arcStroke = Stroke(width = strokePx, cap = StrokeCap.Round)

                    onDrawBehind {
                        drawArc(
                            color = SaatBorder,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = trackStroke,
                        )
                        val sweep = progressProvider().coerceIn(0f, 1f) * 360f
                        if (sweep > 0.2f) {
                            drawArc(
                                color = SaatGold,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = arcStroke,
                            )
                        }
                    }
                },
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}
