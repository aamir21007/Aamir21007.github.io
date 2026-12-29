package io.github.aamir21007.dolls.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.aamir21007.dolls.ui.Faces
import io.github.aamir21007.dolls.ui.LENS
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import java.io.File

// Desktop stand-ins for platform/Platform.kt.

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

private val dir = File(System.getProperty("fonts") ?: "../app/src/main/res/font")
val faces = Faces(
    FontFamily(Font(File(dir, "onest_regular.ttf"), FontWeight.Normal), Font(File(dir, "onest_medium.ttf"), FontWeight.Medium), Font(File(dir, "onest_semibold.ttf"), FontWeight.SemiBold), Font(File(dir, "onest_bold.ttf"), FontWeight.Bold)),
    FontFamily(Font(File(dir, "jersey.ttf"), FontWeight.Normal)),
)

private val icons = HashMap<String, Pair<ImageBitmap, ImageBitmap>>()
@Composable fun iconLayers(id: String): Pair<ImageBitmap, ImageBitmap> = icons.getOrPut(id) { layer(id, "back") to layer(id, "front") }
private fun layer(id: String, n: String): ImageBitmap = org.jetbrains.skia.Image.makeFromEncoded(File(dir, "../drawable-nodpi/ic_${id}_$n.png").readBytes()).toComposeImageBitmap()

@Composable fun OnBack(enabled: Boolean, back: () -> Unit) {}
