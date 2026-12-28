package io.github.aamir21007.dolls.stage

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import dolls.art.Canvas
import dolls.art.lift
import dolls.mind.Critter
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Window settings shared by everything that floats over other apps. */
fun floating(w: Int, h: Int, touch: Boolean = true) = WindowManager.LayoutParams(
    w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or (if (touch) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
    PixelFormat.TRANSLUCENT,
).apply {
    gravity = Gravity.TOP or Gravity.LEFT
    if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
    else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
}

/**
 * A doll's window is tiny and its picture changes all the time. Painting it directly costs less than waking up the
 * graphics chip for every step, and Android decides about that by looking at the app a view belongs to.
 */
private class Unhurried(base: Context) : ContextWrapper(base) {
    private val info = ApplicationInfo(base.applicationInfo).apply { flags = flags and ApplicationInfo.FLAG_HARDWARE_ACCELERATED.inv() }
    override fun getApplicationInfo() = info
}

/**
 * One doll's place on the real screen. It normally sits in a window hardly bigger than itself, so the app below
 * stays usable; a wider window takes over for a moment when a balloon or a cartwheel needs the room.
 */
@SuppressLint("ViewConstructor")
class Pane(private val context: Context, private val wm: WindowManager, val doll: Critter, private val hands: Fingers, private val paint: Executor) {
    /** What fingers can do to a doll. */
    interface Fingers { fun tap(p: Pane); fun doubleTap(p: Pane); fun hold(p: Pane); fun letGo(p: Pane); fun grab(p: Pane, rawX: Float, rawY: Float); fun drag(p: Pane, rawX: Float, rawY: Float); fun drop(p: Pane) }

    private val calm = Unhurried(context)
    private inner class Frame(val cutX: Int, val cutY: Int, val w: Int, val h: Int) : View(calm) {
        val bitmap: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val params = floating(w * scale, h * scale).apply { flags = flags and WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED.inv() }; private val from = Rect(0, 0, w, h); private val to = Rect()
        var attached = false; private var settled = 0
        private val plain = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(c: android.graphics.Canvas) { to.set(0, 0, width, height); c.drawBitmap(bitmap, from, to, plain); settled++ }
        /** Drawn at least once since it appeared. */
        val shown get() = attached && settled > 1
        fun load(argb: IntArray) { bitmap.setPixels(argb, cutY * W + cutX, W, 0, 0, w, h) }
        fun put(px: Int, py: Int) {
            val x = px + cutX * scale; val y = py + cutY * scale
            if (!attached) { params.x = x; params.y = y; params.width = w * scale; params.height = h * scale; settled = 0; runCatching { wm.addView(this, params); attached = true } }
            else if (params.x != x || params.y != y || params.width != w * scale) { params.x = x; params.y = y; params.width = w * scale; params.height = h * scale; runCatching { wm.updateViewLayout(this, params) } }
            invalidate()
        }
        fun drop() { if (attached) { attached = false; runCatching { wm.removeViewImmediate(this) } } }
        @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent) = finger(e)
    }

    var scale = 4
    /** Off the screen for now, for example during a full-screen video. */
    var hidden = false
        set(v) { field = v; if (v) clear() }
    private val front = Canvas(W, H, OX, OY); private val back = Canvas(W, H, OX, OY)
    private var drawing = back
    private val snug = Frame(OX - 32, OY - 78, 64, 88); private val wide = Frame(0, 0, W, H)
    private var active = snug
    private var roomy = 0f
    @Volatile private var busy = false
    private var owed = 1f
    private val main = Handler(Looper.getMainLooper())

    /** Feet on the real screen. */
    var screenX = 0; private set
    var screenY = 0; private set
    val headY: Int get() = screenY - ((doll.puppet.painter.standing() + maxOf(0f, doll.puppet.pose.lift)) * scale).toInt()

    /** Pictures a second it needs right now; about half of that while the phone is saving its battery. */
    fun rate(thrifty: Boolean) = if (thrifty) doll.fps.coerceAtMost(if (touching || doll.state == Critter.State.AIR) 40 else 20) else doll.fps

    /** Moves time on. Drawing happens on another thread; a doll whose picture is not finished waits its turn. */
    fun step(dt: Float, floor: Int, thrifty: Boolean) {
        owed += dt
        if (busy || owed < 1f / rate(thrifty) - 0.006f) return
        var left = min(owed, 0.12f); val passed = owed; owed = 0f
        while (left > 0.0001f) { val s = min(left, 0.034f); doll.update(s); left -= s }
        if (roomy > 0f) roomy -= passed
        if (hidden) return
        screenX = (doll.x * scale).roundToInt(); screenY = floor - (doll.y * scale).roundToInt()
        val px = screenX - OX * scale; val py = screenY - OY * scale
        busy = true; val c = drawing
        val fx = doll.puppet.fx; if (active === snug && touching) { fx.left = snug.cutX; fx.top = snug.cutY; fx.right = snug.cutX + snug.w } else { fx.left = 0; fx.top = 0; fx.right = W }
        paint.execute { doll.puppet.draw(c); val spill = spills(c); val same = front.argb.contentEquals(back.argb); main.post { busy = false; if (gone) return@post; show(c, spill, same, px, py) } }
    }

    private fun show(c: Canvas, spill: Boolean, same: Boolean, px: Int, py: Int) {
        drawing = if (c === back) front else back
        if (hidden) { clear(); return }
        if (spill) roomy = 0.7f
        // Standing still between two breaths: nothing to do for the phone.
        if (same && px == lastX && py == lastY && scale == lastScale && active.shown && roomy <= 0f && !(if (active === snug) wide else snug).attached) return
        lastX = px; lastY = py; lastScale = scale
        // Never swap windows under a finger: that would cut the touch short.
        val want = if (touching) active else if (roomy > 0f) wide else snug
        want.load(c.argb); want.put(px, py)
        if (want !== active) { if (want.shown) { active.drop(); active = want } else if (active.attached) { active.load(c.argb); active.put(px, py) } else active = want }
        else { val other = if (active === snug) wide else snug; if (other.attached && active.shown) other.drop() }
    }

    /** Whether something was drawn outside the small window. */
    private fun spills(c: Canvas): Boolean {
        val l = snug.cutX; val r = l + snug.w; val t = snug.cutY; val b = t + snug.h
        for (y in 0 until H) { val o = y * W; if (y < t || y >= b) { for (x in 0 until W) if (c.argb[o + x] != 0) return true } else { for (x in 0 until l) if (c.argb[o + x] != 0) return true; for (x in r until W) if (c.argb[o + x] != 0) return true } }
        return false
    }

    private var lastX = 0; private var lastY = 0; private var lastScale = 0
    private var gone = false
    private fun clear() { snug.drop(); wide.drop() }
    fun close() { gone = true; main.removeCallbacks(long); clear() }

    // ---- Fingers -------------------------------------------------------------------------------------

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    var touching = false; private set
    private var downX = 0f; private var downY = 0f; private var dragging = false; private var held = false; private var lastTap = 0L
    private val long = Runnable { if (touching && !dragging) { held = true; hands.hold(this) } }

    private fun finger(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; dragging = false; held = false; downX = e.rawX; downY = e.rawY; main.postDelayed(long, 380) }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && !held && hypot(e.rawX - downX, e.rawY - downY) > slop * 1.2f) { dragging = true; main.removeCallbacks(long); hands.grab(this, downX, downY) }
                if (dragging) hands.drag(this, e.rawX, e.rawY)
            }
            MotionEvent.ACTION_UP -> {
                main.removeCallbacks(long); touching = false
                if (dragging) hands.drop(this) else if (held) hands.letGo(this)
                else if (e.eventTime - lastTap < 300) { lastTap = 0; hands.doubleTap(this) } else { lastTap = e.eventTime; hands.tap(this) }
            }
            MotionEvent.ACTION_CANCEL -> { main.removeCallbacks(long); touching = false; if (dragging) hands.drop(this) else if (held) hands.letGo(this) }
        }
        return true
    }

    companion object { const val W = 112; const val H = 124; const val OX = 56; const val OY = 108 }
}
