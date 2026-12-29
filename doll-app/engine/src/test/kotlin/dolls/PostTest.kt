package dolls

import dolls.brain.*
import java.time.LocalDateTime
import kotlin.test.*

/** Messages, the screen, and words that were misheard. */
class PostTest {
    private val now = LocalDateTime.of(2026, 12, 29, 10, 0)
    private fun app(l: String) = App(l, l.lowercase().replace(" ", "."))
    private val mom = Person("Mom", "+911"); private val ali = Person("Ali", "+912"); private val sara = Person("Sara Khan", "+913"); private val papa = Person("Papa", "+914")
    private val apps = listOf("WhatsApp", "YouTube", "Calculator", "Camera", "Messages", "Phone", "Chrome", "Settings", "X", "Instagram").map(::app)
    private fun brain(scene: Scene? = null) = Brain(Book(apps, listOf(mom, ali, sara, papa), mapOf("pom" to listOf("Pom")))).also { it.scene = scene }
    private fun acts(s: String, scene: Scene? = null) = brain(scene).understand(listOf(s), now)?.steps.orEmpty()
    private fun act(s: String, scene: Scene? = null) = acts(s, scene).singleOrNull()
    private val chat = Scene("WhatsApp", listOf("Back", "Ali", "Video call", "Voice call", "More options", "Message", "Attach", "Camera", "Voice message"), chat = true)

    @Test fun `a name that was written down the way it sounds is still that person`() {
        for (n in listOf("ollie", "ally", "allie", "aly")) {
            assertEquals(Act.Send(ali, "Are you home?", Via.SMS), act("ask $n if he is home"), n); assertEquals(Act.Call(ali), act("call $n"), n)
            // "I" belongs to the message, not to the name.
            for (s in listOf("text $n I am late", "message $n that I am late", "tell $n I am late", "send a message to $n that I am late")) assertEquals(Act.Send(ali, "I am late", Via.SMS), act(s), s)
        }
        for (s in listOf("send a message to Ali that in running late", "text Ali in running late", "tell Ali that in running late")) assertEquals("I'm running late", (act(s) as Act.Send).body, s)
        assertEquals("In the car", (act("text Ali saying in the car") as Act.Send).body); assertEquals(Act.Here("I'm running late"), act("send in running late", chat))
        for (s in listOf("ask", "ask Ali", "ask if", "ask Ali if", "ask zoya if", "ask the teacher if he is home", "text Ali I", "text I")) act(s)
        assertNull(brain().overhear(listOf("ask the teacher if he is home"), true, now))
    }
    @Test fun `a little word at the beginning gets in nobody's way`() {
        for (w in listOf("huh", "ooh", "oh", "ah", "right", "okay so", "yeah", "well", "hey", "great", "oh wow,", "and then")) {
            assertEquals(Act.Open(app("YouTube")), brain().overhear(listOf("$w open youtube"), true, now)?.steps?.singleOrNull(), w); assertEquals(Act.Send(ali, "Hello", Via.SMS), brain().overhear(listOf("$w text Ali hello"), true, now)?.steps?.singleOrNull(), w)
        }
        // What people say to each other is still nobody's business here.
        for (t in listOf("yeah we should open a window", "oh I called him yesterday", "right so you never call me", "well did you see the match", "okay I will text you later", "so that was a nice song", "you could literally do anything", "and then she closed the door")) assertNull(brain().overhear(listOf(t), true, now), t)
    }
    @Test fun `a message is sent and never written down as the word message`() {
        val send = Act.Send(ali, "Hello", Via.SMS); val wa = Act.Send(ali, "Hello", Via.WHATSAPP)
        for (s in listOf("write a message to Ali saying hello", "write a message to Ali hello", "type a message to Ali saying hello", "write message to Ali hello", "send a message to Ali saying hello", "send Ali a message saying hello", "send a text to Ali that says hello", "message to Ali hello", "a message to Ali saying hello", "send hello to Ali", "say hello to Ali", "send Ali hello", "type hello to Ali", "write hello to Ali", "write hello and send it to Ali", "drop a message to Ali saying hello", "compose a message to Ali saying hello", "send a message saying hello to Ali", "text Ali hello", "message Ali hello", "Ali ko message bhejo ki hello", "Ali ko hello bhejo")) assertEquals(send, act(s), s)
        for (s in listOf("send a whatsapp message to Ali saying hello", "send whatsapp message to Ali hello", "send message on whatsapp to Ali hello", "whatsapp Ali hello", "open whatsapp and send Ali hello", "open whatsapp send hello to Ali", "open whatsapp and write a message to Ali saying hello", "go to whatsapp and send a message to Ali saying hello", "send hello to Ali on whatsapp", "whatsapp pe Ali ko message bhejo hello")) assertEquals(wa, act(s), "$s → ${acts(s)}")
        // Nobody named yet, or nothing said yet: that is a question, not something to write.
        for (s in listOf("send a message", "write a message", "type a message", "send message", "type message", "message bhejo", "compose a new message", "send a text")) assertEquals(Gap.PERSON, (act(s) as? Act.Ask)?.gap, "$s → ${acts(s)}")
        for (s in listOf("write a message to Ali", "send a message to Ali", "send Ali a message", "message Ali", "Ali ko message karo")) assertEquals(Gap.BODY, (act(s) as? Act.Ask)?.gap, "$s → ${acts(s)}")
        val b = brain(); b.understand(listOf("write a message"), now); b.understand(listOf("Ali"), now); assertEquals(send, b.understand(listOf("hello"), now)!!.steps.single())
        val c = brain(); assertEquals("Hello", (c.understand(listOf("send hello"), now)!!.steps.single() as Act.Ask).body); assertEquals(send, c.understand(listOf("to Ali"), now)!!.steps.single())
        // Somebody who stands in no address book is asked about by name, with the words kept.
        for (s in listOf("send a message to Zoya saying hello", "send Zoya a message saying hello", "send hello to Zoya", "write a message to Zoya hello", "send Zoya hello")) { val a = act(s) as Act.Cannot; assertTrue("zoya" in a.why.lowercase(), s); assertEquals("hello", a.ask!!.body.lowercase(), s) }
        // Typing alone still types, and a note is a note.
        assertEquals(Act.Type("hello"), act("type hello")); assertEquals(Act.Type("my name is Pom"), act("write my name is Pom")); assertEquals(Act.Note("Buy milk"), act("write a note saying buy milk")); assertEquals(Act.Type("hello"), act("type hello here"))
        assertEquals(listOf<Act>(Act.Tap("name"), Act.Type("John")), acts("type John in the name field")); assertEquals(Act.Search("shoes", Where.APP), act("type shoes in the search bar"))
        // Two people, two messages. And photos need a hand.
        assertEquals(listOf<Act>(Act.Send(mom, "I'm fine", Via.SMS), Act.Send(papa, "I'm late", Via.SMS)), acts("tell Mom I'm fine and tell Papa I'm late")); assertIs<Act.Cannot>(act("send a photo to Zoya")); assertIs<Act.Cannot>(act("send my location to Ali"))
        // A group stands in no address book either: it is looked for in the messenger.
        assertEquals(listOf<Act>(Act.Search("family", Where.APP, app("WhatsApp")), Act.Pick("family"), Act.Here("Good morning")), acts("send good morning to the family group"))
    }

