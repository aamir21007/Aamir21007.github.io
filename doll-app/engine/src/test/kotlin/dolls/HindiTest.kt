package dolls

import dolls.brain.*
import dolls.mind.Trick
import java.time.LocalDateTime
import kotlin.test.*

/** Hindi in both spellings, and several wishes in one breath. */
class HindiTest {
    private val now = LocalDateTime.of(2026, 12, 29, 10, 0)
    private val apps = "YouTube Messages Gmail Calendar WhatsApp Clock Photos Spotify Netflix Camera Calculator Settings Chrome Maps Instagram".split(' ').map { App(it, it.lowercase()) }
    private val mummy = Person("Mummy", "+911"); private val papa = Person("Papa", "+912"); private val rahul = Person("Rahul Sharma", "+913")
    private val book = Book(apps, listOf(mummy, papa, rahul, Person("Sara Khan", "+914"), Person("Mom", "+915")), mapOf("pom" to listOf("Pom"), "miso" to listOf("Chiku")))
    private fun app(n: String) = apps.first { it.label == n }
    private fun steps(s: String) = Brain(book).understand(listOf(s), now)?.steps
    private fun check(all: Map<String, List<Act>>) { val wrong = all.filter { (s, want) -> steps(s) != want }.map { (s, want) -> "“$s”\n   wanted $want\n   got    ${steps(s)}" }; assertTrue(wrong.isEmpty(), wrong.size.toString() + " wrong\n" + wrong.joinToString("\n")) }
    private fun at(h: Int, m: Int = 0, d: Int = 29) = LocalDateTime.of(2026, 12, d, h, m)

    @Test fun `apps, switches and the screen`() = check(mapOf(
        "phone dark mode karo" to listOf(Act.Panel(Sheet.DARK, true)), "dark mode band karo" to listOf(Act.Panel(Sheet.DARK, false)), "night mode on karo" to listOf(Act.Theme(true)), "video ko full screen karo" to listOf(Act.Tap("full screen")), "kuch bhi chala do" to listOf(Act.Media(Key.PLAY)), "koi accha gaana chala do YouTube par" to listOf(Act.Play("", app("YouTube"))),
        "Ramayan movie dhundho aur chala do" to listOf(Act.Watch("Ramayan movie")), "Kesariya gaana dhundo aur bajao" to listOf(Act.Play("Kesariya")),
        "YouTube kholo" to listOf(Act.Open(app("YouTube"))), "youtube khol do" to listOf(Act.Open(app("YouTube"))), "यूट्यूब खोलो" to listOf(Act.Open(app("YouTube"))), "व्हाट्सएप खोल दो" to listOf(Act.Open(app("WhatsApp"))), "open karo YouTube" to listOf(Act.Open(app("YouTube"))),
        "torch jala do" to listOf(Act.Torch(true)), "torch on karo" to listOf(Act.Torch(true)), "टॉर्च बंद कर दो" to listOf(Act.Torch(false)), "zara torch jala dena yaar" to listOf(Act.Torch(true)), "wifi on karo" to listOf(Act.Panel(Sheet.WIFI, true)), "bluetooth band kar dijiye" to listOf(Act.Panel(Sheet.BLUETOOTH, false)),
        "awaaz badhao" to listOf(Act.Volume(Level.UP)), "awaaz thodi kam karo" to listOf(Act.Volume(Level.DOWN)), "volume 50 percent karo" to listOf(Act.Volume(Level.SET, 50)), "brightness kam karo" to listOf(Act.Bright(Level.DOWN)), "phone silent karo" to listOf(Act.Ringer(0)),
        "neeche scroll karo" to listOf(Act.Scroll(Dir.DOWN)), "wapas jao" to listOf(Act.Hand(Press.BACK)), "home par jao" to listOf(Act.Hand(Press.HOME)), "screenshot lo" to listOf(Act.Hand(Press.SHOT)), "number 5 dabao" to listOf(Act.TapNumber(5)), "subscribe par click karo" to listOf(Act.Tap("subscribe")), "selfie lo" to listOf(Act.Shoot("selfie")),
    ))

