package dolls.art

import dolls.art.Paints.above
import dolls.art.Paints.band
import dolls.art.Paints.below
import dolls.art.Paints.oval
import dolls.art.Paints.panel
import dolls.art.Paints.patch
import dolls.art.Paints.spots

/**
 * The dolls. Each one is a list of solids and a face, so adding or changing a doll means editing
 * numbers here and nothing else.
 *
 * Colour slots 0..11 are free for each doll; the shared ones live in [DollPainter].
 */
object Cast {
    private const val HAIR = DollPainter.HAIR
    private const val NOSE = DollPainter.NOSE
    private const val LENS = DollPainter.LENS
    private const val METAL = DollPainter.METAL
    private const val DARK = DollPainter.DARK
    private const val LEAF = DollPainter.LEAF
    private const val GEAR = DollPainter.GEAR

    private fun palette(
        vararg own: Int, hair: Int = 0x3B2A26, nose: Int = 0x4A2C2C, lens: Int = 0xFFF8E8,
        metal: Int = 0xF0BC4A, dark: Int = 0x3A3F4A, leaf: Int = 0x7DB55A,
    ): IntArray {
        val out = IntArray(DollPainter.SLOTS) { 0x999999 }
        own.copyInto(out)
        out[HAIR] = hair; out[NOSE] = nose; out[LENS] = lens; out[METAL] = metal; out[DARK] = dark; out[LEAF] = leaf
        return out
    }

    /** The same solid on both arms, both legs or both ears. */
    private fun both(l: Bone, r: Bone, tl: Int, tr: Int, make: (Bone, Int, Float) -> Part) = listOf(make(l, tl, -1f), make(r, tr, 1f))
    private fun arms(make: (Bone, Int, Float) -> Part) = both(Bone.ARM_L, Bone.ARM_R, Team.ARM_L, Team.ARM_R, make)
    private fun legs(make: (Bone, Int, Float) -> Part) = both(Bone.LEG_L, Bone.LEG_R, Team.LEG_L, Team.LEG_R, make)
    private fun ears(make: (Bone, Int, Float) -> Part) = both(Bone.EAR_L, Bone.EAR_R, Team.EAR_L, Team.EAR_R, make)

    // ------------------------------------------------------------------------------------------------
    // Pom: a pom-pom that learned to walk.

