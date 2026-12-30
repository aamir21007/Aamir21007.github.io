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
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityWindowInfo
import dolls.brain.Dir
import dolls.brain.Find
import dolls.brain.Pick
import dolls.brain.Press
import io.github.aamir21007.dolls.R
import io.github.aamir21007.dolls.core.Guard
import io.github.aamir21007.dolls.doer.Hands
import io.github.aamir21007.dolls.sys
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Presses, types and scrolls when a doll is told to. It reads the screen when a command needs it, and in Skydive Mode,
 * which is off until somebody switches it on, after every change. It remembers only the page that is open, and what it
 * sees never leaves the phone. Passwords are never read or written.
 */
class HandsService : AccessibilityService(), Hands {
    private val main = Handler(Looper.getMainLooper())
    private var layer: Layer? = null

    override fun onServiceConnected() { Hands.now = this; if (watching) watch(true) }
    override fun onUnbind(i: android.content.Intent?): Boolean { Hands.now = null; watch(false); layer?.close(); layer = null; return super.onUnbind(i) }
    override fun onDestroy() { if (Hands.now === this) Hands.now = null; eyes?.looper?.quitSafely(); eyes = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        // Numbers belong to the page they were made for.
        if (e?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && e.packageName != packageName && layer?.numbers?.isNotEmpty() == true && SystemClock.uptimeMillis() - since > 1200) numbers(false)
        if (watching && e != null && e.packageName != packageName) {
            if (e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) slid = SystemClock.uptimeMillis()
            glance(e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        }
    }
    override fun onInterrupt() {}

    // ---- Following the screen ------------------------------------------------------------------------

    override val glass get() = sys<WindowManager>()
    private var watching = false; private var eyes: Handler? = null
    /** Counts the changes on the screen, and which of them has been read. */
    @Volatile private var changes = 0; @Volatile private var known = -1; @Volatile private var last: Hands.Page? = null; @Volatile private var glanced = 0L; @Volatile private var planned = false
    override val sight: Hands.Page? get() = last.takeIf { watching && known == changes && SystemClock.uptimeMillis() - acted > 240 }
    /** After something has been pressed the page needs a moment to show it. */
    @Volatile private var acted = 0L
    private fun stir() { acted = SystemClock.uptimeMillis(); if (watching) main.post { glance(true) } }

    override fun watch(on: Boolean) {
        watching = on; last = null; planned = false; calm = QUICK; eyes?.removeCallbacksAndMessages(null)
        val i = runCatching { serviceInfo }.getOrNull()
        if (i != null) {
            i.eventTypes = if (on) AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED or AccessibilityEvent.TYPE_VIEW_FOCUSED else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            i.notificationTimeout = if (on) 60 else 200; runCatching { serviceInfo = i }
        }
        if (on) { if (eyes == null) eyes = Handler(HandlerThread("eyes", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper); glance() }
    }
    /** When a page was last sliding by, and how long it waits between two looks. */
    @Volatile private var slid = 0L; @Volatile private var calm = QUICK
    private val reading = Runnable { regard() }
    /** Something has changed: reads the page again, but never more than four times a second. [soon]: it is another page. */
    private fun glance(soon: Boolean = false) {
        changes++; if (soon) calm = QUICK; if (!watching || planned && !soon) return
        if (planned) eyes?.removeCallbacks(reading); planned = true; val c = calm
        eyes?.postDelayed(reading, (glanced + c - SystemClock.uptimeMillis()).coerceIn(50, c))
    }
    private fun regard() {
        // Being read takes an app some of its own time. While a page slides by under a finger that would make it stutter.
        val now = SystemClock.uptimeMillis(); if (watching && now - slid < 180 && now - glanced < 1500) { eyes?.postDelayed(reading, 90); return }
        planned = false; glanced = now; val at = changes; val p = runCatching { look() }.getOrNull()
        if (p != null && watching) {
            // Only a clock is ticking, or a film is running? Then every now and then is enough. Whoever has to press something looks for itself.
            calm = if (p.app == last?.app && p.items.size == last?.items?.size) minOf(calm * 3 / 2, SLOW) else QUICK
            last = p; known = at; main.post { if (watching) Hands.seen?.invoke(p) }
        }
        // It went on changing meanwhile.
        if (at != changes) main.post { if (watching && !planned) { changes--; glance() } }
    }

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

    override fun press(p: Press): Boolean { stir(); return go(p) }
    private fun go(p: Press): Boolean = when (p) {
        Press.BACK -> performGlobalAction(GLOBAL_ACTION_BACK); Press.HOME -> performGlobalAction(GLOBAL_ACTION_HOME); Press.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        Press.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); Press.QUICK -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS); Press.POWER -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG); Press.SPLIT -> performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        Press.SHOT -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT); Press.LOCK -> Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        Press.CLOSE -> if (Build.VERSION.SDK_INT >= 31 && performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)) true else performGlobalAction(GLOBAL_ACTION_BACK)
        Press.ENTER -> { val f = field(); f != null && (Build.VERSION.SDK_INT >= 30 && f.performAction(AccessibilityAction.ACTION_IME_ENTER.id) || enterKey()) }
        else -> false
    }

    // ---- Finding things ------------------------------------------------------------------------------

    private class Item(val node: AccessibilityNodeInfo, val label: String, val at: Rect, val act: AccessibilityNodeInfo?)

    /** Collects what can be seen on the page or, with [beyond], what lies just outside of the screen. */
    private fun walk(n: AccessibilityNodeInfo?, depth: Int, out: ArrayList<Item>, budget: IntArray, beyond: Boolean) {
        if (n == null || depth > 60 || budget[0]-- <= 0) return
        val seen = n.isVisibleToUser; if (!seen && !beyond) return
        val r = Rect(); n.getBoundsInScreen(r)
        // A calculator writes "×" on a key and calls it "multiply", which is what people say.
        val all = listOf(n.text, n.contentDescription, if (Build.VERSION.SDK_INT >= 26) n.hintText else null).filter { !it.isNullOrBlank() }; val own = (all.firstOrNull { x -> x!!.any(Char::isLetterOrDigit) } ?: all.firstOrNull())?.toString()?.trim().orEmpty()
        var hit: AccessibilityNodeInfo? = n; var up = 0; while (hit != null && !hit.isClickable && up < 6) { hit = hit.parent; up++ }
        if ((if (beyond) !seen else r.width() > 4 && r.height() > 4) && (own.isNotEmpty() || n.isClickable)) out += Item(n, own, r, if (hit?.isClickable == true) hit else null)
        for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, out, budget, beyond)
    }
    private fun items(beyond: Boolean = false): List<Item> { val out = ArrayList<Item>(); val b = intArrayOf(2600); walk(page, 0, out, b, beyond); return out }

    override fun find(label: String) = best(items(), label, Find.SURE)
    override fun reveal(label: String) = best(items(beyond = true), label, 0.80f)?.also { (it.node as AccessibilityNodeInfo).performAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN.id) }

    private fun best(all: List<Item>, label: String, least: Float): Hands.Target? =
        Find.best(all.map { Find.Name(it.label, if (it.label.isEmpty()) it.node.viewIdResourceName?.substringAfter('/')?.replace('_', ' ').orEmpty() else "", it.act != null, it.node.isEditable) }, label, least)?.let { all[it] }?.let { Hands.Target(it.label.ifEmpty { label }, it.at, it.act ?: it.node) }

    override fun tap(t: Hands.Target, long: Boolean): Boolean {
        val n = t.node as? AccessibilityNodeInfo; n?.refresh()
        // Still out of sight: that can be pressed all the same, just not with a finger.
        if (n != null && !n.isVisibleToUser) return n.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)
        val now = Rect(t.at); n?.getBoundsInScreen(now)
        layer().ring(now.exactCenterX(), now.exactCenterY()); stir()
        if (n != null && n.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)) return true
        // A real touch, then. It must not land on a doll that happens to stand there.
        clear(now.exactCenterX(), now.exactCenterY()) { stroke(now.exactCenterX(), now.exactCenterY(), now.exactCenterX(), now.exactCenterY(), if (long) 700 else 60) }; return true
    }
    /** Does [then] as soon as nobody stands in front of that place. */
    private fun clear(x: Float, y: Float, then: () -> Unit) { main.post { if (Hands.aside?.invoke(x, y) == true) main.postDelayed(then, 60) else then() } }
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
        layer().numbers = targets.map { it.at }; layer().kick(); main.postDelayed(tidy, 80_000); return targets.size
    }
    override fun number(n: Int) = targets.getOrNull(n - 1)

    // ---- Typing, scrolling ---------------------------------------------------------------------------

    private fun field(): AccessibilityNodeInfo? = page?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable } ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
    override val cursor get() = field() != null
    /** Older phones have no other way to press "search" on the keyboard than with a finger. It is in the lower right corner. */
    private fun enterKey(): Boolean { val r = Rect(); (runCatching { windows }.getOrNull()?.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return false).getBoundsInScreen(r); if (r.height() < 200) return false; val x = r.right - r.width() * 0.07f; val y = r.bottom - r.height() * 0.11f; return stroke(x, y, x, y, 60) }
    override fun type(text: String): Boolean {
        val f = field() ?: items().filter { it.node.isEditable }.let { it.singleOrNull() ?: it.firstOrNull { e -> e.node.isFocused } }?.node?.also { it.performAction(AccessibilityNodeInfo.ACTION_FOCUS) } ?: return false
        if (f.isPassword) return false; stir()
        val old = if (Build.VERSION.SDK_INT >= 26 && f.isShowingHintText) "" else f.text?.toString().orEmpty(); val all = if (old.isBlank()) text else "$old $text"
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, all) })
    }

    override fun scroll(dir: Dir): Boolean {
        var best: AccessibilityNodeInfo? = null; var size = 0; val r = Rect(); val want = when (dir) { Dir.DOWN -> AccessibilityAction.ACTION_SCROLL_DOWN; Dir.UP -> AccessibilityAction.ACTION_SCROLL_UP; Dir.LEFT -> AccessibilityAction.ACTION_SCROLL_LEFT; Dir.RIGHT -> AccessibilityAction.ACTION_SCROLL_RIGHT }
        fun look(n: AccessibilityNodeInfo?, d: Int) { if (n == null || d > 50 || !n.isVisibleToUser) return; if (n.isScrollable) { n.getBoundsInScreen(r); val area = r.width() * r.height() * (if (want in n.actionList) 2 else 1); if (area > size) { size = area; best = n } }; for (i in 0 until n.childCount) look(n.getChild(i), d + 1) }
        look(page, 0); val b = best ?: return false; stir()
        if (want in b.actionList) return b.performAction(want.id)
        return b.performAction(if (dir == Dir.DOWN || dir == Dir.RIGHT) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }
    override fun swipe(dir: Dir) {
        val m = resources.displayMetrics; val w = m.widthPixels.toFloat(); val h = m.heightPixels.toFloat(); val x = w / 2; val y = h / 2
        stir(); fun go(ax: Float, ay: Float, bx: Float, by: Float, ms: Long) = clear(ax, ay) { stroke(ax, ay, bx, by, ms) }
        when (dir) { Dir.UP -> go(x, h * 0.70f, x, h * 0.25f, 220); Dir.DOWN -> go(x, h * 0.30f, x, h * 0.75f, 220); Dir.LEFT -> go(w * 0.85f, y, w * 0.15f, y, 200); Dir.RIGHT -> go(w * 0.15f, y, w * 0.85f, y, 200) }
    }

    override fun sendButton(): Hands.Target? {
        val all = items(); val h = resources.displayMetrics.heightPixels
        val known = setOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send", "com.google.android.apps.messaging:id/send_message_button_icon", "com.google.android.apps.messaging:id/send_message_button_container", "com.samsung.android.messaging:id/send_button1")
        val i = all.firstOrNull { it.node.viewIdResourceName in known && it.act != null } ?: all.filter { it.at.centerY() > h * 0.3f && it.act != null }.filter { val l = it.label.lowercase(); l == "send" || l.startsWith("send ") && l.length < 24 && "voice" !in l && "money" !in l && "photo" !in l }.maxByOrNull { it.at.right + it.at.bottom / 4 } ?: return null
        return Hands.Target("Send", i.at, i.act)
    }

    override fun flip(on: Boolean, near: String?): Boolean? {
        val all = items(); val rows = near?.let { n -> all.filter { n in it.label.lowercase() } }
        val s = all.filter { i -> i.node.isCheckable && (rows == null || rows.any { r -> r.act != null && r.act == i.act || Math.abs(r.at.centerY() - i.at.centerY()) < i.at.height() }) }.minByOrNull { it.at.top } ?: return null
        if (s.node.isChecked == on) return false
        layer().ring(s.at.exactCenterX(), s.at.exactCenterY()); return (s.act ?: s.node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
    override fun read(): String {
        val t = ArrayList<String>(); for (i in items()) if (i.label.length > 2 && !i.node.isPassword && t.none { it == i.label }) t += i.label
        val s = t.sortedByDescending { it.length > 24 }.joinToString(". "); return if (s.length <= 220) s else s.take(217).substringBeforeLast(' ') + "…"
    }

    // ---- Working through an app ----------------------------------------------------------------------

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
            val name = if (parts.any { ADDRESS.containsMatchIn(it.node.viewIdResourceName?.substringAfter('/').orEmpty()) }) Pick.ADDRESS else parts.sortedWith(compareBy({ it.at.top / 24 }, { it.at.left })).map { it.label.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ").ifEmpty { n.viewIdResourceName?.substringAfter('/')?.replace('_', ' ').orEmpty() }.take(160)
            val press = parts.any { it.act != null } || field != null
            if (!press) { if (name.length > 1 && told.add(name)) { lines += "   " + Guard.mask(name); long += name.length }; continue }
            val state = buildString { val c = parts.firstOrNull { it.node.isCheckable }?.node ?: n.takeIf { it.isCheckable }; if (c != null) append(if (c.isChecked) ", on" else ", off"); if (n.isSelected || parts.any { it.node.isSelected }) append(", selected"); if (field?.isFocused == true) append(", cursor is here"); if (!n.isEnabled) append(", greyed out") }
            val box = parts.firstOrNull { it.node.isCheckable }?.node ?: n.takeIf { it.isCheckable }
            out += Hands.Target(name, at, if (field != null) field else n, field != null, hidden, box?.isChecked)
            val kind = if (hidden) "password field" else if (field != null) (if (Build.VERSION.SDK_INT >= 26 && field.isShowingHintText || field.text.isNullOrBlank()) "empty text field" else "text field") else if (n.className?.endsWith("Switch") == true) "switch" else "button"
            lines += "${out.size}. $kind “${if (hidden) "" else Guard.mask(name)}”$state"; long += name.length + 16
        }
        if (more(p, 0)) lines += "(the page goes on further down: scroll)"
        val line = field(); val draft = line != null && !line.isPassword && !line.text.isNullOrBlank() && !(Build.VERSION.SDK_INT >= 26 && line.isShowingHintText)
        return Hands.Page(pack, lines.joinToString("\n"), out, secret, line != null, draft)
    }
    /** The names browsers give to the line with the address. */
    private val ADDRESS = Regex("^(?:url_?bar|location_bar(?:_edit_text)?|url_field|address_?bar.*|mozac_browser_toolbar.*|omnibar.*|url_edit.*|enter_url|url)$", RegexOption.IGNORE_CASE)
    private fun more(n: AccessibilityNodeInfo?, d: Int): Boolean { if (n == null || d > 40 || !n.isVisibleToUser) return false; if (n.isScrollable && AccessibilityAction.ACTION_SCROLL_DOWN in n.actionList) return true; for (i in 0 until n.childCount) if (more(n.getChild(i), d + 1)) return true; return false }

    override fun fill(into: Hands.Target?, text: String): Boolean {
        val n = into?.node as? AccessibilityNodeInfo; n?.refresh()
        val f = (n?.takeIf { it.isEditable } ?: field() ?: items().firstOrNull { it.node.isEditable }?.node) ?: return false
        if (f.isPassword) return false; stir()
        f.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    }

    override fun spark(fromX: Int, fromY: Int, t: Hands.Target) = layer().fly(fromX.toFloat(), fromY.toFloat(), t.at.exactCenterX(), t.at.exactCenterY())
    override fun frame(t: Hands.Target) = layer().frame(t.at)
    override fun puff(x: Float, y: Float, size: Float) = layer().puff(x, y, size)
    override fun carry(who: Any, picture: Bitmap?, x: Int, y: Int, scale: Int) { if (picture == null) layer?.land(who) else layer().carry(who, picture, x, y, scale) }

    // ---- A see-through sheet for numbers and sparks --------------------------------------------------

    private fun layer() = layer ?: Layer(this).also { layer = it }

    @SuppressLint("ViewConstructor")
    private inner class Layer(c: Context) : View(c) {
        var numbers: List<Rect> = emptyList()
        private val d = resources.displayMetrics.density
        private val wm = sys<WindowManager>()
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = resources.getFont(R.font.onest_bold); textAlign = Paint.Align.CENTER; textSize = 12.5f * d; color = 0xFF17302C.toInt() }
        private var on = false; private var flown = 0L; private var x0 = 0f; private var y0 = 0f; private var x1 = 0f; private var y1 = 0f; private var ringed = 0L; private var rx = 0f; private var ry = 0f; private var popped = 0L
        private val sizes = RectF(); private val framed = RectF(); private var frameAt = 0L
        /** Clouds behind a rocket: where, since when, how big. A ring of them, so that nothing is made while one flies. */
        private val puffs = FloatArray(PUFFS * 3); private val puffAt = LongArray(PUFFS); private var puffN = 0

        fun fly(ax: Float, ay: Float, bx: Float, by: Float) { x0 = ax; y0 = ay; x1 = bx; y1 = by; flown = SystemClock.uptimeMillis(); kick() }
        fun ring(x: Float, y: Float) { rx = x; ry = y; ringed = SystemClock.uptimeMillis(); kick() }
        fun frame(r: Rect) { framed.set(r); frameAt = SystemClock.uptimeMillis(); kick() }
        fun puff(x: Float, y: Float, s: Float) { val i = puffN++ % PUFFS; puffs[i * 3] = x; puffs[i * 3 + 1] = y; puffs[i * 3 + 2] = s; puffAt[i] = SystemClock.uptimeMillis(); kick() }
        /** Whoever is in the air right now. */
        private inner class Flyer(val picture: Bitmap) { val from = Rect(0, 0, picture.width, picture.height); val to = Rect() }
        private val flyers = LinkedHashMap<Any, Flyer>(); private val pixels = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
        fun carry(who: Any, b: Bitmap, x: Int, y: Int, s: Int) { val f = flyers[who]?.takeIf { it.picture === b } ?: Flyer(b).also { flyers[who] = it }; f.to.set(x, y, x + b.width * s, y + b.height * s); kick() }
        fun land(who: Any) { if (flyers.remove(who) != null) kick() }
        fun kick() {
            popped = SystemClock.uptimeMillis()
            if (!on) {
                val p = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS } }
                on = runCatching { wm.addView(this, p) }.isSuccess
            }
            invalidate()
        }
        /** Nothing to show for a while: the sheet goes. In Skydive Mode it stays a little longer, because the next flight is never far. */
        private val tidied = Runnable { if (numbers.isEmpty() && flyers.isEmpty() && SystemClock.uptimeMillis() - maxOf(flown, ringed, popped) > 600) close() }
        fun close() { main.removeCallbacks(tidied); if (on) { on = false; runCatching { wm.removeViewImmediate(this) } } }

        override fun onDraw(c: Canvas) {
            val now = SystemClock.uptimeMillis(); var busy = false
            val pop = ((now - popped) / 220f).coerceIn(0f, 1f); if (pop < 1f && numbers.isNotEmpty()) busy = true
            for ((i, r) in numbers.withIndex()) {
                val s = "${i + 1}"; val w = maxOf(20 * d, text.measureText(s) + 11 * d); val h = 20 * d; val cx = (r.left + w / 2 + 2 * d).coerceIn(w / 2, width - w / 2); val cy = (r.top + h / 2 + 2 * d).coerceIn(h / 2, height - h / 2)
                val k = 0.6f + 0.4f * pop; sizes.set(cx - w / 2 * k, cy - h / 2 * k, cx + w / 2 * k, cy + h / 2 * k)
                ink.style = Paint.Style.FILL; ink.color = 0x40102820; sizes.offset(0f, 1.6f * d); c.drawRoundRect(sizes, 10 * d, 10 * d, ink); sizes.offset(0f, -1.6f * d); ink.color = 0xFFFFD98A.toInt(); c.drawRoundRect(sizes, 10 * d, 10 * d, ink); c.drawText(s, cx, cy + 4.4f * d, text)
            }
            // Smoke in pixels, as everything around the dolls is made of them.
            for (i in 0 until PUFFS) {
                val u = (now - puffAt[i]) / 620f; if (u !in 0f..1f) continue; busy = true; val s = puffs[i * 3 + 2]; val g = s / 4; val k = (0.55f + u * 0.75f) * s / 2; val x = puffs[i * 3]; val y = puffs[i * 3 + 1] - u * s * 0.5f
                ink.style = Paint.Style.FILL; ink.color = if (i % 3 == 0) 0xFFE4DCCF.toInt() else 0xFFFFF8EC.toInt(); ink.alpha = ((1 - u) * (1 - u) * 235).toInt()
                c.drawRect(x - k, y - k + g, x + k, y + k - g, ink); c.drawRect(x - k + g, y - k, x + k - g, y - k + g, ink); c.drawRect(x - k + g, y + k - g, x + k - g, y + k, ink)
            }
            val q = (now - frameAt) / 3200f
            if (q in 0f..1f) {
                busy = true; val e = (q * 9).coerceAtMost(1f); val gap = (6 + (1 - e) * 26 + sin(q * 9 * PI).toFloat() * 1.5f) * d; val a = if (q > 0.85f) (1 - q) / 0.15f else e
                sizes.set(framed); sizes.inset(-gap, -gap); ink.style = Paint.Style.STROKE; ink.strokeWidth = 5.5f * d; ink.color = 0xFF17302C.toInt(); ink.alpha = (a * 90).toInt(); c.drawRoundRect(sizes, 14 * d, 14 * d, ink); ink.strokeWidth = 3.5f * d; ink.color = 0xFFFFC76B.toInt(); ink.alpha = (a * 255).toInt(); c.drawRoundRect(sizes, 14 * d, 14 * d, ink)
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
            for (f in flyers.values) c.drawBitmap(f.picture, f.from, f.to, pixels)
            if (busy) postInvalidateOnAnimation() else if (numbers.isEmpty() && flyers.isEmpty()) { main.removeCallbacks(tidied); main.postDelayed(tidied, if (watching) 20_000 else 650) }
        }
    }
    private companion object { const val PUFFS = 24; const val QUICK = 260L; const val SLOW = 1300L }
}
