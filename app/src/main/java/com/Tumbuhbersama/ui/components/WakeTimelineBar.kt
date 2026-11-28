package com.Tumbuhbersama.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Tumbuhbersama.config.TreeConfig
import com.Tumbuhbersama.ui.theme.BlushRose
import java.time.LocalTime

/**
 * Editorial 00–24h timeline tick bar highlighting JENDELA BANGUN 04–10
 * and marking the device's current local time.
 */
@Composable
fun WakeTimelineBar(
    currentTime: LocalTime,
    modifier: Modifier = Modifier,
) {
    val outlineColor = MaterialTheme.colorScheme.outline
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bgColor = MaterialTheme.colorScheme.background

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "JENDELA BANGUN 04–10",
            style = MaterialTheme.typography.labelSmall,
            color = BlushRose,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
        ) {
            val w = size.width
            val pad = 12.dp.toPx()
            val trackW = (w - pad * 2f).coerceAtLeast(1f)
            val baseY = size.height * 0.62f

            // Baseline
            drawLine(
                color = outlineColor,
                start = Offset(pad, baseY),
                end = Offset(pad + trackW, baseY),
                strokeWidth = 1.dp.toPx(),
            )

            // Ticks every 2 hours (0, 2, 4, ..., 24)
            for (hour in 0..24 step 2) {
                val x = pad + (hour / 24f) * trackW
                val isMajor = hour % 6 == 0
                val tickH = if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = outlineColor,
                    start = Offset(x, baseY),
                    end = Offset(x, baseY - tickH),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Highlighted wake window 04:00 - 10:00
            val startX = pad + (TreeConfig.WAKE_WINDOW_START_HOUR / 24f) * trackW
            val endX = pad + (TreeConfig.WAKE_WINDOW_END_HOUR / 24f) * trackW
            drawLine(
                color = BlushRose,
                start = Offset(startX, baseY),
                end = Offset(endX, baseY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Current time indicator dot
            val minuteOfDay = currentTime.hour * 60f + currentTime.minute
            val nowFraction = (minuteOfDay / (24f * 60f)).coerceIn(0f, 1f)
            val nowX = pad + nowFraction * trackW
            val active = TreeConfig.isWithinWakeWindow(currentTime)
            val dotColor = if (active) BlushRose else mutedColor
            drawCircle(
                color = dotColor,
                radius = 4.dp.toPx(),
                center = Offset(nowX, baseY),
            )
            drawCircle(
                color = bgColor,
                radius = 2.dp.toPx(),
                center = Offset(nowX, baseY),
            )
        }
    }
}
