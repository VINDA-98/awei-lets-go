package com.partytable.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

enum class AweiArt { Bluff, Words, Handoff }

private val Vanilla = Color(0xFFFFFAE9)
private val Leaf = Color(0xFFC0EB7D)

@Composable
fun AweiCardArt(type: AweiArt, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val factor = size.minDimension / 120f
        translate((size.width - 120f * factor) / 2, (size.height - 120f * factor) / 2) {
            scale(factor, pivot = Offset.Zero) {
                when (type) {
                    AweiArt.Bluff -> drawBluffArt()
                    AweiArt.Words -> drawWordsArt()
                    AweiArt.Handoff -> drawHandoffArt()
                }
            }
        }
    }
}

private fun DrawScope.card(x: Float, y: Float, width: Float, height: Float, radius: Float, color: Color, outline: Boolean = true) {
    val top = Offset(x, y)
    val frame = Size(width, height)
    val corners = CornerRadius(radius, radius)
    drawRoundRect(color, top, frame, corners)
    if (outline) drawRoundRect(AweiPalette.Ink, top, frame, corners, style = Stroke(2.5f))
}

private fun DrawScope.mark(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 2.5f, color: Color = AweiPalette.Ink) {
    drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
}

private fun DrawScope.drawBluffArt() {
    rotate(14f, Offset(70f, 54f)) {
        card(39f, 27f, 63f, 53f, 14f, AweiPalette.Ink, outline = false)
        mark(65f, 78f, 78f, 89f, 5f)
        mark(78f, 89f, 83f, 76f, 5f)
        drawIntoCanvas { canvas ->
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AweiPalette.Yellow.toArgb()
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                textSize = 33f
            }
            canvas.nativeCanvas.drawText("?", 70f, 66f, text)
        }
    }
    rotate(-12f, Offset(42f, 76f)) {
        card(14f, 60f, 58f, 36f, 12f, Vanilla)
        mark(31f, 93f, 24f, 101f, 3f)
        mark(24f, 101f, 24f, 91f, 3f)
        drawCircle(AweiPalette.Ink, 3f, Offset(32f, 78f))
        drawCircle(AweiPalette.Ink, 3f, Offset(43f, 78f))
        drawCircle(AweiPalette.Ink, 3f, Offset(54f, 78f))
    }
    mark(76f, 20f, 81f, 12f)
    mark(88f, 26f, 96f, 22f)
}

private fun DrawScope.drawWordsArt() {
    rotate(-14f, Offset(52f, 60f)) {
        card(30f, 26f, 44f, 68f, 10f, AweiPalette.Primary)
        mark(43f, 74f, 62f, 74f, color = Vanilla)
    }
    rotate(12f, Offset(80f, 68f)) {
        card(57f, 34f, 46f, 68f, 10f, Leaf)
        drawCircle(AweiPalette.Ink, 9f, Offset(78f, 63f), style = Stroke(3.2f))
        mark(85f, 69f, 93f, 77f, 4f)
    }
    mark(84f, 17f, 91f, 10f)
    mark(94f, 22f, 103f, 20f)
}

private fun DrawScope.drawHandoffArt() {
    rotate(-12f, Offset(44f, 58f)) {
        card(18f, 20f, 52f, 76f, 12f, AweiPalette.Primary)
    }
    rotate(10f, Offset(72f, 63f)) {
        card(46f, 25f, 52f, 76f, 12f, AweiPalette.Yellow)
        mark(61f, 63f, 84f, 63f, 5f)
        mark(75f, 54f, 84f, 63f, 5f)
        mark(84f, 63f, 75f, 72f, 5f)
    }
}
