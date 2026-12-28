package dolls.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val TAU = (PI * 2).toFloat()
const val DEG = (PI / 180).toFloat()

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun clamp(x: Float, lo: Float, hi: Float) = if (x < lo) lo else if (x > hi) hi else x
fun clamp01(x: Float) = clamp(x, 0f, 1f)
fun wave(t: Float) = sin(t * TAU)
fun coswave(t: Float) = cos(t * TAU)
fun fract(x: Float) = x - kotlin.math.floor(x)

/** Moves [a] towards [b]; [rate] is how much of the gap closes per second (exponential). */
fun approach(a: Float, b: Float, rate: Float, dt: Float) = b + (a - b) * exp(-rate * dt)

object Ease {
    fun inOut(t: Float) = clamp01(t).let { it * it * (3 - 2 * it) }
    fun `in`(t: Float) = clamp01(t).let { it * it }
    fun out(t: Float) = clamp01(t).let { 1 - (1 - it) * (1 - it) }
    fun outCubic(t: Float) = clamp01(t).let { 1 - (1 - it) * (1 - it) * (1 - it) }

    /** Overshoots a little, then settles: the "pop" used everywhere. */
    fun back(t: Float, s: Float = 1.70158f): Float {
        val u = clamp01(t) - 1
        return 1 + u * u * ((s + 1) * u + s)
    }

    fun elastic(t: Float): Float {
        val u = clamp01(t)
        if (u == 0f || u == 1f) return u
        return (2.0.pow(-10.0 * u) * sin((u * 10 - 0.75) * (2 * PI) / 3) + 1).toFloat()
    }

    fun bounce(t: Float): Float {
        var u = clamp01(t)
        val n = 7.5625f
        val d = 2.75f
        return when {
            u < 1 / d -> n * u * u
            u < 2 / d -> { u -= 1.5f / d; n * u * u + 0.75f }
            u < 2.5 / d -> { u -= 2.25f / d; n * u * u + 0.9375f }
            else -> { u -= 2.625f / d; n * u * u + 0.984375f }
        }
    }

    /** 0 → 1 → 0 over the span, smooth at both ends. */
    fun hump(t: Float) = clamp01(t).let { sin(it * PI.toFloat()) }
}

/** Damped spring; used for ears, tails, hats, squash and everything that should wobble. */
class Spring(var stiffness: Float = 180f, var damping: Float = 14f, var x: Float = 0f) {
    var v = 0f

    fun step(target: Float, dt: Float): Float {
        // Two half steps keep stiff springs stable at low frame rates.
        val h = dt * 0.5f
        repeat(2) {
            v += (stiffness * (target - x) - damping * v) * h
            x += v * h
        }
        return x
    }

    fun kick(velocity: Float) { v += velocity }
    fun snap(to: Float) { x = to; v = 0f }
}

fun hash(x: Int, y: Int, z: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + z * 1440662683
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}

/** Smooth 1-D noise in 0..1, for drifting and idle motion. */
fun drift(t: Float, seed: Int = 0): Float {
    val i = kotlin.math.floor(t).toInt()
    val f = t - i
    return lerp(hash(i, seed), hash(i + 1, seed), f * f * (3 - 2 * f))
}

/** Small seedable random source, so behaviour can be replayed in tests. */
class Dice(seed: Long = System.nanoTime()) {
    // Neighbouring seeds would otherwise start with nearly the same numbers.
    private val r = java.util.Random((seed xor (seed ushr 30)) * -0x40a7b892e31b1a47L xor 0x5DEECE66DL)
    fun f() = r.nextFloat()
    fun range(a: Float, b: Float) = a + (b - a) * r.nextFloat()
    fun int(n: Int) = r.nextInt(n)
    fun chance(p: Float) = r.nextFloat() < p
    fun sign() = if (r.nextBoolean()) 1f else -1f
    fun <T> pick(list: List<T>): T = list[r.nextInt(list.size)]
}

