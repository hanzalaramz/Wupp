package com.wa.beastclient.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.WuppTickStyle

/** Receipt progress, from waiting to send through to read. */
enum class ReceiptLevel { PENDING, SENT, DELIVERED, READ }

fun receiptLevelOf(status: String): ReceiptLevel = when (status.uppercase()) {
    "READ", "PLAYED" -> ReceiptLevel.READ
    "DELIVERED" -> ReceiptLevel.DELIVERED
    "SENT", "LOCAL_SENT" -> ReceiptLevel.SENT
    else -> ReceiptLevel.PENDING
}

/**
 * Draws a receipt in one of the custom [WuppTickStyle]s. Every style keeps the same reading:
 * one mark = sent, two = delivered, two in the read colour = read.
 */
@Composable
fun ReceiptGlyph(
    level: ReceiptLevel,
    style: WuppTickStyle,
    tint: Color,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(width = 17.dp, height = 11.5.dp)
            .semantics { contentDescription = description }
    ) {
        if (level == ReceiptLevel.PENDING) {
            drawPending(tint)
            return@Canvas
        }
        val marks = if (level == ReceiptLevel.SENT) 1 else 2
        when (style) {
            WuppTickStyle.AUTO, WuppTickStyle.CLASSIC, WuppTickStyle.THREAD -> drawThreadChecks(marks, tint)
            WuppTickStyle.DOTS -> drawDots(marks, tint, filled = level != ReceiptLevel.SENT)
            WuppTickStyle.RINGS -> drawRings(marks, tint, filled = level == ReceiptLevel.READ)
            WuppTickStyle.DIAMONDS -> drawDiamonds(marks, tint, filled = level == ReceiptLevel.READ)
            WuppTickStyle.BARS -> drawBars(
                count = when (level) {
                    ReceiptLevel.SENT -> 1
                    ReceiptLevel.DELIVERED -> 2
                    else -> 3
                },
                tint = tint
            )
        }
    }
}

private fun DrawScope.drawPending(tint: Color) {
    val r = size.height * 0.36f
    val c = Offset(size.width - r - 1.dp.toPx(), size.height / 2f)
    val w = 1.2.dp.toPx()
    drawCircle(tint, radius = r, center = c, style = Stroke(width = w))
    drawLine(tint, c, Offset(c.x, c.y - r * 0.6f), strokeWidth = w, cap = StrokeCap.Round)
    drawLine(tint, c, Offset(c.x + r * 0.45f, c.y), strokeWidth = w, cap = StrokeCap.Round)
}

private fun DrawScope.drawThreadChecks(marks: Int, tint: Color) {
    val w = 1.35.dp.toPx()
    val h = size.height
    val step = 4.6.dp.toPx()
    val checkW = size.width - step - 1.dp.toPx()
    val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    repeat(marks) { i ->
        // Second check sits to the right, so a single check lines up where the pair ends.
        val dx = if (marks == 1) step else i * step
        val path = Path().apply {
            moveTo(dx + w, h * 0.55f)
            lineTo(dx + checkW * 0.36f, h * 0.84f)
            lineTo(dx + checkW, h * 0.16f)
        }
        drawPath(path, tint, style = stroke)
    }
}

private fun DrawScope.drawDots(marks: Int, tint: Color, filled: Boolean) {
    val r = 2.3.dp.toPx()
    val gap = 2.2.dp.toPx()
    val cy = size.height / 2f
    var cx = size.width - r - 0.5.dp.toPx()
    repeat(marks) {
        drawCircle(
            tint,
            radius = r,
            center = Offset(cx, cy),
            style = if (filled) Fill else Stroke(width = 1.2.dp.toPx())
        )
        cx -= r * 2f + gap
    }
}

private fun DrawScope.drawRings(marks: Int, tint: Color, filled: Boolean) {
    val r = size.height * 0.36f
    val cy = size.height / 2f
    var cx = size.width - r - 0.8.dp.toPx()
    val w = 1.25.dp.toPx()
    repeat(marks) { i ->
        if (filled && i == 0) {
            drawCircle(tint, radius = r, center = Offset(cx, cy))
            // A small knocked-out check inside the front ring.
            val p = Path().apply {
                moveTo(cx - r * 0.45f, cy + r * 0.02f)
                lineTo(cx - r * 0.1f, cy + r * 0.38f)
                lineTo(cx + r * 0.5f, cy - r * 0.36f)
            }
            drawPath(p, Color.Black.copy(alpha = 0.55f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawCircle(tint, radius = r, center = Offset(cx, cy), style = Stroke(width = w))
        }
        cx -= r * 1.25f
    }
}

private fun DrawScope.drawDiamonds(marks: Int, tint: Color, filled: Boolean) {
    val half = size.height * 0.36f
    val cy = size.height / 2f
    var cx = size.width - half - 0.8.dp.toPx()
    repeat(marks) {
        val p = Path().apply {
            moveTo(cx, cy - half)
            lineTo(cx + half * 0.8f, cy)
            lineTo(cx, cy + half)
            lineTo(cx - half * 0.8f, cy)
            close()
        }
        drawPath(
            p,
            tint,
            style = if (filled) Fill else Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
        )
        cx -= half * 1.9f
    }
}

private fun DrawScope.drawBars(count: Int, tint: Color) {
    val barW = 2.4.dp.toPx()
    val gap = 1.8.dp.toPx()
    val full = size.height * 0.9f
    val bottom = size.height * 0.95f
    val startX = size.width - (barW * 3 + gap * 2) - 0.5.dp.toPx()
    for (i in 0 until 3) {
        val h = full * (0.45f + 0.275f * i)
        val x = startX + i * (barW + gap)
        drawRoundRect(
            color = if (i < count) tint else tint.copy(alpha = 0.25f),
            topLeft = Offset(x, bottom - h),
            size = Size(barW, h),
            cornerRadius = CornerRadius(barW / 2f)
        )
    }
}
