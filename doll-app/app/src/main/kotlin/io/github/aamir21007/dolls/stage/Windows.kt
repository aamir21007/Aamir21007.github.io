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
import io.github.aamir21007.dolls.ui.BarKeys
import io.github.aamir21007.dolls.ui.BarState
import io.github.aamir21007.dolls.ui.BubbleState
import io.github.aamir21007.dolls.ui.FlightBar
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
class Balloon(private val context: Context, private val loft: Loft, private val owner: Owner, private val store: Store, private val dark: () -> Boolean, private val poked: () -> Unit) {
    val state = BubbleState()
    private val density = context.resources.displayMetrics.density
    private var params = floating(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
    private var view: ComposeView? = null; private var by: WindowManager? = null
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
        if (old != null) old.removeCallbacks(remove) else raise()
    }
    private fun raise() {
        val v = ComposeView(context); owner.adopt(v); view = v
        v.setContent { Dressed(context, store) { SpeechBubble(state, store.pixelType, poked) { drop() } } }
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) v.post { place(true) } }
        params.alpha = 0f; by = loft.add(v, params); if (by == null) view = null
        v.post { params.alpha = 1f; place(true) }
    }

    /** Off to the other layer, if there is another one now. */
    fun move() {
        val old = view ?: return; val was = by; if (was === loft.now || state.speech == null) return
        params = WindowManager.LayoutParams().also { it.copyFrom(params) }; old.removeCallbacks(remove); raise(); runCatching { was?.removeViewImmediate(old) }
    }

    /** Fades out; the window goes once that has played. */
    fun hide() { if (state.speech == null) return; state.speech = null; view?.postDelayed(remove, 420) }
    fun drop() { state.speech = null; view?.let { it.removeCallbacks(remove); runCatching { by?.removeViewImmediate(it) } }; view = null; push = 0f }

    /** Whether it is in front of that place, and out of the way for a moment. */
    fun covers(x: Float, y: Float): Boolean { val v = view ?: return false; if (!open || v.width == 0) return false; v.getLocationOnScreen(spot); return x >= spot[0] && x < spot[0] + v.width && y >= spot[1] && y < spot[1] + v.height }
    private val spot = IntArray(2)
    fun duck(ms: Long) { val v = view ?: return; val f = params.flags; params.alpha = 0f; params.flags = f or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; runCatching { by?.updateViewLayout(v, params) }; v.postDelayed({ if (view === v) { params.alpha = 1f; params.flags = f and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv(); runCatching { by?.updateViewLayout(v, params) } } }, ms) }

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
        if (force || params.x != px || params.y != py || params.gravity != g) { params.x = px; params.y = py; params.gravity = g; runCatching { by?.updateViewLayout(v, params) } }
    }
}

/** The window of the flight bar: small, always on top, and wherever somebody has pushed it. */
@SuppressLint("ViewConstructor")
class BarWindow(private val context: Context, private val loft: Loft, private val owner: Owner, private val store: Store, private val dark: () -> Boolean, ears: () -> Unit, say: (String) -> Unit, stop: () -> Unit, off: () -> Unit) {
    val state = BarState()
    private val density = context.resources.displayMetrics.density; private var view: ComposeView? = null; private var by: WindowManager? = null
    /** Held by its middle, so it can change its size without jumping to the side. */
    private var params = floating(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
    private var screenW = 0; private var screenH = 0; private var roof = 0; private var area = Rect()
    /** Its middle, and its upper edge. */
    private var midX = 0f; private var top = 0f
    private val keys = BarKeys(ears, ::write, say, stop, off, { dx, dy -> midX += dx; top += dy; place() }, { store.barX = midX / screenW; store.barY = top / screenH })
    val open get() = view != null && state.open

    /** [w], [h] and [roof] are the size of the screen and the height of its status bar, [area] is what windows are measured against. */
    fun show(w: Int, h: Int, roof: Int, area: Rect) {
        state.dark = dark(); val turned = w != screenW || h != screenH; screenW = w; screenH = h; this.roof = roof; this.area = area
        if (turned) { midX = (if (store.barX < 0) 0.5f else store.barX) * w; top = if (store.barY < 0) roof + 2 * density else store.barY * h }
        if (view != null) { if (!state.open) state.open = true; if (turned) place(); move() } else raise()
    }
    private fun raise() {
        val v = ComposeView(context); owner.adopt(v); view = v; state.open = true
        v.setContent { Dressed(context, store) { FlightBar(state, keys) { if (!state.open) drop() } } }
        // It grows with the words in it, to both sides.
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) v.post { if (view === v) place() } }
        place(); by = loft.add(v, params); if (by == null) view = null
    }
    /** Off to the other layer, if there is another one now. The old window stays until the new one can be seen. */
    private fun move() {
        val old = view ?: return; val was = by; if (was === loft.now || state.writing) return
        params = WindowManager.LayoutParams().also { it.copyFrom(params) }; raise(); old.postDelayed({ runCatching { was?.removeViewImmediate(old) } }, 450)
    }
    fun hide() { if (view != null) { write(false); state.open = false } }
    fun drop() { view?.let { runCatching { by?.removeViewImmediate(it) } }; view = null }

    private fun place() {
        val w = (view?.width ?: 0).takeIf { it > 0 } ?: (190 * density).roundToInt(); val h = view?.height ?: 0; if (screenW == 0) return
        midX = midX.coerceIn(w / 2f, maxOf(w / 2f, screenW - w / 2f)); top = top.coerceIn(roof * 0.5f, maxOf(roof.toFloat(), screenH - h - 40 * density))
        val x = (midX - area.width() / 2f).roundToInt(); val y = top.roundToInt(); if (view?.isAttachedToWindow == true && params.x == x && params.y == y) return
        params.x = x; params.y = y; view?.let { v -> if (v.isAttachedToWindow) runCatching { by?.updateViewLayout(v, params) } }
    }
    /** For writing it needs the keyboard, which otherwise belongs to the app below. */
    private fun write(on: Boolean) {
        if (state.writing == on) return; state.writing = on
        params.flags = if (on) params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.softInputMode = if (on) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING else WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        view?.let { v -> runCatching { by?.updateViewLayout(v, params) } }
    }
    private val spot = IntArray(2)
    /** Whether it is in front of that place, and out of the way for a moment. */
    fun covers(x: Float, y: Float): Boolean { val v = view ?: return false; if (v.width == 0) return false; v.getLocationOnScreen(spot); return x >= spot[0] && x < spot[0] + v.width && y >= spot[1] && y < spot[1] + v.height }
    fun duck(ms: Long) { val v = view ?: return; params.alpha = 0f; params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; runCatching { by?.updateViewLayout(v, params) }; v.postDelayed({ if (view === v) { params.alpha = 1f; params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv(); runCatching { by?.updateViewLayout(v, params) } } }, ms) }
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
