package dolls.mind

import dolls.motion.Clip

/** Room for the dolls, in art pixels. x grows to the right, y grows upwards from the floor. */
class World(var w: Float = 270f, var h: Float = 560f) {
    /** Raised floor, for example the top of the keyboard. */
    var floor = 0f
    /** Best behaviour, for example inside our own app: everyone stays on the floor, away from the buttons. */
    var tidy = false
    /** Everyone in here, so that dolls can find a free spot. */
    var crowd: List<Critter> = emptyList()
}

enum class Roam(val label: String, val blurb: String) {
    HOME("Homebody", "Stays close to where you put it"),
    STROLL("Explorer", "Wanders, climbs, naps"),
    ZOOM("Zoomies", "Hardly ever sits still"),
}

/** What a person decided about how dolls behave. Shared by all dolls and read live. */
class Habits(
    var roam: Roam = Roam.STROLL,
    /** Seconds without company before a nap becomes likely. */
    var napAfter: Float = 75f,
    var climbs: Boolean = true,
    /**
     * Doll physics. On: whoever is let go falls, gets hurt, cries, and loses its temper if that goes on.
     * Off: a doll stays exactly where it was put, until it is told to walk about again.
     */
    var physics: Boolean = false,
    /** Now and then a doll shares a thought without being asked. */
    var thinksAloud: Boolean = true,
)

/** What the dolls can tell about the phone. */
class Senses(
    var night: Boolean = false,
    var battery: Int = 80,
    var charging: Boolean = false,
    var music: Boolean = false,
)

/** Mumbles and little noises. */
enum class Sound {
    CHAT, HUH, YES, NO, HMM, GIGGLE, WHEE, OOF, YAWN, SNORE, HUM, SNEEZE, GASP, MUNCH, TADA, GRUMBLE, AWW, OUCH, SOB, SNIFF, POP, BELL, LISTEN, DING, NOPE, SENT, WHOOSH, BUCKLE;
    /** Comes out of the mouth, so the mouth moves along. */
    val moves get() = this < POP
}

/** Why a doll wants to say something; the text itself comes from the line library. */
enum class Topic { TAP, THOUGHT, WAKE, SLEEPY, DIZZY, GRUMPY, SHY, CHARGING, LOW, FULL, MUSIC, NIGHT, MORNING, HELLO, MEET, REPLY, THROWN, DROPPED, HELD, HIDING,
    /** Put somewhere by hand, and staying there. */
    PUT,
    /** Doll physics: a hard knock, being comforted, running out of patience. */
    HURT, COMFORTED, COMFORT, FED_UP, STAND_IN, SHIFT_OVER, BACK }

/** Things a doll asks its surroundings to do. */
interface Stage {
    fun sound(doll: Critter, sound: Sound) {}
    /** Show a line about [topic]; [to] is the doll it is talking to, if any. */
    fun say(doll: Critter, topic: Topic, to: Critter? = null) {}
    fun haptic(doll: Critter, strength: Float) {}
    /** Has been knocked about once too often. Somebody else has to take its place for a while; it is about to storm off. */
    fun fedUp(doll: Critter) {}
    /** Its rocket is burning, and the smoke comes out at ([x], [y]) of its picture. */
    fun trail(doll: Critter, x: Float, y: Float) {}

    object Empty : Stage
}

/** Named tricks a person can ask for. */
enum class Trick(val clip: Clip, val seconds: Float, val words: String) {
    DANCE(Clip.DANCE_BOUNCE, 5f, "dance"), ROBOT(Clip.DANCE_ROBOT, 5f, "robot dance"), TWIRL(Clip.DANCE_TWIRL, 4.8f, "twirl"),
    SPIN(Clip.SPIN, 1.1f, "spin"), FLIP(Clip.FLIP, 1.25f, "flip"), JUMP(Clip.JOY, 1.25f, "jump"), WAVE(Clip.WAVE, 1.9f, "wave"),
    BOW(Clip.BOW, 1.6f, "bow"), SALUTE(Clip.SALUTE, 1.3f, "salute"), CLAP(Clip.CLAP, 1.5f, "clap"), SIT(Clip.SIT, 14f, "sit"),
    JUGGLE(Clip.JUGGLE, 6f, "juggle"), MAGIC(Clip.MAGIC, 2.8f, "magic"), SING(Clip.HUM, 6.4f, "sing"), PLAY(Clip.STRUM, 6.4f, "play music"),
    READ(Clip.READ, 13f, "read"), SNACK(Clip.EAT, 4f, "eat a cookie"), DRINK(Clip.DRINK, 3.4f, "have a drink"), LIFT(Clip.LIFT, 6.6f, "work out"),
    JACKS(Clip.JACKS, 5f, "jumping jacks"), MEDITATE(Clip.MEDITATE, 12f, "meditate"), GUM(Clip.GUM, 3.8f, "blow a bubble"), SELFIE(Clip.SELFIE, 2.8f, "selfie"),
    LOVE(Clip.LOVE, 1.9f, "show love"), FANFARE(Clip.FANFARE, 1.8f, "fanfare"), SPECIAL(Clip.SIGNATURE, 3f, "your special move"),
}