    /** The way speech recognition writes Hindi: English words in Hindi letters as well. */
    @Test fun `as it is written down in Hindi letters`() = check(mapOf(
        "क्रोम में सर्च करो सबसे अच्छा मोबाइल बीस हजार के अंदर" to listOf(Act.Search("सबसे अच्छा मोबाइल 20000 के अंदर", Where.WEB)), "यूट्यूब में अरिजीत सिंह के गाने सर्च करो और पहला वाला चलाओ" to listOf(Act.Search("arijit singh ke gane", Where.YOUTUBE), Act.Pick("arijit singh ke gane", 1)),
        "मौसम कैसा है और टाइम क्या हुआ है" to listOf(Act.Look("weather"), Act.Tell(Fact.TIME)), "दिल्ली का तापमान बताओ" to listOf(Act.Look("weather in Delhi")), "कल का मौसम कैसा रहेगा" to listOf(Act.Look("weather tomorrow")), "पेट्रोल का दाम क्या है" to listOf(Act.Look("what is the price of petrol")),
        "प्रधानमंत्री कौन है" to listOf(Act.Look("who is the prime minister of India")), "राहुल को हैप्पी बर्थडे का मैसेज भेजो" to listOf(Act.Send(rahul, "हैप्पी बर्थडे", Via.SMS)), "राहुल को व्हाट्सएप करके बोलो कि मैं आ रहा हूं" to listOf(Act.Send(rahul, "मैं आ रहा हूं", Via.WHATSAPP)),
        "दस मिनट में मुझे याद दिलाना कि दूध लाना है" to listOf(Act.Remind(at(10, 10), "दूध लाना है", emptySet())), "मेरी लिस्ट में दूध और अंडे डालो" to listOf(Act.ListAdd(listOf("Milk", "Eggs"))), "कोई अच्छा गाना चलाओ" to listOf(Act.Media(Key.PLAY)), "एक फनी वीडियो दिखाओ" to listOf(Act.Watch("funny video")),
        "सेटिंग्स में जाओ और डार्क मोड ऑन करो" to listOf(Act.Panel(Sheet.DARK, true)), "सारे ऐप बंद कर दो" to listOf(Act.Hand(Press.CLEAR)), "सब बंद कर दो" to listOf(Act.Hand(Press.CLEAR)), "इंस्टाग्राम रील्स खोलो" to listOf(Act.Part(app("Instagram"), "reels")), "राहुल की चैट खोलो" to listOf(Act.Talk(rahul, Via.WHATSAPP)),
    ))

    @Test fun `in a shop`() {
        val shop = App("Flipkart", "flipkart"); val b = Book(apps + shop, emptyList(), emptyMap())
        fun check(s: String, want: Act) = kotlin.test.assertEquals(listOf(want), Brain(b).understand(listOf(s), now)?.steps, s)
        check("फ्लिपकार्ट पर जूते सर्च करो", Act.Search("shoes", Where.APP, shop)); check("flipkart par bachchon ke liye lal joote dhundo", Act.Search("red shoes for kids", Where.APP, shop)); check("flipkart par bees hazar ke andar mobile search karo", Act.Search("mobile under 20000", Where.APP, shop))
        check("flipkart par kurti dikhao", Act.Search("kurti", Where.APP, shop)); check("फ्लिपकार्ट पर मेरा कार्ट दिखाओ", Act.Part(shop, "cart"))
    }

    @Test fun `the second one, and away with the ad`() = check(mapOf(
        "pehli video chalao" to listOf(Act.Pick("", 1)), "doosra wala kholo" to listOf(Act.Pick("", 2)), "teesra gaana bajao" to listOf(Act.Pick("", 3)), "पहली वीडियो चलाओ" to listOf(Act.Pick("", 1)), "दूसरा वाला खोलो" to listOf(Act.Pick("", 2)),
        "ad skip karo" to listOf(Act.Skip), "ad hatao" to listOf(Act.Skip), "YouTube par Kesariya chalao aur uske baad 10 minute ka timer lagao" to listOf(Act.Watch("Kesariya", app("YouTube")), Act.Timer(600, "")),
        "pehle torch jalao phir gaana chalao" to listOf(Act.Torch(true), Act.Media(Key.PLAY)),
    ))

