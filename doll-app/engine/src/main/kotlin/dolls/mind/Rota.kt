package dolls.mind

/** [away] is having a break until [until] (milliseconds), and [cover] stands in for it. Empty: nobody does any more. */
data class Shift(val away: String, val cover: String, val until: Long)

/**
 * Who is out on the screen, and who is only out because somebody else has had enough. Every step gives back the
 * new state; nothing in here knows about screens or clocks.
 */
data class Rota(val out: Set<String>, val shifts: List<Shift> = emptyList()) {

    /** Whoever could stand in: at home, and not having a break. */
    fun free(all: List<String>): List<String> = all.filter { it !in out && shifts.none { s -> s.away == it } }

    /** [doll] has had enough and [cover] takes its place. A stand-in who has had enough hands over the rest of the shift instead. */
    fun swap(doll: String, cover: String, now: Long, long: Long = BREAK): Rota {
        if (doll !in out || cover in out || doll == cover) return this
        val covering = shifts.firstOrNull { it.cover == doll }
        return Rota(out - doll + cover, if (covering != null) shifts.map { if (it === covering) it.copy(cover = cover) else it } else shifts + Shift(doll, cover, now + long))
    }

    /** Breaks that are over at [now]. */
    fun due(now: Long): List<Shift> = shifts.filter { it.until <= now }

    /** Everyone whose break is over comes back, and their stand-ins go home. */
    fun turn(now: Long): Rota { val over = due(now); return if (over.isEmpty()) this else Rota(out - over.map { it.cover }.toSet() + over.map { it.away }, shifts - over.toSet()) }

    /**
     * Brings the shifts in line after a person has sent somebody out or home by hand: calling a doll back ends its
     * break and the stand-in goes; sending the stand-in home leaves the place empty until the break is over.
     */
    fun tidy(): Rota {
        if (shifts.isEmpty()) return this
        val back = shifts.filter { it.away in out }
        return Rota(out - back.map { it.cover }.toSet(), (shifts - back.toSet()).map { if (it.cover.isNotEmpty() && it.cover !in out) it.copy(cover = "") else it })
    }

    companion object { /** Five minutes to calm down. */ const val BREAK = 5 * 60_000L }
}
