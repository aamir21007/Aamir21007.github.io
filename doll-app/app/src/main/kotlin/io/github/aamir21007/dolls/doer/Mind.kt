package io.github.aamir21007.dolls.doer

import android.content.Context
import io.github.aamir21007.dolls.core.Finder
import io.github.aamir21007.dolls.core.Found
import io.github.aamir21007.dolls.core.Net
import io.github.aamir21007.dolls.core.Store
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** The online half of the dolls' brain: looks things up on open websites. No account, no key, and no other AI behind it. */
class Mind(private val c: Context, private val store: Store) {
    val online get() = Phone.online(c)

    private val pages = Net.Pages(Net())
    private val finder = Finder({ u -> pages.get(u) }, object : Finder.Here {
        override val town get() = store.town
        override val guess get() = ZoneId.systemDefault().id.let { if ('/' !in it || it.startsWith("Etc")) "" else it.substringAfterLast('/').replace('_', ' ') }
        override val land get() = Phone.lands(c).firstOrNull() ?: Locale.getDefault().country
        override val now: LocalDateTime get() = LocalDateTime.now()
        override val h24 get() = android.text.format.DateFormat.is24HourFormat(c)
    })

    /** Weather, money and news first, then words, places and facts. Null if none of them knows. */
    suspend fun look(question: String): Found? = if (!store.looksUp) null else finder.live(question) ?: finder.find(question)
}