/** 3×4 transform in plain fields, so the renderer never allocates. */
class Xf {
    @JvmField var a = 1f; @JvmField var b = 0f; @JvmField var c = 0f; @JvmField var x = 0f
    @JvmField var d = 0f; @JvmField var e = 1f; @JvmField var f = 0f; @JvmField var y = 0f
    @JvmField var g = 0f; @JvmField var h = 0f; @JvmField var i = 1f; @JvmField var z = 0f

    fun identity(): Xf {
        a = 1f; b = 0f; c = 0f; x = 0f
        d = 0f; e = 1f; f = 0f; y = 0f
        g = 0f; h = 0f; i = 1f; z = 0f
        return this
    }

    fun set(o: Xf): Xf {
        a = o.a; b = o.b; c = o.c; x = o.x
        d = o.d; e = o.e; f = o.f; y = o.y
        g = o.g; h = o.h; i = o.i; z = o.z
        return this
    }

    fun move(tx: Float, ty: Float, tz: Float = 0f): Xf {
        x += a * tx + b * ty + c * tz
        y += d * tx + e * ty + f * tz
        z += g * tx + h * ty + i * tz
        return this
    }

    /** Positive pitch nods down/forward. */
    fun pitch(r: Float): Xf {
        if (r == 0f) return this
        val s = sin(r); val k = cos(r)
        var p = b; var q = c; b = p * k + q * s; c = q * k - p * s
        p = e; q = f; e = p * k + q * s; f = q * k - p * s
        p = h; q = i; h = p * k + q * s; i = q * k - p * s
        return this
    }

    /** Positive yaw turns towards screen right. */
    fun yaw(r: Float): Xf {
        if (r == 0f) return this
        val s = sin(r); val k = cos(r)
        var p = a; var q = c; a = p * k - q * s; c = q * k + p * s
        p = d; q = f; d = p * k - q * s; f = q * k + p * s
        p = g; q = i; g = p * k - q * s; i = q * k + p * s
        return this
    }

    /** Positive roll leans towards screen right (clockwise on screen). */
    fun roll(r: Float): Xf {
        if (r == 0f) return this
        val s = sin(r); val k = cos(r)
        var p = a; var q = b; a = p * k - q * s; b = q * k + p * s
        p = d; q = e; d = p * k - q * s; e = q * k + p * s
        p = g; q = h; g = p * k - q * s; h = q * k + p * s
        return this
    }

    fun scale(sx: Float, sy: Float, sz: Float): Xf {
        a *= sx; d *= sx; g *= sx
        b *= sy; e *= sy; h *= sy
        c *= sz; f *= sz; i *= sz
        return this
    }

    fun px(lx: Float, ly: Float, lz: Float) = a * lx + b * ly + c * lz + x
    fun py(lx: Float, ly: Float, lz: Float) = d * lx + e * ly + f * lz + y
    fun pz(lx: Float, ly: Float, lz: Float) = g * lx + h * ly + i * lz + z

    /** Points the local Y axis along (dx,dy,dz), keeping the local Z as close to the viewer as possible. */
    fun aim(dx: Float, dy: Float, dz: Float): Xf {
        val n = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val ux = dx / n; val uy = dy / n; val uz = dz / n
        // side = u × z(0,0,1), falling back when u points at the viewer.
        var sx = uy; var sy = -ux; var sz = 0f
        var l = sqrt(sx * sx + sy * sy)
        if (l < 1e-3f) { sx = 1f; sy = 0f; sz = 0f; l = 1f }
        sx /= l; sy /= l
        val fx = sy * uz - sz * uy
        val fy = sz * ux - sx * uz
        val fz = sx * uy - sy * ux
        val oa = a; val ob = b; val oc = c
        val od = d; val oe = e; val of = f
        val og = g; val oh = h; val oi = i
        a = oa * sx + ob * sy + oc * sz; b = oa * ux + ob * uy + oc * uz; c = oa * fx + ob * fy + oc * fz
        d = od * sx + oe * sy + of * sz; e = od * ux + oe * uy + of * uz; f = od * fx + oe * fy + of * fz
        g = og * sx + oh * sy + oi * sz; h = og * ux + oh * uy + oi * uz; i = og * fx + oh * fy + oi * fz
        return this
    }
}

fun near(a: Float, b: Float, eps: Float = 1e-3f) = abs(a - b) <= eps
