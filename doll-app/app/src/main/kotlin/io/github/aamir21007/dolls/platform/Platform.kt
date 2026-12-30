package io.github.aamir21007.dolls.platform

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.ui.Faces
import io.github.aamir21007.dolls.ui.LENS
import io.github.aamir21007.dolls.ui.PANE
import android.graphics.RenderEffect as AndroidEffect

// The few things that differ between the phone and the design preview (see doll-app/preview).

/** Before Android 10 nobody else can use the microphone while somebody listens. */
val sharesMic = Build.VERSION.SDK_INT >= 29

/** A picture that is redrawn from raw colours many times a second. */
class PixelImage(val w: Int, val h: Int) {
    private val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val image: ImageBitmap = bitmap.asImageBitmap()
    fun load(argb: IntArray) = bitmap.setPixels(argb, 0, w, 0, 0, w, h)
}

/** The landscape in a form the graphics chip can bend. Null on phones that are too old for it. */
class Film private constructor(internal val sharp: Shader, internal val soft: Shader) {
    companion object {
        fun of(sharp: ImageBitmap, soft: ImageBitmap): Film? = if (Build.VERSION.SDK_INT < 33) null else Film(reel(sharp), reel(soft))
        @RequiresApi(33) private fun reel(i: ImageBitmap) = BitmapShader(i.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    }
}

/** One pane of glass as the graphics chip sees it. */
class Lens private constructor(private val glass: Any) {
    private val brush = ShaderBrush(glass as Shader)
    fun set(name: String, vararg v: Float) { if (Build.VERSION.SDK_INT >= 33) (glass as RuntimeShader).setFloatUniform(name, v) }
    fun brush(f: Film): Brush { if (Build.VERSION.SDK_INT >= 33) (glass as RuntimeShader).apply { setInputShader("sharp", f.sharp); setInputShader("soft", f.soft) }; return brush }
    companion object {
        private var broken = false
        /** Null where the simpler drawing has to do. */
        fun grind(): Lens? = if (Build.VERSION.SDK_INT < 33 || broken) null else try { Lens(RuntimeShader(LENS)) } catch (e: RuntimeException) { broken = true; Log.w("Dolls", "no lens", e); null }
    }
}

/** What has been drawn in one place, to be seen through a pane of glass in another. */
class Mirror internal constructor(internal val seen: GraphicsLayer, internal val pane: GraphicsLayer)
/** Null on phones that are too old for it. */
@Composable fun rememberMirror(): Mirror? { if (Build.VERSION.SDK_INT < 33) return null; val seen = rememberGraphicsLayer(); val pane = rememberGraphicsLayer(); return remember(seen, pane) { Mirror(seen, pane) } }
/** Shows its content as usual, and lets [m] keep it. */
fun Modifier.mirrored(m: Mirror?): Modifier = if (m == null) this else drawWithContent { m.seen.record { this@drawWithContent.drawContent() }; drawLayer(m.seen) }

/** Glass that softens and bends whatever a [Mirror] has kept. */
class Sight private constructor(private val glass: Any) {
    private var effect: RenderEffect? = null
    fun set(name: String, vararg v: Float) { if (Build.VERSION.SDK_INT >= 33) (glass as RuntimeShader).setFloatUniform(name, v) }
    /** Belongs after the last [set]: how soft things look through it, in pixels. */
    fun polish(haze: Float) { if (Build.VERSION.SDK_INT >= 33) effect = AndroidEffect.createChainEffect(AndroidEffect.createRuntimeShaderEffect(glass as RuntimeShader, "content"), AndroidEffect.createBlurEffect(haze, haze, Shader.TileMode.CLAMP)).asComposeRenderEffect() }
    /** Draws the pane that lies at [at]. [under] draws what lies even further back. */
    fun look(s: DrawScope, m: Mirror, at: Offset, under: DrawScope.() -> Unit) = with(s) { m.pane.record { under(); translate(-at.x, -at.y) { drawLayer(m.seen) } }; m.pane.renderEffect = effect; drawLayer(m.pane) }
    companion object {
        private var broken = false
        fun grind(): Sight? = if (Build.VERSION.SDK_INT < 33 || broken) null else try { Sight(RuntimeShader(PANE)) } catch (e: RuntimeException) { broken = true; Log.w("Dolls", "no pane", e); null }
    }
}

val faces = Faces(
    FontFamily(Font(R.font.onest_regular, FontWeight.Normal), Font(R.font.onest_medium, FontWeight.Medium), Font(R.font.onest_semibold, FontWeight.SemiBold), Font(R.font.onest_bold, FontWeight.Bold)),
    FontFamily(Font(R.font.jersey, FontWeight.Normal)),
)

private val ICONS = mapOf(
    "pom" to intArrayOf(R.drawable.ic_pom_back, R.drawable.ic_pom_front), "miso" to intArrayOf(R.drawable.ic_miso_back, R.drawable.ic_miso_front), "lolo" to intArrayOf(R.drawable.ic_lolo_back, R.drawable.ic_lolo_front),
    "boba" to intArrayOf(R.drawable.ic_boba_back, R.drawable.ic_boba_front), "puddle" to intArrayOf(R.drawable.ic_puddle_back, R.drawable.ic_puddle_front), "ember" to intArrayOf(R.drawable.ic_ember_back, R.drawable.ic_ember_front),
    "dot" to intArrayOf(R.drawable.ic_dot_back, R.drawable.ic_dot_front), "quip" to intArrayOf(R.drawable.ic_quip_back, R.drawable.ic_quip_front), "coral" to intArrayOf(R.drawable.ic_coral_back, R.drawable.ic_coral_front),
    "dune" to intArrayOf(R.drawable.ic_dune_back, R.drawable.ic_dune_front), "rumpus" to intArrayOf(R.drawable.ic_rumpus_back, R.drawable.ic_rumpus_front), "night" to intArrayOf(R.drawable.ic_night_back, R.drawable.ic_night_front),
)
/** Background and foreground of a built-in icon. */
@Composable fun iconLayers(id: String): Pair<ImageBitmap, ImageBitmap> { val i = ICONS[id] ?: ICONS.getValue("pom"); return ImageBitmap.imageResource(i[0]) to ImageBitmap.imageResource(i[1]) }

@Composable fun OnBack(enabled: Boolean, back: () -> Unit) = BackHandler(enabled, back)
