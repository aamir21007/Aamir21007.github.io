package dolls.talk

import java.time.DayOfWeek
import java.time.LocalDate

/** What dolls say about the date. Written for them, like everything in [Lines]. */
object Days {
    private val year = mapOf(
        (12 to 31) to listOf("Last day of the year!| Quick,| one more *nap.*", "I packed for the new year.| It's mostly *crumbs.*", "Tomorrow I'll say I haven't tripped *all year.*| It'll be true for a minute."),
        (1 to 1) to listOf("*Happy new year!*| I've tripped twice already.", "New year,| same *tiny legs.*", "*Happy new year!*| It still has| that new-year ~smell~."),
        (2 to 14) to listOf("I made you a card.| It's one pixel big,| but it's *red.*", "Somebody likes you.| It's *me.*| I'm somebody."),
        (2 to 29) to listOf("Most years don't have this day.| *Act natural.*", "Same time next *leap year?*"),
        (4 to 1) to listOf("I swapped all your icons!| …| *Kidding.*| I can't reach them.", "Don't believe a word today.| *Including these.*"),
        (10 to 31) to listOf("*Boo!*| …| _Did it work?_", "I'm dressed as a ~scary~ doll.| It's all in the *eyebrows.*"),
        (12 to 24) to listOf("I knitted you something.| It's *invisible.*| Very warm, though.", "It's snowing!| No, wait.| That's *dust.*"),
        (12 to 25) to listOf("Whatever you're celebrating,| save me a *crumb.*", "I got you a present!| It's *me.*| I kept the box."),
    )
    val week = mapOf(
        DayOfWeek.MONDAY to listOf("Monday.| I voted *against* it.", "It's Monday.| Blink twice| if you need a *cookie.*"),
        DayOfWeek.TUESDAY to listOf("Tuesday is just Monday| with its *shoes* on."),
        DayOfWeek.WEDNESDAY to listOf("Middle of the week!| It's all downhill from here.| *Wheee.*"),
        DayOfWeek.THURSDAY to listOf("Thursday.| I can *smell* the weekend.| It smells like toast."),
        DayOfWeek.FRIDAY to listOf("It's *Friday!*| I did nothing all week| and I'm *exhausted.*"),
        DayOfWeek.SATURDAY to listOf("Saturday plans:| lie down,| then lie down *differently.*"),
        DayOfWeek.SUNDAY to listOf("Sunday.| The week is *recharging.*| So am I."),
    )
    val all get() = year.values.flatten() + week.values.flatten()
    /** Lines for a day worth celebrating, or null for an ordinary one. */
    fun on(d: LocalDate): List<String>? = year[d.monthValue to d.dayOfMonth]
}
