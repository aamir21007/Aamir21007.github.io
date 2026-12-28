package io.github.aamir21007.dolls.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** Corners whose curve starts early and ends late, so edges flow into them without a visible join. */
class Smooth(private val r: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(smooth(size, with(density) { r.toPx() }))
    override fun equals(other: Any?) = other is Smooth && other.r == r
    override fun hashCode() = r.hashCode()
}
val Capsule = Smooth(999.dp)

fun smooth(size: Size, radius: Float, inset: Float = 0f): Path {
    val w = size.width - inset * 2; val h = size.height - inset * 2; val most = min(w, h) / 2; val r = min(radius - inset, most).coerceAtLeast(0f)
    // Reach further along the edge than a circle would, as far as there is room.
    val e = min(r * 1.45f, most); val c = r * 0.10f + (1.45f - e / r.coerceAtLeast(0.01f)) * r * 0.62f
    return Path().apply {
        val x0 = inset; val y0 = inset; val x1 = inset + w; val y1 = inset + h
        moveTo(x0 + e, y0); lineTo(x1 - e, y0); cubicTo(x1 - c, y0, x1, y0 + c, x1, y0 + e); lineTo(x1, y1 - e); cubicTo(x1, y1 - c, x1 - c, y1, x1 - e, y1)
        lineTo(x0 + e, y1); cubicTo(x0 + c, y1, x0, y1 - c, x0, y1 - e); lineTo(x0, y0 + e); cubicTo(x0, y0 + c, x0 + c, y0, x0 + e, y0); close()
    }
}