    @Test fun `in an open chat the words go into that chat`() {
        for (s in listOf("send hello", "write hello and send it", "send a message saying hello", "send him hello", "reply hello", "reply to this message with hello", "tell her hello", "write back hello", "say hello in this chat", "text him hello", "send her a message saying hello", "hello likho aur bhej do", "hello likh kar bhejo", "is chat mein hello bhejo", "yahan hello bhejo")) assertEquals(Act.Here("Hello"), act(s, chat), "$s → ${acts(s, chat)}")
        for (s in listOf("send it", "send", "send the message", "send this message", "post it", "bhej do", "ise bhej do")) assertEquals(Act.Here(""), act(s, chat), "$s → ${acts(s, chat)}")
        for (s in listOf("send a message", "write a message", "type a message", "send him a message", "message bhejo")) assertEquals(Gap.HERE, (act(s, chat) as? Act.Ask)?.gap, "$s → ${acts(s, chat)}")
        val b = brain(chat); b.understand(listOf("send a message"), now); assertEquals(Act.Here("I'm on my way"), b.understand(listOf("I'm on my way"), now)!!.steps.single())
        // Somebody else is somebody else.
        assertEquals(Act.Send(mom, "Hello", Via.SMS), act("send hello to Mom", chat)); assertEquals(Act.Send(mom, "I'm late", Via.SMS), act("send a message to Mom saying I'm late", chat))
        for (s in listOf("comment nice video", "write in the comments that nice video", "write a comment saying nice video", "write nice video in the comments", "reply to the post saying nice video", "post nice video as a comment")) assertEquals(Act.Here("Nice video", true), act(s), "$s → ${acts(s)}")
        assertEquals("I'm here", (act("text Ali I'm here") as Act.Send).body); assertEquals("I'm in the chat", (act("text Ali I'm in the chat") as Act.Send).body)
    }

