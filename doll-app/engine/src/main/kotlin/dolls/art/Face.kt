package dolls.art

/** Eye shapes a face can switch between. */
enum class Eyes { OPEN, HALF, SHUT, HAPPY, WIDE, WINK, SQUINT, STAR, HEART, DIZZY, SAD, SPARK, SIDE, CRY }

enum class Mouth { SMILE, CAT, FLAT, SMALL_O, BIG_O, GRIN, FROWN, WOBBLE, SMIRK, CHEW, TONGUE, NONE }

enum class Brows { NONE, UP, CROSS, WORRY, ONE_UP }

/** What the face is doing right now. */
class Mood(
    @JvmField var eyes: Eyes = Eyes.OPEN,
    @JvmField var mouth: Mouth = Mouth.SMILE,
    @JvmField var brows: Brows = Brows.NONE,
    @JvmField var blush: Float = 0.55f,
) {
    fun set(o: Mood) { eyes = o.eyes; mouth = o.mouth; brows = o.brows; blush = o.blush }
}

/** How a doll's own eyes are drawn when simply open. */
enum class EyeStyle(val label: String) { GLOSSY("Glossy"), PUPPY("Puppy"), BUTTON("Button"), IRIS("Bright"), LASHES("Lashes"), COOL("Cool"), TINY("Tiny") }

/**
 * Where the features sit, in art pixels from the centre of the head.
 * Features are hand-drawn and placed on whole pixels, so the face stays crisp however the head turns.
 */
class FaceSpec(
    val eyeX: Float, val eyeY: Float,
    val mouthY: Float,
    val cheekX: Float, val cheekY: Float,
    /** Set when the eyes sit on bumps instead of the skull. */
    val eyeZ: Float = 0f,
    val style: EyeStyle = EyeStyle.GLOSSY,
    val rest: Mouth = Mouth.SMILE,
    val iris: Int = 0x3A2A24,
    val ink: Int = 0x2A1C1A,
    val blush: Int = 0xF2788A,
    val nose: Stamp? = null,
    val noseY: Float = 0f,
    val whiskers: Boolean = false,
    /** Robots draw their features as light on a screen. */
    val screen: Boolean = false,
    /** Masked faces: blank lenses instead of pupils. */
    val lens: Boolean = false,
)

/** # ink · o white shine · i iris · j light iris · q dim shine · r tongue · d deep mouth · w white · t tear · l light in the tear */
internal object FaceArt {
    private fun s(art: String) = Stamp(art)

    val glossy = s(
        """
        .###.
        #oo##
        #oo##
        #####
        ###q#
        .###.
        """)
    val glossyNarrow = s(
        """
        .##.
        #o##
        #o##
        ####
        ##q#
        .##.
        """)
    val puppy = s(
        """
        ..###..
        .#####.
        #ooo###
        #ooo###
        #oo####
        #####q#
        .##qq#.
        ..###..
        """)
    val puppyNarrow = s(
        """
        .###.
        #####
        #oo##
        #oo##
        #o###
        ###q#
        #qq##
        .###.
        """)
    val button = s(
        """
        .##.
        #o##
        ####
        ####
        .##.
        """)
    val buttonNarrow = s(
        """
        ##.
        o##
        ###
        ###
        ##.
        """)
    val iris = s(
        """
        .####.
        #oo###
        #oo#i#
        ###ii#
        #iijj#
        .#jj#.
        """)
    val irisNarrow = s(
        """
        .###.
        #o###
        #o#i#
        ##ii#
        #ijj#
        .#j#.
        """)
    val lashes = s(
        """
        .....#.
        .###.##
        #oo###.
        #oo##..
        ##ii#..
        #iij#..
        .###...
        """)
    val lashesNarrow = s(
        """
        ....#.
        .##.##
        #o###.
        #o##..
        #ii#..
        #ij#..
        .##...
        """)
    val cool = s(
        """
        ######
        #oo#i#
        ##iij#
        .#jj#.
        """)
    val coolNarrow = s(
        """
        #####
        #o#i#
        #iij#
        .#j#.
        """)
    val tiny = s(
        """
        .#.
        #o#
        ###
        .#.
        """)

