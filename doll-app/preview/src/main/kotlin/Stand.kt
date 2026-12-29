package io.github.aamir21007.dolls.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.aamir21007.dolls.ui.Faces
import io.github.aamir21007.dolls.ui.LENS
import io.github.aamir21007.dolls.ui.PANE
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Picture
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import java.io.File

// Desktop stand-ins for platform/Platform.kt.

val sharesMic = true

class PixelImage(val w: Int, val h: Int) {
    private val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32(w, h, ColorAlphaType.PREMUL)) }
    private val bytes = ByteArray(w * h * 4)
    val image: ImageBitmap = bitmap.asComposeImageBitmap()
    fun load(argb: IntArray) {
        for (i in 0 until w * h) { val p = argb[i]; val a = p ushr 24; bytes[i * 4] = ((p and 255) * a / 255).toByte(); bytes[i * 4 + 1] = ((p shr 8 and 255) * a / 255).toByte(); bytes[i * 4 + 2] = ((p shr 16 and 255) * a / 255).toByte(); bytes[i * 4 + 3] = a.toByte() }
        bitmap.installPixels(bytes); bitmap.notifyPixelsChanged()
    }
}

/** Set to false to see the drawing for phones older than Android 13. */
val modern = System.getProperty("old") == null
/** Without a graphics chip the lens is slow, so only the frames that are kept get it. */
var filming = true
class Film private constructor(internal val sharp: Shader, internal val soft: Shader) {
    companion object {
        fun of(sharp: ImageBitmap, soft: ImageBitmap): Film? = if (modern && filming) Film(reel(sharp), reel(soft)) else null
        private fun reel(i: ImageBitmap) = org.jetbrains.skia.Image.makeFromBitmap(i.asSkiaBitmap()).makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null)
    }
}
class Lens private constructor(private val glass: RuntimeShaderBuilder) {
    fun set(name: String, vararg v: Float) { when (v.size) { 1 -> glass.uniform(name, v[0]); 2 -> glass.uniform(name, v[0], v[1]); 3 -> glass.uniform(name, v[0], v[1], v[2]); else -> glass.uniform(name, v[0], v[1], v[2], v[3]) } }
    fun brush(f: Film): Brush { glass.child("sharp", f.sharp); glass.child("soft", f.soft); return ShaderBrush(glass.makeShader()) }
    companion object { private val effect by lazy { RuntimeEffect.makeForShader(LENS) }; fun grind(): Lens? = if (modern) Lens(RuntimeShaderBuilder(effect)) else null }
}

class Mirror internal constructor() { internal var seen: Picture? = null }
@Composable fun rememberMirror(): Mirror? = if (modern) remember { Mirror() } else null
fun Modifier.mirrored(m: Mirror?): Modifier = if (m == null) this else drawWithContent {
    val r = PictureRecorder(); detour(r.beginRecording(Rect.makeWH(size.width, size.height)).asComposeCanvas()) { drawContent() }
    val p = r.finishRecordingAsPicture(); m.seen = p; drawContext.canvas.nativeCanvas.drawPicture(p)
}
/** This version of Compose has no layers to record into, so its canvas is swapped for a moment. */
private fun ContentDrawScope.detour(to: Canvas, go: () -> Unit) {
    val inner = javaClass.getDeclaredField("canvasDrawScope").apply { isAccessible = true }.get(this) as CanvasDrawScope; val p = CanvasDrawScope::class.java.getMethod("getDrawParams").invoke(inner)
    val set = p.javaClass.getMethod("setCanvas", Canvas::class.java); val was = drawContext.canvas; set.invoke(p, to); try { go() } finally { set.invoke(p, was) }
}
class Sight private constructor(private val glass: RuntimeShaderBuilder) {
    private var haze = 0f
    fun set(name: String, vararg v: Float) { when (v.size) { 1 -> glass.uniform(name, v[0]); 2 -> glass.uniform(name, v[0], v[1]); 3 -> glass.uniform(name, v[0], v[1], v[2]); else -> glass.uniform(name, v[0], v[1], v[2], v[3]) } }
    fun polish(haze: Float) { this.haze = haze }
    fun look(s: DrawScope, m: Mirror, at: Offset, under: DrawScope.() -> Unit) = with(s) {
        val c = drawContext.canvas.nativeCanvas; val sigma = 0.57735f * haze + 0.5f; val soft = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        c.saveLayer(Rect.makeWH(size.width, size.height), Paint().apply { imageFilter = if (filming) ImageFilter.makeRuntimeShader(glass, "content", soft) else soft })
        under(); c.translate(-at.x, -at.y); m.seen?.let { c.drawPicture(it) }; c.restore(); Unit
    }
    companion object { private val effect by lazy { RuntimeEffect.makeForShader(PANE) }; fun grind(): Sight? = if (modern) Sight(RuntimeShaderBuilder(effect)) else null }
}

private val dir = File(System.getProperty("fonts") ?: "../app/src/main/res/font")
val faces = Faces(
    FontFamily(Font(File(dir, "onest_regular.ttf"), FontWeight.Normal), Font(File(dir, "onest_medium.ttf"), FontWeight.Medium), Font(File(dir, "onest_semibold.ttf"), FontWeight.SemiBold), Font(File(dir, "onest_bold.ttf"), FontWeight.Bold)),
    FontFamily(Font(File(dir, "jersey.ttf"), FontWeight.Normal)),
)

private val icons = HashMap<String, Pair<ImageBitmap, ImageBitmap>>()
@Composable fun iconLayers(id: String): Pair<ImageBitmap, ImageBitmap> = icons.getOrPut(id) { layer(id, "back") to layer(id, "front") }
private fun layer(id: String, n: String): ImageBitmap = org.jetbrains.skia.Image.makeFromEncoded(File(dir, "../drawable-nodpi/ic_${id}_$n.png").readBytes()).toComposeImageBitmap()

@Composable fun OnBack(enabled: Boolean, back: () -> Unit) {}
