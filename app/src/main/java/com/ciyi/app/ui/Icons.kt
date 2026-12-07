package com.ciyi.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/* 用 Canvas 画极简线性图标，避免引入额外图标库依赖。 */

@Composable
fun MenuIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sx = w * 0.18f
        val ex = w * 0.82f
        val stroke = 1.6.dp.toPx()
        listOf(0.32f, 0.50f, 0.68f).forEach { fy ->
            drawLine(tint, Offset(sx, h * fy), Offset(ex, h * fy), stroke, StrokeCap.Round)
        }
    }
}

@Composable
fun SettingsIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        listOf(0.28f to 0.34f, 0.52f to 0.67f, 0.76f to 0.43f).forEach { (fy, fx) ->
            drawLine(tint, Offset(w * 0.16f, h * fy), Offset(w * 0.84f, h * fy), stroke, StrokeCap.Round)
            drawCircle(tint, radius = w * 0.075f, center = Offset(w * fx, h * fy))
        }
    }
}

@Composable
fun PlusIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.width * 0.3f
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke, StrokeCap.Round)
        drawLine(tint, Offset(c.x, c.y - r), Offset(c.x, c.y + r), stroke, StrokeCap.Round)
    }
}

@Composable
fun CheckIcon(modifier: Modifier = Modifier, tint: Color = CiyiAccent) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        val p1 = Offset(w * 0.22f, h * 0.52f)
        val p2 = Offset(w * 0.42f, h * 0.72f)
        val p3 = Offset(w * 0.78f, h * 0.30f)
        drawLine(tint, p1, p2, stroke, StrokeCap.Round)
        drawLine(tint, p2, p3, stroke, StrokeCap.Round)
    }
}

@Composable
fun ChevronDownIcon(modifier: Modifier = Modifier, tint: Color = CiyiMuted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        drawLine(tint, Offset(w * 0.25f, h * 0.40f), Offset(w * 0.5f, h * 0.62f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.62f), Offset(w * 0.75f, h * 0.40f), stroke, StrokeCap.Round)
    }
}

@Composable
fun ChevronUpIcon(modifier: Modifier = Modifier, tint: Color = CiyiMuted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        drawLine(tint, Offset(w * 0.25f, h * 0.62f), Offset(w * 0.5f, h * 0.40f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, h * 0.40f), Offset(w * 0.75f, h * 0.62f), stroke, StrokeCap.Round)
    }
}

@Composable
fun CloseIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.26f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.26f, h * 0.74f), stroke, StrokeCap.Round)
    }
}

@Composable
fun ImportIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.5.dp.toPx()
        // 向下的箭头进入底部横线
        drawLine(tint, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.62f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.34f, h * 0.47f), Offset(w * 0.5f, h * 0.63f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.66f, h * 0.47f), Offset(w * 0.5f, h * 0.63f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, h * 0.80f), Offset(w * 0.78f, h * 0.80f), stroke, StrokeCap.Round)
    }
}

@Composable
fun SpeakerIcon(modifier: Modifier = Modifier, tint: Color = CiyiMuted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val body = Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            lineTo(w * 0.32f, h * 0.38f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.50f, h * 0.80f)
            lineTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.16f, h * 0.62f)
            close()
        }
        drawPath(body, tint)
        val stroke = 1.5.dp.toPx()
        drawArc(
            tint,
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.26f),
            size = Size(w * 0.36f, h * 0.48f),
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        drawArc(
            tint,
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.26f, h * 0.14f),
            size = androidx.compose.ui.geometry.Size(w * 0.58f, h * 0.72f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun TrashIcon(modifier: Modifier = Modifier, tint: Color = CiyiMuted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.3.dp.toPx()
        drawLine(tint, Offset(w * 0.26f, h * 0.30f), Offset(w * 0.74f, h * 0.30f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.42f, h * 0.24f), Offset(w * 0.58f, h * 0.24f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.34f), Offset(w * 0.36f, h * 0.78f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, h * 0.34f), Offset(w * 0.64f, h * 0.78f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.78f), Offset(w * 0.64f, h * 0.78f), stroke, StrokeCap.Round)
    }
}

@Composable
fun SearchIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        val r = w * 0.26f
        drawCircle(tint, radius = r, center = Offset(w * 0.44f, h * 0.42f), style = Stroke(stroke))
        drawLine(tint, Offset(w * 0.64f, h * 0.62f), Offset(w * 0.80f, h * 0.78f), stroke, StrokeCap.Round)
    }
}

@Composable
fun StatsIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.7.dp.toPx()
        drawLine(tint, Offset(w * 0.24f, h * 0.80f), Offset(w * 0.24f, h * 0.56f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.80f), Offset(w * 0.50f, h * 0.34f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.76f, h * 0.80f), Offset(w * 0.76f, h * 0.46f), stroke, StrokeCap.Round)
    }
}

@Composable
fun PencilIcon(modifier: Modifier = Modifier, tint: Color = CiyiMuted) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.3.dp.toPx()
        drawLine(tint, Offset(w * 0.28f, h * 0.72f), Offset(w * 0.72f, h * 0.28f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.34f, h * 0.73f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.24f, h * 0.76f), Offset(w * 0.27f, h * 0.66f), stroke, StrokeCap.Round)
    }
}

@Composable
fun BackIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(tint, Offset(w * 0.60f, h * 0.24f), Offset(w * 0.36f, h * 0.50f), stroke, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.36f, h * 0.50f), Offset(w * 0.60f, h * 0.76f), stroke, StrokeCap.Round)
    }
}

@Composable
fun StarIcon(modifier: Modifier = Modifier, tint: Color = CiyiInk, filled: Boolean = false) {
    Canvas(modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val outer = size.width * 0.42f
        val inner = outer * 0.44f
        val path = Path()
        repeat(10) { i ->
            val angle = Math.toRadians((-90 + i * 36).toDouble())
            val r = if (i % 2 == 0) outer else inner
            val x = c.x + (r * Math.cos(angle)).toFloat()
            val y = c.y + (r * Math.sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) {
            drawPath(path, tint)
        } else {
            drawPath(path, tint, style = Stroke(1.5.dp.toPx()))
        }
    }
}
