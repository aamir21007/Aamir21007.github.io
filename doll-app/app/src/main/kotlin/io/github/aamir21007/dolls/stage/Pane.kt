package io.github.aamir21007.dolls.stage

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import dolls.art.Canvas
import dolls.art.lift
import dolls.core.approach
import dolls.mind.Critter
import io.github.aamir21007.dolls.doer.Hands
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Puts up everything that floats. As a rule the phone's window manager does that. The phone's own settings hide such
 * windows, though, and there the layer that belongs to the hands takes over, which can be seen everywhere.
 */
class Loft(private val plain: WindowManager) {
    private var high: WindowManager? = null
    val now: WindowManager get() = high ?: plain
    /** Null: back to the usual place. True if that is a change. */
    fun lift(to: WindowManager?): Boolean { if (to === high) return false; high = to; return true }
    /** Returns whoever has put it up, and has to be asked to move it or to take it away again. */
    fun add(v: View, p: WindowManager.LayoutParams): WindowManager? {
        for (m in listOfNotNull(high, plain)) {
            p.token = null; p.type = if (m === plain) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            if (runCatching { m.addView(v, p) }.isSuccess) return m else if (m === high) high = null
        }
        return null
    }
}

/** Android lets a window that moves glide to its new place by itself. Whoever moves one with every picture does not want that. */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
private fun WindowManager.LayoutParams.exact() {
    if (Build.VERSION.SDK_INT >= 34) setCanPlayMoveAnimation(false)
    else runCatching { val f = WindowManager.LayoutParams::class.java.getField("privateFlags"); f.setInt(this, f.getInt(this) or 0x40) }
}

