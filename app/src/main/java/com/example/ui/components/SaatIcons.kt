package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight minimalist line ImageVectors matching the exact attached bottom-bar reference.
 * Zero dependency on material-icons-extended to keep APK tiny and rendering fast.
 */
object SaatIcons {
    private val strokeBrush = SolidColor(Color.White)

    val Clock: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatClock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 3.5f)
                close()
            }
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 7.2f)
                lineTo(12f, 12f)
                lineTo(15.6f, 14.2f)
            }
        }.build()
    }

    val Alarm: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatAlarm",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Clock body
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 6.2f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 6.2f)
                close()
            }
            // Left and right twin bells
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4.0f, 7.0f)
                lineTo(7.2f, 4.2f)
                moveTo(20.0f, 7.0f)
                lineTo(16.8f, 4.2f)
            }
            // Hands inside alarm clock
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 9.5f)
                lineTo(12f, 13.5f)
                lineTo(14.8f, 15.2f)
            }
        }.build()
    }

    val Pomodoro: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatPomodoro",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Tomato circle outline
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 7.2f)
                arcTo(6.8f, 6.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 7.2f)
                close()
            }
            // Minimalist leaf/stem crown on top
            path(
                stroke = strokeBrush,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 7.0f)
                lineTo(12f, 4.0f)
                moveTo(12f, 6.5f)
                lineTo(9.2f, 4.7f)
                moveTo(12f, 6.5f)
                lineTo(14.8f, 4.7f)
            }
        }.build()
    }

    val Timer: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatTimer",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Top & bottom horizontal bars
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(7.0f, 4.0f)
                lineTo(17.0f, 4.0f)
                moveTo(7.0f, 20.0f)
                lineTo(17.0f, 20.0f)
            }
            // Hourglass pinched silhouette
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.2f, 4.0f)
                lineTo(8.2f, 7.2f)
                curveTo(8.2f, 9.8f, 12.0f, 11.6f, 12.0f, 12.0f)
                curveTo(12.0f, 12.4f, 15.8f, 14.2f, 15.8f, 16.8f)
                lineTo(15.8f, 20.0f)
                moveTo(15.8f, 4.0f)
                lineTo(15.8f, 7.2f)
                curveTo(15.8f, 9.8f, 12.0f, 11.6f, 12.0f, 12.0f)
                curveTo(12.0f, 12.4f, 8.2f, 14.2f, 8.2f, 16.8f)
                lineTo(8.2f, 20.0f)
            }
        }.build()
    }

    val Stopwatch: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatStopwatch",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Stopwatch body
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 6.8f)
                arcTo(6.9f, 6.9f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.99f, 6.8f)
                close()
            }
            // Top crown button & right angled side button
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(9.8f, 3.6f)
                lineTo(14.2f, 3.6f)
                moveTo(12.0f, 3.6f)
                lineTo(12.0f, 6.4f)
                moveTo(17.2f, 7.8f)
                lineTo(19.0f, 6.0f)
            }
            // Diagonal hand
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12.0f, 13.7f)
                lineTo(15.2f, 10.6f)
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder(
            name = "SaatClose",
            defaultWidth = 20.dp,
            defaultHeight = 20.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = strokeBrush,
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }.build()
    }
}
