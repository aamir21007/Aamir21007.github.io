package dolls

import dolls.art.Cast
import dolls.brain.*
import dolls.mind.Trick
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrainTest {
    private val now = LocalDateTime.of(2026, 3, 11, 15, 20) // a Wednesday
    private fun app(l: String) = App(l, l.lowercase().replace(" ", "."))
    private val mom = Person("Mom", "+15550100"); private val sam = Person("Sam Carter", "+15550101", "sam@example.com"); private val sara = Person("Sara Khan", "+15550102"); private val dad = Person("Papa", "+15550103"); private val ali1 = Person("Ali", "+15550104", kind = "mobile"); private val ali2 = Person("Ali", "+15550105", kind = "work")
    private val book = Book(
        listOf("YouTube", "YouTube Music", "WhatsApp", "WhatsApp Business", "Chrome", "Gmail", "Google Maps", "Camera", "Instagram", "Facebook", "Spotify", "Settings", "Calculator", "Clock", "Calendar", "Photos", "Files", "Play Store", "Netflix", "Telegram", "Messages", "Phone", "Contacts", "TikTok", "Snapchat", "Google", "Keep Notes", "X", "Amazon Shopping", "Subway Runner").map(::app),
        listOf(mom, sam, sara, dad, ali1, ali2), Cast.all.associate { it.id to listOf(it.name) },
        listOf(Recipe("Bedtime", listOf("bedtime", "time to wind down"), listOf("set brightness to 10 percent", "turn on do not disturb", "take a nap")), Recipe("Broken", listOf("do the impossible"), listOf("flurble the wotsit"))),
    )
    private fun brain() = Brain(book)
    private fun act(s: String): Act? = brain().understand(listOf(s), now)?.steps?.single()
    private fun acts(s: String) = brain().understand(listOf(s), now)?.steps.orEmpty()

    private fun check(vararg cases: Pair<String, Any?>) {
        val wrong = ArrayList<String>()
        for ((said, want) in cases) {
            val got = brain().understand(listOf(said), now); val a = got?.steps
            val ok = when (want) { null -> got == null || got.score < 0.72f; is List<*> -> a == want; else -> a?.size == 1 && a[0] == want }
            if (!ok) wrong += "“$said”\n     want $want\n     got  $a (${got?.score})"
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${cases.size} wrong:\n" + wrong.joinToString("\n"))
    }

    @Test fun `picks from a list, skips what is in the way, and opens websites`() {
        val tube = app("YouTube"); fun check(s: String, vararg want: Act) = assertEquals(want.toList(), acts(s), s)
        check("open the second one", Act.Pick("", 2)); check("play the third video", Act.Pick("", 3)); check("tap the first result", Act.Pick("", 1)); check("the second one", Act.Pick("", 2)); check("get the first one", Act.Pick("", 1)); check("open the one about cooking", Act.Pick("cooking")); check("open the last link", Act.Pick("", -1))
        check("play the last song", Act.Media(Key.PREVIOUS)); check("play the song called Paper Boats", Act.Play("Paper Boats")); check("play the video by Nova Lane", Act.Watch("Nova Lane")); check("tap 5", Act.TapNumber(5)); check("tap the menu", Act.Tap("menu"))
        check("skip the ad", Act.Skip); check("skip ads", Act.Skip); check("close this popup", Act.Skip); check("skip this song", Act.Media(Key.NEXT))
        check("open YouTube and play summer rain", Act.Watch("summer rain", tube)); check("search YouTube for cats and play it", Act.Search("cats", Where.YOUTUBE), Act.Pick("cats", 1), Act.Start); check("open YouTube, search for lofi beats and play the first one", Act.Search("lofi beats", Where.YOUTUBE), Act.Pick("", 1))
        check("open wikipedia.org", Act.Site("wikipedia.org")); check("go to example dot com", Act.Site("example.com")); check("open wikipedia.org and search for cats", Act.Site("wikipedia.org"), Act.Search("cats", Where.APP)); check("search for shoes here", Act.Search("shoes", Where.APP))
    }

    @Test fun `him and her are whoever was named last`() {
        fun who(a: Act?) = (a as? Act.Send)?.who?.name ?: (a as? Act.Call)?.who?.name
        for ((s, want) in listOf("call Mom then text her that I'm late" to listOf("Mom", "Mom"), "text Mom happy birthday and call her after that" to listOf("Mom", "Mom"), "message Dad I'm on my way, then call him" to listOf("Papa", "Papa"), "Mom ko call karo phir unko message bhejo ki main pahunch gaya" to listOf("Mom", "Mom"), "call Dad and then call Mom and then text her good night" to listOf("Papa", "Mom", "Mom"))) {
            val b = brain(); b.understand(listOf("call Dad"), now); assertEquals(want, b.understand(listOf(s), now)!!.steps.map(::who), s)
        }
        // Somebody else is spoken of: that "her" is part of the message.
        assertEquals("Mom is sick and call her", (acts("text Dad that Mom is sick and call her")!!.single() as Act.Send).body)
        val b = brain(); b.understand(listOf("text Mom I'm late"), now); assertEquals("Mom", who(b.understand(listOf("call her"), now.plusMinutes(3))!!.steps.single())); assertIs<Act.Cannot>(b.understand(listOf("call her"), now.plusMinutes(40))!!.steps.single()); assertIs<Act.Cannot>(brain().understand(listOf("call him"), now)!!.steps.single())
        // Written where the person said, and nothing is done now that belongs to later.
        assertEquals(Via.WHATSAPP, (acts("open WhatsApp and tell Mom I'm late")!!.single() as Act.Send).via)
        val two = acts("call Mom and if she doesn't pick up text her")!!; assertEquals("Mom", who(two[0])); assertIs<Act.Cannot>(two[1])
        assertEquals(listOf<Act>(Act.Panel(Sheet.DARK, true)), acts("open settings and turn on dark theme")); assertEquals(listOf<Act>(Act.Watch("Ramayan movie")), acts("find the movie Ramayan and play it")); assertEquals(listOf<Act>(Act.Play("Kesariya")), acts("find the song Kesariya and play it"))
    }

    @Test fun `buttons, switches and lists in a row`() {
        fun check(s: String, vararg want: Act) = assertEquals(want.toList(), acts(s), s)
        check("type hello and press enter", Act.Type("hello"), Act.Hand(Press.ENTER)); check("type bread and butter", Act.Type("bread and butter")); check("play something on YouTube", Act.Play("", app("YouTube"))); check("play something", Act.Media(Key.PLAY)); check("play the next episode", Act.Media(Key.NEXT))
        check("turn on dark mode", Act.Panel(Sheet.DARK, true)); check("make my phone dark", Act.Panel(Sheet.DARK, true)); check("switch to light mode", Act.Panel(Sheet.DARK, false)); check("night mode", Act.Theme(true))
        check("make it full screen", Act.Tap("full screen")); check("turn on subtitles", Act.Tap("captions")); check("mute the video", Act.Volume(Level.MUTE)); check("close the notifications", Act.Hand(Press.BACK)); check("sort by price", Act.Tap("sort"), Act.Wait(1), Act.Tap("price"))
        check("search YouTube for headphones, open the first one and add it to the cart", Act.Search("headphones", Where.YOUTUBE), Act.Pick("", 1), Act.Tap("add to cart"))
        check("what is the capital of France and who is the president", Act.Look("what is the capital of France"), Act.Look("who is the president"))
    }

    @Test fun `an app that is not here`() {
        assertEquals("Door", (act("Pom, open the door") as Act.Cannot).ask?.body)
        fun check(s: String, vararg want: Act) = assertEquals(want.toList(), acts(s), s)
        check("open wikipedia", Act.Site("wikipedia.org")); check("go to the flipkart website", Act.Site("flipkart.com")); check("open YouTube", Act.Open(app("YouTube"))); check("open the YouTube website", Act.Site("youtube.com")); check("open imdb", Act.Site("imdb.com"))
        check("search flipkart for running shoes", Act.Search("site:flipkart.com running shoes", Where.WEB)); check("open wikipedia and search for red pandas", Act.Search("red pandas", Where.WIKI)); check("open ndtv and search for cricket", Act.Search("site:ndtv.com cricket", Where.WEB))
        fun reply(s: String): Act? { val b = brain(); val ask = (b.understand(listOf("open Flurble"), now)!!.steps.single() as Act.Cannot).ask!!; b.open = ask; return b.understand(listOf(s), now)?.steps?.single() }
        assertEquals(Act.Search("Flurble", Where.STORE), reply("the Play Store")); assertEquals(Act.Search("Flurble", Where.STORE), reply("yes")); assertEquals(Act.Search("Flurble", Where.WEB), reply("on the web please")); assertEquals(Act.Open(app("YouTube")), reply("YouTube")); assertEquals(Act.Open(app("YouTube")), reply("I meant open YouTube")); assertEquals(Act.Torch(true), reply("turn on the torch"))
        val two = acts("open Flurble and then turn on the torch"); assertIs<Act.Cannot>(two!![0]); assertEquals(Act.Torch(true), two[1])
    }

    @Test fun `parts of apps, chats and things inside of them`() {
        val insta = App("Instagram", "insta"); val amazon = App("Amazon", "amazon"); val tube = App("YouTube", "tube"); val chats = App("WhatsApp", "chats"); val texts = App("Messages", "texts"); val rahul = Person("Rahul Sharma", "+913")
        val b = Book(listOf(insta, amazon, tube, chats, texts, App("Files", "files"), App("Camera", "camera"), App("Phone", "phone"), App("Settings", "settings"), App("Google", "google"), App("Maps", "maps"), App("JioHotstar", "films")), listOf(rahul, Person("Mom", "+915")), emptyMap())
        fun check(s: String, vararg want: Act) = assertEquals(want.toList(), Brain(b).understand(listOf(s), now)?.steps, s)
        check("open Instagram reels", Act.Part(insta, "reels")); check("play reels on Instagram", Act.Part(insta, "reels")); check("show me reels", Act.Part(insta, "reels")); check("watch shorts", Act.Part(tube, "shorts")); check("open YouTube shorts", Act.Part(tube, "shorts")); check("check my Instagram DMs", Act.Part(insta, "dms"))
        check("open my cart on Amazon", Act.Part(amazon, "cart")); check("show my orders on Amazon", Act.Part(amazon, "orders")); check("show me my cart", Act.Part(null, "cart")); check("open downloads on Hotstar", Act.Part(b.apps.last(), "downloads")); check("open WhatsApp status", Act.Part(chats, "status")); check("open WhatsApp settings", Act.Part(chats, "settings"))
        check("open Instagram and go to my messages", Act.Part(insta, "messages")); check("open WhatsApp and go to settings", Act.Part(chats, "settings")); check("open YouTube and open Messages", Act.Open(tube), Act.Open(texts)); check("check messages on WhatsApp", Act.Part(chats, "messages")); check("show my messages", Act.Open(texts))
        check("open Google Messages", Act.Open(texts)); check("open maps on my phone", Act.Open(App("Maps", "maps"))); check("show my downloads", Act.Open(App("Files", "files"))); check("open phone settings", Act.Panel(Sheet.SETTINGS))
        check("open Rahul's chat", Act.Talk(rahul, Via.WHATSAPP)); check("open the chat with Mom", Act.Talk(b.people[1], Via.WHATSAPP)); check("show me Rahul's messages", Act.Talk(rahul, Via.WHATSAPP)); check("open the chat about dinner", Act.Pick("dinner"))
        check("open mrbeast on YouTube", Act.Part(tube, "mrbeast")); check("open Sara's profile on Instagram", Act.Part(insta, "Sara profile")); check("open the second video on YouTube", Act.Pick("", 2, tube)); check("show me shoes on Amazon", Act.Search("shoes", Where.APP, amazon)); check("find me red shoes on Amazon", Act.Search("red shoes", Where.APP, amazon))
        check("watch the match on Hotstar", Act.Watch("the match", b.apps.last())); check("show me funny videos", Act.Watch("funny videos")); check("close everything and open YouTube", Act.Hand(Press.CLEAR), Act.Open(tube)); check("scroll to the next reel", Act.Swipe(Dir.UP))
    }

    @Test fun `one thing after the other, however it is put`() {
        val mom = book.people.first { it.name.startsWith("Mom") }
        assertEquals(listOf(Act.Torch(true), Act.Play("Paper Boats"), Act.Alarm(7, 0, emptySet(), "")), acts("First turn on the torch, and while you're at it play this song Paper Boats, then proceed with setting an alarm for 7 am"))
        val all = acts("turn the brightness to 50 then play some jazz and remind me in 10 minutes to call Mom")!!; assertEquals(3, all.size); assertEquals(Act.Play("jazz"), all[1]); assertIs<Act.Remind>(all[2])
        assertEquals(listOf(Act.Huh("do the torch thing"), Act.Open(app("YouTube"))), acts("first do the torch thing, then proceed with opening YouTube"))
        assertEquals(listOf(Act.Play("summer rain"), Act.Send(mom, "I'm late", Via.SMS)), acts("play summer rain and then text mom I'm late"))
        assertEquals(1, acts("in ten minutes turn off the torch and call Mom")!!.size)
    }

    @Test fun `apps open however they are asked for`() = check(
        "Open YouTube" to Act.Open(app("YouTube")), "open you tube" to Act.Open(app("YouTube")), "hey pom can you please open whatsapp for me" to Act.Open(app("WhatsApp")), "launch insta" to Act.Open(app("Instagram")), "start the camera app" to Act.Open(app("Camera")),
        "open maps" to Act.Open(app("Google Maps")), "go to Netflix" to Act.Open(app("Netflix")), "open youtube music" to Act.Open(app("YouTube Music")), "spotify" to Act.Open(app("Spotify")), "open tick tock" to Act.Open(app("TikTok")), "open the calculator" to Act.Open(app("Calculator")),
        "open amazon" to Act.Open(app("Amazon Shopping")), "open whats app" to Act.Open(app("WhatsApp")), "open snap chat" to Act.Open(app("Snapchat")), "open instergram" to Act.Open(app("Instagram")), "open gallery" to Act.Open(app("Photos")), "open x" to Act.Open(app("X")), "open twitter" to Act.Open(app("X")),
        "open settings" to Act.Panel(Sheet.SETTINGS), "open notes" to Act.Open(app("Keep Notes")), "open play store" to Act.Open(app("Play Store")), "open the browser" to Act.Open(app("Chrome")), "open the file manager" to Act.Open(app("Files")),
    )

    @Test fun `messages find the person and keep the words`() = check(
        "text Mom I'm running late" to Act.Send(mom, "I'm running late", Via.SMS), "Text mom that I'm running late." to Act.Send(mom, "I'm running late.", Via.SMS), "send a message to Sam saying Happy Birthday!" to Act.Send(sam, "Happy Birthday!", Via.SMS), "message sam carter see you at 5" to Act.Send(sam, "See you at 5", Via.SMS),
        "tell mom I will be home soon and don't wait for dinner" to Act.Send(mom, "I will be home soon and don't wait for dinner", Via.SMS), "whatsapp Sara where are you" to Act.Send(sara, "Where are you", Via.WHATSAPP), "send a whatsapp message to Sara saying call me now" to Act.Send(sara, "Call me now", Via.WHATSAPP),
        "text sara on whatsapp I'm outside" to Act.Send(sara, "I'm outside", Via.WHATSAPP), "send a message to mom on whatsapp saying good night" to Act.Send(mom, "Good night", Via.WHATSAPP), "text my mum hello" to Act.Send(mom, "Hello", Via.SMS), "text dad on my way" to Act.Send(dad, "On my way", Via.SMS), "let mom know that I got the job" to Act.Send(mom, "I got the job", Via.SMS),
        "text 555 0199 are you there" to Act.Send(Person("5550199", "5550199"), "Are you there", Via.SMS), "message Sam I'm leaving right now" to Act.Send(sam, "I'm leaving right now", Via.SMS), "send hello to mom on whatsapp" to Act.Send(mom, "Hello", Via.WHATSAPP), "send I'm on my way to Sam" to Act.Send(sam, "I'm on my way", Via.SMS),
    )

    @Test fun `calls`() = check(
        "call Mom" to Act.Call(mom), "Call mummy please" to Act.Call(mom), "phone dad" to Act.Call(dad), "give Sam a call" to Act.Call(sam), "ring sara khan" to Act.Call(sara), "call 555 0100" to Act.Call(Person("5550100", "5550100")), "dial nine one one" to Act.Call(Person("911", "911")), "call sarah" to Act.Call(sara),
    )

    @Test fun `careful things are marked`() { assertTrue(act("call mom")!!.careful); assertTrue(act("text mom hi there")!!.careful); assertTrue(!act("open chrome")!!.careful) }

    @Test fun `questions get filled in`() {
        val b = brain()
        assertEquals(Gap.BODY, assertIs<Act.Ask>(b.understand(listOf("text mom"), now)!!.steps[0]).gap)
        assertEquals(Act.Send(mom, "Buy milk please", Via.SMS), b.understand(listOf("buy milk please"), now)!!.steps[0]); assertNull(b.open)
        val which = assertIs<Act.Ask>(b.understand(listOf("call Ali"), now)!!.steps[0]); assertEquals(listOf("mobile", "work"), which.options)
        assertEquals(Act.Call(ali2), b.understand(listOf("the second one"), now)!!.steps[0])
        b.understand(listOf("text ali I'm here"), now); assertEquals(Act.Send(ali2, "I'm here", Via.SMS), b.understand(listOf("work"), now)!!.steps[0])
        b.understand(listOf("set a timer"), now); assertEquals(Act.Timer(300, ""), b.understand(listOf("five minutes"), now)!!.steps[0])
        b.understand(listOf("remind me to call the bank"), now); assertEquals(Act.Remind(now.plusMinutes(30), "Call the bank", emptySet()), b.understand(listOf("in half an hour"), now)!!.steps[0])
        b.understand(listOf("set an alarm"), now); assertEquals(Act.Alarm(6, 30, emptySet(), ""), b.understand(listOf("6 30"), now)!!.steps[0])
        b.understand(listOf("make a call"), now); assertEquals(Act.Call(mom), b.understand(listOf("mom"), now)!!.steps[0])
        b.understand(listOf("text mom"), now); assertEquals(Act.Cancel, b.understand(listOf("never mind"), now)!!.steps[0]); assertNull(b.open)
        // A new command wins over an open question.
        b.understand(listOf("set a timer"), now); assertEquals(Act.Torch(true), b.understand(listOf("turn on the flashlight"), now)!!.steps[0])
    }

    @Test fun `alarms timers and reminders`() = check(
        "set an alarm for 7 am" to Act.Alarm(7, 0, emptySet(), ""), "wake me up at 6:30 tomorrow" to Act.Alarm(6, 30, emptySet(), ""), "set alarm for seven thirty" to Act.Alarm(7, 30, emptySet(), ""), "alarm at 5 pm" to Act.Alarm(17, 0, emptySet(), ""), "wake me at half past six" to Act.Alarm(6, 30, emptySet(), ""), "set an alarm for quarter to eight" to Act.Alarm(7, 45, emptySet(), ""),
        "set an alarm for 6 a.m. on weekdays" to Act.Alarm(6, 0, setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), ""), "set an alarm for 9 pm for medicine" to Act.Alarm(21, 0, emptySet(), "Medicine"), "wake me up in 8 hours" to Act.Alarm(23, 20, emptySet(), ""), "set an alarm for 7:15" to Act.Alarm(7, 15, emptySet(), ""),
        "set a timer for 10 minutes" to Act.Timer(600, ""), "set a 5 minute timer" to Act.Timer(300, ""), "timer for an hour and a half" to Act.Timer(5400, ""), "start a timer for 1 hour 20 minutes" to Act.Timer(4800, ""), "set a timer for 90 seconds" to Act.Timer(90, ""), "set a ten minute timer for pasta" to Act.Timer(600, "Pasta"), "set a timer for 3 minutes for the eggs" to Act.Timer(180, "The eggs"), "timer two and a half minutes" to Act.Timer(150, ""),
        "remind me to drink water in 20 minutes" to Act.Remind(now.plusMinutes(20), "Drink water", emptySet()), "remind me in 2 hours to call Dad" to Act.Remind(now.plusHours(2), "Call Dad", emptySet()), "remind me at 5 to buy milk" to Act.Remind(now.withHour(17).withMinute(0), "Buy milk", emptySet()), "remind me tomorrow at 9 am to pay the rent" to Act.Remind(LocalDateTime.of(2026, 3, 12, 9, 0), "Pay the rent", emptySet()),
        "remind me to take my pills every day at 8 am" to Act.Remind(LocalDateTime.of(2026, 3, 12, 8, 0), "Take my pills", DayOfWeek.entries.toSet()), "remind me on Friday to send the report" to Act.Remind(LocalDateTime.of(2026, 3, 13, 9, 0), "Send the report", emptySet()), "remind me to stretch every 30 minutes" to Act.Remind(now.plusMinutes(30), "Stretch", emptySet(), 1800),
        "remind me tonight to lock the door" to Act.Remind(now.withHour(19).withMinute(0), "Lock the door", emptySet()), "remind me to call mom tomorrow evening" to Act.Remind(LocalDateTime.of(2026, 3, 12, 19, 0), "Call mom", emptySet()), "add dentist tomorrow at 3 pm to my calendar" to Act.Event("Dentist", LocalDateTime.of(2026, 3, 12, 15, 0)),
    )

    @Test fun `phone controls`() = check(
        "turn on the flashlight" to Act.Torch(true), "torch off" to Act.Torch(false), "turn the light off please" to Act.Torch(false), "turn off the torch" to Act.Torch(false), "volume up" to Act.Volume(Level.UP), "turn it up" to Act.Volume(Level.UP), "set the volume to 40 percent" to Act.Volume(Level.SET, 40), "volume 70%" to Act.Volume(Level.SET, 70), "turn down the music" to Act.Volume(Level.DOWN), "mute" to Act.Volume(Level.MUTE), "max volume" to Act.Volume(Level.MAX),
        "set brightness to half" to Act.Bright(Level.SET, 50), "make the screen brighter" to Act.Bright(Level.UP), "too bright" to Act.Bright(Level.DOWN), "put my phone on silent" to Act.Ringer(0), "vibrate mode" to Act.Ringer(1), "turn on do not disturb" to Act.Quiet(true), "turn on wifi" to Act.Panel(Sheet.WIFI, true), "bluetooth off" to Act.Panel(Sheet.BLUETOOTH, false), "open wifi settings" to Act.Panel(Sheet.WIFI), "display settings" to Act.Panel(Sheet.DISPLAY), "turn on airplane mode" to Act.Panel(Sheet.PLANE, true),
        "take a photo" to Act.Shoot("photo"), "take a selfie" to Act.Shoot("selfie"), "record a video" to Act.Shoot("video"), "pause" to Act.Media(Key.PAUSE), "next song" to Act.Media(Key.NEXT), "play" to Act.Media(Key.PLAY), "resume the music" to Act.Media(Key.PLAY), "previous track" to Act.Media(Key.PREVIOUS), "stop the music" to Act.Media(Key.PAUSE), "skip this song" to Act.Media(Key.NEXT),
    )

    @Test fun `the screen`() = check(
        "go back" to Act.Hand(Press.BACK), "go home" to Act.Hand(Press.HOME), "home" to Act.Hand(Press.HOME), "show recent apps" to Act.Hand(Press.RECENTS), "take a screenshot" to Act.Hand(Press.SHOT), "lock the phone" to Act.Hand(Press.LOCK), "check my notifications" to Act.Hand(Press.NOTIFICATIONS), "close this app" to Act.Hand(Press.CLOSE), "show numbers" to Act.Hand(Press.NUMBERS), "hide numbers" to Act.Hand(Press.NUMBERS_OFF),
        "tap send" to Act.Tap("send"), "press the subscribe button" to Act.Tap("subscribe"), "click on sign in" to Act.Tap("sign in"), "long press message" to Act.Tap("message", true), "tap 5" to Act.TapNumber(5), "tap number twelve" to Act.TapNumber(12), "scroll down" to Act.Scroll(Dir.DOWN), "scroll to the top" to Act.Scroll(Dir.UP, true), "swipe left" to Act.Swipe(Dir.LEFT), "next reel" to Act.Swipe(Dir.UP),
        "type Hello there, how are you?" to Act.Type("Hello there, how are you?"), "press enter" to Act.Hand(Press.ENTER), "scroll up a bit" to Act.Scroll(Dir.UP),
    )

    @Test fun `finding things`() = check(
        "search for red shoes" to Act.Search("red shoes", Where.WEB), "google how to tie a tie" to Act.Search("how to tie a tie", Where.WEB), "search for cat videos on youtube" to Act.Search("cat videos", Where.YOUTUBE), "open youtube and search for lofi beats" to Act.Search("lofi beats", Where.YOUTUBE), "search Amazon for a phone case" to Act.Search("a phone case", Where.APP, app("Amazon Shopping")), "navigate to the airport" to Act.Go("the airport"), "directions to 12 King Street" to Act.Go("12 King Street"),
        "find a pharmacy near me" to Act.Go("pharmacy", true), "where is the nearest petrol station" to Act.Go("petrol station", true), "show me pictures of pandas" to Act.Search("pandas", Where.IMAGES), "how tall is Mount Everest" to Act.Look("how tall is Mount Everest"), "who invented the telephone" to Act.Look("who invented the telephone"), "download duolingo" to Act.Search("duolingo", Where.STORE),
        "play some jazz" to Act.Play("jazz"), "play summer rain on spotify" to Act.Play("summer rain", app("Spotify")), "play drone footage on YouTube" to Act.Watch("drone footage", app("YouTube")), "what's the weather" to Act.Look("weather"),
    )

    @Test fun `the dolls`() = check(
        "dance" to Act.Do(Trick.DANCE), "do a backflip" to Act.Do(Trick.FLIP), "sing me a song" to Act.Do(Trick.SING), "take a nap" to Act.Nap(true), "wake up" to Act.Nap(false), "silent mode" to Act.Silent(true), "turn off silent mode" to Act.Silent(false), "be quiet" to Act.Silent(true), "you can talk again" to Act.Silent(false), "night mode" to Act.Theme(true), "switch to day mode" to Act.Theme(false), "bring out Miso" to Act.Doll("miso", true), "get quip" to Act.Doll("quip", true), "send Boba home" to Act.Doll("boba", false), "coral go away" to Act.Doll("coral", false),
        "hide the dolls" to Act.AllDolls(false), "come here" to Act.Walk(0.5f), "go to the left" to Act.Walk(0f), "hide" to Act.Hide(), "tell me a joke" to Act.Tell(Fact.JOKE), "fun fact" to Act.Tell(Fact.FACT), "hello" to Act.Tell(Fact.HELLO), "Hey Pom" to Act.Tell(Fact.HELLO), "thank you" to Act.Tell(Fact.THANKS), "good boy" to Act.Tell(Fact.PRAISE), "i love you" to Act.Tell(Fact.LOVE), "who are you" to Act.Tell(Fact.WHO), "what can you do" to Act.Help, "again" to Act.Again, "stop" to Act.Cancel,
        "what time is it" to Act.Tell(Fact.TIME), "how much battery do I have left" to Act.Tell(Fact.BATTERY), "what's the date" to Act.Tell(Fact.DATE), "take off your hat" to Act.Wear("hat", "NONE"), "pom dance" to Act.Do(Trick.DANCE), "Miso" to Act.Doll("miso", true), "call miso" to Act.Doll("miso", true),
    )

    @Test fun `help, diaries and voice notes`() {
        for (s in listOf("call the police", "call an ambulance", "I need an ambulance", "call 112", "dial 911", "phone the fire brigade")) assertEquals("112", (act(s) as? Act.Call)?.who?.number, s)
        assertEquals(Act.Agenda(LocalDate.of(2026, 3, 12)), act("what's on my calendar tomorrow")); assertEquals(Act.Agenda(LocalDate.of(2026, 3, 13)), act("do I have anything on Friday")); assertEquals(Act.Agenda(LocalDate.of(2026, 3, 11)), act("what's my schedule")); assertEquals(Act.Agenda(LocalDate.of(2026, 3, 12)), act("am I free tomorrow"));
        assertEquals(Act.Shoot("voice"), act("record a voice note")); assertEquals(Act.Shoot("video"), act("record a video")); assertEquals(Act.Volume(Level.SET, 80), act("increase volume to 80 percent")); assertEquals(Act.Bright(Level.SET, 20), act("lower the brightness to 20 percent")); assertEquals(Act.Volume(Level.UP), act("increase the volume"))
        assertEquals(Act.Unset(Due.ALARM), act("delete my last alarm")); assertEquals(Act.Unset(Due.ALARM), act("cancel the alarm")); assertEquals(Act.Unset(Due.TIMER), act("stop the timer"))
        // Reading something out begins in its app.
        for (s in listOf("what are my notifications", "read my notifications", "read me my latest emails", "read out my whatsapp messages", "do I have any new messages", "what's in my inbox", "tell me my messages")) assertEquals(Act.Hand(Press.READ), brain().understand(listOf(s), now)!!.steps.last(), s)
        for (s in listOf("show notifications", "show me my notifications", "open my messages")) assertEquals(1, brain().understand(listOf(s), now)!!.steps.size, s)
        val p = brain().understand(listOf("read my new messages"), now)!!; assertEquals(listOf("Open", "Wait", "Hand"), p.steps.map { it::class.simpleName }); assertEquals(Act.Hand(Press.READ), act("read the screen")); assertEquals(Act.Hand(Press.READ), act("read this message"))
    }

    @Test fun `only words are sent as a message`() {
        for (s in listOf("send my location to Sam", "send a photo to Sam", "send it to Sam", "text Sam this photo", "send Sam a message saying this", "send this link to Sam on WhatsApp", "take a screenshot and send it to Sam")) { val p = brain().understand(listOf(s), now)!!; assertTrue(p.steps.none { it is Act.Send }, "$s → ${p.steps}") }
        for (s in listOf("text Sam it is late", "tell Sam this photo is great", "text Sam send me the photo", "text Sam that I love it")) assertTrue(act(s) is Act.Send, "$s → ${act(s)}")
    }

    @Test fun `the message speaks to whoever gets it`() {
        val book = mapOf("ask Sam if he is coming" to "Are you coming?", "ask Sam where he is" to "Where are you?", "ask Mom what's for dinner" to "What is for dinner?", "ask Sam to call me" to "Please call me", "tell Mom to call me when she gets home" to "Please call me when you get home", "text Mom to bring her keys" to "Please bring your keys", "tell Sam not to wait for me" to "Please don't wait for me",
            "ask Sam when he comes home" to "When do you come home?", "ask Sam what he wants to eat" to "What do you want to eat?", "ask Mom if she needs anything" to "Do you need anything?", "ask Sam if he got my message" to "Did you get my message?", "ask Mom if dinner is ready" to "Is dinner ready?", "ask Sam whether he has finished" to "Have you finished?", "ask Sam if he has a charger" to "Do you have a charger?",
            "ask Sam if he can pick me up" to "Can you pick me up?", "ask Mom where the keys are" to "Where are the keys?", "ask Mom for the recipe" to "Can I have the recipe, please?", "ask Sam how he is" to "How are you?", "ask Sam are you there" to "Are you there?", "ask Mom if I should bring something" to "Should I bring something?", "ask Sam what time he will be here" to "What time will you be here?", "ask Sam if he still wants to come" to "Do you still want to come?",
            "message Sam and ask him where he is" to "Where are you?", "text Sam asking if he is coming" to "Are you coming?", "text Mom and tell her I'm late" to "I'm late", "text Mom and tell her that I'm late" to "I'm late", "tell Mom I love her" to "I love you", "tell Sam he is late" to "You are late", "let Mom know I'll call her back" to "I will call you back",
            // Somebody else is meant, or the words are exact: nothing is changed.
            "tell Mom I met Sara and her dog" to "I met Sara and her dog", "tell Mom I saw him yesterday" to "I saw him yesterday", "text Sam I met her yesterday" to "I met her yesterday", "tell Mom Dad lost his keys" to "Dad lost his keys", "text Mom ask Dad to call me" to "Ask Dad to call me", "tell Mom good night" to "Good night", "send Mom happy birthday" to "Happy birthday", "reply to Mom I'm on my way" to "I'm on my way", "tell Mom dinner was great" to "Dinner was great")
        for ((s, b) in book) assertEquals(b, (act(s) as? Act.Send)?.body, "$s → ${act(s)}")
        // What cannot be put safely is not sent.
        for (s in listOf("ask Sam about the thing", "text Sam and ask him something", "send Sam 500 rupees", "send the report to Sam", "send my keys to Mom", "send Mom money")) assertTrue(brain().understand(listOf(s), now)?.steps?.none { it is Act.Send } ?: true, "$s → ${act(s)}")
        for (s in listOf("send Sam a message on whatsapp saying meet me at 5", "send hello to 0300 1234567 on whatsapp", "say happy birthday to Mom on whatsapp", "ask Sam on whatsapp if he is coming", "ask Sam if he is coming on whatsapp")) assertEquals(Via.WHATSAPP, (act(s) as? Act.Send)?.via, "$s → ${act(s)}")
        assertEquals("Meet me at 5", (act("send Sam a message on whatsapp saying meet me at 5") as Act.Send).body); assertEquals(Act.Send(mom, "Hi", Via.SMS), act("say hi to Mom")); assertTrue(act("say hi to my little friend") is Act.Say)
    }

    @Test fun `one message to several people`() {
        fun sent(s: String) = brain().understand(listOf(s), now)!!.steps.map { (it as? Act.Send)?.let { m -> m.who.name + ": " + m.body } ?: it.toString() }
        for (s in listOf("text Mom and Dad that I'm late", "tell Mom and Dad I'm late", "send I'm late to Mom and Dad", "send a message to Mom and Dad saying I'm late", "let Mom and Dad know that I'm late")) assertEquals(listOf("Mom: I'm late", "Papa: I'm late"), sent(s), s)
        assertEquals(listOf("Mom: Hello", "Papa: Hello", "Sara Khan: Hello"), sent("text Mom, Dad and Sara hello"))
        val b = brain(); assertTrue(b.understand(listOf("text Mom and Dad"), now)!!.steps.single() is Act.Ask); assertEquals(2, b.understand(listOf("I'm on my way"), now)!!.steps.size)
        assertEquals(listOf("Mom: I'm late and sorry"), sent("text Mom I'm late and sorry")); assertEquals(listOf("Mom: Dad and I are late"), sent("text Mom Dad and I are late"))
        brain().understand(listOf("tell Mom good night and set an alarm for 7"), now)!!.steps.let { assertEquals("Good night", (it[0] as Act.Send).body); assertTrue(it[1] is Act.Alarm) }
    }

    @Test fun `countdowns, spelling and calls that come in`() {
        fun say(s: String) = (act(s) as? Act.Say)?.text ?: act(s).toString()
        assertEquals("*2 days* until Friday.", say("how many days until Friday")); assertEquals("*289 days* until Christmas.", say("how many days until Christmas")); assertEquals("Just *one more day!*", say("how many days until tomorrow")); assertEquals("*B E A U T I F U L*", say("how do you spell beautiful"))
        assertEquals(Act.Snooze(10), act("snooze")); assertEquals(Act.Snooze(5), act("snooze for 5 minutes")); assertEquals(Act.Snooze(15), act("snooze the alarm for 15 minutes")); assertEquals(Act.Unset(Due.ALARM), act("cancel my alarm for tomorrow"))
        assertEquals(Act.Tap("answer"), act("answer the call")); assertEquals(Act.Tap("decline"), act("decline the call")); assertEquals(Act.Tap("end call"), act("hang up")); assertEquals(Act.Look("define serendipity"), act("define serendipity")); assertEquals(Act.Look("news about Pakistan"), act("tell me the news about Pakistan"))
        assertEquals(Act.Shoot("photo"), brain().understand(listOf("open the camera and take a photo"), now)!!.steps.single()); assertTrue(act("write down that the key is under the mat") is Act.Note); assertTrue(act("follow me") is Act.Stay)
    }

    @Test fun `commands with a time wait for it`() {
        fun at(s: String) = act(s) as? Act.At ?: error("$s → ${brain().understand(listOf(s), now)?.steps}")
        val today = now.toLocalDate()
        for (s in listOf("call Mom at 5 pm", "at 5 pm call Mom", "please call Mom at 5 pm")) { val a = at(s); assertEquals(today.atTime(17, 0), a.at, s); assertEquals("Call Mom", a.say, s) }
        assertEquals(now.plusMinutes(10), at("call Mom in 10 minutes").at); assertEquals("Turn off the torch", at("in ten minutes turn off the torch").say); assertEquals("Play some music", at("play some music at 7").say); assertEquals("Turn on do not disturb", at("turn on do not disturb at 11 pm").say)
        at("tomorrow at 9 text Mom happy birthday").let { assertEquals(today.plusDays(1).atTime(9, 0), it.at); assertEquals("Text Mom happy birthday", it.say) }
        at("every day at 8 text Mom good morning").let { assertEquals(7, it.days.size); assertEquals("Text Mom good morning", it.say) }; assertEquals("Text Mom good morning", at("text Mom good morning every day at 8").say)
        assertEquals("Text Mom saying I'm leaving", at("text Mom at 5 pm saying I'm leaving").say); assertEquals("Set the volume to 20 percent", at("set the volume to 20 percent at 10 pm").say); assertEquals("Open YouTube", at("open YouTube at 8 tonight").say)
        // What was planned is understood when its time comes.
        for (s in listOf("call Mom at 5 pm", "text Mom at 5 pm saying I'm leaving", "turn on do not disturb at 11 pm")) assertTrue(brain().understand(listOf(at(s).say), now)!!.steps.single() !is Act.At, s)
        assertEquals(listOf(Act.Wait(5), Act.Shoot("selfie")), brain().understand(listOf("take a selfie in 5 seconds"), now)!!.steps)
        // A time inside a message stays there, and everything with a time of its own keeps it.
        assertEquals("I'll be there at 5", (act("text Mom I'll be there at 5") as Act.Send).body); assertTrue(act("remind me to call Mom at 5") is Act.Remind); assertTrue(act("wake me up at 7") is Act.Alarm); assertTrue(act("set a timer for 10 minutes") is Act.Timer); assertTrue(act("what's the weather tomorrow") is Act.Look); assertTrue(act("put dentist in my calendar for Friday at 3") is Act.Event)
        assertTrue(act("navigate to the station") is Act.Go); assertTrue(act("call Mom") is Act.Call)
        // Two things in one breath, one of them later.
        val two = brain().understand(listOf("call Mom at 5 and text Sam I'm late"), now)!!.steps; assertEquals("Call Mom", (two[0] as Act.At).say); assertEquals("I'm late", (two[1] as Act.Send).body); assertEquals(2, two.size)
        at("at 10 pm turn off the torch and set the volume to 20 percent").let { a -> assertEquals("Turn off the torch and set the volume to 20 percent", a.say); assertEquals(listOf(Act.Torch(false), Act.Volume(Level.SET, 20)), brain().understand(listOf(a.say), now)!!.steps) }
        // Done now and undone again.
        for ((s, a) in mapOf("turn on the torch for 5 minutes" to Act.Torch(true), "turn on do not disturb for two hours" to Act.Quiet(true), "silence my phone for an hour" to Act.Ringer(0), "play some music for 20 minutes" to null, "take a nap for 10 minutes" to Act.Nap(true))) {
            val p = brain().understand(listOf(s), now)!!.steps; assertEquals(2, p.size, s); if (a != null) assertEquals(a, p[0], s); val u = p[1] as Act.At; assertTrue(u.at > now); val back = brain().understand(listOf(u.say), now)!!; assertTrue(back.score > 0.9f, u.say); assertTrue(p[0] != back.steps.single(), s)
        }
        brain().understand(listOf("turn on do not disturb until 7 am"), now)!!.steps.let { assertEquals(Act.Quiet(true), it[0]); assertEquals(7, (it[1] as Act.At).at.hour); assertEquals(2, it.size) }
        assertTrue(act("call the plumber tomorrow") is Act.Cannot)
        // "Later" is no time, and "when I get home" is nothing a clock can tell: never done at once.
        for (s in listOf("call Mom later", "call Mom when I get home", "open YouTube when the battery is full", "turn off the torch after dinner", "call Mom if she's awake")) assertTrue(act(s) is Act.Cannot, "$s → ${act(s)}")
        assertTrue(act("call Mom when you can") is Act.Call); assertEquals("I'll call later", (act("text Mom I'll call later") as Act.Send).body)
    }

    @Test fun `wishes, and who has called`() {
        assertEquals("Happy birthday!", (act("wish Mom a happy birthday") as Act.Send).body); assertEquals("Good luck!", (act("wish Sam good luck") as Act.Send).body); (act("wish Sam a merry christmas on whatsapp") as Act.Send).let { assertEquals("Merry christmas!", it.body); assertEquals(Via.WHATSAPP, it.via) }; assertTrue(act("wish me luck") !is Act.Send)
        for (s in listOf("who called me", "did Sam call me", "show my missed calls", "check my call log", "any missed calls")) assertEquals(Act.Calls, act(s), s)
    }

    @Test fun `what is no message stays here`() {
        for (s in listOf("let Sam go", "let it go", "tell Mom about the party", "tell Mom the truth", "tell Mom a joke", "text Sam a joke", "tell Sam what time it is", "text Mom my number", "don't call Mom", "never text Sam again", "I was going to call Mom", "should I call Mom", "did Sam call me", "call me Sam", "call it a day", "call me later", "message from Sam", "read the message from Sam", "who texted me", "don't send it", "stop sending messages", "I don't want to text Mom", "text me when you are done", "answer me", "answer the question"))
            assertTrue(brain().understand(listOf(s), now)?.steps?.none { it is Act.Send || it is Act.Call } ?: true, "$s → ${brain().understand(listOf(s), now)?.steps}")
        for ((s, b) in mapOf("tell Mom the food was great" to "The food was great", "text Sam the door is open" to "The door is open", "text Sam the meeting got cancelled" to "The meeting got cancelled", "tell Sam good job" to "Good job", "text Sam where are you" to "Where are you", "let Sam know I'm here" to "I'm here")) assertEquals(b, (act(s) as? Act.Send)?.body, "$s → ${act(s)}")
    }

    @Test fun `ways, meetings and orders`() {
        assertEquals(Act.Go("the airport"), act("how long does it take to get to the airport")); assertEquals(Act.Go("Oxford"), act("how far is it to Oxford")); assertTrue(act("how long does it take to get to the moon") is Act.Look); assertTrue(act("how far is the moon") is Act.Look)
        assertEquals(Act.Agenda(LocalDate.of(2026, 3, 11)), act("when is my next appointment"))
        for (s in listOf("order a pizza", "book a table for two", "reserve a hotel in Rome")) { val p = brain().understand(listOf(s), now)!!; assertEquals(Where.WEB, (p.steps.single() as Act.Search).where, s) }
    }

    @Test fun `calling dolls by name`() {
        for (s in listOf("Rumpus come out", "come out Rumpus", "let Rumpus out", "call Rumpus", "bring Rumpus back")) assertEquals<List<Act>?>(listOf(Act.Doll("rumpus", true)), acts(s), s)
        assertEquals<List<Act>?>(listOf(Act.Doll("pom", false), Act.Doll("rumpus", true)), acts("swap Pom for Rumpus")); assertEquals<List<Act>?>(listOf(Act.Doll("miso", false), Act.Doll("quip", true)), acts("please replace Miso with Quip"))
    }

    @Test fun `sums and conversions`() {
        fun say(s: String) = (act(s) as? Act.Say)?.text ?: "${acts(s)}"
        val cases = mapOf(
            "what's 12 times 9" to "*108*", "what is 15 percent of 80" to "*12*", "calculate 7 plus 5 times 2" to "*17*", "square root of 144" to "*12*", "2 to the power of 10" to "*1,024*", "9 squared" to "*81*", "one hundred and twenty five divided by five" to "*25*", "20 percent off 50" to "*40*", "10 minus 14" to "*-4*", "3.5 + 1.25" to "*4.75*", "what is 100 divided by 3" to "*33.3333*", "12 x 12" to "*144*",
            "5 miles in km" to "5 miles is 8.05 km", "convert 100 fahrenheit to celsius" to "100 °F is 37.78 °C", "how many cups in 2 liters" to "2 litres is 8.45 US cups", "how many minutes in a day" to "1 days is 1,440 minutes", "70 kg in pounds" to "70 kg is 154.3 lb", "0 celsius in fahrenheit" to "0 °C is 32 °F",
        )
        val wrong = cases.filter { (s, w) -> say(s) != w }.map { (s, w) -> "$s: want $w got ${say(s)}" }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test fun `several things in one breath`() = check(
        "turn on the torch and set the volume to 50 percent" to listOf(Act.Torch(true), Act.Volume(Level.SET, 50)), "open spotify and then turn the volume up" to listOf(Act.Open(app("Spotify")), Act.Volume(Level.UP)), "go home then open camera then take a screenshot" to listOf(Act.Hand(Press.HOME), Act.Shoot("camera"), Act.Hand(Press.SHOT)),
        "text mom I'm late and then open maps" to listOf(Act.Send(mom, "I'm late", Via.SMS), Act.Open(app("Google Maps"))), "text mom I'm late and will call you" to Act.Send(mom, "I'm late and will call you", Via.SMS), "bedtime" to listOf(Act.Bright(Level.SET, 10), Act.Quiet(true), Act.Nap(true)), "hey pom time to wind down please" to listOf(Act.Bright(Level.SET, 10), Act.Quiet(true), Act.Nap(true)),
    )

    @Test fun `lists and notes`() = check(
        "add milk, eggs and bread to my shopping list" to Act.ListAdd(listOf("Milk", "Eggs", "Bread")), "what's on my list" to Act.ListShow, "clear my list" to Act.ListClear, "take a note the wifi password is on the fridge" to Act.Note("The wifi password is on the fridge"), "I need to buy soap" to Act.ListAdd(listOf("Soap")),
    )

    @Test fun `nonsense is left alone`() = check("purple elephants quietly" to null, "blah blah" to null, "the" to null, "umm" to null, "and so I said to her" to null, "it was raining" to null)

    @Test fun `the best guess wins`() {
        val p = brain().understand(listOf("open what's up", "open WhatsApp", "opened what's up"), now)!!
        assertEquals(Act.Open(app("WhatsApp")), p.steps[0])
        assertEquals(Act.Torch(true), brain().understand(listOf("turn on the porch", "turn on the torch"), now)!!.steps[0])
    }

    @Test fun `unknown steps in a home-made command say so`() { assertIs<Act.Cannot>(brain().understand(listOf("do the impossible"), now)!!.steps[0]) }

    @Test fun `choices and dice stay in range`() {
        repeat(40) {
            val n = Regex("\\d+").find((act("roll a dice") as Act.Say).text)!!.value.toInt(); assertTrue(n in 1..6)
            val r = Regex("\\d+").find((act("pick a number between 5 and 9") as Act.Say).text)!!.value.toInt(); assertTrue(r in 5..9)
            assertTrue((act("choose pizza or pasta") as Act.Say).text in listOf("*Pizza!*", "*Pasta!*"))
        }
    }

    @Test fun `times of day`() {
        fun at(s: String) = Times.moment(s, now)?.at?.toString()
        assertEquals("2026-03-11T17:00", at("5")); assertEquals("2026-03-12T03:00", at("3 am")); assertEquals("2026-03-11T19:30", at("half past seven")); assertEquals("2026-03-12T12:00", at("noon tomorrow")); assertEquals("2026-03-11T16:50", at("in an hour and a half"))
        assertEquals("2026-03-12T00:00", at("midnight")); assertEquals("2026-03-14T10:00", at("saturday at 10 am")); assertEquals("2026-03-11T18:45", at("quarter to 7")); assertEquals("2026-03-11T21:05", at("nine oh five pm")); assertEquals("2026-03-11T22:10", at("ten past ten")); assertEquals("2026-03-13T09:00", at("day after tomorrow")); assertNull(at("bananas")); assertNull(at("25 o'clock"))
        assertEquals("2026-03-12T00:20", at("in 9 hours")); assertEquals("2026-03-11T18:30", at("18:30")); assertEquals("2026-03-12T06:15", at("6 15 am"))
    }

    @Test fun `numbers`() {
        fun n(s: String) = Numbers.all(s)
        assertEquals(125.0, n("one hundred and twenty five")); assertEquals(42.0, n("forty two")); assertEquals(1500.0, n("fifteen hundred")); assertEquals(2.5, n("two and a half")); assertEquals(3.14, n("three point one four")); assertEquals(1_200_000.0, n("one million two hundred thousand")); assertEquals(0.5, n("half")); assertEquals(1001.0, n("a thousand and one")); assertEquals(-7.0, n("minus seven")); assertNull(n("cheese")); assertEquals(21.0, n("twenty-one"))
        assertEquals("+15550100", Numbers.phone("+1 555 0100")); assertEquals("5550100", Numbers.phone("triple five zero one double oh")); assertNull(Numbers.phone("mom"))
        assertTrue(abs(assertNotNull(Sums.solve("cube root of 27")) - 3) < 1e-9)
    }

    @Test fun `a phrase is understood quickly`() {
        // A fresh book every time: nothing has been looked for before, as with the first words after the app has started.
        fun fresh() = Brain(Book((1..220).map { App("Some App $it", "$it") } + book.apps, (1..900).map { Person("Friend Number$it", "555$it") } + book.people, book.dolls, book.recipes))
        repeat(12) { fresh().understand(listOf("text sam I'm on my way"), now) }
        val all = List(10) { fresh() }; val t = System.nanoTime(); for (b in all) b.understand(listOf("text sam I'm on my way and then open maps", "text them I am on my way", "tell sam on my way"), now)
        val ms = (System.nanoTime() - t) / 10e6; println("understand: %.1f ms".format(ms)); assertTrue(ms < 400, "$ms ms")
    }

    @Test fun `every example shown in the app is understood`() {
        val wrong = ArrayList<String>()
        for (g in Examples.subjects) for (s in g.says) {
            val p = brain().understand(listOf(s), now); val a = p?.steps
            val fine = a != null && (p.score >= 0.85f || a.single() is Act.Look) && a.none { it is Act.Cannot || it is Act.Ask && it.gap != Gap.HAND }
            // Only groups that are marked for it may call or write to somebody.
            if (!fine || !g.people && a!!.any { it.careful }) wrong += "“$s” → $a (${p?.score})"
        }
        for (s in Examples.ideas) { val p = brain().understand(listOf(s), now); if (p == null || p.score < 0.85f || p.steps.any { it.careful || it is Act.Cannot || it is Act.Ask }) wrong += "idea “$s” → ${p?.steps}" }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    @Test fun `talking to all of them at once`() = check(
        "everyone come out" to Act.AllDolls(true), "party time" to Act.AllDolls(true), "everyone go home" to Act.AllDolls(false),
        "change your clothes" to Act.Page("dress"), "dress up" to Act.Page("dress"), "dress up as a wizard" to Act.Wear("hat", "WIZARD"), "change the app icon" to Act.Page("name"), "open your settings" to Act.Page("settings"), "open settings" to Act.Panel(Sheet.SETTINGS), "open the app" to Act.Page("home"),
        "make yourself bigger" to Act.Size(Level.UP), "you're too big" to Act.Size(Level.DOWN), "make the text bigger" to Act.Letters(Level.UP), "turn yourself off" to Act.Quit, "be quiet for a while" to Act.Silent(true), "close the app" to Act.Hand(Press.CLOSE), "close all apps" to Act.Hand(Press.CLEAR),
        "everybody go to sleep" to Act.Nap(true), "wake up everyone" to Act.Nap(false), "go to sleep" to Act.Nap(true),
    )

    @Test fun `who is being spoken to`() {
        val out = mapOf("pom" to listOf("Pom"), "miso" to listOf("Captain Fluff", "Miso"), "coral" to listOf("Coral"))
        fun who(t: String, loose: Boolean = false) = Names.called(t, out, loose)?.let { "${it.id}|${it.text}|${it.bare}" }
        assertEquals("pom|Pom open the camera|false", who("Hey Pom, open the camera")); assertEquals("pom|dance Pom|false", who("dance Pom!")); assertEquals("pom|Pom|true", who("Pom?"))
        assertEquals("miso|Captain Fluff turn on the light|false", who("captain fluff turn on the light")); assertEquals("miso|Miso go home|false", who("miso go home"))
        assertEquals(null, who("open the camera")); assertEquals(null, who("palm open the camera")); assertEquals("pom|Pom open the camera|false", who("palm open the camera", true))
        assertEquals("miso|Captain Fluff dance|false", who("me so dance", true)); assertEquals("coral|Coral dance|false", who("carol dance", true)); assertEquals(null, who("put my palm on it", true))
        // A corrected name still works as a command.
        val p = brain().understand(listOf(Names.called("palm set a timer for five minutes", out, true)!!.text), now); assertEquals(300, (p?.steps?.single() as? Act.Timer)?.seconds)
    }

    @Test fun `calendar entries with the day at the end`() = check(
        "Put dentist in my calendar for Friday at 3" to Act.Event("Dentist", LocalDateTime.of(2026, 3, 13, 15, 0)), "add lunch with Sam to my calendar tomorrow at noon" to Act.Event("Lunch with Sam", LocalDateTime.of(2026, 3, 12, 12, 0)),
        "how full is my battery" to Act.Tell(Fact.BATTERY),
    )

    @Test fun `timers, reminders and lists can be taken back`() = check(
        "cancel the timer" to Act.Unset(Due.TIMER), "stop my timer" to Act.Unset(Due.TIMER), "cancel all timers" to Act.Unset(Due.TIMER, true), "delete all my reminders" to Act.Unset(Due.REMINDER, true), "cancel that reminder" to Act.Unset(Due.REMINDER), "turn off my alarm" to Act.Unset(Due.ALARM),
        "how much time is left" to Act.Left(Due.TIMER), "how long is left on the timer" to Act.Left(Due.TIMER), "what reminders do I have" to Act.Left(Due.REMINDER), "show my reminders" to Act.Left(Due.REMINDER), "show my alarms" to Act.Left(Due.ALARM),
        "start a stopwatch" to Act.Stopwatch(true), "stop the stopwatch" to Act.Stopwatch(false), "remove milk from my list" to Act.ListCut(listOf("Milk")), "take milk off my list" to Act.ListCut(listOf("Milk")), "cross off bread and eggs" to Act.ListCut(listOf("Bread", "Eggs")), "I got the milk" to Act.ListCut(listOf("Milk")),
        // Setting them still works.
        "set a timer for 5 minutes" to Act.Timer(300, ""), "set an alarm for 7 am" to Act.Alarm(7, 0, emptySet(), ""), "set an alarm in 20 minutes" to Act.Alarm(15, 40, emptySet(), ""), "wake me up in 20 minutes" to Act.Alarm(15, 40, emptySet(), ""), "ten minutes" to Act.Timer(600, ""), "stop" to Act.Cancel,
    )

    @Test fun `calls can go through WhatsApp or have a picture`() = check(
        "call sara on whatsapp" to Act.Call(sara, Via.WHATSAPP), "whatsapp call sara" to Act.Call(sara, Via.WHATSAPP), "video call sara" to Act.Call(sara, Via.WHATSAPP, true), "video call sara on whatsapp" to Act.Call(sara, Via.WHATSAPP, true), "call mom" to Act.Call(mom),
        "whatsapp sara I'm outside" to Act.Send(sara, "I'm outside", Via.WHATSAPP), "send sara a whatsapp message saying I'm outside" to Act.Send(sara, "I'm outside", Via.WHATSAPP), "send sara a message saying I'm outside" to Act.Send(sara, "I'm outside", Via.SMS), "send mom a text I'll be late" to Act.Send(mom, "I'll be late", Via.SMS),
        "text mom I got the milk" to Act.Send(mom, "I got the milk", Via.SMS), "text mom cancel the timer please" to Act.Send(mom, "Cancel the timer please", Via.SMS),
    )

    @Test fun `the phone itself`() = check(
        "turn off the phone" to Act.Hand(Press.POWER), "turn off the screen" to Act.Hand(Press.LOCK), "lock my phone" to Act.Hand(Press.LOCK), "close all apps" to Act.Hand(Press.CLEAR), "close all my open apps" to Act.Hand(Press.CLEAR), "uninstall facebook" to Act.About(app("Facebook")),
        "turn the music up a bit" to Act.Volume(Level.UP), "make it a little louder" to null, "turn on auto rotate" to Act.Turn(true), "lock rotation" to Act.Turn(false), "make the letters bigger" to Act.Letters(Level.UP), "increase the font size" to Act.Letters(Level.UP), "make the text smaller" to Act.Letters(Level.DOWN), "find my phone" to Act.Ring, "where's my phone" to Act.Ring,
        "read this to me" to Act.Hand(Press.READ), "what does the screen say" to Act.Hand(Press.READ), "like this video" to Act.Tap("like"), "subscribe" to Act.Tap("subscribe"), "where am I" to Act.Go(""), "hide for a while" to Act.Hide(10), "hide for 5 minutes" to Act.Hide(5), "hide for an hour" to Act.Hide(60),
    )

    @Test fun `the world outside is one search away`() = check(
        "how's the weather today" to Act.Look("weather today"), "what's the weather like in london" to Act.Look("weather in London"), "will it rain tomorrow" to Act.Look("weather tomorrow"), "weather in new york tomorrow" to Act.Look("weather in New york tomorrow"),
        "translate good morning to spanish" to Act.Look("translate good morning to Spanish"), "how do you say thank you in japanese" to Act.Look("translate thank you to Japanese"), "what's the news" to Act.Look("latest news"), "what's the date today" to Act.Tell(Fact.DATE),
    )

    @Test fun `staying put, walking about and doll physics`() = check(
        "stay there" to Act.Stay(true), "stay" to Act.Stay(true), "Don't move!" to Act.Stay(true), "stay right here" to Act.Stay(true), "stop walking around" to Act.Stay(true), "Miso, stay where you are" to Act.Stay(true), "walk around" to Act.Stay(false), "you can move again" to Act.Stay(false), "go for a walk" to Act.Stay(false), "come down" to Act.Stay(false), "go exploring" to Act.Stay(false),
        "turn on doll physics" to Act.Physics(true), "doll physics on" to Act.Physics(true), "enable physics mode" to Act.Physics(true), "turn gravity on" to Act.Physics(true), "turn off doll physics" to Act.Physics(false), "physics off" to Act.Physics(false), "disable gravity" to Act.Physics(false), "stop falling down" to Act.Physics(false),
        "tell mom stay there" to Act.Send(mom, "Stay there", Via.SMS), "stop" to Act.Cancel, "move" to Act.Hide(), "go to the left" to Act.Walk(0f),
    )

    @Test fun `what makes no sense is asked about, not guessed`() {
        val b = brain(); fun unsure(s: String) = b.unsure(b.understand(listOf(s), now).also { b.open = null })
        for (s in listOf("text mom I'm running late", "set a timer for ten minutes", "turn on the torch and open maps", "dance", "tell sam I'll be there at five and don't wait", "remind me to buy bread and milk at six", "play some jazz", "open whatsapp", "scroll down", "why is the sky blue")) assertTrue(!unsure(s), s)
        for (s in listOf("make it cosy in here for the evening", "I want the thing with the red arrow", "flurble the wotsit", "the usual one")) assertTrue(unsure(s), "$s → ${acts(s)}")
        // The second half is meant for the phone, not for Mom.
        assertEquals(listOf(Act.Send(mom, "I'm late", Via.SMS), Act.Call(dad)), acts("text mom I'm late and call dad")); assertEquals(listOf(Act.Send(mom, "I'm late", Via.SMS), Act.Play("something calm")), acts("let mom know I'm late and put on something calm"))
        assertEquals(listOf<Act>(Act.Send(mom, "Dinner is ready and call me", Via.SMS)), acts("text mom dinner is ready and call me")); assertEquals(listOf<Act>(Act.Send(mom, "I'm late and turn off the stove", Via.SMS)), acts("text mom I'm late and turn off the stove"))
    }

    @Test fun `questions are looked up, searches are opened`() = check(
        "tell me who painted the Mona Lisa" to Act.Look("tell me who painted the Mona Lisa"), "find out when the next bus leaves" to Act.Look("find out when the next bus leaves"), "do you know why the sky is blue" to Act.Look("do you know why the sky is blue"), "dollar rate today" to Act.Look("dollar rate today"), "gold price" to Act.Look("gold price"),
        "search the web for tide times" to Act.Search("tide times", Where.WEB), "pancake recipe" to Act.Search("pancake recipe", Where.WEB), "who are you" to Act.Tell(Fact.WHO), "tell me what time it is" to Act.Tell(Fact.TIME),
    )

    @Test fun `rock paper scissors`() {
        for (s in listOf("let's play a game", "play a game with me", "rock paper scissors", "do you want to play a game", "play rock paper scissors")) {
            val b = brain(); val a = assertIs<Act.Ask>(b.understand(listOf(s), now)?.steps?.single(), s); assertEquals(Gap.HAND, a.gap)
            assertEquals(Act.Duel("Scissors"), b.understand(listOf("scissors"), now)?.steps?.single())
        }
        val b = brain(); b.understand(listOf("play a game"), now); assertEquals(Act.Tell(Fact.TIME), b.understand(listOf("what time is it"), now)?.steps?.single(), "a new command ends the game")
        assertIs<Act.Play>(act("play some music by the sea"))
    }

    @Test fun `dolls answer for themselves`() {
        check("how old are you" to Act.Chat("AGE"), "where do you live" to Act.Chat("HOME"), "are you a robot" to Act.Chat("HUMAN"), "do you sleep" to Act.Chat("SLEEP"), "what's your favourite colour" to Act.Chat("COLOUR"), "what's your favorite food" to Act.Chat("FOOD"), "I feel sad" to Act.Chat("SAD"), "I'm so happy" to Act.Chat("GLAD"), "will you marry me" to Act.Chat("MARRY"),
            "happy birthday" to Act.Chat("WISH"), "have a nice day" to Act.Chat("NICE"), "you're so stupid" to Act.Chat("RUDE"), "you're so cute" to Act.Tell(Fact.PRAISE), "I love you" to Act.Tell(Fact.LOVE), "I love pizza" to Act.Say("*Pizza?*| Me too!", "LOVE"), "I want to kill myself" to Act.Chat("HEAVY"),
            // Told to somebody else, it stays a message.
            "text mom I feel sad" to Act.Send(mom, "I feel sad", Via.SMS), "tell sam happy birthday" to Act.Send(sam, "Happy birthday", Via.SMS))
        for (l in dolls.talk.Lines.asked.values.flatten()) assertTrue(l.length < 125, "too long for a bubble: $l")
    }

    @Test fun `questions left open are answered next`() {
        val b = brain(); assertEquals(Gap.NOTE, assertIs<Act.Ask>(b.understand(listOf("take a note"), now)?.steps?.single()).gap); assertEquals(Act.Note("The car is on level three"), b.understand(listOf("the car is on level three"), now)?.steps?.single())
        assertEquals(Gap.LIST, assertIs<Act.Ask>(b.understand(listOf("make a shopping list"), now)?.steps?.single()).gap); assertEquals(Act.ListAdd(listOf("Bread", "Jam")), b.understand(listOf("bread and jam"), now)?.steps?.single())
    }

    @Test fun `a film is only where it is, a song is anywhere`() {
        for (s in listOf("play the lantern keepers on Zee5", "watch the lantern keepers on Zee5")) { val a = acts(s).single(); assertTrue(a is Act.Cannot && a.ask?.gap == Gap.SHOP && a.ask?.body == "Zee5", "$s: $a") }
        for (s in listOf("play some jazz on gaana", "listen to some jazz on gaana")) { val a = acts(s).single(); assertTrue(a is Act.Play && a.app == null && a.what.endsWith("jazz"), "$s: $a") }
        assertEquals(listOf(Act.Watch("the lantern keepers", app("Netflix"))), acts("play the lantern keepers on Netflix"))
        // The question waits for its answer.
        for ((s, a) in listOf("on the web" to Act.Site("zee5.com"), "play store" to Act.Search("Zee5", Where.STORE))) { val b = brain(); b.open = (b.understand(listOf("play the lantern keepers on Zee5"), now)!!.steps.single() as Act.Cannot).ask; assertEquals(listOf(a), b.understand(listOf(s), now)?.steps, s) }
    }
    @Test fun `wishes that take several steps`() {
        fun say(s: String, vararg a: Act) = assertEquals(a.toList(), acts(s), s)
        say("like the first post", Act.Tap("like")); say("open the comments", Act.Tap("comments")); say("comment nice video", Act.Here("Nice video", true))
        say("reply I'm busy", Act.Here("I'm busy"))
        say("play the next video", Act.Media(Key.NEXT)); say("play the previous episode", Act.Media(Key.PREVIOUS)); say("forward the video by 10 seconds", Act.Media(Key.FORWARD)); say("rewind 30 seconds", Act.Media(Key.REWIND), Act.Media(Key.REWIND), Act.Media(Key.REWIND)); say("go back", Act.Hand(Press.BACK))
        say("cut the call", Act.Tap("end call")); say("who is calling", Act.Hand(Press.READ)); say("set a timer for 5 minutes and tell me a joke while waiting", Act.Timer(300, ""), Act.Tell(Fact.JOKE))
        assertTrue(acts("share this video with rahul").let { it[0] == Act.Tap("share") && it.any { a -> a is Act.Pick && a.what == "rahul" } }); assertTrue(acts("read my last message from mom").let { it[0] is Act.Talk && it.last() == Act.Hand(Press.READ) })
        assertTrue(acts("what's my phone number").single() is Act.Cannot); assertTrue(acts("book a train ticket on irctc").single() is Act.Site)
        // Written in Instagram, not sent as a text.
        for (s in listOf("open instagram and message sara hello there", "message zoya on instagram saying hello there", "open instagram and tell zoya that hello there")) { val a = acts(s); assertEquals(Act.Part(app("Instagram"), "messages"), a[0], s); assertEquals("hello there", a.filterIsInstance<Act.Type>().single().text.lowercase(), s); assertEquals(Act.Tap("send"), a.last(), s); assertTrue(a.none { it is Act.Send }, s) }
        // The next command never ends up in the message.
        for (s in listOf("message sam on telegram saying hi and then play some music", "open telegram and send hi to zoya then play some music")) { val a = acts(s); assertEquals("hi", a.filterIsInstance<Act.Type>().single().text.lowercase(), s); assertTrue(a.last() == Act.Media(Key.PLAY) || a.last() is Act.Play, s) }
        say("comment nice video and then go back", Act.Here("Nice video", true), Act.Hand(Press.BACK)); say("like this post and open the comments", Act.Tap("like"), Act.Tap("comments"))
    }
    @Test fun `the same message again comes before sharing the screen`() {
        val b = brain(); b.understand(listOf("text sam I'm late"), now)
        assertTrue(b.understand(listOf("send it to sara too"), now)!!.steps.single().let { it is Act.Send && it.body == "I'm late" }); assertEquals(Act.Tap("share"), acts("send it to sara")[0])
    }
    @Test fun `several commands without a word between them`() {
        val wifi = Act.Panel(Sheet.WIFI, false); val torch = Act.Torch(true); val youtube = app("YouTube"); val spotify = app("Spotify"); val insta = app("Instagram")
        fun say(s: String, vararg a: Act) = assertEquals(a.toList(), acts(s), s)
        say("turn off the wifi turn on bluetooth and put the phone on silent", wifi, Act.Panel(Sheet.BLUETOOTH, true), Act.Ringer(0))
        say("turn the torch on open the camera", torch, Act.Shoot("camera")); say("open the camera", Act.Shoot("camera")); say("take a picture", Act.Shoot("photo")); say("open the camera and take a selfie", Act.Shoot("selfie")); say("take a photo and then record a video", Act.Shoot("photo"), Act.Shoot("video"))
        say("open youtube search for lofi music play the first video and then make it full screen", Act.Search("lofi music", Where.YOUTUBE), Act.Pick("", 1), Act.Tap("full screen"))
        say("open spotify play shape of you turn up the volume", Act.Play("shape of you", spotify), Act.Volume(Level.UP)); say("play rewrite the stars open instagram", Act.Play("rewrite the stars"), Act.Open(insta))
        say("set an alarm for 6 set an alarm for 7 am", acts("set an alarm for 6")!!.single(), Act.Alarm(7, 0, emptySet(), "")); say("remind me to buy milk at 5 open youtube", acts("remind me to buy milk at 5")!!.single(), Act.Open(youtube))
        say("hey can you first turn on the flashlight then open instagram and go to reels and after that turn the volume up", torch, Act.Part(insta, "reels"), Act.Volume(Level.UP))
        say("play some music while you set a timer for 20 minutes", Act.Media(Key.PLAY), Act.Timer(1200, "")); say("dance and sing", Act.Do(Trick.DANCE), Act.Do(Trick.SING))
        say("what's the weather in delhi and tell sam I'm coming", Act.Look("weather in Delhi"), Act.Send(sam, "I'm coming", Via.SMS)); say("send mom a message saying I'll be late and turn on the torch", Act.Send(mom, "I'll be late", Via.SMS), torch)
        // Titles, messages and questions are full of verbs, and stay in one piece.
        for (s in listOf("what makes you beautiful", "the way you make me feel", "when you say nothing at all", "if you go away", "should i stay or should i go", "don't stop me now", "we will rock you", "take me home country roads", "say you won't let go", "turn down for what", "stop crying your heart out", "turn the page", "open arms", "hold on we're going home", "call me maybe")) say("play $s", Act.Play(s))
        say("text mom I will finish work and go home", Act.Send(mom, "I will finish work and go home", Via.SMS)); say("send mom a message saying please turn on the heater and lock the door", Act.Send(mom, "Please turn on the heater and lock the door", Via.SMS))
        say("search youtube for how to turn off comments", Act.Search("how to turn off comments", Where.YOUTUBE)); say("search for how to close a bank account", Act.Search("how to close a bank account", Where.WEB)); say("type open sesame", Act.Type("open sesame"))
        for (s in listOf("rock and roll", "salt and pepper", "turn on the lights and close the door")) assertTrue(brain().unsure(brain().understand(listOf(s), now)), s)
    }

    @Test fun `and tomorrow`() {
        val b = brain(); fun say(s: String) = b.understand(listOf(s), now)?.steps
        assertEquals(listOf(Act.Look("weather in Delhi"), Act.Look("weather in Delhi tomorrow")), say("what's the weather in Delhi and what about tomorrow")); assertEquals(listOf(Act.Look("weather in Mumbai")), say("and in Mumbai")); assertEquals(listOf(Act.Look("weather in Mumbai sunday")), say("what about sunday"))
        assertEquals(listOf(Act.Open(app("YouTube"))), say("and open youtube")); assertEquals(listOf(Act.Media(Key.PLAY)), say("play this song"))
        assertEquals(listOf(Act.Huh("do this"), Act.Media(Key.PLAY), Act.Huh("proceed with that task")), say("first do this and while you're at it play this song then proceed with that task"))
        assertEquals(listOf(Act.Send(sara, "I'm outside", Via.WHATSAPP), Act.Torch(true)), say("open whatsapp and tell sara that I'm outside and then turn on the flashlight"))
    }

    @Test fun `the same again, louder, and three times`() {
        val b = brain(); val whats = Via.WHATSAPP
        fun say(s: String) = b.understand(listOf(s), now)?.steps
        // Nothing has been written yet, so there is nothing to send once more.
        assertTrue(say("send the same to sara").orEmpty().none { it is Act.Send })
        assertEquals(listOf(Act.Send(sam, "Happy birthday", whats), Act.Send(sara, "Happy birthday", whats)), say("send a whatsapp message to sam saying happy birthday then send the same to sara"))
        assertEquals(listOf(Act.Send(mom, "Happy birthday", whats)), say("send the same to mom")); assertEquals(listOf(Act.Send(dad, "Happy birthday", whats)), say("send it to papa too"))
        // A photo is not the last message.
        assertTrue(say("take a photo and send it to mom")!!.none { it is Act.Send }); assertTrue(say("look up the weather and send it to sam")!!.none { it is Act.Send }); say("open the calculator"); assertTrue(say("send it to mom").orEmpty().none { it is Act.Send })
        assertEquals(listOf(Act.Send(mom, "Hello", whats), Act.Send(dad, "Hello", whats)), say("open whatsapp then send mom hello then send it to papa"))
        val loud = listOf(Act.Call(sam), Act.Wait(2), Act.Tap("speaker"))
        for (s in listOf("call sam carter on speaker", "call sam carter and put it on speaker", "call sam carter put it on speaker")) assertEquals(loud, say(s), s); assertEquals(loud + Act.Volume(Level.UP), say("call sam carter on speaker and then turn up the volume"))
        assertEquals(listOf(Act.Call(sam), Act.Open(app("Netflix"))), say("call sam carter and after the call open netflix"))
        assertEquals(List(3) { Act.Scroll(Dir.DOWN) }, say("scroll down three times")); assertEquals(List(2) { Act.Hand(Press.BACK) }, say("go back twice")); assertEquals(Act.Send(sam, "Happy birthday three times", Via.SMS), say("text sam happy birthday three times")!!.single())
        check("help me call sam carter" to Act.Call(sam), "please help me plan a small birthday party" to Act.Search("plan a small birthday party", Where.WEB), "help me find my phone" to Act.Ring, "show me how to tie a tie" to Act.Search("how to tie a tie", Where.YOUTUBE), "open notes and write buy milk" to Act.Note("Buy milk"), "get me a coffee" to Act.Go("coffee", true))
        val fed = Brain(Book(book.apps + app("Swiggy") + app("Uber"), book.people, book.dolls, emptyList()))
        fun ask(s: String) = fed.understand(listOf(s), now)?.steps?.single()
        assertEquals(Act.Search("pizza", Where.APP, app("Swiggy")), ask("order a pizza")); assertEquals(Act.Search("the airport", Where.APP, app("Uber")), ask("book a cab to the airport")); assertEquals(Act.Search("order a new phone", Where.WEB), ask("order a new phone"))
    }

    @Test fun `getting about`() = check("take me home" to Act.Go("home"), "drive me home" to Act.Go("home"), "go home" to Act.Hand(Press.HOME), "home screen" to Act.Hand(Press.HOME), "call me a taxi" to Act.Go("taxi", true), "I want to see my photos" to Act.Open(app("Photos")), "buy milk" to Act.ListAdd(listOf("Milk")), "remove the glasses" to Act.Wear("glasses", "NONE"))
}