    @Test fun `people`() = check(mapOf(
        "mummy ko call karo" to listOf(Act.Call(mummy)), "papa ko phone lagao" to listOf(Act.Call(papa)), "राहुल को कॉल करो" to listOf(Act.Call(rahul)), "whatsapp par mummy ko video call karo" to listOf(Act.Call(mummy, Via.WHATSAPP, true)),
        "mummy ko message karo ki main late aaunga" to listOf(Act.Send(mummy, "Main late aaunga", Via.SMS)), "Rahul ko whatsapp par message bhejo ki kal milte hain" to listOf(Act.Send(rahul, "Kal milte hain", Via.WHATSAPP)), "papa ko bolo ki khana kha lena" to listOf(Act.Send(papa, "Khana kha lena", Via.SMS)),
        "मम्मी को मैसेज करो कि मैं लेट आऊंगा" to listOf(Act.Send(mummy, "मैं लेट आऊंगा", Via.SMS)), "mummy ko good morning bhejo" to listOf(Act.Send(mummy, "Good morning", Via.SMS)), "text papa ki main late hoon" to listOf(Act.Send(papa, "Main late hoon", Via.SMS)), "text mom main aa raha hoon" to listOf(Act.Send(Person("Mom", "+915"), "Main aa raha hoon", Via.SMS)),
        "mummy aur papa ko message karo ki hum aa rahe hain" to listOf(Act.Send(mummy, "Hum aa rahe hain", Via.SMS), Act.Send(papa, "Hum aa rahe hain", Via.SMS)),
    ))

    @Test fun `times`() = check(mapOf(
        "subah 7 baje ka alarm laga do" to listOf(Act.Alarm(7, 0, emptySet(), "")), "saade 7 baje ka alarm lagao" to listOf(Act.Alarm(7, 30, emptySet(), "")), "सुबह सात बजे का अलार्म लगाओ" to listOf(Act.Alarm(7, 0, emptySet(), "")), "kal subah 6 baje mujhe jaga dena" to listOf(Act.Alarm(6, 0, emptySet(), "")),
        "paanch minute ka timer lagao" to listOf(Act.Timer(300, "")), "aadhe ghante ka timer set karo" to listOf(Act.Timer(1800, "")), "dedh ghante ka timer lagao" to listOf(Act.Timer(5400, "")), "raat 9 baje mujhe dawai lena yaad dilana" to listOf(Act.Remind(at(21), "Dawai lena", emptySet())), "10 minute baad mujhe yaad dilana ki gas band karni hai" to listOf(Act.Remind(at(10, 10), "Gas band karni hai", emptySet())),
        "5 baje mummy ko call karo" to listOf(Act.At(at(17), "Call mummy")), "2 minute ke liye torch jalao" to listOf(Act.Torch(true), Act.At(at(10, 2), "Turn off the torch")), "note karo ki kal bank jaana hai" to listOf(Act.Note("Kal bank jaana hai")), "time kya hua hai" to listOf(Act.Tell(Fact.TIME)), "aaj kya tareekh hai" to listOf(Act.Tell(Fact.DATE)),
    ))

