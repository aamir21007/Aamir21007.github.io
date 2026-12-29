package dolls.motion

/**
 * Who a doll is, beyond how it looks: how it moves, how lively it is, what it likes doing, and how it
 * sounds. Weights are relative; anything not listed counts as 1.
 */
class Soul(
    val gait: Gait,
    /** Art pixels per second when walking. */
    val pace: Float,
    /** Art pixels covered by one full stride. */
    val stride: Float,
    /** 0 = couch potato, 1 = never sits still. */
    val energy: Float,
    val loves: Map<Clip, Float> = emptyMap(),
    /** Mumble pitch in Hz, mouth size (1 = small child, lower = bigger creature) and breathiness. */
    val pitch: Float, val mouth: Float, val breath: Float = 0.12f, val buzz: Float = 0f,
    /** How sing-song the voice is. */
    val lilt: Float = 1f,
)

object Souls {
    private val map = mapOf(
        "pom" to Soul(Gait.HOP, 26f, 15f, 0.72f, mapOf(Clip.EAT to 3f, Clip.JOY to 2f, Clip.GIGGLE to 2f), pitch = 330f, mouth = 1.36f, lilt = 1.3f),
        "miso" to Soul(Gait.WALK, 22f, 15f, 0.42f, mapOf(Clip.SIT to 3f, Clip.LOOK_AROUND to 2f, Clip.FLY to 3f, Clip.SIGNATURE to 2f), pitch = 292f, mouth = 1.26f, lilt = 1.1f),
        "lolo" to Soul(Gait.WADDLE, 20f, 13f, 0.66f, mapOf(Clip.LOVE to 2.5f, Clip.GIGGLE to 3f, Clip.GUM to 2f), pitch = 372f, mouth = 1.42f, breath = 0.20f, lilt = 1.5f),
        "boba" to Soul(Gait.WADDLE, 15f, 14f, 0.34f, mapOf(Clip.DRINK to 4f, Clip.EAT to 2f, Clip.READ to 2f, Clip.HUM to 2f), pitch = 172f, mouth = 1.02f, lilt = 0.7f),
        "puddle" to Soul(Gait.LEAP, 27f, 21f, 0.40f, mapOf(Clip.MEDITATE to 4f, Clip.FLY to 3f, Clip.READ to 2f), pitch = 205f, mouth = 1.08f, buzz = 0.30f, lilt = 0.8f),
        "ember" to Soul(Gait.TROT, 33f, 15f, 0.80f, mapOf(Clip.MAGIC to 2f, Clip.SIGNATURE to 2f, Clip.PROUD to 2f, Clip.DANCE_TWIRL to 2f), pitch = 268f, mouth = 1.22f, lilt = 1.2f),
        "dot" to Soul(Gait.TICK, 20f, 13f, 0.55f, mapOf(Clip.DANCE_ROBOT to 5f, Clip.SALUTE to 2f, Clip.THINK to 2f), pitch = 246f, mouth = 1.18f, buzz = 0.85f, breath = 0.02f, lilt = 0.9f),
        "quip" to Soul(Gait.DASH, 42f, 16f, 0.92f, mapOf(Clip.FLIP to 4f, Clip.SIGNATURE to 3f, Clip.JUGGLE to 2f, Clip.SALUTE to 2f), pitch = 226f, mouth = 1.13f, lilt = 1.4f),
        "coral" to Soul(Gait.SKATE, 38f, 30f, 0.86f, mapOf(Clip.SIGNATURE to 3f, Clip.SELFIE to 2.5f, Clip.DANCE_SIDE to 3f, Clip.GUM to 2f), pitch = 276f, mouth = 1.24f, lilt = 1.2f),
        "dune" to Soul(Gait.STRUT, 19f, 15f, 0.38f, mapOf(Clip.STRUM to 4f, Clip.SIT to 2f, Clip.DRINK to 2f, Clip.SIGNATURE to 2f), pitch = 184f, mouth = 1.05f, breath = 0.18f, lilt = 0.8f),
        "rumpus" to Soul(Gait.DASH, 34f, 15f, 0.90f, mapOf(Clip.SIGNATURE to 4f, Clip.JUGGLE to 2f, Clip.WINK to 2f, Clip.MAGIC to 2f, Clip.GIGGLE to 2f), pitch = 214f, mouth = 1.16f, breath = 0.22f, buzz = 0.18f, lilt = 1.5f),
    )
    private val plain = Soul(Gait.WALK, 24f, 14f, 0.5f, pitch = 260f, mouth = 1.2f)
    fun of(id: String) = map[id] ?: plain
}
