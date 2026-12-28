package io.github.aamir21007.dolls.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.aamir21007.dolls.ui.Faces
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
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

private val dir = File(System.getProperty("fonts") ?: "../app/src/main/res/font")
val faces = Faces(
    FontFamily(Font(File(dir, "onest_regular.ttf"), FontWeight.Normal), Font(File(dir, "onest_medium.ttf"), FontWeight.Medium), Font(File(dir, "onest_semibold.ttf"), FontWeight.SemiBold), Font(File(dir, "onest_bold.ttf"), FontWeight.Bold)),
    FontFamily(Font(File(dir, "jersey.ttf"), FontWeight.Normal)),
)

private val icons = HashMap<String, Pair<ImageBitmap, ImageBitmap>>()
@Composable fun iconLayers(id: String): Pair<ImageBitmap, ImageBitmap> = icons.getOrPut(id) { layer(id, "back") to layer(id, "front") }
private fun layer(id: String, n: String): ImageBitmap = org.jetbrains.skia.Image.makeFromEncoded(File(dir, "../drawable-nodpi/ic_${id}_$n.png").readBytes()).toComposeImageBitmap()

@Composable fun OnBack(enabled: Boolean, back: () -> Unit) {}