    @Test fun `music, films and questions`() = check(mapOf(
        "koi accha sa gaana chalao" to listOf(Act.Media(Key.PLAY)), "Arijit Singh ke gaane chalao" to listOf(Act.Play("Arijit Singh")), "Spotify par Kesariya chalao" to listOf(Act.Play("Kesariya", app("Spotify"))), "gaana band karo" to listOf(Act.Media(Key.PAUSE)), "agla gaana" to listOf(Act.Media(Key.NEXT)),
        "yaar Ramayan movie dekhna hai mujhe" to listOf(Act.Watch("Ramayan movie")), "YouTube par Ramayan movie chalao" to listOf(Act.Watch("Ramayan movie", app("YouTube"))), "YouTube kholo aur Arijit Singh search karo" to listOf(Act.Search("Arijit Singh", Where.YOUTUBE)),
        "Delhi ka mausam kaisa hai" to listOf(Act.Look("weather in Delhi")), "India ka pradhan mantri kaun hai" to listOf(Act.Look("who is the prime minister of India")), "France ki rajdhani kya hai" to listOf(Act.Look("what is the capital of France")), "joke sunao" to listOf(Act.Tell(Fact.JOKE)), "nacho" to listOf(Act.Do(Trick.DANCE)), "tum kaun ho" to listOf(Act.Tell(Fact.WHO)),
    ))

    @Test fun `several things in one breath`() = check(mapOf(
        "First turn on the torch, and while you're at it, play some music, then set a timer for ten minutes" to listOf(Act.Torch(true), Act.Media(Key.PLAY), Act.Timer(600, "")),
        "first open YouTube and then search for cats and after that turn the volume up" to listOf(Act.Search("cats", Where.YOUTUBE), Act.Volume(Level.UP)),
        "pehle torch jalao phir gaana bajao aur 10 minute ka timer lagao" to listOf(Act.Torch(true), Act.Media(Key.PLAY), Act.Timer(600, "")), "पहले टॉर्च जलाओ फिर गाना बजाओ" to listOf(Act.Torch(true), Act.Media(Key.PLAY)),
        "pehle YouTube kholo, uske baad mummy ko message karo ki main theek hoon aur khana kha liya, phir torch band karo" to listOf(Act.Open(app("YouTube")), Act.Send(mummy, "Main theek hoon aur khana kha liya", Via.SMS), Act.Torch(false)),
        "mummy ko message karo ki main late aaunga aur papa ko call karo" to listOf(Act.Send(mummy, "Main late aaunga", Via.SMS), Act.Call(papa)), "torch aur wifi band karo" to listOf(Act.Torch(false), Act.Panel(Sheet.WIFI, false)),
        "turn on the torch ¦ and play despacito" to listOf(Act.Torch(true), Act.Play("despacito")), "text mom that ¦ I'm running late" to listOf(Act.Send(Person("Mom", "+915"), "I'm running late", Via.SMS)), "text mom good night, sleep well" to listOf(Act.Send(Person("Mom", "+915"), "Good night, sleep well", Via.SMS)),
        "turn on the torch and then florb the wizzle" to listOf(Act.Torch(true), Act.Huh("florb the wizzle")), "open whatsapp and frobnicate the gizmo" to listOf(Act.Open(app("WhatsApp")), Act.Huh("frobnicate the gizmo")),
    ))

    @Test fun `stopping, leaving and asking back`() {
        for (s in listOf("close yourself", "shut yourself down", "shut down", "turn yourself off", "band ho jao", "khud ko band karo", "apne aap ko band kar do")) assertEquals(listOf<Act>(Act.Quit), steps(s), s)
        for (s in listOf("ruk jao", "bas karo", "stop", "cancel karo")) assertEquals(listOf<Act>(Act.Cancel), steps(s), s)
        // Half a name: asked about before anything reaches the wrong person.
        for ((yes, no) in listOf("yes" to "no", "haan" to "nahi")) {
            val b = Brain(book); assertEquals(Gap.SURE, (b.understand(listOf("call Rahool"), now)!!.steps[0] as Act.Ask).gap); assertEquals(Act.Call(rahul), b.understand(listOf(yes), now)!!.steps[0])
            b.understand(listOf("text Rahool I am late"), now); assertEquals(Act.Send(rahul, "I am late", Via.SMS), b.understand(listOf(yes), now)!!.steps[0])
            b.understand(listOf("text Rahool I am late"), now); assertEquals(Gap.PERSON, (b.understand(listOf(no), now)!!.steps[0] as Act.Ask).gap); assertEquals(Act.Send(papa, "I am late", Via.SMS), b.understand(listOf("Papa"), now)!!.steps[0])
        }
        val b = Brain(book); b.understand(listOf("mummy ko message karo"), now); assertEquals(Act.Send(mummy, "Main theek hoon", Via.SMS), b.understand(listOf("main theek hoon"), now)!!.steps[0])
    }