    val pom: DollModel = run {
        val fr = Frame(
            hipY = 5f, hipX = 7f, bodyY = 14f, neckY = 9f, headY = 25.5f, shoulderX = 18.5f, shoulderY = 21f, shoulderZ = 6f,
            armLong = 8f, earX = 10.5f, earY = 15.5f, earRoll = 0.44f, tailY = 12f, tailZ = 14f, hatY = 18f, armRest = 0.95f, orbit = 19.5f, collarY = 12.5f, collarR = 17.5f, spinY = 23f,
        )
        val skull = Shape(21f, 19f, 18.5f)
        val fluff = 0; val face = 1; val horn = 2; val paw = 3
        DollModel(
            "pom", "Pom", "A pom-pom that learned to walk", fr, skull,
            FaceSpec(eyeX = 7.8f, eyeY = -0.5f, mouthY = -6.6f, cheekX = 12.2f, cheekY = -6f, style = EyeStyle.PUPPY, rest = Mouth.SMILE, ink = 0x2B2430, blush = 0xF47F86),
            palette(0x9FDCC4, 0xFFF1DC, 0xF2B45C, 0xF7CFA8),
            listOf(Tint("Fluff", intArrayOf(fluff)), Tint("Face", intArrayOf(face)), Tint("Horns", intArrayOf(horn)), Tint("Paws", intArrayOf(paw))),
            listOf(
                Part(Bone.HEAD, skull, fluff, Team.HEAD, y = 16.5f, line = Ink.FULL, calm = 0.30f, fur = 0.10f,
                    // Two lobes and a chin make a heart-shaped face.
                    paint = arrayOf(oval(face, -0.33f, -0.02f, 0.40f, 0.44f), oval(face, 0.33f, -0.02f, 0.40f, 0.44f), oval(face, 0f, -0.32f, 0.50f, 0.36f))),
                Part(Bone.HEAD, Shape(4.6f, 4.4f, 4.4f), fluff, Team.HEAD, y = 36.5f, line = Ink.FULL, fur = 0.34f),
                Part(Bone.HEAD, Shape(3.4f, 3.2f, 3.4f), fluff, Team.HEAD, x = 3.6f, y = 35f, line = Ink.FULL, fur = 0.34f),
            ) + arms { b, t, _ -> Part(b, Shape(4f, 5.8f, 4f), fluff, t, y = 4f, line = Ink.FULL, fur = 0.14f, paint = arrayOf(above(paw, 0.45f))) }
                + legs { b, t, _ -> Part(b, Shape(5.4f, 3.6f, 6.6f), paw, t, y = -2f, z = 4f, line = Ink.FULL) }
                + ears { b, t, _ -> Part(b, Shape(3.6f, 5.6f, 3.4f, 2, 4, -0.74f), horn, t, y = 3.4f) },
            height = 50, earRise = 5f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Miso: a patchwork cat who believes the phone is hers.

    val miso: DollModel = run {
        val fr = Frame(
            hipY = 6f, hipX = 5.6f, bodyY = 14f, neckY = 21.5f, headY = 34f, shoulderX = 9f, shoulderY = 20f, shoulderZ = 2f,
            armLong = 9f, earX = 11.8f, earY = 9.5f, earRoll = 0.36f, tailY = 9f, tailZ = 8f, hatY = 13.5f, armRest = 0.30f,
        )
        val skull = Shape(19f, 14.8f, 15f)
        val cream = 0; val orange = 1; val soot = 2; val pink = 3
        DollModel(
            "miso", "Miso", "Believes the phone is hers", fr, skull,
            FaceSpec(eyeX = 8.6f, eyeY = -1.8f, mouthY = -6.8f, cheekX = 13f, cheekY = -5.6f, style = EyeStyle.IRIS, rest = Mouth.CAT,
                iris = 0x5FA35B, ink = 0x33262B, blush = 0xF29A8E, nose = FaceArt.catNose, noseY = -4.2f, whiskers = true),
            palette(0xFFF3DF, 0xF0A04B, 0x544A55, 0xF5A9A0, nose = 0xE88A86),
            listOf(Tint("Coat", intArrayOf(cream)), Tint("Patches", intArrayOf(orange)), Tint("Smudges", intArrayOf(soot)), Tint("Ears", intArrayOf(pink))),
            listOf(
                Part(Bone.BODY, Shape(11.2f, 10.2f, 10f, taper = -0.14f), cream, Team.BODY, y = 8f, paint = arrayOf(patch(orange, 0.9f, 0.1f, 0.35f, 0.80f), patch(soot, -0.8f, -0.5f, 0.2f, 0.86f))),
                Part(Bone.HEAD, skull, cream, Team.HEAD, y = 12.5f, line = Ink.FULL, calm = 0.38f,
                    paint = arrayOf(patch(orange, 0.72f, 0.72f, 0.42f, 0.80f), patch(soot, -0.86f, 0.62f, 0.2f, 0.84f))),
            ) + arms { b, t, s -> Part(b, Shape(3.6f, 6.2f, 3.6f), cream, t, y = 4.6f, line = Ink.FULL, paint = if (s > 0) arrayOf(below(orange, -0.1f)) else null) }
                + legs { b, t, _ -> Part(b, Shape(4.4f, 4.2f, 5.6f), cream, t, y = -3f, z = 1.8f, line = Ink.FULL) }
                + ears { b, t, s -> Part(b, Shape(6.4f, 7f, 3.6f, 2, 4, -0.80f), if (s > 0) orange else soot, t, y = 4.6f, line = Ink.SOFT,
                    paint = arrayOf(oval(pink, 0f, -0.25f, 0.52f, 0.62f))) }
                + listOf(
                    Part(Bone.TAIL, Shape(2.9f, 6f, 2.9f), cream, Team.TAIL, x = 4f, y = 1.5f, z = -3f, roll = 1.15f),
                    Part(Bone.TAIL, Shape(2.9f, 6.4f, 2.9f), orange, Team.TAIL, x = 11f, y = 7f, z = -3f, roll = 0.25f),
                    Part(Bone.TAIL, Shape(3.1f, 4.4f, 3.1f), soot, Team.TAIL, x = 11f, y = 14f, z = -3f, roll = -0.55f),
                ),
            decals = listOf(collar(20.5f - 6f, 10.5f)),
            height = 56, gear = 0x3E9C95, earRise = 7f,
        )
    }

    private fun collar(y: Float, z: Float) = Decal(
        Bone.BODY, Stamp(
            """
            ggggggggg
            .ggg#ggg.
            ...#M#...
            ..#mMm#..
            ..#k#k#..
            ...###...
            """), 0f, y - 1f, z, team = Team.NECK, worn = Worn.NECK,
        keys = mapOf('g' to DollPainter.NECK, 'm' to METAL, 'M' to DollPainter.exact(METAL, 5), '#' to DollPainter.exact(METAL, 0), 'k' to DollPainter.exact(METAL, 1)),
    )

    // ------------------------------------------------------------------------------------------------
    // Lolo: an axolotl who is delighted by everything.

    val lolo: DollModel = run {
        val fr = Frame(
            hipY = 5.5f, hipX = 5.6f, bodyY = 13f, neckY = 20f, headY = 31.5f, shoulderX = 8.6f, shoulderY = 18.5f, shoulderZ = 2f,
            armLong = 8.5f, earX = 18f, earY = 3f, earZ = -3f, tailY = 9f, tailZ = 7f, hatY = 12.8f, armRest = 0.45f,
        )
        val skull = Shape(21f, 13.8f, 14.5f)
        val pink = 0; val belly = 1; val frill = 2
        DollModel(
            "lolo", "Lolo", "Delighted by absolutely everything", fr, skull,
            FaceSpec(eyeX = 12f, eyeY = -0.5f, mouthY = -4.6f, cheekX = 14.5f, cheekY = -5.4f, style = EyeStyle.BUTTON, rest = Mouth.SMILE, ink = 0x3A2433, blush = 0xF26D8C),
            palette(0xFBB6C2, 0xFFE3DF, 0xE8577A),
            listOf(Tint("Skin", intArrayOf(pink)), Tint("Belly", intArrayOf(belly)), Tint("Frills", intArrayOf(frill))),
            listOf(
                Part(Bone.BODY, Shape(10.6f, 10f, 9.4f, taper = -0.10f), pink, Team.BODY, y = 7.5f, paint = arrayOf(oval(belly, 0f, -0.1f, 0.66f, 0.80f))),
                Part(Bone.HEAD, skull, pink, Team.HEAD, y = 11.5f, line = Ink.FULL, calm = 0.38f, paint = arrayOf(spots(frill, 0.52f, 0.17f, 12, 0.52f))),
            ) + ears { b, t, s -> Part(b, Shape(2.7f, 8f, 2.4f, taper = -0.25f), frill, t, y = 5.6f, x = s * 1f, roll = s * 0.55f, fur = 0.20f) }
                + ears { b, t, s -> Part(b, Shape(2.8f, 8.6f, 2.4f, taper = -0.25f), frill, t, y = 1.6f, x = s * 4.6f, roll = s * 1.25f, fur = 0.20f, bias = 0.4f) }
                + ears { b, t, s -> Part(b, Shape(2.5f, 7f, 2.2f, taper = -0.25f), frill, t, y = -4f, x = s * 3.4f, roll = s * 1.95f, fur = 0.20f, bias = 0.8f) }
                + arms { b, t, _ -> Part(b, Shape(3.2f, 5.8f, 3.2f), pink, t, y = 4.4f, line = Ink.FULL) }
                + legs { b, t, _ -> Part(b, Shape(4.3f, 3.9f, 5.6f), pink, t, y = -2.8f, z = 1.8f, line = Ink.FULL) }
                + listOf(
                    Part(Bone.TAIL, Shape(3.4f, 8f, 3.6f, taper = -0.3f), pink, Team.TAIL, x = 8f, y = 0.5f, z = -2f, roll = 1.05f),
                    Part(Bone.TAIL, Shape(6.2f, 7.4f, 1.6f, taper = -0.35f), frill, Team.TAIL, x = 13.5f, y = 4.5f, z = -3f, roll = 0.75f),
                ),
            height = 50,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Boba: a bear with a milk-tea belly.

    val boba: DollModel = run {
        val fr = Frame(
            hipY = 6f, hipX = 6.6f, bodyY = 15f, neckY = 23f, headY = 35.5f, shoulderX = 11.5f, shoulderY = 21.5f, shoulderZ = 2.5f,
            armLong = 9.5f, earX = 13f, earY = 11.5f, earRoll = 0.3f, tailY = 9f, tailZ = 11f, hatY = 15f, armRest = 0.38f,
        )
        val skull = Shape(18.4f, 15.6f, 15.5f)
        val brown = 0; val tan = 1; val milk = 2; val pearl = 3; val straw = 4
        DollModel(
            "boba", "Boba", "Gentle giant, very small", fr, skull,
            FaceSpec(eyeX = 8.4f, eyeY = -0.5f, mouthY = -8f, cheekX = 13f, cheekY = -5.6f, rest = Mouth.SMILE, ink = 0x2B1A18, blush = 0xE87D6B, nose = FaceArt.bearNose, noseY = -4f),
            palette(0xA66B45, 0xF1D2A6, 0xE9BE92, 0x4A2A24, 0xF0776A, nose = 0x3C2320),
            listOf(Tint("Fur", intArrayOf(brown)), Tint("Muzzle", intArrayOf(tan)), Tint("Milk tea", intArrayOf(milk)), Tint("Straw", intArrayOf(straw))),
            listOf(
                Part(Bone.BODY, Shape(13.6f, 11.8f, 12f, taper = -0.10f), brown, Team.BODY, y = 9f, fur = 0.02f,
                    paint = arrayOf(oval(milk, 0f, -0.08f, 0.70f, 0.78f), Paints.only(spots(pearl, 0.42f, 0.36f, 21)) { u, v, w -> w > 0 && v < -0.18f && (u * u) / 0.40f + (v + 0.08f) * (v + 0.08f) / 0.52f < 1f })),
                Part(Bone.HEAD, skull, brown, Team.HEAD, y = 12.5f, line = Ink.FULL, calm = 0.38f, fur = 0.025f),
                Part(Bone.HEAD, Shape(8f, 5.4f, 5f), tan, Team.HEAD, y = 6.8f, z = 12.6f, line = Ink.NONE),
            ) + arms { b, t, _ -> Part(b, Shape(4.3f, 6.7f, 4.3f), brown, t, y = 5f, line = Ink.FULL, fur = 0.03f, paint = arrayOf(above(tan, 0.70f))) }
                + legs { b, t, _ -> Part(b, Shape(5.2f, 4.2f, 6f), brown, t, y = -3f, z = 1.8f, line = Ink.FULL, paint = arrayOf(oval(tan, 0f, -0.1f, 0.6f, 0.6f))) }
                + ears { b, t, _ -> Part(b, Shape(5.6f, 5.4f, 3.6f), brown, t, y = 1f, line = Ink.SOFT, paint = arrayOf(oval(tan, 0f, -0.05f, 0.58f, 0.58f))) }
                + listOf(
                    Part(Bone.TAIL, Shape(4f, 4f, 4f), brown, Team.TAIL, z = -2f, fur = 0.12f),
                    // Takeaway-cup hat.
                    Part(Bone.HAT, Shape(8f, 1.4f, 8f, 2, 8), LENS, Team.HAT, y = 0.6f, worn = Worn.HAT),
                    Part(Bone.HAT, Shape(6.8f, 4.6f, 6.8f, 2, 4), milk, Team.HAT, y = 4.6f, worn = Worn.HAT, gloss = 0.35f, paint = arrayOf(above(LENS, 0.42f))),
                    Part(Bone.HAT, Shape(1.5f, 7f, 1.5f, 2, 8), straw, Team.PROP, x = 3.2f, y = 12f, roll = 0.24f, worn = Worn.HAT, paint = arrayOf(Paints.stripes(LENS, 2.2f, 0.4f))),
                ),
            height = 60, earRise = 3f, ownRise = 19f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Puddle: a frog under a mushroom.

    val puddle: DollModel = run {
        val fr = Frame(
            hipY = 5.5f, hipX = 7f, bodyY = 13f, neckY = 20f, headY = 30.5f, shoulderX = 10f, shoulderY = 18.5f, shoulderZ = 2.5f,
            armLong = 9f, tailY = 9f, tailZ = 7f, hatY = 14.6f, hatZ = -2f, armRest = 0.42f,
        )
        val skull = Shape(19.5f, 13f, 15f)
        val green = 0; val belly = 1; val cap = 2; val dot = 3; val stem = 4
        DollModel(
            "puddle", "Puddle", "Deep thoughts, shallow water", fr, skull,
            FaceSpec(eyeX = 11.6f, eyeY = 6.6f, eyeZ = 16f, mouthY = -2.6f, cheekX = 13.6f, cheekY = -3.4f, rest = Mouth.CAT, ink = 0x24302A, blush = 0xF08A78),
            palette(0x86BF62, 0xEAF0BE, 0xD9713C, 0xFFF1D6, 0xF3E2C4),
            listOf(Tint("Skin", intArrayOf(green)), Tint("Belly", intArrayOf(belly)), Tint("Mushroom", intArrayOf(cap), spot = Spot.HAT), Tint("Dots", intArrayOf(dot, stem), floatArrayOf(0f, -0.05f))),
            listOf(
                Part(Bone.BODY, Shape(12.4f, 10f, 10.6f, taper = -0.14f), green, Team.BODY, y = 7.5f, paint = arrayOf(oval(belly, 0f, -0.06f, 0.70f, 0.82f))),
                Part(Bone.HEAD, skull, green, Team.HEAD, y = 10.5f, line = Ink.FULL, calm = 0.38f, paint = arrayOf(oval(belly, 0f, -0.95f, 0.86f, 0.62f))),
                Part(Bone.HEAD, Shape(7.4f, 7.4f, 6.6f), green, Team.HEAD, x = -12f, y = 17f, z = 9f, line = Ink.SOFT, calm = 0.3f, paint = arrayOf(oval(dot, 0f, -0.04f, 0.68f, 0.70f))),
                Part(Bone.HEAD, Shape(7.4f, 7.4f, 6.6f), green, Team.HEAD, x = 12f, y = 17f, z = 9f, line = Ink.SOFT, calm = 0.3f, paint = arrayOf(oval(dot, 0f, -0.04f, 0.68f, 0.70f))),
            ) + arms { b, t, _ -> Part(b, Shape(3.2f, 6.2f, 3.2f), green, t, y = 4.7f, line = Ink.FULL) }
                + legs { b, t, s -> Part(b, Shape(6.2f, 3.0f, 6.6f), green, t, x = s * 1.4f, y = -2.8f, z = 2.6f, line = Ink.FULL) }
                + listOf(
                    Part(Bone.HAT, Shape(8f, 4.4f, 8f, 2, 4), stem, Team.TRIM, y = 0f, worn = Worn.HAT),
                    Part(Bone.HAT, Shape(16.6f, 8.8f, 15f, 2, 2, -0.24f), cap, Team.HAT, y = 6.6f, worn = Worn.HAT, line = Ink.FULL,
                        paint = arrayOf(spots(dot, 0.86f, 0.33f, 6, -0.42f), below(stem, -0.70f))),
                ),
            height = 54, earRise = 0f, ownRise = 15f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Ember: a fox with places to be.

    val ember: DollModel = run {
        val fr = Frame(
            hipY = 6.5f, hipX = 5.4f, bodyY = 14f, neckY = 21.5f, headY = 33f, shoulderX = 8.8f, shoulderY = 20f, shoulderZ = 2f,
            armLong = 9f, earX = 11.4f, earY = 9f, earRoll = 0.30f, tailY = 9f, tailZ = 8f, hatY = 13f, armRest = 0.30f,
        )
        val skull = Shape(19.4f, 14f, 14.6f, taper = 0.06f)
        val fox = 0; val cream = 1; val sock = 2; val scarf = 3
        DollModel(
            "ember", "Ember", "Quick, clever, slightly dramatic", fr, skull,
            FaceSpec(eyeX = 8.6f, eyeY = -1.2f, mouthY = -7.6f, cheekX = 13.2f, cheekY = -5.4f, rest = Mouth.SMILE, ink = 0x2E1D22, blush = 0xEE6F62, nose = FaceArt.dotNose, noseY = -4f),
            palette(0xEE8140, 0xFFEBD2, 0x5A3038, 0x2F8F8B, nose = 0x3A2228),
            listOf(Tint("Fur", intArrayOf(fox)), Tint("Cheeks", intArrayOf(cream)), Tint("Socks", intArrayOf(sock)), Tint("Scarf", intArrayOf(scarf), spot = Spot.NECK)),
            listOf(
                Part(Bone.BODY, Shape(10.8f, 10.2f, 9.6f, taper = -0.12f), fox, Team.BODY, y = 8f, paint = arrayOf(oval(cream, 0f, 0.1f, 0.58f, 0.80f))),
                Part(Bone.HEAD, skull, fox, Team.HEAD, y = 11.5f, line = Ink.FULL, calm = 0.38f, fur = 0.02f,
                    paint = arrayOf(oval(cream, -0.62f, -0.62f, 0.62f, 0.58f), oval(cream, 0.62f, -0.62f, 0.62f, 0.58f), oval(cream, 0f, -0.7f, 0.46f, 0.52f))),
                Part(Bone.HEAD, Shape(5.4f, 3.8f, 4.4f), cream, Team.HEAD, y = 5.8f, z = 12.8f, line = Ink.NONE),
                Part(Bone.BODY, Shape(12.2f, 3.5f, 11.4f, 2, 4), scarf, Team.NECK, y = 15.6f, z = 0.6f, line = Ink.FULL, worn = Worn.NECK),
                Part(Bone.BODY, Shape(3.1f, 6.4f, 1.7f, 2, 4, -0.12f), scarf, Team.PROP, x = 5.6f, y = 9.4f, z = 10.4f, roll = -0.12f, line = Ink.FULL, worn = Worn.NECK, paint = arrayOf(below(cream, -0.70f))),
            ) + arms { b, t, _ -> Part(b, Shape(3.5f, 6.2f, 3.5f), fox, t, y = 4.6f, line = Ink.FULL, paint = arrayOf(above(sock, 0.05f))) }
                + legs { b, t, _ -> Part(b, Shape(4.2f, 4.4f, 5.4f), sock, t, y = -3.2f, z = 1.6f, line = Ink.FULL) }
                + ears { b, t, _ -> Part(b, Shape(6.4f, 8.4f, 3.6f, 2, 4, -0.84f), fox, t, y = 5.6f, paint = arrayOf(oval(cream, 0f, -0.3f, 0.5f, 0.6f), above(sock, 0.36f))) }
                + listOf(
                    Part(Bone.TAIL, Shape(4f, 6f, 4f), fox, Team.TAIL, x = 6f, y = 0f, z = -4f, roll = 1.25f, fur = 0.08f),
                    Part(Bone.TAIL, Shape(7.4f, 10f, 6.6f, taper = -0.15f), fox, Team.TAIL, x = 15.5f, y = 7f, z = -5f, roll = 0.42f, fur = 0.11f, paint = arrayOf(above(cream, 0.36f))),
                ),
            height = 58, gear = 0x2F8F8B, earRise = 9f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Dot: a retro robot with a screen for a face.

    val dot: DollModel = run {
        val fr = Frame(
            hipY = 6.5f, hipX = 5.6f, bodyY = 14f, neckY = 21.5f, headY = 34f, shoulderX = 11f, shoulderY = 19f, shoulderZ = 1f,
            armLong = 9.5f, earX = 18.5f, earY = 0f, tailY = 9f, tailZ = 8f, hatY = 13.4f, armRest = 0.24f,
        )
        val skull = Shape(18.6f, 13.6f, 12.6f, 8, 8)
        val shell = 0; val red = 1; val glass = 2; val steel = 3
        DollModel(
            "dot", "Dot", "Runs on batteries and compliments", fr, skull,
            FaceSpec(eyeX = 7f, eyeY = 0.6f, mouthY = -5.4f, cheekX = 11.5f, cheekY = -4.4f, style = EyeStyle.BUTTON, rest = Mouth.SMILE, iris = 0x5FD6C4, blush = 0xE86A5C, screen = true),
            palette(0xF6E5BE, 0xE4583E, 0x25323B, 0x9AA7AC),
            listOf(Tint("Shell", intArrayOf(shell)), Tint("Buttons", intArrayOf(red)), Tint("Screen", intArrayOf(glass)), Tint("Joints", intArrayOf(steel))),
            listOf(
                Part(Bone.BODY, Shape(11.6f, 8.6f, 9f, 4, 8), shell, Team.BODY, y = 7f, paint = arrayOf(panel(glass, 0f, 0.05f, 0.50f, 0.46f), band(red, -0.86f, -0.62f))),
                Part(Bone.BODY, Shape(5f, 3f, 5f, 2, 8), steel, Team.NECK, y = 15.6f),
                Part(Bone.HEAD, skull, shell, Team.HEAD, y = 12.5f, line = Ink.FULL, calm = 0.38f, gloss = 0.25f, paint = arrayOf(panel(glass, 0f, -0.04f, 0.80f, 0.74f))),
                Part(Bone.HAT, Shape(0.9f, 4.4f, 0.9f, 2, 8), steel, Team.TRIM, y = 4f, worn = Worn.HAT),
                Part(Bone.HAT, Shape(3.1f, 3.1f, 3.1f), red, Team.HAT, y = 9.6f, gloss = 0.7f, worn = Worn.HAT),
            ) + arms { b, t, _ -> Part(b, Shape(2.4f, 5.4f, 2.4f, 2, 4), steel, t, y = 4f, line = Ink.FULL) }
                + arms { b, t, _ -> Part(b, Shape(3.9f, 3.9f, 3.9f), shell, t, y = 9.6f, line = Ink.FULL, bias = 0.3f) }
                + legs { b, t, _ -> Part(b, Shape(2.4f, 3.6f, 2.4f, 2, 4), steel, t, y = -1.6f, line = Ink.SOFT) }
                + legs { b, t, _ -> Part(b, Shape(5f, 2.8f, 6f, 4, 4), red, t, y = -4f, z = 1.6f, line = Ink.FULL) }
                + ears { b, t, _ -> Part(b, Shape(2.8f, 5.2f, 5.2f, 4, 2), red, t, line = Ink.SOFT) },
            decals = listOf(
                Decal(Bone.BODY, Stamp(
                    """
                    .hh.hh.
                    hhhhhhh
                    .hhhhh.
                    ..hhh..
                    ...h...
                    """), 0f, 7.6f, 9.4f, on = Team.BODY, keys = mapOf('h' to DollPainter.exact(red, 4))),
            ),
            height = 60, earRise = 0f, ownRise = 13f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Quip: a masked hero whose superpower is not shutting up.

    val quip: DollModel = run {
        val fr = Frame(
            hipY = 7.5f, hipX = 5.2f, bodyY = 15f, neckY = 23f, headY = 35f, shoulderX = 9.4f, shoulderY = 21.4f, shoulderZ = 1.5f,
            armLong = 10f, earX = 6.5f, earY = 13f, earZ = -5f, earRoll = 0.62f, tailY = 15f, tailZ = 8f, hatY = 14.6f, armRest = 0.30f,
        )
        val skull = Shape(17.4f, 15.2f, 15f)
        val suit = 0; val skin = 1; val gold = 2; val coral = 3; val deep = 4
        DollModel(
            "quip", "Quip", "Masked hero. Never stops talking", fr, skull,
            FaceSpec(eyeX = 7.6f, eyeY = 1.6f, mouthY = -7.4f, cheekX = 12f, cheekY = -7f, rest = Mouth.GRIN, ink = 0x1C2A30, lens = true),
            palette(0x1F938C, 0xF4C6A0, 0xF4B63C, 0xF9745C, 0x15605F, lens = 0xFFF7E2),
            listOf(Tint("Suit", intArrayOf(suit, deep), floatArrayOf(0f, -0.16f)), Tint("Scarf", intArrayOf(coral), spot = Spot.NECK), Tint("Gloves", intArrayOf(gold)), Tint("Lenses", intArrayOf(LENS)), Tint("Skin", intArrayOf(skin))),
            listOf(
                Part(Bone.BODY, Shape(10.2f, 10.2f, 8.6f, 2, 4, 0.10f), suit, Team.BODY, y = 8f, paint = arrayOf(band(gold, -0.52f, -0.28f), below(deep, -0.52f))),
                Part(Bone.HEAD, skull, suit, Team.HEAD, y = 12f, line = Ink.FULL, calm = 0.38f,
                    paint = arrayOf(oval(skin, 0f, -0.66f, 0.78f, 0.50f), oval(deep, -0.44f, 0.12f, 0.40f, 0.38f), oval(deep, 0.44f, 0.12f, 0.34f, 0.32f))),
                Part(Bone.BODY, Shape(11.8f, 3.7f, 10.6f, 2, 4), coral, Team.NECK, y = 15.8f, z = 0.4f, line = Ink.FULL, worn = Worn.NECK),
                // Two long scarf tails streaming behind.
                Part(Bone.TAIL, Shape(2.7f, 7f, 1.6f, 2, 4, 0.18f), coral, Team.TAIL, x = 12f, y = 6f, z = 1f, roll = 1.45f, worn = Worn.NECK, line = Ink.FULL),
                Part(Bone.TAIL, Shape(3.2f, 6f, 1.6f, 2, 4, 0.22f), coral, Team.TAIL, x = 21f, y = 4f, z = 1f, roll = 1.95f, worn = Worn.NECK, line = Ink.FULL, paint = arrayOf(above(LENS, 0.62f))),
                Part(Bone.TAIL, Shape(2.7f, 7.4f, 1.6f, 2, 4, 0.25f), coral, Team.BACK, x = 13.5f, y = -1f, z = -1f, roll = 2.15f, worn = Worn.NECK, line = Ink.FULL, paint = arrayOf(above(LENS, 0.66f))),
            ) + ears { b, t, _ -> Part(b, Shape(3.6f, 7.6f, 2.4f, taper = 0.34f), suit, t, y = 6f, worn = Worn.HAT, paint = arrayOf(above(deep, 0.35f))) }
                + arms { b, t, _ -> Part(b, Shape(3.4f, 6.4f, 3.4f), suit, t, y = 4.6f, line = Ink.FULL) }
                + arms { b, t, _ -> Part(b, Shape(4.1f, 3.9f, 4.1f), gold, t, y = 9.2f, line = Ink.FULL, bias = 0.3f) }
                + legs { b, t, _ -> Part(b, Shape(3.8f, 5.4f, 3.8f), deep, t, y = -2.6f, line = Ink.SOFT) }
                + legs { b, t, _ -> Part(b, Shape(4.6f, 3.4f, 6f, 2, 4), gold, t, y = -4.6f, z = 1.6f, line = Ink.FULL) },
            decals = listOf(
                // Chest badge: a speech bubble, naturally.
                Decal(Bone.BODY, Stamp(
                    """
                    .wwwww.
                    ww.w.ww
                    wwwwwww
                    .wwwww.
                    ..ww...
                    ..w....
                    """.replace("ww.w.ww", "wwkwkww")), 0f, 9.4f, 9.6f, on = Team.BODY, keys = mapOf('w' to LENS, 'k' to 4)),
            ),
            height = 62, gear = 0xF9745C, earRise = 0f, ownRise = 11f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Coral and Dune: best friends from a beach town that only exists after sunset.

    val coral: DollModel = run {
        val fr = Frame(
            hipY = 9f, hipX = 4.8f, bodyY = 17f, neckY = 24f, headY = 36f, shoulderX = 8.8f, shoulderY = 22.2f, shoulderZ = 1.5f,
            armLong = 10f, earX = 15.5f, earY = 10f, earZ = -4f, tailY = 9f, tailZ = 7f, hatY = 13.8f, armRest = 0.28f,
        )
        val skull = Shape(16.8f, 14.8f, 14.6f)
        val skin = 0; val jacket = 1; val white = 2; val sun = 3; val legs = 4; val skate = 5; val wheel = 6
        DollModel(
            "coral", "Coral", "Skates first, asks questions later", fr, skull,
            FaceSpec(eyeX = 7.6f, eyeY = -3f, mouthY = -8.6f, cheekX = 11.8f, cheekY = -8f, style = EyeStyle.LASHES, rest = Mouth.SMILE, iris = 0x6E3B22, ink = 0x2A1512, blush = 0xEE6F5C),
            palette(0xCB8A5E, 0x1FB5AE, 0xFFF6E8, 0xFFC94A, 0x33405A, 0xFFF6E8, 0xF25C7A, hair = 0xF0604A),
            listOf(Tint("Hair", intArrayOf(HAIR)), Tint("Jacket", intArrayOf(jacket)), Tint("Stripe", intArrayOf(sun)), Tint("Leggings", intArrayOf(legs)), Tint("Wheels", intArrayOf(wheel)), Tint("Skin", intArrayOf(skin))),
            listOf(
                Part(Bone.BODY, Shape(9.8f, 8.8f, 8.2f, 2, 4), jacket, Team.BODY, y = 7f, paint = arrayOf(band(sun, 0.02f, 0.30f), above(white, 0.30f), below(legs, -0.78f))),
                Part(Bone.HEAD, skull, skin, Team.HEAD, y = 12f, line = Ink.FULL, calm = 0.42f),
                Part(Bone.HEAD, Shape(17.8f, 13.4f, 15.6f), HAIR, Team.TRIM, y = 17f, z = -4f, line = Ink.FULL, fur = 0.05f),
            ) + ears { b, t, s -> Part(b, Shape(9.6f, 9.4f, 8.6f), HAIR, t, x = s * 5f, y = 3f, line = Ink.SOFT, fur = 0.14f) }
                + ears { b, t, s -> Part(b, Shape(2.2f, 3.2f, 4.4f), sun, t, x = -s * 2.6f, y = -0.4f, line = Ink.SOFT) }
                + arms { b, t, _ -> Part(b, Shape(3.6f, 5.8f, 3.6f), jacket, t, y = 4f, line = Ink.FULL, paint = arrayOf(band(sun, 0.30f, 0.62f))) }
                + arms { b, t, _ -> Part(b, Shape(3f, 3.1f, 3f), skin, t, y = 9.6f, line = Ink.FULL, bias = 0.3f) }
                + legs { b, t, _ -> Part(b, Shape(3.6f, 6f, 3.6f), legs, t, y = -2.6f, line = Ink.SOFT) }
                + legs { b, t, _ -> Part(b, Shape(4.2f, 2.8f, 5.8f, 2, 4), skate, t, y = -5f, z = 1.2f, line = Ink.FULL, paint = arrayOf(below(jacket, -0.45f))) }
                + legs { b, t, _ -> Part(b, Shape(1.9f, 1.9f, 1.9f), wheel, t, x = -2.2f, y = -8f, z = 4f, line = Ink.FULL) }
                + legs { b, t, _ -> Part(b, Shape(1.9f, 1.9f, 1.9f), wheel, t, x = 2.2f, y = -8f, z = 4f, line = Ink.FULL) }
                + listOf(
                    // Sun visor: band all the way round, brim in front.
                    Part(Bone.HAT, Shape(18.2f, 2.4f, 16.6f, 2, 8), white, Team.HAT, y = -5.2f, z = -2f, pitch = -0.12f, worn = Worn.HAT, line = Ink.FULL),
                    Part(Bone.HAT, Shape(13.4f, 1.5f, 9f, 2, 4), sun, Team.PROP, y = -5.8f, z = 11.5f, pitch = 0.30f, worn = Worn.HAT, line = Ink.FULL, gloss = 0.3f),
                ),
            height = 62, gear = 0xFFC94A, earRise = 6f,
        )
    }

    val dune: DollModel = run {
        val fr = Frame(
            hipY = 9f, hipX = 5f, bodyY = 17f, neckY = 24f, headY = 36f, shoulderX = 9.6f, shoulderY = 22.2f, shoulderZ = 1.5f,
            armLong = 10.4f, earX = 16.4f, earY = -3f, tailY = 9f, tailZ = 7f, hatY = 13.6f, armRest = 0.26f,
        )
        val skull = Shape(16.8f, 14.8f, 14.6f)
        val skin = 0; val shirt = 1; val leaf = 2; val tee = 3; val shorts = 4; val shoe = 5; val hat = 6
        DollModel(
            "dune", "Dune", "Never in a hurry, always on time", fr, skull,
            FaceSpec(eyeX = 7.6f, eyeY = -3f, mouthY = -9f, cheekX = 12f, cheekY = -8.4f, style = EyeStyle.GLOSSY, rest = Mouth.SMIRK, iris = 0x3E7F8C, ink = 0x2A1D1A, blush = 0xE8785C),
            palette(0xE9B283, 0xF58FA0, 0xFFF0D8, 0xFFFAF0, 0x3D7F86, 0xFFF6E8, 0x2E8E8A, hair = 0xE9BE6A),
            listOf(Tint("Hat", intArrayOf(hat), spot = Spot.HAT), Tint("Hair", intArrayOf(HAIR)), Tint("Shirt", intArrayOf(shirt)), Tint("Palms", intArrayOf(leaf)), Tint("Shorts", intArrayOf(shorts)), Tint("Shoes", intArrayOf(shoe)), Tint("Skin", intArrayOf(skin))),
            listOf(
                Part(Bone.BODY, Shape(10.4f, 8.8f, 8.4f, 2, 4), shirt, Team.BODY, y = 7f,
                    paint = arrayOf(below(shorts, -0.74f), oval(tee, 0f, 0.05f, 0.30f, 1.1f), spots(leaf, 0.62f, 0.27f, 15))),
                Part(Bone.HEAD, skull, skin, Team.HEAD, y = 12f, line = Ink.FULL, calm = 0.42f),
                // Shaggy beach hair that spills out from under the hat.
                Part(Bone.HEAD, Shape(18.2f, 13f, 15.4f), HAIR, Team.TRIM, y = 15f, z = -5f, line = Ink.SOFT, fur = 0.09f),
                Part(Bone.HEAD, Shape(5.4f, 5f, 5f), HAIR, Team.TRIM, x = -12.6f, y = 18.4f, z = 9f, roll = 0.5f, line = Ink.FULL, fur = 0.16f, tuck = 5.4f),
                Part(Bone.HEAD, Shape(5.4f, 5f, 5f), HAIR, Team.TRIM, x = 12.6f, y = 18.4f, z = 9f, roll = -0.5f, line = Ink.FULL, fur = 0.16f, tuck = 5.4f),
                Part(Bone.HEAD, Shape(7f, 3.6f, 4.4f), HAIR, Team.TRIM, x = 2f, y = 21.6f, z = 12f, roll = 0.18f, line = Ink.FULL, fur = 0.14f, tuck = 6f),
                // The top of the head, for when the hat is off.
                Part(Bone.HEAD, Shape(14.6f, 6.6f, 12.4f), HAIR, Team.TRIM, y = 22.4f, z = -0.6f, line = Ink.SOFT, fur = 0.10f, worn = Worn.CROWN),
            ) + ears { b, t, _ -> Part(b, Shape(2.6f, 3.4f, 2.4f), skin, t, line = Ink.SOFT) }
                + arms { b, t, _ -> Part(b, Shape(3.9f, 4.6f, 3.9f), shirt, t, y = 3f, line = Ink.FULL, paint = arrayOf(spots(leaf, 0.9f, 0.30f, 8))) }
                + arms { b, t, _ -> Part(b, Shape(2.9f, 4.4f, 2.9f), skin, t, y = 8f, line = Ink.FULL, bias = -0.4f) }
                + legs { b, t, _ -> Part(b, Shape(4.4f, 4.6f, 4.2f, 2, 4), shorts, t, y = -1.4f, line = Ink.SOFT) }
                + legs { b, t, _ -> Part(b, Shape(2.8f, 3.6f, 2.8f), skin, t, y = -5.4f, line = Ink.SOFT, bias = -0.5f) }
                + legs { b, t, _ -> Part(b, Shape(4.4f, 2.6f, 6f, 2, 4), shoe, t, y = -6.6f, z = 1.6f, line = Ink.FULL, paint = arrayOf(below(GEAR, -0.35f))) }
                + listOf(
                    Part(Bone.HAT, Shape(19.6f, 3.4f, 17.6f, 2, 8, -0.13f), hat, Team.HAT, y = -1.2f, z = -0.6f, pitch = 0.05f, worn = Worn.HAT, line = Ink.FULL),
                    Part(Bone.HAT, Shape(14.6f, 6.4f, 13.4f, 2, 8, -0.12f), hat, Team.HAT, y = 6.4f, z = -0.8f, worn = Worn.HAT, paint = arrayOf(below(tee, -0.52f))),
                ),
            height = 64, ownGlasses = Glasses.SHADES, gear = 0xF2B53C, earRise = 4f, ownRise = 13f, mane = 3f,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Rumpus: a small imp in a homemade mask who knows there is a person behind the glass.

    val rumpus: DollModel = run {
        val fr = Frame(
            hipY = 5.5f, hipX = 6f, bodyY = 13f, neckY = 18f, headY = 30f, shoulderX = 11.5f, shoulderY = 18f, shoulderZ = 2.5f,
            armLong = 9f, earX = 15f, earY = 4.5f, earZ = -2f, earRoll = 1.28f, tailY = 8f, tailZ = 9f, hatY = 15.5f, armRest = 0.42f, collarY = 17.5f, collarR = 13.6f,
        )
        // Head and tummy run into each other like a bean.
        val skull = Shape(17.4f, 17f, 15.4f, taper = -0.10f)
        val plum = 0; val belly = 1; val mask = 2; val scarf = 3; val stripe = 4; val sole = 5
        DollModel(
            "rumpus", "Rumpus", "Knows you're there. Has notes", fr, skull,
            FaceSpec(eyeX = 7.8f, eyeY = 2.4f, mouthY = -5.6f, cheekX = 12f, cheekY = -4.4f, style = EyeStyle.PUPPY, rest = Mouth.SMIRK, iris = 0x3E2A1E, ink = 0x2A1830, blush = 0xE77C8E),
            palette(0x7D4F8C, 0xD9B5CF, 0xE3A92F, 0x8FD0B4, 0xFFF4DC, 0x54335F, hair = 0x54335F),
            listOf(Tint("Fur", intArrayOf(plum, sole, HAIR), floatArrayOf(0f, -0.14f, -0.14f)), Tint("Tummy", intArrayOf(belly)), Tint("Mask", intArrayOf(mask)), Tint("Scarf", intArrayOf(scarf), spot = Spot.NECK), Tint("Stripes", intArrayOf(stripe))),
            listOf(
                Part(Bone.BODY, Shape(13f, 11.4f, 11.4f, taper = -0.10f), plum, Team.BODY, y = 6.5f, line = Ink.FULL, fur = 0.03f, paint = arrayOf(oval(belly, 0f, -0.05f, 0.60f, 0.86f))),
                Part(Bone.HEAD, skull, plum, Team.HEAD, y = 12.6f, line = Ink.FULL, calm = 0.36f, fur = 0.02f,
                    paint = arrayOf(band(mask, -0.13f, 0.48f), oval(belly, 0f, -0.46f, 0.62f, 0.34f))),
                // The knot of the mask, with two ribbons that never behave.
                Part(Bone.HEAD, Shape(2.6f, 2.8f, 2.4f), mask, Team.BACK, x = 0f, y = 16.4f, z = -15.4f, line = Ink.FULL),
                Part(Bone.HEAD, Shape(2.4f, 7.4f, 1.5f, 2, 4, 0.24f), mask, Team.BACK, x = 20.4f, y = 9.6f, z = -9f, roll = -1.72f, line = Ink.FULL),
                Part(Bone.HEAD, Shape(2.2f, 6.2f, 1.4f, 2, 4, 0.24f), mask, Team.BACK, x = 18.6f, y = 4.6f, z = -10f, roll = -2.25f, line = Ink.FULL),
                // A striped scarf, knitted in a hurry.
                Part(Bone.BODY, Shape(14.2f, 3.3f, 12.4f, 2, 4), scarf, Team.NECK, y = 11.2f, z = 0.6f, line = Ink.FULL, worn = Worn.NECK, paint = arrayOf(Paints.upright(stripe, 9f, 0.42f))),
                Part(Bone.BODY, Shape(3.4f, 6.4f, 1.8f, 2, 4, -0.10f), scarf, Team.PROP, x = -7f, y = 5.2f, z = 11.4f, roll = 0.14f, line = Ink.FULL, worn = Worn.NECK, paint = arrayOf(Paints.stripes(stripe, 1.7f, 0.42f, 0.1f))),
                // One wonky tuft on top.
                Part(Bone.HAT, Shape(2.8f, 5.2f, 2.8f, 2, 4, -0.5f), HAIR, Team.HAT, x = 1.2f, y = 3.4f, roll = -0.42f, worn = Worn.HAT, line = Ink.FULL),
                Part(Bone.HAT, Shape(2.8f, 2.8f, 2.8f), HAIR, Team.PROP, x = 4.4f, y = 8.2f, worn = Worn.HAT, line = Ink.FULL, fur = 0.3f),
                Part(Bone.TAIL, Shape(1.9f, 6.6f, 1.9f), plum, Team.TAIL, x = 7f, y = 1f, z = -2f, roll = 1.2f, line = Ink.FULL),
                Part(Bone.TAIL, Shape(1.9f, 5.2f, 1.9f), plum, Team.TAIL, x = 14.6f, y = 5.6f, z = -2f, roll = 0.2f, line = Ink.FULL),
                Part(Bone.TAIL, Shape(3.8f, 3.8f, 3.2f), HAIR, Team.PROP, x = 14.2f, y = 12f, z = -2f, line = Ink.FULL, fur = 0.28f),
            ) + arms { b, t, _ -> Part(b, Shape(3.7f, 6.4f, 3.7f), plum, t, y = 4.6f, line = Ink.FULL, paint = arrayOf(above(sole, 0.34f))) }
                + legs { b, t, _ -> Part(b, Shape(5.6f, 3.5f, 7f), sole, t, y = -2.2f, z = 2.6f, line = Ink.FULL) }
                + ears { b, t, _ -> Part(b, Shape(5.4f, 9.4f, 3f, 2, 2, -0.52f), plum, t, y = 7.4f, line = Ink.FULL, paint = arrayOf(oval(belly, 0f, -0.14f, 0.52f, 0.66f))) },
            decals = listOf(
                // The tooth.
                Decal(Bone.HEAD, Stamp("w.\nww\nww"), 4.6f, 7.4f, 14.8f, on = Team.HEAD, keys = mapOf('w' to DollPainter.exact(stripe, 5))),
            ),
            height = 54, gear = 0x8FD0B4, earRise = 0f, ownRise = 10f,
        )
    }

    val all: List<DollModel> = listOf(pom, miso, lolo, boba, puddle, ember, dot, quip, coral, dune, rumpus)
    fun byId(id: String?): DollModel = all.firstOrNull { it.id == id } ?: pom
}