    val shut = s(
        """
        #...#
        .###.
        """)
    val half = s(
        """
        #####
        #oo##
        #####
        .###.
        """)
    val happy = s(
        """
        .###.
        ##.##
        #...#
        """)
    val wide = s(
        """
        ..###..
        .#ooo#.
        #ooooo#
        #oo##o#
        #oo##o#
        .#ooo#.
        ..###..
        """)
    val squintL = s(
        """
        ##...
        ..##.
        ....#
        ..##.
        ##...
        """)
    val star = s(
        """
        ...#...
        ..#y#..
        ###y###
        #yyoyy#
        .#yyy#.
        #yy#yy#
        ##...##
        """)
    val heart = s(
        """
        .hh.hh.
        hhohhhh
        hhhhhhh
        .hhhhh.
        ..hhh..
        ...h...
        """)
    val dizzy = s(
        """
        .####.
        #....#
        #.##.#
        #.#..#
        #..##.
        .#....
        """)
    val sad = s(
        """
        .###.
        #oo##
        #oo##
        #####
        #qqq#
        .###.
        """)
    /** Squeezed shut with a stream running down from each. The second one is the same half a beat later. */
    val cryA = s(
        """
        ##...##
        .#####.
        ..tlt..
        ..tlt..
        ..ttt..
        ..tlt..
        ..tlt..
        ..ttt..
        ...t...
        """)
    val cryB = s(
        """
        ##...##
        .#####.
        ..ttt..
        ..tlt..
        ..tlt..
        ..ttt..
        ..tlt..
        .ttlt..
        ..ttt..
        """)
    /** An X of sticking plaster for a sore head. */
    val plaster = s(
        """
        .##...##.
        #pp#.#pp#
        #ppp#ppp#
        .#ppwpp#.
        ..#www#..
        .#ppwpp#.
        #ppp#ppp#
        #pp#.#pp#
        .##...##.
        """)
    val spark = s(
        """
        .####.
        #oo###
        #oo#o#
        ######
        #o##q#
        .####.
        """)

    val lens = s(
        """
        ..####..
        .#wwww#.
        #wwwwww#
        #wwwwww#
        #wwwwww#
        .#wwww#.
        ..####..
        """)
    val lensSmall = s(
        """
        .####.
        #wwww#
        #wwww#
        #wwww#
        .####.
        """)
    val lensHappy = s(
        """
        ..####..
        .#wwww#.
        #ww##ww#
        #w#..#w#
        .#....#.
        """)
    val lensHappySmall = s(
        """
        .####.
        #wwww#
        #w##w#
        .#..#.
        """)
    val lensShut = s(
        """
        #......#
        ########
        .######.
        """)
    val lensShutSmall = s(
        """
        #....#
        ######
        """)
    val lensHalf = s(
        """
        ########
        #wwwwww#
        #wwwwww#
        .#wwww#.
        ..####..
        """)
    val lensHalfSmall = s(
        """
        ######
        #wwww#
        .####.
        """)

    val smile = s(
        """
        #...#
        .###.
        """)
    val cat = s(
        """
        #..#..#
        .##.##.
        """)
    val flat = s("####")
    val smallO = s(
        """
        .##.
        #dd#
        #rr#
        .##.
        """)
    val bigO = s(
        """
        .####.
        #dddd#
        #dddd#
        #drrd#
        .#rr#.
        ..##..
        """)
    val grin = s(
        """
        #########
        #wwwwwww#
        .#drrrd#.
        ..#rrr#..
        ...###...
        """)
    val frown = s(
        """
        .###.
        #...#
        """)
    val wobble = s(
        """
        .#...#.
        #.#.#.#
        ...#...
        """)
    val smirk = s(
        """
        .....#
        ####.#
        ....#.
        """)
    val chewA = s(
        """
        .###.
        #...#
        .###.
        """)
    val tongue = s(
        """
        #...#
        .###.
        .rr#.
        .rr..
        """)

    val browFlat = s("####")
    val browInner = s(
        """
        ##..
        ..##
        """)

    val cheek = s(
        """
        .bbb.
        bbbbb
        .bbb.
        """)
    val cheekNarrow = s(
        """
        .bb
        bbb
        .bb
        """)
    val hatch = s(
        """
        .b.b.
        b.b..
        """)

    val catNose = s(
        """
        nnn
        .n.
        """)
    val bearNose = s(
        """
        .nnn.
        nnonn
        .nnn.
        """)
    val dotNose = s(
        """
        .nn.
        nnon
        .nn.
        """)
}