    @Test fun `English stays English`() {
        for (s in listOf("set a timer for ten minutes", "Set me an alarm for 7", "play a song for me", "Hey Pom, open the camera", "remind me to call the main office", "tell him or her to call me", "what is on the main road", "so what do we do now", "read me a book", "band music", "how is the weather in Paris")) assertFalse(Hindi.likely(s), s)
        for (s in listOf("torch jalao", "mummy ko call karo", "kya haal hai", "gaana bajao", "bas karo", "यह क्या है", "main theek hoon", "neeche jao")) assertTrue(Hindi.likely(s), s)
        check(mapOf("set a timer for ten minutes" to listOf(Act.Timer(600, "")), "play tum hi ho" to listOf(Act.Play("tum hi ho")), "play kal ho na ho" to listOf(Act.Play("kal ho na ho"))))
    }

    @Test fun `everyday sentences`() {
        for ((said, english) in mapOf(
            "कौन कॉल कर रहा है" to "who is calling", "किसका फोन आ रहा है" to "who is calling", "मेरा फोन रिचार्ज करो" to "recharge my phone", "कमेंट्स खोलो" to "open the comments", "वीडियो दस सेकंड आगे करो" to "forward the video by 10 seconds",
            "कल का मैच कौन जीता" to "who won the match yesterday", "कल का मौसम कैसा रहेगा" to "what's the weather tomorrow", "860 का 25 प्रतिशत कितना होता है" to "what is 25 percent of 860", "दिल्ली से मुंबई कितनी दूर है" to "how far is mumbai from delhi",
            "कल सुबह साढ़े पांच बजे का अलार्म लगाओ" to "set an alarm for tomorrow at 5:30 am", "रोज रात नौ बजे दवाई लेने की याद दिलाना" to "remind me every day at 9 pm to दवाई लेने",
            "गुड मॉर्निंग को हिंदी में क्या बोलते हैं" to "translate good morning to hindi", "राहुल को रिप्लाई करो कि मैं बिजी हूं" to "text rahul saying मैं बिजी हूं", "राहुल को टेलीग्राम पर हाय भेजो" to "message rahul on telegram saying हाय",
            "मम्मी का आखिरी मैसेज पढ़ो" to "read the last message from mummy", "कल राहुल ने क्या बोला" to "read the last message from rahul", "ज़ोमैटो से पनीर बटर मसाला ऑर्डर करो" to "order paneer butter masala from zomato", "मेरे लिए एक पिज्जा ऑर्डर करो" to "order pizza",
            "फेसबुक के नोटिफिकेशन दिखाओ" to "open notifications on facebook", "मिस्टर बीस्ट की लेटेस्ट वीडियो चलाओ" to "watch mr beast latest video", "अरिजीत सिंह का नया गाना चलाओ" to "play arijit singh new song", "आखिरी फोटो दिखाओ" to "show my last photo", "स्टोरेज कितनी बची है" to "how much storage is left",
        )) assertEquals(listOf(english), Hindi.english(said), said)
    }
    @Test fun `several wishes without a word between them`() = check(mapOf(
        "वाईफाई बंद करो ब्लूटूथ ऑन करो और फोन साइलेंट पर कर दो" to listOf(Act.Panel(Sheet.WIFI, false), Act.Panel(Sheet.BLUETOOTH, true), Act.Ringer(0)), "wifi band karo bluetooth on karo" to listOf(Act.Panel(Sheet.WIFI, false), Act.Panel(Sheet.BLUETOOTH, true)),
        "यूट्यूब खोलो लोफी म्यूजिक सर्च करो और पहली वीडियो चलाओ फिर फुल स्क्रीन कर दो" to listOf(Act.Search("लोफी म्यूजिक", Where.YOUTUBE), Act.Pick("लोफी म्यूजिक", 1), Act.Tap("full screen")),
        "पहले व्हाट्सएप पर राहुल को मैसेज करो कि मैं लेट हूं और साथ में यूट्यूब पर अरिजीत सिंह चला दो फिर सुबह छह बजे का अलार्म लगा दो" to listOf(Act.Send(rahul, "मैं लेट हूं", Via.WHATSAPP), Act.Watch("arijit singh", app("YouTube")), Act.Alarm(6, 0, emptySet(), "")),
        "इंस्टाग्राम खोलो रील्स में जाओ और तीन बार नीचे स्क्रॉल करो" to listOf(Act.Part(app("Instagram"), "reels")) + List(3) { Act.Scroll(Dir.DOWN) }, "क्रोम खोलो और आज का क्रिकेट स्कोर सर्च करो" to listOf(Act.Search("आज का क्रिकेट स्कोर", Where.WEB)),
        "राहुल को कॉल करो और स्पीकर ऑन करो" to listOf(Act.Call(rahul), Act.Wait(2), Act.Tap("speaker")), "rahul ko speaker par call karo" to listOf(Act.Call(rahul), Act.Wait(2), Act.Tap("speaker")), "मम्मी को मैसेज करो कि मैं घर पहुंच गया फिर पापा को कॉल करो" to listOf(Act.Send(mummy, "मैं घर पहुंच गया", Via.SMS), Act.Call(papa)),
        "बीस मिनट का टाइमर लगाओ और तब तक गाने चलाओ" to listOf(Act.Timer(1200, ""), Act.Media(Key.PLAY)), "rahul ko whatsapp karo ki main aa raha hoon phir papa ko bhi bhejo" to listOf(Act.Send(rahul, "Main aa raha hoon", Via.WHATSAPP), Act.Send(papa, "Main aa raha hoon", Via.WHATSAPP)),
    ))