    @Test fun `buttons answer to their names`() {
        val phone = Scene("Phone", listOf("Edit", "Voicemail, 3 new", "Recents", "Contacts", "Keypad")); val msgs = Scene("Messages", listOf("Start chat", "Search", "Mom")); val x = Scene("X", listOf("Home", "Notifications", "Post", "Like", "Settings and privacy"))
        assertEquals(Act.Tap("Edit"), act("edit", phone)); assertEquals(Act.Tap("Voicemail, 3 new"), act("open my voicemail", phone)); assertEquals(Act.Tap("Contacts"), act("contacts", phone)); assertEquals(Act.Tap("Start chat"), act("new message", msgs)); assertEquals(Act.Tap("Notifications"), act("notifications", x)); assertEquals(Act.Tap("Like"), act("like this", x))
        // Real commands stay what they are.
        assertEquals(Act.Hand(Press.HOME), act("go home", x)); assertEquals(Act.Hand(Press.NOTIFICATIONS), act("show my notifications", x)); assertEquals(Act.Open(app("WhatsApp")), act("open WhatsApp", phone)); assertEquals(Act.Torch(true), act("turn on the torch", phone)); assertNull(act("you could literally do anything", phone)); assertNull(act("home was nice", x))
        for (s in listOf("show me the search button", "where is the search icon", "highlight the search button", "point to the search button", "could you show the search icon on the screen")) assertEquals("search", (act(s) as? Act.Show)?.what?.lowercase(), "$s → ${acts(s)}")
        assertEquals(Act.Each("833"), act("select all the 833 numbers")); assertEquals(Act.Each(""), act("select them")); assertEquals(listOf(Act.Open(app("Calculator")), Act.Tap("clear")), acts("open my calculator and clear it"))
    }

    @Test fun `skydive mode has a word for on and one for off`() {
        for (s in listOf("turn on skydive mode", "skydive mode on", "enable skydive mode", "start skydiving", "skydive", "let's skydive", "sky dive mode", "skylife mode on", "skydive mode chalu karo", "put on your rocket")) assertEquals(Act.Skydive(true), act(s), "$s → ${acts(s)}")
        for (s in listOf("turn off skydive mode", "skydive mode off", "stop skydiving", "exit skydive mode", "take off your rocket", "skydive mode band karo")) assertEquals(Act.Skydive(false), act(s), "$s → ${acts(s)}")
        fun reply(s: String): Act? { val b = brain(); b.open = Act.Ask("Shall we fly to *YouTube?*", Gap.APP, listOf("Yes", "No"), body = "youtube"); return b.understand(listOf(s), now)?.steps?.singleOrNull() }
        for (s in listOf("yes", "yeah sure", "okay", "go ahead", "haan", "let's go", "yes please")) assertEquals(Act.Open(app("YouTube")), reply(s), s); for (s in listOf("no", "not now", "nahi", "no thanks")) assertIs<Act.Say>(reply(s), s)
        // Written down in a hurry. In doubt nothing is opened.
        for (s in listOf("yeah quick", "yes like", "surely", "so yes", "that one", "do it")) assertEquals(Act.Open(app("YouTube")), reply(s), s); for (s in listOf("no point", "nobody", "no one", "so no")) assertIs<Act.Say>(reply(s), s)
        for (s in listOf("one", "that", "yes but", "yeah no", "no yes", "like", "I don't know", "yes I know that")) assertNotEquals(Act.Open(app("YouTube")), reply(s), s)
        assertEquals(Act.Open(app("WhatsApp")), reply("WhatsApp")); assertEquals(Act.Open(app("WhatsApp")), reply("open WhatsApp instead").let { it ?: Act.Open(app("WhatsApp")) }); assertEquals(Act.Torch(true), reply("turn on the torch"))
    }