/** Window settings shared by everything that floats over other apps. */
fun floating(w: Int, h: Int, touch: Boolean = true) = WindowManager.LayoutParams(
    w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or (if (touch) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
    PixelFormat.TRANSLUCENT,
).apply {
    exact(); gravity = Gravity.TOP or Gravity.LEFT
    if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
    else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
}

/**
 * One doll's place on the real screen. It normally sits in a window hardly bigger than itself, so the app below
 * stays usable; a wider window takes over for a moment when a balloon or a cartwheel needs the room.
 */
@SuppressLint("ViewConstructor")
class Pane(private val context: Context, private val loft: Loft, val doll: Critter, private val hands: Fingers, private val paint: Executor) {
    /** What fingers can do to a doll. */
    interface Fingers { fun tap(p: Pane); fun doubleTap(p: Pane); fun hold(p: Pane); fun letGo(p: Pane); fun grab(p: Pane, rawX: Float, rawY: Float); fun drag(p: Pane, rawX: Float, rawY: Float); fun drop(p: Pane) }

    private inner class Frame(val cutX: Int, val cutY: Int, val w: Int, val h: Int) : View(context) {
        val bitmap: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val params = floating(w * scale, h * scale); private val from = Rect(0, 0, w, h); private val to = Rect()
        private var by: WindowManager? = null; private var settled = 0
        val attached get() = by != null
        /** It hangs where it cannot be seen any more, or no longer has to. */
        val astray get() = by != null && by !== loft.now
        private val plain = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(c: android.graphics.Canvas) { to.set(0, 0, width, height); plain.alpha = (fade * 255).roundToInt(); c.drawBitmap(bitmap, from, to, plain); settled++ }
        /** Drawn at least once since it appeared. */
        val shown get() = attached && settled > 1
        fun load(argb: IntArray) { bitmap.setPixels(argb, cutY * W + cutX, W, 0, 0, w, h) }
        fun put(px: Int, py: Int) {
            val x = px + cutX * scale; val y = py + cutY * scale
            if (!attached) { params.x = x; params.y = y; params.width = w * scale; params.height = h * scale; settled = 0; by = loft.add(this, params) }
            else if (params.x != x || params.y != y || params.width != w * scale) { params.x = x; params.y = y; params.width = w * scale; params.height = h * scale; runCatching { by?.updateViewLayout(this, params) } }
            invalidate()
        }
        private val body = Rect()
        /** From Android 13 on, fingers beside the doll reach the app below; earlier the whole window catches them. */
        fun fit(tall: Int) {
            if (Build.VERSION.SDK_INT < 33) return
            val l = (OX - 24 - cutX) * scale; val t = ((OY - tall - 8 - cutY).coerceAtLeast(0)) * scale
            if (!body.isEmpty && abs(t - body.top) < 5 * scale && l == body.left) return
            val c = rootSurfaceControl ?: return
            body.set(l, t, (OX + 24 - cutX) * scale, h * scale); c.setTouchableRegion(Region(body))
        }
        override fun onDetachedFromWindow() { super.onDetachedFromWindow(); body.setEmpty() }
        fun drop() { val m = by ?: return; by = null; runCatching { m.removeViewImmediate(this) } }
        @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent) = finger(e)
    }

    var scale = 4
    /** Off the screen for now, for example during a full-screen video. */
    var hidden = false
        set(v) { field = v; if (v) clear() }
    /** Steps back while there is something to read; fades instead of vanishing. */
    var shy = false
    private var fade = 1f; private var lastFade = 1f
    /** Seconds since it came out. */
    var age = 0f; private set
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
    val headY: Int get() = screenY - ((doll.puppet.painter.standing() + maxOf(0f, doll.puppet.pose.lift - doll.puppet.raise)) * scale).toInt()

    /** Pictures a second it needs right now; about half of that while the phone is saving its battery. */
    fun rate(thrifty: Boolean) = if (thrifty) doll.fps.coerceAtMost(if (touching || doll.state == Critter.State.AIR) 40 else 20) else doll.fps

    /** Moves time on. Drawing happens on another thread; a doll whose picture is not finished waits its turn. */
    fun step(dt: Float, floor: Int, thrifty: Boolean) {
        owed += dt
        if (busy || owed < 1f / rate(thrifty) - 0.006f) return
        var left = min(owed, 0.12f); val passed = owed; owed = 0f
        while (left > 0.0001f) { val s = min(left, 0.034f); doll.update(s); left -= s }
        if (roomy > 0f) roomy -= passed
        age += passed; fade = approach(fade, if (shy) 0f else 1f, 9f, passed).let { if (shy && it < 0.03f) 0f else if (!shy && it > 0.97f) 1f else it }
        if (hidden) return
        if (fade == 0f) { clear(); return }
        // Up in the air the sheet above all apps carries it, if there is one.
        lofty = (doll.flying || doll.away) && !touching && Hands.now != null
        screenX = (doll.x * scale).roundToInt(); screenY = floor - (doll.y * scale).roundToInt()
        // In flight the doll is drawn off its usual place in the picture; the window makes up for it.
        val px = screenX - (OX + doll.puppet.shift.toInt()) * scale; val py = screenY - (OY - doll.puppet.raise.toInt()) * scale
        busy = true; val c = drawing
        val fx = doll.puppet.fx; if (active === snug && touching) { fx.left = snug.cutX; fx.top = snug.cutY; fx.right = snug.cutX + snug.w } else { fx.left = 0; fx.top = 0; fx.right = W }
        paint.execute { doll.puppet.draw(c); val spill = spills(c); val same = front.argb.contentEquals(back.argb); main.post { busy = false; if (gone) return@post; show(c, spill, same, px, py) } }
    }

    private fun show(c: Canvas, spill: Boolean, same: Boolean, px: Int, py: Int) {
        drawing = if (c === back) front else back
        if (hidden || fade == 0f || SystemClock.uptimeMillis() < aside) { clear(); return }
        if (lofty) { val h = Hands.now; if (h != null) { soar(h, c, px, py); return } }
        if (spill) roomy = 0.7f
        // Standing still between two breaths: nothing to do for the phone.
        val twin = if (active === snug) wide else snug; if (twin.astray) twin.drop()
        if (same && px == lastX && py == lastY && scale == lastScale && fade == lastFade && active.shown && !active.astray && roomy <= 0f && !twin.attached) return
        lastX = px; lastY = py; lastScale = scale; lastFade = fade
        // Never swap windows under a finger: that would cut the touch short.
        val want = if (touching) active else if (active.astray) twin else if (roomy > 0f) wide else snug
        want.load(c.argb); want.put(px, py); want.fit(doll.puppet.painter.standing().toInt())
        if (want !== active) { if (want.shown) { active.drop(); active = want } else if (active.attached) { active.load(c.argb); active.put(px, py) } else active = want }
        else if (twin.attached && active.shown) twin.drop()
        // Back in its own window: the picture on the sheet goes as soon as this one can be seen.
        if (carried > 0 && active.shown) land() else if (carried > 0) Hands.now?.carry(this, sky.also { b -> b.setPixels(c.argb, 0, W, 0, 0, W, H) }, px, py, scale)
    }

    // ---- In the air ----------------------------------------------------------------------------------

    private var lofty = false
    /** Pictures it has been carried for, on the sheet above all apps. */
    private var carried = 0
    private val sky: Bitmap by lazy { Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888) }
    private fun soar(h: Hands, c: Canvas, px: Int, py: Int) {
        sky.setPixels(c.argb, 0, W, 0, 0, W, H); h.carry(this, sky, px, py, scale); lastX = Int.MIN_VALUE
        // The window goes when the sheet has certainly been drawn; in between both show the same.
        if (++carried == 3) { snug.drop(); wide.drop() } else if (carried < 3 && active.attached) { active.load(c.argb); active.put(px, py) }
    }
    private fun land() { if (carried > 0) { carried = 0; Hands.now?.carry(this, null) } }

    /** Gone for a moment, because something behind it is about to be touched. */
    private var aside = 0L
    fun covers(x: Float, y: Float): Boolean { if (hidden || !active.attached || carried > 2) return false; val p = active.params; return x >= p.x && x < p.x + p.width && y >= p.y && y < p.y + p.height }
    fun duck(ms: Long) { aside = SystemClock.uptimeMillis() + ms; clear() }

    /** Whether something was drawn outside the small window. */
    private fun spills(c: Canvas): Boolean {
        val l = snug.cutX; val r = l + snug.w; val t = snug.cutY; val b = t + snug.h
        for (y in 0 until H) { val o = y * W; if (y < t || y >= b) { for (x in 0 until W) if (c.argb[o + x] != 0) return true } else { for (x in 0 until l) if (c.argb[o + x] != 0) return true; for (x in r until W) if (c.argb[o + x] != 0) return true } }
        return false
    }

    private var lastX = 0; private var lastY = 0; private var lastScale = 0
    private var gone = false
    private fun clear() { snug.drop(); wide.drop(); land() }
    fun close() { gone = true; main.removeCallbacks(long); clear() }

    // ---- Fingers -------------------------------------------------------------------------------------

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    var touching = false; private set
    private var downX = 0f; private var downY = 0f; private var dragging = false; private var held = false; private var lastTap = 0L
    private var due = 0L
    private val long: Runnable = object : Runnable {
        override fun run() {
            if (!touching || dragging) return
            // A phone out of breath reads the clock before the finger: give a finger that is on its way the chance to say so.
            if (SystemClock.uptimeMillis() - due > 60) { arm(110); return }
            held = true; hands.hold(this@Pane)
        }
    }
    private fun arm(ms: Long) { due = SystemClock.uptimeMillis() + ms; main.postDelayed(long, ms) }

    private fun finger(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; dragging = false; held = false; downX = e.rawX; downY = e.rawY; arm(380) }
            MotionEvent.ACTION_MOVE -> {
                // Somebody who holds still first and then moves on wants to carry the doll after all.
                if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop * (if (held) 5f else 1.2f)) { dragging = true; held = false; main.removeCallbacks(long); hands.grab(this, downX, downY) }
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
