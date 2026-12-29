package dolls.voice

import dolls.brain.Hindi

/** Between the dolls' own writer of speech and everybody else: it writes in capitals, and it takes hints. */
object Script {
    private val MARK = Regex("<[^>]*>"); private val GAP = Regex("\\s+"); private val ME = Regex("\\bi\\b")
    /** "OPEN MY CAMERA" as people write it. */
    fun tidy(text: String): String = text.replace(MARK, " ").replace(GAP, " ").trim().lowercase().replace(ME, "I").replaceFirstChar { it.uppercase() }

    /**
     * Words that are likely right now, for example names and what stands on the buttons, so that "Sara" is not heard as
     * "Sarah" or "sorry". The first ones matter most; after [most] there are no more.
     */
    fun hints(all: Sequence<String>, most: Int = 120): String {
        val out = LinkedHashSet<String>()
        for (h in all) {
            if (out.size >= most) break
            if (h.length > 48 || h.any { it.isDigit() }) continue
            val plain = Hindi.roman(h).uppercase().replace('’', '\'').map { if (it in 'A'..'Z' || it == '\'') it else ' ' }.joinToString("").replace(GAP, " ").trim()
            if (plain.count { it != ' ' } >= 3 && plain.count { it == ' ' } < 4 && plain.split(' ').none { it.length > 14 }) out += plain
        }
        return out.joinToString("/")
    }
}