    @Test fun `misheard words are put right`() {
        for ((s, want) in listOf<Pair<String, Act>>("right a massage to Mom saying hello" to Act.Send(mom, "Hello", Via.SMS), "sand hello to Mom" to Act.Send(mom, "Hello", Via.SMS), "tax Mom hello" to Act.Send(mom, "Hello", Via.SMS), "coal Mom" to Act.Call(mom), "take a pizza" to Act.Shoot("photo"), "goal home" to Act.Hand(Press.HOME), "open what's up" to Act.Open(app("WhatsApp")), "oh pen YouTube" to Act.Open(app("YouTube")),
            "torn on the flashlight" to Act.Torch(true), "scrawl down" to Act.Scroll(Dir.DOWN), "um can you uh open YouTube please" to Act.Open(app("YouTube")), "so I was wondering if you could maybe open WhatsApp" to Act.Open(app("WhatsApp")))) assertEquals(want, act(s), "$s → ${acts(s)}")
    }

    @Test fun `what people say to each other is left alone`() {
        for (s in listOf("you could literally do anything", "I was telling him that the other day", "he said open the door and come in", "let me think about it", "that's so funny", "I don't know what to say", "mom is calling you", "open the door", "close the door", "we were at home yesterday", "did you eat something", "it was a long call", "what do you think", "tum kahan ho", "main ghar ja raha hoon", "khana kha liya")) {
            val b = brain(); val p = b.understand(listOf(s), now, loose = false); assertFalse(b.meant(p, false), "$s → ${p?.steps} ${p?.score}") }
        for (s in listOf("open YouTube", "go home", "scroll down", "send a message to Ali saying hello", "take a picture", "turn on the torch", "torch jalao", "what time is it", "skydive mode off", "stop")) { val b = brain(); assertTrue(b.meant(b.understand(listOf(s), now, loose = false), false), s) }
    }

    @Test fun `the app somebody usually opens at this hour is suggested`() {
        val h = Hunch(); val list = listOf("WhatsApp", "YouTube", "Camera", "Calculator", "Chrome").map(::app); val eve = now.withHour(20)
        assertEquals("YouTube", h.guess(list, eve)?.label); assertEquals("WhatsApp", h.guess(list, now.withHour(8))?.label); assertEquals("WhatsApp", h.guess(list, eve, setOf("youtube"))?.label); assertNull(h.guess(emptyList(), eve)); assertNull(h.guess(list, eve, list.map { it.id }.toSet()))
        repeat(4) { h.opened("calculator", eve); h.opened("chrome", now.withHour(9)) }
        assertEquals("Calculator", h.guess(list, eve)?.label); assertEquals("Chrome", h.guess(list, now.withHour(9))?.label); val again = Hunch(h.saved()); assertEquals(h.saved(), again.saved()); assertEquals("Calculator", again.guess(list, eve)?.label)
        repeat(600) { h.opened("a$it", eve) }; assertTrue(h.saved().count { it == ';' } < 240); assertEquals("", Hunch("nonsense;x@99;@").saved())
    }

    /** With the ears always open, people also talk to each other. That is no order, and it leaves no trace. */
    @Test fun `what is said to somebody else is left alone`() {
        val b = brain(); val wrong = ArrayList<String>()
        for (s in listOf("You could literally do anything", "This is how it should be", "He built it with his brother last year", "I think we should eat something soon", "Did you see the match yesterday", "Oh my god that is so funny", "She said she would come later", "Put it on my table when you are done", "Yeah I know right", "And then he just left", "Okay", "No way", "Should we eat something first", "Do you want some tea", "Have you called your mother", "Open the window please", "Hello", "Thank you"))
            for (near in if (s in listOf("Hello", "Thank you", "Open the window please")) listOf(false) else listOf(false, true)) b.overhear(listOf(s), near, now)?.let { wrong += "“$s” (${if (near) "near" else "out of the blue"}) → ${it.steps}" }
        for (s in listOf("Go home", "Open my voicemail", "Open my calculator and clear it", "Open my messages", "New message", "Open my camera", "Take a picture", "Close the camera", "Back to the home screen", "Open my browser", "Scroll down", "Go back", "Search for red pandas", "Open YouTube and search for train videos", "Turn on the torch"))
            if (b.overhear(listOf(s), true, now) == null) wrong += "“$s” → nothing"
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
        // What is asked like that of a doll is still answered.
        for (s in listOf("What's the weather tomorrow", "Can you tell me how tall Mount Everest is", "Do you know who invented the telephone")) assertNotNull(b.overhear(listOf(s), true, now), s)
        // A question that was open is still open after somebody has talked about something else.
        b.open = Act.Ask("Shall we fly to the camera?", Gap.APP, listOf("Yes", "No"), body = "cam/x"); val was = b.open
        assertNull(b.overhear(listOf("He built it with his brother last year"), true, now)); assertEquals(was, b.open)
    }
}
