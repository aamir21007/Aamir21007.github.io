package dolls.art

import dolls.core.lerp

/**
 * Everything a doll's body can do, as plain numbers, so poses can be added, blended and sprung.
 * Angles are radians. "L" and "R" mean the left and right side of the screen when the doll faces you.
 */
class Pose {
    @JvmField val v = FloatArray(COUNT)

    fun reset(): Pose { v.fill(0f); return this }
    fun set(o: Pose): Pose { o.v.copyInto(v); return this }

    /** Blends towards [o]: 0 keeps this pose, 1 becomes [o]. */
    fun mix(o: Pose, t: Float): Pose {
        for (i in 0 until COUNT) v[i] = lerp(v[i], o.v[i], t)
        return this
    }

    fun add(o: Pose, k: Float = 1f): Pose {
        for (i in 0 until COUNT) v[i] += o.v[i] * k
        return this
    }

    /** Swaps left and right, so every clip can be played on either side. */
    fun mirror(): Pose {
        for (i in intArrayOf(0, 2, 3, 6, 7, 9, 10, 26, 29, 31)) v[i] = -v[i]
        swap(12, 15); swap(13, 16); swap(14, 17)
        swap(18, 21); swap(19, 22); swap(20, 23)
        swap(24, 25)
        return this
    }

    private fun swap(a: Int, b: Int) { val t = v[a]; v[a] = v[b]; v[b] = t }

    companion object { const val COUNT = 34 }
}

/** Sideways shift, in art pixels. */
var Pose.x: Float get() = v[0]; set(f) { v[0] = f }
/** Height off the ground, in art pixels. */
var Pose.lift: Float get() = v[1]; set(f) { v[1] = f }
/** Which way the whole doll faces: 0 = you, + = screen right. */
var Pose.turn: Float get() = v[2]; set(f) { v[2] = f }
/** Whole body leaning from the feet. */
var Pose.lean: Float get() = v[3]; set(f) { v[3] = f }
/** Squash (-) and stretch (+). Volume is kept, which is what makes it read as soft. */
var Pose.stretch: Float get() = v[4]; set(f) { v[4] = f }
var Pose.bend: Float get() = v[5]; set(f) { v[5] = f }
var Pose.twist: Float get() = v[6]; set(f) { v[6] = f }
var Pose.sway: Float get() = v[7]; set(f) { v[7] = f }
var Pose.nod: Float get() = v[8]; set(f) { v[8] = f }
var Pose.look: Float get() = v[9]; set(f) { v[9] = f }
var Pose.tilt: Float get() = v[10]; set(f) { v[10] = f }
var Pose.headUp: Float get() = v[11]; set(f) { v[11] = f }
/** Arm height: 0 hangs down, PI/2 is level, PI points up. */
var Pose.armL: Float get() = v[12]; set(f) { v[12] = f }
/** Arm direction: 0 out to the side, PI/2 towards the viewer, PI across the chest. */
var Pose.reachL: Float get() = v[13]; set(f) { v[13] = f }
var Pose.longL: Float get() = v[14]; set(f) { v[14] = f }
var Pose.armR: Float get() = v[15]; set(f) { v[15] = f }
var Pose.reachR: Float get() = v[16]; set(f) { v[16] = f }
var Pose.longR: Float get() = v[17]; set(f) { v[17] = f }
var Pose.legL: Float get() = v[18]; set(f) { v[18] = f }
var Pose.stepL: Float get() = v[19]; set(f) { v[19] = f }
var Pose.outL: Float get() = v[20]; set(f) { v[20] = f }
var Pose.legR: Float get() = v[21]; set(f) { v[21] = f }
var Pose.stepR: Float get() = v[22]; set(f) { v[22] = f }
var Pose.outR: Float get() = v[23]; set(f) { v[23] = f }
var Pose.earL: Float get() = v[24]; set(f) { v[24] = f }
var Pose.earR: Float get() = v[25]; set(f) { v[25] = f }
var Pose.wag: Float get() = v[26]; set(f) { v[26] = f }
var Pose.tailUp: Float get() = v[27]; set(f) { v[27] = f }
var Pose.hatUp: Float get() = v[28]; set(f) { v[28] = f }
var Pose.gazeX: Float get() = v[29]; set(f) { v[29] = f }
var Pose.gazeY: Float get() = v[30]; set(f) { v[30] = f }
/** Rotation around the belly, for flips and rolls. */
var Pose.spin: Float get() = v[31]; set(f) { v[31] = f }
/** 0 = standing, 1 = sitting on the ground with legs out. */
var Pose.sit: Float get() = v[32]; set(f) { v[32] = f }
/** Coming closer to the glass: 0.1 = a tenth bigger. */
var Pose.near: Float get() = v[33]; set(f) { v[33] = f }
