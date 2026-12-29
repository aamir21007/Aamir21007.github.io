package io.github.aamir21007.dolls.stage

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.core.Speech
import io.github.aamir21007.dolls.core.Store
import io.github.aamir21007.dolls.platform.faces
import io.github.aamir21007.dolls.sys
import io.github.aamir21007.dolls.ui.BubbleState
import io.github.aamir21007.dolls.ui.LocalFaces
import io.github.aamir21007.dolls.ui.LocalFeel
import io.github.aamir21007.dolls.ui.MenuItem
import io.github.aamir21007.dolls.ui.QuickMenu
import io.github.aamir21007.dolls.ui.SpeechBubble
import kotlin.math.roundToInt

/** Lets Compose run in windows that belong to a service instead of an activity. */
class Owner : LifecycleOwner, SavedStateRegistryOwner {
    private val life = LifecycleRegistry(this); private val saved = SavedStateRegistryController.create(this)
    init { saved.performRestore(null); life.currentState = Lifecycle.State.RESUMED }
    override val lifecycle: Lifecycle get() = life
    override val savedStateRegistry get() = saved.savedStateRegistry
    fun close() { life.currentState = Lifecycle.State.DESTROYED }
    fun adopt(v: View) { v.setViewTreeLifecycleOwner(this); v.setViewTreeSavedStateRegistryOwner(this) }
}

/** Letters and little buzzes for whatever floats. */
@Composable private fun Dressed(c: Context, store: Store, content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalFaces provides faces, LocalFeel provides { if (store.buzz) Buzz.go(c, it) }, content = content)

/** The bubble that belongs to one doll and follows it around. */
@SuppressLint("ViewConstructor")
class Balloon(private val context: Context, private val wm: WindowManager, private val owner: Owner, private val store: Store, private val dark: () -> Boolean, private val poked: () -> Unit) {
    val state = BubbleState()
    private val density = context.resources.displayMetrics.density
    private val params = floating(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
    private var view: ComposeView? = null
    private val remove = Runnable { drop() }
    private var headX = 0; private var headY = 0; private var footY = 0; private var screenW = 0; private var top = 0; private var area = Rect(); private var hold = Gravity.LEFT
    val open get() = state.speech != null
    /** When it appeared. */
    var born = 0L; private set
    /** Left edge, and top edge if it had the screen to itself. */
    var x = 0; private set
    var rest = 0; private set
    val width get() = view?.width ?: 0
    val height get() = view?.height ?: 0
    /** Top edge it is heading for, and how far it has been pushed up so far. */
    var goal = 0
    var push = 0f

    fun show(s: Speech) {
        state.dark = dark(); state.speech = s; born = System.nanoTime()
        val old = view
        if (old != null) { old.removeCallbacks(remove); return }
        val v = ComposeView(context); owner.adopt(v); view = v
        v.setContent { Dressed(context, store) { SpeechBubble(state, store.pixelType, poked) { drop() } } }
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) v.post { place(true) } }
        params.alpha = 0f; runCatching { wm.addView(v, params) }.onFailure { view = null }
        v.post { params.alpha = 1f; place(true) }
    }

    /** Fades out; the window goes once that has played. */
    fun hide() { if (state.speech == null) return; state.speech = null; view?.postDelayed(remove, 420) }
    fun drop() { state.speech = null; view?.let { it.removeCallbacks(remove); runCatching { wm.removeViewImmediate(it) } }; view = null; push = 0f }

    /** [area] is the part of the screen that windows are measured against. */
    fun follow(x: Int, head: Int, foot: Int, width: Int, roof: Int, area: Rect) { headX = x; headY = head; footY = foot; screenW = width; top = roof; this.area = area; aim() }
    fun settle() = place(false)

    private fun aim() {
        val w = width; val h = height; if (w == 0) return
        val edge = (8 * density).roundToInt(); val gap = (3 * density).roundToInt()
        val free = headX - w / 2; x = free.coerceIn(edge, maxOf(edge, screenW - w - edge)); hold = if (x == free) Gravity.CENTER_HORIZONTAL else if (x == edge) Gravity.LEFT else Gravity.RIGHT
        // Above the head if there is room, otherwise below the feet.
        val under = headY - gap - h < top + edge; rest = if (under) footY + gap else headY - gap - h
        state.below = under; state.tail = ((headX - x).toFloat() / w).coerceIn(0.09f, 0.91f)
    }
    /**
     * The window is held where the doll is, by its lower edge and its middle. So it can grow with the words in it
     * and never reaches down over the doll or jumps sideways, not even for a single picture.
     */
    private fun place(force: Boolean) {
        val v = view ?: return; if (v.width == 0) return
        if (force) aim(); val t = if (state.below) rest else maxOf(rest - push.roundToInt(), minOf(rest, top))
        val px = when (hold) { Gravity.LEFT -> x; Gravity.RIGHT -> area.width() - x - v.width; else -> headX - area.width() / 2 }; val py = if (state.below) t else area.height() - t - v.height
        val g = hold or (if (state.below) Gravity.TOP else Gravity.BOTTOM)
        if (force || params.x != px || params.y != py || params.gravity != g) { params.x = px; params.y = py; params.gravity = g; runCatching { wm.updateViewLayout(v, params) } }
    }
}

/** The little glass menu that opens on a double tap. The phone blurs what is behind it when it can. */
class MenuWindow(context: Context, private val store: Store, private val dark: Boolean, private val title: String, private val hint: String, private val items: List<MenuItem>, private val gone: () -> Unit) : ComponentDialog(context, R.style.Overlay) {
    private var leaving by mutableStateOf(false)
    private var tail by mutableFloatStateOf(0.5f)
    private val density = context.resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val w = window ?: return
        // Asking for the frame creates it; without one Android 12 and later cannot take a blur.
        w.decorView
        w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val wm = context.sys<WindowManager>()
        val live = Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled
        w.setBackgroundDrawable(GradientDrawable().apply { cornerRadius = 30 * density; setColor(if (live) 0x01FFFFFF else 0) })
        if (live && Build.VERSION.SDK_INT >= 31) runCatching { w.setBackgroundBlurRadius((26 * density).toInt()) }
        w.setGravity(Gravity.TOP or Gravity.LEFT); w.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        if (Build.VERSION.SDK_INT >= 30) w.attributes = w.attributes.apply { fitInsetsTypes = 0 }
        setContentView(ComposeView(context).apply { setContent { Dressed(context, store) { QuickMenu(title, hint, items, dark, live, leaving) { close() } } } })
        setCanceledOnTouchOutside(true)
        setOnDismissListener { gone() }
    }

    fun open(x: Int, head: Int, foot: Int, screenW: Int, roof: Int) {
        show(); val w = window ?: return; val v = w.decorView; w.attributes = w.attributes.apply { alpha = 0f }
        v.post {
            val edge = (10 * density).toInt(); val gap = (6 * density).toInt()
            w.attributes = w.attributes.apply { this.x = (x - v.width / 2).coerceIn(edge, maxOf(edge, screenW - v.width - edge)); y = if (head - gap - v.height < roof + edge) foot + gap else head - gap - v.height; alpha = 1f }
        }
    }
    fun close() { if (!leaving) { leaving = true; window?.decorView?.postDelayed({ runCatching { dismiss() } }, 150) } }
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (e.action == MotionEvent.ACTION_OUTSIDE) { close(); return true }; return super.onTouchEvent(e) }
}
