package io.github.aamir21007.dolls.hands

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityWindowInfo
import dolls.brain.Dir
import dolls.brain.Like
import dolls.brain.Press
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.core.Guard
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.sys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Presses, types and scrolls when a doll is told to. It reads the screen only at the moment a command needs it and
 * keeps nothing. What it sees leaves the phone in one case only: when Gemini has been switched on with a key of
 * the person's own and a request needs it to work in another app. Passwords are never read or written.
 */
class HandsService : AccessibilityService(), Hands {
    private val main = Handler(Looper.getMainLooper())
    private var layer: Layer? = null

    override fun onServiceConnected() { Hands.now = this }
    override fun onUnbind(i: android.content.Intent?): Boolean { Hands.now = null; layer?.close(); layer = null; return super.onUnbind(i) }
    override fun onDestroy() { if (Hands.now === this) Hands.now = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        // Numbers belong to the page they were made for.
        if (e?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.packageName != packageName && layer?.numbers?.isNotEmpty() == true && SystemClock.uptimeMillis() - since > 1200) numbers(false)
    }
    override fun onInterrupt() {}

    /** The page of the app in front, ignoring the dolls' own windows. */
    private val page: AccessibilityNodeInfo? get() {
        val w = runCatching { windows }.getOrNull().orEmpty()
        val best = w.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION || it.type == AccessibilityWindowInfo.TYPE_SYSTEM && it.isActive }.sortedByDescending { (if (it.isActive) 1000 else 0) + it.layer }.firstNotNullOfOrNull { i -> i.root?.takeIf { it.packageName != packageName || i.type == AccessibilityWindowInfo.TYPE_APPLICATION } }
        return best ?: rootInActiveWindow
    }
    override val front get() = page?.packageName?.toString()
    override val keyboard: Int? get() {
        val r = Rect(); val d = resources.displayMetrics.density
        (runCatching { windows }.getOrNull()?.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return null).getBoundsInScreen(r)
        if (r.height() <= 120 * d) return null
        // Nobody stands in front of the line that is being written; on top of it is a good place.
        val f = Rect(); findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.getBoundsInScreen(f)
        return if (!f.isEmpty && f.bottom <= r.top + 6 * d && r.top - f.bottom < 36 * d && f.height() < 170 * d) f.top - (5 * d).toInt() else r.top
    }

    override fun press(p: Press): Boolean = when (p) {
        Press.BACK -> performGlobalAction(GLOBAL_ACTION_BACK); Press.HOME -> performGlobalAction(GLOBAL_ACTION_HOME); Press.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        Press.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); Press.QUICK -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); Press.POWER -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG); Press.SPLIT -> performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        Press.SHOT -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT); Press.LOCK -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        Press.CLOSE -> if (Build.VERSION.SDK_INT >= 31 && performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)) true else performGlobalAction(GLOBAL_ACTION_BACK)
        Press.ENTER -> { val f = field(); f != null && Build.VERSION.SDK_INT >= 30 && f.performAction(AccessibilityAction.ACTION_IME_ENTER.id) }
        else -> false
    }

    // ---- Finding things ------------------------------------------------------------------------------

    private class Item(val node: AccessibilityNodeInfo, val label: String, val at: Rect, val act: AccessibilityNodeInfo?)

    /** Collects what can be seen on the page or, with [beyond], what lies just outside of the screen. */
    private fun walk(n: AccessibilityNodeInfo?, depth: Int, out: ArrayList<Item>, budget: IntArray, beyond: Boolean) {
        if (n == null || depth > 60 || budget[0]-- <= 0) return
        val seen = n.isVisibleToUser; if (!seen && !beyond) return
        val r = Rect(); n.getBoundsInScreen(r)
        val own = listOf(n.text, n.contentDescription, if (Build.VERSION.SDK_INT >= 26) n.hintText else null).firstOrNull { !it.isNullOrBlank() }?.toString()?.trim().orEmpty()
        var hit: AccessibilityNodeInfo? = n; var up = 0; while (hit != null && !hit.isClickable && up < 6) { hit = hit.parent; up++ }
        if ((if (beyond) !seen else r.width() > 4 && r.height() > 4) && (own.isNotEmpty() || n.isClickable)) out += Item(n, own, r, if (hit?.isClickable == true) hit else null)
        for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, out, budget, beyond)
    }
    private fun items(beyond: Boolean = false): List<Item> { val out = ArrayList<Item>(); val b = intArrayOf(2600); walk(page, 0, out, b, beyond); return out }

    override fun find(label: String) = best(items(), label, 0.66f)
    override fun reveal(label: String) = best(items(beyond = true), label, 0.80f)?.also { (it.node as AccessibilityNodeInfo).performAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN.id) }

    private fun best(all: List<Item>, label: String, least: Float): Hands.Target? {
        var best: Item? = null; var top = 0f
        for (i in all) {
            if (i.label.isEmpty() || i.label.length > 90) { if (i.label.isEmpty()) { val id = i.node.viewIdResourceName?.substringAfter('/')?.replace('_', ' ') ?: continue; val s = Like.score(id, label) * 0.72f; if (s > top) { top = s; best = i } }; continue }
            var s = Like.score(i.label, label); val a = i.label.lowercase(); val b = label.lowercase()
            if (a != b && a.startsWith(b)) s = maxOf(s, 0.88f) else if (a.contains(" $b")) s = maxOf(s, 0.80f)
            // Of two that fit, the one with less around it is more likely meant.
            s += 0.03f * minOf(1f, b.length / a.length.toFloat())
            if (i.act == null) s -= 0.06f; if (i.node.isEditable) s += 0.01f
            if (s > top) { top = s; best = i }
        }
        return best?.takeIf { top > least }?.let { Hands.Target(it.label.ifEmpty { label }, it.at, it.act ?: it.node) }
    }

    override fun tap(t: Hands.Target, long: Boolean): Boolean {
        val n = t.node as? AccessibilityNodeInfo; n?.refresh()
        // Still out of sight: that can be pressed all the same, just not with a finger.
        if (n != null && !n.isVisibleToUser) return n.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)
        val now = Rect(t.at); n?.getBoundsInScreen(now)
        layer().ring(now.exactCenterX(), now.exactCenterY())
        if (n != null && n.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)) return true
        return stroke(now.exactCenterX(), now.exactCenterY(), now.exactCenterX(), now.exactCenterY(), if (long) 700 else 60)
    }
    private fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, ms: Long): Boolean = dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(x0.coerceAtLeast(1f), y0.coerceAtLeast(1f)); lineTo(x1.coerceAtLeast(1f), y1.coerceAtLeast(1f)) }, 0, ms)).build(), null, null)

    // ---- Numbers -------------------------------------------------------------------------------------

    private var targets = emptyList<Hands.Target>(); private var since = 0L
    private val tidy = Runnable { numbers(false) }
    override val numbered get() = targets.isNotEmpty()
    override fun numbers(show: Boolean): Int {
        main.removeCallbacks(tidy)
        if (!show && targets.isEmpty()) return 0
        if (!show) { targets = emptyList(); layer?.numbers = emptyList(); layer?.kick(); return 0 }
        val seen = ArrayList<Rect>(); val out = ArrayList<Hands.Target>()
        for (i in items()) { val a = i.act ?: continue; val r = Rect(); a.getBoundsInScreen(r); if (r.width() < 12 || r.height() < 12 || seen.any { it == r }) continue; seen += Rect(r); out += Hands.Target(i.label, r, a); if (out.size >= 99) break }
        targets = out.sortedWith(compareBy({ it.at.top / 48 }, { it.at.left })); since = SystemClock.uptimeMillis()
        layer().numbers = targets.map { it.at }; layer().kick(); main.postDelayed(tidy, 45_000); return targets.size
    }
    override fun number(n: Int) = targets.getOrNull(n - 1)

    // ---- Typing, scrolling ---------------------------------------------------------------------------

    private fun field(): AccessibilityNodeInfo? = page?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable } ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
    override fun type(text: String): Boolean {
        val f = field() ?: items().filter { it.node.isEditable }.let { it.singleOrNull() ?: it.firstOrNull { e -> e.node.isFocused } }?.node?.also { it.performAction(AccessibilityNodeInfo.ACTION_FOCUS) } ?: return false
        if (f.isPassword) return false
        val old = if (Build.VERSION.SDK_INT >= 26 && f.isShowingHintText) "" else f.text?.toString().orEmpty(); val all = if (old.isBlank()) text else "$old $text"
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, all) })
    }

    override fun scroll(dir: Dir): Boolean {
        var best: AccessibilityNodeInfo? = null; var size = 0; val r = Rect(); val want = when (dir) { Dir.DOWN -> AccessibilityAction.ACTION_SCROLL_DOWN; Dir.UP -> AccessibilityAction.ACTION_SCROLL_UP; Dir.LEFT -> AccessibilityAction.ACTION_SCROLL_LEFT; Dir.RIGHT -> AccessibilityAction.ACTION_SCROLL_RIGHT }
        fun look(n: AccessibilityNodeInfo?, d: Int) { if (n == null || d > 50 || !n.isVisibleToUser) return; if (n.isScrollable) { n.getBoundsInScreen(r); val area = r.width() * r.height() * (if (want in n.actionList) 2 else 1); if (area > size) { size = area; best = n } }; for (i in 0 until n.childCount) look(n.getChild(i), d + 1) }
        look(page, 0); val b = best ?: return false
        if (want in b.actionList) return b.performAction(want.id)
        return b.performAction(if (dir == Dir.DOWN || dir == Dir.RIGHT) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }
    override fun swipe(dir: Dir) {
        val m = resources.displayMetrics; val w = m.widthPixels.toFloat(); val h = m.heightPixels.toFloat(); val x = w / 2; val y = h / 2
        when (dir) { Dir.UP -> stroke(x, h * 0.70f, x, h * 0.25f, 220); Dir.DOWN -> stroke(x, h * 0.30f, x, h * 0.75f, 220); Dir.LEFT -> stroke(w * 0.85f, y, w * 0.15f, y, 200); Dir.RIGHT -> stroke(w * 0.15f, y, w * 0.85f, y, 200) }
    }

    override fun sendButton(): Hands.Target? {
        val all = items(); val h = resources.displayMetrics.heightPixels
        val known = setOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send", "com.google.android.apps.messaging:id/send_message_button_icon", "com.google.android.apps.messaging:id/send_message_button_container", "com.samsung.android.messaging:id/send_button1")
        val i = all.firstOrNull { it.node.viewIdResourceName in known && it.act != null } ?: all.filter { it.at.centerY() > h * 0.3f && it.act != null }.filter { val l = it.label.lowercase(); l == "send" || l.startsWith("send ") && l.length < 24 && "voice" !in l && "money" !in l && "photo" !in l }.maxByOrNull { it.at.right + it.at.bottom / 4 } ?: return null
        return Hands.Target("Send", i.at, i.act)
    }

    override fun flip(on: Boolean): Boolean? {
        val s = items().filter { it.node.isCheckable }.minByOrNull { it.at.top } ?: return null
        if (s.node.isChecked == on) return false
        layer().ring(s.at.exactCenterX(), s.at.exactCenterY()); return (s.act ?: s.node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
    override fun read(): String {
        val t = ArrayList<String>(); for (i in items()) if (i.label.length > 2 && !i.node.isPassword && t.none { it == i.label }) t += i.label
        val s = t.sortedByDescending { it.length > 24 }.joinToString(". "); return if (s.length <= 220) s else s.take(217).substringBeforeLast(' ') + "…"
    }

    // ---- For the AI ----------------------------------------------------------------------------------

    override fun look(): Hands.Page {
        val p = page; val pack = p?.packageName?.toString().orEmpty(); var secret = false; val h = resources.displayMetrics.heightPixels
        // Whatever sits on the same button belongs together: a picture, a name and a time make one entry.
        val groups = LinkedHashMap<AccessibilityNodeInfo, ArrayList<Item>>()
        for (i in items()) groups.getOrPut(i.act ?: i.node) { ArrayList() } += i
        val out = ArrayList<Hands.Target>(); val lines = ArrayList<String>(); val told = HashSet<String>(); var long = 0
        for ((n, parts) in groups.entries.sortedWith(compareBy({ val r = Rect(); it.key.getBoundsInScreen(r); r.top / 40 }, { val r = Rect(); it.key.getBoundsInScreen(r); r.left }))) {
            if (long > 7000 || out.size >= 130) { lines += "(there is more on this page)"; break }
            val field = parts.firstOrNull { it.node.isEditable }?.node; val hidden = n.isPassword || parts.any { it.node.isPassword }; if (hidden) secret = true
            val at = Rect(); n.getBoundsInScreen(at); if (at.height() > h * 0.9f && n.isClickable && parts.all { it.label.isEmpty() }) continue
            val name = parts.sortedWith(compareBy({ it.at.top / 24 }, { it.at.left })).map { it.label.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ").ifEmpty { n.viewIdResourceName?.substringAfter('/')?.replace('_', ' ').orEmpty() }.take(160)
            val press = parts.any { it.act != null } || field != null
            if (!press) { if (name.length > 1 && told.add(name)) { lines += "   " + Guard.mask(name); long += name.length }; continue }
            val state = buildString { val c = parts.firstOrNull { it.node.isCheckable }?.node ?: n.takeIf { it.isCheckable }; if (c != null) append(if (c.isChecked) ", on" else ", off"); if (n.isSelected || parts.any { it.node.isSelected }) append(", selected"); if (field?.isFocused == true) append(", cursor is here"); if (!n.isEnabled) append(", greyed out") }
            out += Hands.Target(name, at, if (field != null) field else n, field != null, hidden)
            val kind = if (hidden) "password field" else if (field != null) (if (Build.VERSION.SDK_INT >= 26 && field.isShowingHintText || field.text.isNullOrBlank()) "empty text field" else "text field") else if (n.className?.endsWith("Switch") == true) "switch" else "button"
            lines += "${out.size}. $kind “${if (hidden) "" else Guard.mask(name)}”$state"; long += name.length + 16
        }
        if (more(p, 0)) lines += "(the page goes on further down: scroll)"
        targets = emptyList()
        return Hands.Page(pack, lines.joinToString("\n"), out, secret)
    }
    private fun more(n: AccessibilityNodeInfo?, d: Int): Boolean { if (n == null || d > 40 || !n.isVisibleToUser) return false; if (n.isScrollable && AccessibilityAction.ACTION_SCROLL_DOWN in n.actionList) return true; for (i in 0 until n.childCount) if (more(n.getChild(i), d + 1)) return true; return false }

    override fun fill(into: Hands.Target?, text: String): Boolean {
        val n = into?.node as? AccessibilityNodeInfo; n?.refresh()
        val f = (n?.takeIf { it.isEditable } ?: field() ?: items().firstOrNull { it.node.isEditable }?.node) ?: return false
        if (f.isPassword) return false
        f.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    }

    override suspend fun see(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return suspendCancellableCoroutine { k ->
            runCatching {
                takeScreenshot(Display.DEFAULT_DISPLAY, Dispatchers.Default.asExecutor(), object : TakeScreenshotCallback {
                    override fun onSuccess(s: ScreenshotResult) { k.resume(runCatching { s.hardwareBuffer.use { b -> small(Bitmap.wrapHardwareBuffer(b, s.colorSpace)!!.copy(Bitmap.Config.ARGB_8888, false)) } }.getOrNull()) }
                    override fun onFailure(code: Int) { k.resume(null) }
                })
            }.onFailure { if (k.isActive) k.resume(null) }
        }
    }
    /** Just big enough to read. */
    private fun small(b: Bitmap): String {
        val k = minOf(1f, 720f / minOf(b.width, b.height)); val s = Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true); val out = java.io.ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 62, out); return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    override fun spark(fromX: Int, fromY: Int, t: Hands.Target) = layer().fly(fromX.toFloat(), fromY.toFloat(), t.at.exactCenterX(), t.at.exactCenterY())

    // ---- A see-through sheet for numbers and sparks --------------------------------------------------

    private fun layer() = layer ?: Layer(this).also { layer = it }

    @SuppressLint("ViewConstructor")
    private inner class Layer(c: Context) : View(c) {
        var numbers: List<Rect> = emptyList()
        private val d = resources.displayMetrics.density
        private val wm = sys<WindowManager>()
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = resources.getFont(R.font.onest_bold); textAlign = Paint.Align.CENTER; textSize = 12.5f * d; color = 0xFF17302C.toInt() }
        private var on = false; private var flown = 0L; private var x0 = 0f; private var y0 = 0f; private var x1 = 0f; private var y1 = 0f; private var ringed = 0L; private var rx = 0f; private var ry = 0f; private var popped = 0L
        private val sizes = RectF()

        fun fly(ax: Float, ay: Float, bx: Float, by: Float) { x0 = ax; y0 = ay; x1 = bx; y1 = by; flown = SystemClock.uptimeMillis(); kick() }
        fun ring(x: Float, y: Float) { rx = x; ry = y; ringed = SystemClock.uptimeMillis(); kick() }
        fun kick() {
            popped = SystemClock.uptimeMillis()
            if (!on) {
                val p = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS } }
                on = runCatching { wm.addView(this, p) }.isSuccess
            }
            invalidate()
        }
        fun close() { if (on) { on = false; runCatching { wm.removeViewImmediate(this) } } }

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis(); var busy = false
            val pop = ((now - popped) / 220f).coerceIn(0f, 1f); if (pop < 1f && numbers.isNotEmpty()) busy = true
            for ((i, r) in numbers.withIndex()) {
                val s = "${i + 1}"; val w = maxOf(20 * d, text.measureText(s) + 11 * d); val h = 20 * d; val cx = (r.left + w / 2 + 2 * d).coerceIn(w / 2, width - w / 2); val cy = (r.top + h / 2 + 2 * d).coerceIn(h / 2, height - h / 2)
                val k = 0.6f + 0.4f * pop; sizes.set(cx - w / 2 * k, cy - h / 2 * k, cx + w / 2 * k, cy + h / 2 * k)
                ink.style = Paint.Style.FILL; ink.color = 0x40102820; sizes.offset(0f, 1.6f * d); c.drawRoundRect(sizes, 10 * d, 10 * d, ink); sizes.offset(0f, -1.6f * d); ink.color = 0xFFFFD98A.toInt(); c.drawRoundRect(sizes, 10 * d, 10 * d, ink); c.drawText(s, cx, cy + 4.4f * d, text)
            }
            // A spark hops from the doll's hand to the button.
            val f = (now - flown) / 400f
            if (f in 0f..1.25f) {
                busy = true
                for (k in 0 until 7) { val u = f - k * 0.045f; if (u !in 0f..1f) continue; val e = u * u * (3 - 2 * u); val x = x0 + (x1 - x0) * e; val y = y0 + (y1 - y0) * e - sin(u * PI).toFloat() * (60 * d + abs(x1 - x0) * 0.12f); val s = (5.5f - k * 0.7f) * d
                    ink.style = Paint.Style.FILL; ink.color = if (k == 0) Color.WHITE else if (k % 2 == 0) 0xFFFFC76B.toInt() else 0xFFFF9B7A.toInt(); ink.alpha = 255 - k * 28; c.save(); c.rotate(u * 300 + k * 30, x, y); c.drawRect(x - s, y - s * 0.34f, x + s, y + s * 0.34f, ink); c.drawRect(x - s * 0.34f, y - s, x + s * 0.34f, y + s, ink); c.restore() }
            }
            val g = (now - ringed) / 460f
            if (g in 0f..1f) { busy = true; val e = 1 - (1 - g) * (1 - g); ink.style = Paint.Style.STROKE; ink.strokeWidth = (1 - g) * 5 * d + 0.5f; ink.color = 0xFFFFC76B.toInt(); ink.alpha = ((1 - g) * 255).toInt(); c.drawCircle(rx, ry, (8 + 30 * e) * d, ink) }
            if (busy) postInvalidateOnAnimation() else if (numbers.isEmpty()) main.post { if (numbers.isEmpty() && SystemClock.uptimeMillis() - maxOf(flown, ringed) > 600) close() }
        }
    }
}
