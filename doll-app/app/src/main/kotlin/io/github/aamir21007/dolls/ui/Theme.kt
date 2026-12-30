package io.github.aamir21007.dolls.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Colours come from the meadow: moss, pine, lantern and persimmon. [night] runs from 0 (day) to 1 (night), so
 * the change between the two is a dusk and not a switch.
 */
class Tones(val night: Float) {
    private fun mix(day: Long, dark: Long) = lerp(Color(day), Color(dark), night)
    /** Text on glass. */
    val ink = mix(0xFF17302C, 0xFFF3EFE0)
    val soft = mix(0xFF47615B, 0xFFB4C9C2)
    val faint = mix(0xFF7C938C, 0xFF7F9A95)
    /** Milk in the glass. */
    val glass = mix(0x73F8FCF2, 0x6E12303A)
    val glassHigh = mix(0x8CFBFEF7, 0x8A17383F)
    val sunk = mix(0x1A17302C, 0x24000000)
    val line = mix(0x1F17302C, 0x1FF3EFE0)
    val rim = mix(0xF2FFFFFF, 0x66E5F5EC)
    val shade = mix(0x40284A44, 0x80051216)
    /** What is switched on. */
    val moss = mix(0xFF3E8E66, 0xFF63B98B)
    val mossInk = mix(0xFFFFFFFF, 0xFF08231B)
    val sun = mix(0xFFF0A13C, 0xFFFFC76B)
    val persimmon = mix(0xFFDE6A45, 0xFFF58A66)
    val berry = mix(0xFFC8475A, 0xFFF08A95)
    val dark get() = night > 0.5f
}

val LocalTones = compositionLocalOf { Tones(0f) }
/** The two typefaces: one for the app, one for the dolls. */
class Faces(val app: FontFamily, val pixel: FontFamily)
val LocalFaces = staticCompositionLocalOf<Faces> { error("no fonts") }

/** Movement with the feel of real things: quick to start, soft to settle. */
object Motion {
    fun <T> snappy(): AnimationSpec<T> = spring(dampingRatio = 0.78f, stiffness = 520f)
    fun <T> bouncy(): AnimationSpec<T> = spring(dampingRatio = 0.58f, stiffness = 420f)
    fun <T> smooth(): AnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 220f)
    fun <T> gentle(): AnimationSpec<T> = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessLow)
}

enum class Type(val size: TextUnit, val weight: FontWeight, val gap: TextUnit, val high: TextUnit) {
    HUGE(34.sp, FontWeight.Bold, (-0.025).em, 40.sp), TITLE(24.sp, FontWeight.Bold, (-0.02).em, 29.sp), HEAD(18.sp, FontWeight.SemiBold, (-0.012).em, 23.sp),
    BODY(16.sp, FontWeight.Medium, (-0.006).em, 22.sp), NOTE(13.5.sp, FontWeight.Medium, 0.em, 18.5.sp), TINY(11.5.sp, FontWeight.SemiBold, 0.01.em, 14.sp),
}

@Composable
fun Txt(text: String, type: Type = Type.BODY, color: Color = LocalTones.current.ink, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, weight: FontWeight = type.weight, pixel: Boolean = false, size: TextUnit = type.size) {
    val f = LocalFaces.current
    BasicText(text, modifier, TextStyle(color = color, fontSize = if (pixel) size * 1.3f else size, fontWeight = if (pixel) FontWeight.Normal else weight, letterSpacing = if (pixel) 0.01.em else type.gap, lineHeight = if (pixel) type.high * 1.08f else type.high, fontFamily = if (pixel) f.pixel else f.app, textAlign = align), overflow = TextOverflow.Ellipsis, maxLines = lines)
}
