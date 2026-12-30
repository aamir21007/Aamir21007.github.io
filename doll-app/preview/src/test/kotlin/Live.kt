import io.github.aamir21007.dolls.core.Finder
import io.github.aamir21007.dolls.core.Net
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime

/** Asks the real services. Shows at a glance whether one of them has changed or gone away. */
fun main() = runBlocking {
    // Thirty questions at once are more than a person asks in an hour, so whoever wants a break gets it here as well.
    val net = Net(); var bad = 0; var patience = 300
    suspend fun ask(u: String): Net.Reply? {
        var r: Net.Reply? = null
        for (n in 1..4) {
            r = runCatching { net.get(u) }.getOrElse { println("   ! ${it.javaClass.simpleName} ${it.message} for $u"); null } ?: return null
            if (r.code != 429 || patience <= 0) break
            val s = (if (r.wait > 0) r.wait else 20).coerceAtMost(70); println("   … asked to wait ${r.wait} s: ${r.text.replace(Regex("<[^>]+>|\\s+"), " ").take(300)}"); patience -= s; delay(s * 1000L)
        }
        return r
    }
    val f = Finder({ u -> val r = ask(u); if (r != null && !r.ok) println("   ! ${r.code} for $u"); r?.takeIf { it.ok }?.text }, object : Finder.Here { override val town = ""; override val guess = "Karachi"; override val land = "PK"; override val now: LocalDateTime = LocalDateTime.now() })
    for (q in listOf("what's the weather like", "will it rain in London tomorrow", "weather in New York on Saturday", "when is sunset in Lahore", "how much is 100 dollars in rupees", "what's the news", "news about cricket", "translate good morning to Urdu", "what does serendipity mean", "how tall is the Eiffel Tower", "how old is the universe", "what is the capital of Australia", "who invented the telephone", "how far is the moon", "what is photosynthesis", "population of Pakistan", "who wrote Hamlet", "how fast is a cheetah", "when was the Great Wall of China built", "what language do they speak in Brazil",
        "how many people live in Pakistan", "who is the president of France", "who is the prime minister of India", "how old is Ada Lovelace", "when was the Eiffel Tower built", "how high is Mount Everest", "what currency do they use in Japan", "when was the internet invented", "who painted the Mona Lisa", "how big is Pakistan")) {
        val a = f.find(q); if (a == null) bad++
        println("$q\n   → ${a?.say ?: "(nothing: this would go to the browser)"}${a?.lines?.take(3)?.joinToString("") { "\n     · $it" }.orEmpty()}${a?.source?.takeIf { it.isNotEmpty() }?.let { "   [$it] ${a.link}" }.orEmpty()}")
    }
    println("$bad of 30 without an answer"); if (bad > 10) throw IllegalStateException("Too many services do not answer")
}