    @Test fun `what is clear is done, what is not is asked about`() {
        check(mapOf(
            "टॉर्च जलाओ और कुछ अजीब सा करो" to listOf(Act.Torch(true), Act.Huh("कुछ अजीब सा करो")), "आज मौसम कैसा है और कल का भी बताओ" to listOf(Act.Look("weather"), Act.Look("weather tomorrow")),
            "meri awaz sun rahe ho" to listOf(Act.Chat("HEAR")), "पहले टॉर्च जलाओ और उसके साथ साथ बिलीवर गाना चलाओ फिर व्हाट्सएप खोलो" to listOf(Act.Torch(true), Act.Play("bilivar"), Act.Open(app("WhatsApp"))),
        ))
        val s = steps("mom ko call karo agar wo na uthaye to message karo ki main late hoon")!!; assertEquals(Act.Call(Person("Mom", "+915")), s[0]); assertIs<Act.Cannot>(s[1])
        // Money never leaves by itself, and a message about it is only a message.
        for (x in listOf("राहुल को 500 रुपये भेजो", "राहुल को पांच सौ रुपये ट्रांसफर करो", "pay 500 rupees to rahul", "pay rahul 500", "send 500 rupees to rahul", "pay the electricity bill")) assertIs<Act.Cannot>(steps(x)!!.single(), x)
        val gpay = App("PhonePe", "phonepe"); assertEquals(Act.Open(gpay), Brain(Book(apps + gpay, book.people)).understand(listOf("pay 500 rupees to rahul"), now)!!.steps[0])
        check(mapOf("send rahul a message that I sent 500 rupees" to listOf(Act.Send(rahul, "I sent 500 rupees", Via.SMS))))
    }

    @Test fun `letters`() = assertEquals(listOf("kholo", "karo", "namaste", "rahul", "mausam", "subah", "youtube"), listOf("खोलो", "करो", "नमस्ते", "राहुल", "मौसम", "सुबह", "यूट्यूब").map(Hindi::roman))
}
