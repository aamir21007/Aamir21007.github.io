package io.github.aamir21007.dolls.platform

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.ui.Faces

// The few things that differ between the phone and the design preview (see doll-app/preview).

/** A picture that is redrawn from raw colours many times a second. */
class PixelImage(val w: Int, val h: Int) {
    private val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val image: ImageBitmap = bitmap.asImageBitmap()
    fun load(argb: IntArray) = bitmap.setPixels(argb, 0, w, 0, 0, w, h)
}

val faces = Faces(
    FontFamily(Font(R.font.onest_regular, FontWeight.Normal), Font(R.font.onest_medium, FontWeight.Medium), Font(R.font.onest_semibold, FontWeight.SemiBold), Font(R.font.onest_bold, FontWeight.Bold)),
    FontFamily(Font(R.font.jersey, FontWeight.Normal)),
)

private val ICONS = mapOf(
    "pom" to intArrayOf(R.drawable.ic_pom_back, R.drawable.ic_pom_front), "miso" to intArrayOf(R.drawable.ic_miso_back, R.drawable.ic_miso_front), "lolo" to intArrayOf(R.drawable.ic_lolo_back, R.drawable.ic_lolo_front),
    "boba" to intArrayOf(R.drawable.ic_boba_back, R.drawable.ic_boba_front), "puddle" to intArrayOf(R.drawable.ic_puddle_back, R.drawable.ic_puddle_front), "ember" to intArrayOf(R.drawable.ic_ember_back, R.drawable.ic_ember_front),
    "dot" to intArrayOf(R.drawable.ic_dot_back, R.drawable.ic_dot_front), "quip" to intArrayOf(R.drawable.ic_quip_back, R.drawable.ic_quip_front), "coral" to intArrayOf(R.drawable.ic_coral_back, R.drawable.ic_coral_front),
    "dune" to intArrayOf(R.drawable.ic_dune_back, R.drawable.ic_dune_front), "night" to intArrayOf(R.drawable.ic_night_back, R.drawable.ic_night_front),
)
/** Background and foreground of a built-in icon. */
@Composable fun iconLayers(id: String): Pair<ImageBitmap, ImageBitmap> { val i = ICONS[id] ?: ICONS.getValue("pom"); return ImageBitmap.imageResource(i[0]) to ImageBitmap.imageResource(i[1]) }

@Composable fun OnBack(enabled: Boolean, back: () -> Unit) = BackHandler(enabled, back)
