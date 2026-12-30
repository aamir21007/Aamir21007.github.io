package dolls.brain

import java.time.LocalDateTime

/**
 * Hindi, in its own letters or spelled the way people type it ("mummy ko call karo"), put into the plain English
 * that [Grammar] understands. What goes into a message or a note stays exactly as it was said.
 *
 * First the words are brought into one spelling ([words]), then [rules] turn a clause into an English command.
 * To teach it something new, add a line to [rules]; `karo` there stands for karo, kar do, kar dena, kijiye …
 */
object Hindi {
    // ---- Letters -------------------------------------------------------------------------------------

    private val CONS = mapOf('क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n", 'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n", 'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l")
    private val DOTTED = mapOf("क" to "q", "ख" to "kh", "ग" to "g", "ज" to "z", "ड" to "r", "ढ" to "rh", "फ" to "f")
    private val VOWELS = mapOf('अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e", 'ऋ' to "ri", 'ऎ' to "e", 'ऒ' to "o")
    private val SIGNS = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e", 'ृ' to "ri")
    fun devanagari(s: String) = s.any { it in 'ऀ'..'ॿ' }

    /** English words the way Hindi speech recognition writes them. */
    private val LOANS = """
        यूट्यूब youtube|यूटयूब youtube|व्हाट्सएप whatsapp|व्हाट्सऐप whatsapp|व्हाट्सप्प whatsapp|वॉट्सऐप whatsapp|वॉट्सएप whatsapp|वाट्सएप whatsapp|व्हाट्सअप whatsapp|वाट्सअप whatsapp|व्हाट्सेप whatsapp|मैसेज message|मेसेज message|मैसेजेस messages|संदेश message|एसएमएस sms|अलार्म alarm|टॉर्च torch|टार्च torch|फ्लैशलाइट flashlight|गूगल google|मैप map|मैप्स maps|इंस्टाग्राम instagram|इंस्टा instagram|फेसबुक facebook|स्पॉटिफाई spotify|स्पॉटिफ़ाई spotify|नेटफ्लिक्स netflix|हॉटस्टार hotstar|जियो jio|अमेज़न amazon|अमेजन amazon|फ्लिपकार्ट flipkart|पेटीएम paytm|फोनपे phonepe|फ़ोनपे phonepe|टेलीग्राम telegram|स्नैपचैट snapchat|ट्विटर twitter|क्रोम chrome|जीमेल gmail|ईमेल email|मेल mail
        कैमरा camera|फोटो photo|फ़ोटो photo|वीडियो video|विडियो video|म्यूजिक music|म्यूज़िक music|सॉन्ग song|सॉन्ग्स songs|टाइमर timer|वॉल्यूम volume|वोल्यूम volume|स्क्रीन screen|स्क्रीनशॉट screenshot|सेटिंग setting|सेटिंग्स settings|वाईफाई wifi|वाई-फाई wifi|वाइफाई wifi|ब्लूटूथ bluetooth|बैटरी battery|कॉल call|काल call|फोन phone|फ़ोन phone|सेल्फी selfie|मिनट minute|सेकंड second|सेकेंड second|लाइट light|मोड mode|साइलेंट silent|वाइब्रेट vibrate|नोट note|नोट्स notes|लिस्ट list|ब्राइटनेस brightness|प्ले play|स्टोर store|सर्च search|ओपन open|क्लोज close|क्लोज़ close|स्टार्ट start|स्टॉप stop|नेक्स्ट next|ऑन on|ऑफ off|ऑफ़ off|सेट set|डांस dance|जोक joke|बैक back|होम home|ऐप app|एप app|ऐप्स apps|टाइप type|टैप tap|क्लिक click|प्रेस press|स्क्रॉल scroll|डाउनलोड download|इंस्टॉल install|डेटा data|डाटा data|इंटरनेट internet|नेट net|हॉटस्पॉट hotspot|लोकेशन location|न्यूज़ news|न्यूज news|मूवी movie|फिल्म film|नंबर number|बटन button|रिमाइंडर reminder|नोटिफिकेशन notification|कैलेंडर calendar|कैलकुलेटर calculator|गैलरी gallery|गेम game|हेलो hello|हैलो hello|हाय hi|हे hey|ओके ok|प्लीज please|प्लीज़ please|थैंक्यू thanks|थैंक you|सॉरी sorry|गुड good|मॉर्निंग morning|नाइट night|बाय bye|रिकॉर्ड record|कैंसल cancel|कैंसिल cancel|म्यूट mute|फुल full|पॉज pause|परसेंट percent|प्रतिशत percent|टाइम time|डेट date|ऑनलाइन online|पिज़्ज़ा pizza|पिज्जा pizza|मम्मी mummy|पापा papa|एटीएम atm|हॉस्पिटल hospital|रेस्टोरेंट restaurant|होटल hotel|पेट्रोल petrol|पंप pump|क्रिकेट cricket|स्कोर score|मैच match|सब्सक्राइब subscribe|लाइक like|शेयर share|सेंड send|ऐड add|एड add|लॉक lock|कम kam
        ट्रांसफर transfer|ट्रान्सफर transfer|पेमेंट payment|रिप्लाई reply|रिप्लाय reply|रीप्लाई reply|रिचार्ज recharge|रीचार्ज recharge|ज़ोमैटो zomato|जोमैटो zomato|जोमाटो zomato|ज़ोमाटो zomato|स्विगी swiggy|ब्लिंकिट blinkit|ज़ेप्टो zepto|जेप्टो zepto|उबर uber|ऊबर uber|ओला ola|रैपिडो rapido|रीस्टार्ट restart|रिस्टार्ट restart|रीबूट reboot|स्विच switch|स्टोरेज storage|स्पेस space|मेमोरी memory|कमेंट comment|कमेंट्स comments|कॉमेंट comment|वॉलपेपर wallpaper|वालपेपर wallpaper|आईफोन iphone|आइफोन iphone|आईफ़ोन iphone|सैमसंग samsung|सैमसंग्स samsung|वनप्लस oneplus|रेडमी redmi|शाओमी xiaomi|रियलमी realme|ओप्पो oppo|वीवो vivo|मोटोरोला motorola|मिस्टर mr|बीस्ट beast|लेटेस्ट latest|न्यू new|रोज roz|रोज़ roz|रोजाना rozana|रोज़ाना rozana|साढ़े saadhe|साढे saadhe|साढ़े saadhe|डेढ़ dedh|डेढ dedh|डेढ़ dedh|ढाई dhai|ढ़ाई dhai|पौने paune|सवा sava|टेलीग्राम telegram|टेलिग्राम telegram|स्नैपचैट snapchat|फेसबुक facebook|मैसेंजर messenger|ट्विटर twitter|सिग्नल signal|प्रतिशत percent|परसेंट percent|पर्सेंट percent|पनीर paneer|बटर butter|मसाला masala|पिज़्ज़ा pizza|पिज्जा pizza|पिज़्जा pizza|बर्गर burger|बिरयानी biryani|चिकन chicken|कॉफी coffee|कॉफ़ी coffee|टैक्सी taxi|कैब cab|ऑटो auto|जापानी japanese|फ्रेंच french|जर्मन german|स्पेनिश spanish|इंग्लिश english|अंग्रेजी english|अंग्रेज़ी english|हिंदी hindi|हिन्दी hindi|उर्दू urdu|पंजाबी punjabi|मराठी marathi|गुजराती gujarati|तमिल tamil|तेलुगु telugu|बंगाली bengali|में mein|मे mein|मैं main|सिंह singh|हेडफोन headphone|हेडफोन्स headphones|हेडफ़ोन headphone|इयरफोन earphones|ईयरफोन earphones|इयरफोन्स earphones|ईयरफोन्स earphones|इयरबड्स earbuds|ईयरबड्स earbuds|चार्जर charger|मोबाइल mobile|मोबाईल mobile|लैपटॉप laptop|कंप्यूटर computer|कम्प्यूटर computer|टैबलेट tablet|स्पीकर speaker|स्मार्ट smart|वॉच watch|टीवी tv|कवर cover|केबल cable|पावर power|बैंक bank|माउस mouse|कीबोर्ड keyboard
        शर्ट shirt|टी-शर्ट t-shirt|टीशर्ट t-shirt|जींस jeans|जीन्स jeans|ड्रेस dress|बैग bag|शूज shoes|शूज़ shoes|ऑर्डर order|कार्ट cart|प्राइस price|ऑफर offer|ऑफ़र offer|सेल sale|डिस्काउंट discount|डिलीवरी delivery|शॉपिंग shopping|फ्री free|बुक book|टिकट ticket|ट्रेन train|फ्लाइट flight|कैब cab|टैक्सी taxi|बाइक bike|डॉक्टर doctor|जिम gym
        ट्रेलर trailer|टीजर teaser|टीज़र teaser|एपिसोड episode|सीजन season|सीज़न season|सीरीज series|सीरीज़ series|वेब web|चैनल channel|लाइव live|शॉर्ट short|शॉर्ट्स shorts|रील reel|रील्स reels|स्टोरी story|स्टोरीज stories|स्टेटस status|रीमिक्स remix|लोफी lofi|लो-फाई lofi|लोफाई lofi|डीजे dj|प्लेलिस्ट playlist|एल्बम album|वीडियोज videos|वीडियोस videos|फनी funny|कॉमेडी comedy|हॉरर horror|एक्शन action|रोमांटिक romantic|सैड sad|पार्टी party|ओल्ड old|न्यू new|लेटेस्ट latest|बेस्ट best|टॉप top|हिट hit|हिट्स hits|हिंदी hindi|हिन्दी hindi|इंग्लिश english|पंजाबी punjabi|भोजपुरी bhojpuri|बॉलीवुड bollywood|हॉलीवुड hollywood|कार्टून cartoon|शो show
        पोस्ट post|कमेंट comment|फॉलो follow|प्रोफाइल profile|प्रोफ़ाइल profile|चैट chat|चैट्स chats|ग्रुप group|रिप्लाई reply|फॉरवर्ड forward|वॉइस voice|वॉयस voice|डिलीट delete|सेलेक्ट select|सिलेक्ट select|कॉपी copy|पेस्ट paste|कट cut|सेव save|एडिट edit|अपलोड upload|अपडेट update|रिफ्रेश refresh|ज़ूम zoom|जूम zoom|स्वाइप swipe|स्लाइड slide|चेक check|कनेक्ट connect|रीस्टार्ट restart|स्विच switch|डार्क dark|नॉर्मल normal|सबटाइटल subtitles|सबटाइटल्स subtitles|कैप्शन captions|मैक्सिमम maximum|मिनिमम minimum
        स्कूल school|कॉलेज college|ऑफिस office|ऑफ़िस office|स्टेशन station|एयरपोर्ट airport|मार्केट market|मॉल mall|पार्क park|कैफे cafe|पिज्ज़ा pizza|बर्गर burger|कॉफी coffee|कॉफ़ी coffee|केक cake|सैंडविच sandwich
        हैप्पी happy|हैपी happy|बर्थडे birthday|एनिवर्सरी anniversary|मीटिंग meeting|क्लास class|एग्जाम exam|एग्ज़ाम exam|रिजल्ट result|रिज़ल्ट result|प्रॉब्लम problem|पासवर्ड password|कोड code|वेदर weather|टेंपरेचर temperature|टेम्परेचर temperature|फुटबॉल football|आईपीएल ipl|इंडिया india|दिल्ली delhi|कोलकाता kolkata|कलकत्ता kolkata|बेंगलुरु bengaluru|बैंगलोर bangalore|चेन्नई chennai|हैदराबाद hyderabad|लखनऊ lucknow|जयपुर jaipur|पुणे pune|मुंबई mumbai|मुम्बई mumbai|अहमदाबाद ahmedabad|कानपुर kanpur|चंडीगढ़ chandigarh|भोपाल bhopal|इंदौर indore|पटना patna|आगरा agra|नोएडा noida|गुरुग्राम gurugram|गुड़गांव gurgaon
        राष्ट्रपति rashtrapati|आ aa|नहीं nahi|नही nahi|हूं hoon|हूँ hoon|बोर bore|मुख्यमंत्री mukhyamantri|राजधानी rajdhani|ताजमहल taj mahal|डायरेक्ट direct|ऑर्डर्स orders|डाउनलोड्स downloads|सब्सक्रिप्शन subscriptions|सब्सक्रिप्शंस subscriptions|हिस्ट्री history|विशलिस्ट wishlist|वॉचलिस्ट watchlist|लाइब्रेरी library|प्रोफाइल्स profiles|अकाउंट account|अकाउण्ट account|मीशो meesho|मिंत्रा myntra|मिन्त्रा myntra|अजियो ajio|ब्लिंकिट blinkit|जेप्टो zepto|ज़ेप्टो zepto|स्विगी swiggy|जोमैटो zomato|ज़ोमैटो zomato|ओला ola|उबर uber|रैपिडो rapido|ट्रूकॉलर truecaller|सोनी sony|प्राइम prime|सावन saavn|लिंक्डइन linkedin|पिंटरेस्ट pinterest|मैसेंजर messenger|कॉन्टैक्ट contact|कॉन्टैक्ट्स contacts|कांटेक्ट contact|ड्राइव drive|डायलर dialer|फाइल file|फाइल्स files|गैलेरी gallery
    """.trimIndent().split('|', '\n').map { it.trim() }.filter { it.isNotEmpty() }.associate { it.substringBefore(' ') to it.substringAfter(' ') }

    /** Hindi letters in Latin ones, the way people type them. Everything else stays as it is. */
    fun roman(text: String): String = if (!devanagari(text)) text else text.split(' ').joinToString(" ") { w -> if (devanagari(w)) LOANS[w.trim { !it.isLetterOrDigit() && it !in SIGNS && it != '्' && it != 'ं' && it != 'ँ' && it != '़' }] ?: letters(w) else w }
    private fun letters(w: String): String {
        class S(val c: String, var v: String, val fixed: Boolean, val head: Boolean)
        val out = ArrayList<S>(); var i = 0; var rest = ""
        val s = java.text.Normalizer.normalize(w, java.text.Normalizer.Form.NFD)
        while (i < s.length) {
            val c = s[i]; when {
                c in CONS -> { var l = CONS.getValue(c); if (i + 1 < s.length && s[i + 1] == '़') { l = DOTTED[c.toString()] ?: l; i++ }; val n = s.getOrNull(i + 1); if (n == '्') { out += S(l, "", true, false); i++ } else if (n != null && n in SIGNS) { out += S(l, SIGNS.getValue(n), true, false); i++ } else out += S(l, "a", false, false) }
                c in VOWELS -> out += S("", VOWELS.getValue(c), true, true)
                c == 'ं' || c == 'ँ' -> out += S(if (s.getOrNull(i + 1) in setOf('प', 'ब', 'म', 'भ', 'फ')) "m" else "n", "", true, false)
                c == 'ः' -> {}
                c in '०'..'९' -> out += S(('0' + (c - '०')).toString(), "", true, false)
                c == '।' -> rest = "."
                else -> out += S(c.toString(), "", true, false)
            }; i++
        }
        // The silent "a": at the end of a word, and between two syllables that carry their own vowel.
        val spoken = out.filter { it.c.isNotEmpty() || it.v.isNotEmpty() }; if (spoken.size > 1 && !spoken.last().fixed) spoken.last().v = ""
        for (k in spoken.size - 2 downTo 1) if (!spoken[k].fixed && spoken[k].v == "a" && spoken[k + 1].v.isNotEmpty() && spoken[k - 1].v.isNotEmpty() && spoken[k + 1].c.isNotEmpty()) spoken[k].v = ""
        return spoken.joinToString("") { it.c + it.v } + rest
    }

    // ---- One spelling --------------------------------------------------------------------------------

    /** Kholo, kholoo and khollo are the same word; so are zyada and jyaada. */
    private fun key(w: String) = w.lowercase().replace("chh", "ch").replace("chch", "ch").replace("aa", "a").replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u").replace("ph", "f").replace('w', 'v').replace('z', 'j').replace('q', 'k').replace(Regex("(.)\\1"), "$1")

    /** Root to the forms that are not simply built from it. Every form also takes "do", "dena", "dijiye" … behind it. */
    private val VERBS = listOf(
        "karo" to "kar karo karna karni karne kariye kariyega kijiye kijie kijiyega kardo karde kardena kardijiye kr kro krdo krde krna karke karein", "kholo" to "khol kholo kholna kholni kholiye kholdo kholde khul", "bhejo" to "bhej bhejo bhejna bhejni bhejiye bhejdo bhejde send",
        "chalao" to "chala chalao chalana chalani chalaiye chalado chalade chalwao", "bajao" to "baja bajao bajana bajaiye bajado bajade", "lagao" to "laga lagao lagana lagani lagaiye lagado lagade lagwao", "jalao" to "jala jalao jalana jalaiye jalado jalade", "bujhao" to "bujha bujhao bujhana bujhaiye bujhado bujhade",
        "batao" to "bata batao batana bataiye batado batade btao bta btana batlao", "bolo" to "bol bolo bolna boliye boldo bolde keh kaho kehna kahna kehdo kehde kahiye", "dikhao" to "dikha dikhao dikhana dikhaiye dikhado dikhade dikhlao", "sunao" to "suna sunao sunana sunaiye sunado sunade",
        "dhundo" to "dhundh dhoond dhoondh dhundo dhoondo dhundho dhoondho dhundhna dhoondna dhundna dhundhiye khoj khojo khojna talash", "likho" to "likh likho likhna likhiye likhdo likhde likhkar likhke", "padho" to "padh padho padhna padhiye padhdo parho parh padhkar", "roko" to "rok roko rokna rokiye rokdo rokde",
        "hatao" to "hata hatao hatana hataiye hatado hatade nikalo nikaal nikal", "badhao" to "badha badhao badhana badhaiye badhado barhao barha badhado", "ghatao" to "ghata ghatao ghatana ghataiye ghatado", "dabao" to "daba dabao dabana dabaiye dabado", "khincho" to "khinch kheench khincho kheencho khichna khicho kheechna khich kheech kheecho",
        "banao" to "bana banao banana banaiye banado bnao", "dalo" to "dal daal dalo daalo dalna daalna daliye daldo jodo jod", "jagao" to "jaga jagao jagana jagaiye jagado jagade uthao utha uthana uthado", "rakho" to "rakh rakho rakhna rakhiye", "dilao" to "dila dilao dilana dilaiye dilado dilana", "bulao" to "bula bulao bulana bulaiye bulado",
    ).flatMap { (r, f) -> f.split(' ').map { key(it) to r } }.toMap()
    private val HELPERS = setOf("do", "de", "dena", "dedo", "dijiye", "dijie", "dijiyega", "lo", "le", "lena", "lijiye", "lijiyega", "dijiega", "dein", "dou").map(::key).toSet()
    private val AFTER = setOf("na", "zara", "yaar", "yar", "please", "pls", "plz", "jaldi", "abhi", "toh", "bhai", "ji", "naa").map(::key).toSet()
    /** Little words, brought into one spelling. */
    private val SMALL = listOf(
        "ko" to "ko koh", "par" to "par pe pr per pay", "mein" to "mein me mei mai men", "hai" to "hai h he hain hei hy hae", "kya" to "kya kyaa kia", "mujhe" to "mujhe mujhko mujhey mereko hume hamein humko hamen mjhe", "aur" to "aur or our", "phir" to "phir fir phr", "band" to "band bandh bund", "gaana" to "gaana gana ganna gaane gane gaanaa",
        "awaaz" to "awaaz awaz avaaz aawaz awaj aavaj", "neeche" to "neeche niche nichay neechay", "upar" to "upar uper oopar upr", "wapas" to "wapas vapas waapas vapis wapis", "peeche" to "peeche piche pichhe", "subah" to "subah subha subeh suba savere sawere", "shaam" to "shaam sham saam", "raat" to "raat rat raath", "dopahar" to "dopahar dopaher dupahar dopehar", "baje" to "baje bje bajay",
        "ghante" to "ghante ghanta ghanto ghantay ghnte ghantaa", "kal" to "kal kl", "aaj" to "aaj aj", "yaad" to "yaad yad", "chalu" to "chalu chaalu shuru shuroo suru", "kitna" to "kitna kitni kitne ktna", "kaisa" to "kaisa kaisi kaise kesa kese kesi", "kaun" to "kaun kon koun", "kahan" to "kahan kaha kahaan khan kidhar", "kab" to "kab kb", "khud" to "khud khudko", "mera" to "mera meri mere", "tum" to "tum tu", "pehle" to "pehle pahle pehley pahley", "pehla" to "pehla pehli pahla pahli pehela pahala pahali", "doosra" to "doosra dusra doosri dusri doosre dusre doosara doosari dusara", "teesra" to "teesra tisra teesri tisri teesre teesara teesari", "chautha" to "chautha chauthi choutha chouthi", "paanchva" to "paanchva panchva paanchvi panchvi panchwa paanchvan", "aakhri" to "aakhri akhri aakhiri akhiri aakhiree", "tareekh" to "tareekh tarikh tareek", "liye" to "liye liyay lie", "uske" to "uske usky", "saath" to "saath sath", "bas" to "bas bus bss", "nahi" to "nahi nahin nai nhi nahee", "haan" to "haan han haa haanji",
        "whatsapp" to "whatsapp watsapp whatsaap whatsap vatsap vhatsap vhatsep whatsup", "message" to "message msg massage mesej messege messaj mesage", "phone" to "phone fone fon", "ke" to "ke k", "kam" to "kam kum", "zyada" to "zyada jyada jada zada ziada", "ruko" to "ruko ruk rukna rukiye rukjao", "jao" to "jao ja jaao jaiye jana jaana jaani chalo chale chal", "aao" to "aao aa aaja aajao aana ana aaiye ajao", "batti" to "batti", "thik" to "theek thik tik thk", "chup" to "chup choop", "wala" to "wala waala vala", "wali" to "wali waali vali", "wale" to "wale waale vale", "agla" to "agla agli agle", "pichla" to "pichla pichli pichhla", "koi" to "koi", "kuch" to "kuch kuchh kch",
        "nacho" to "nacho naacho nach naach nachna", "gao" to "gao gaao", "baith" to "baith baitho baithiye beth", "utho" to "utho uth uthiye jaago jago jaag", "so" to "so soja sojao sona", "raho" to "raho rahna rehna", "ho" to "ho", "dekhna" to "dekhna dekhni dekhne dekhu dekhun dekhenge", "sunna" to "sunna sunni sunne", "percent" to "percent pratishat prtishat",
    ).flatMap { (r, f) -> f.split(' ').map { key(it) to r } }.toMap()

    private val ORDER = mapOf("pehla" to "first", "first" to "first", "doosra" to "second", "second" to "second", "teesra" to "third", "third" to "third", "chautha" to "fourth", "paanchva" to "fifth", "aakhri" to "last", "last" to "last")
    /** Any of these, and the sentence may well be Hindi. */
    private val SIGNALS = VERBS.values.toSet() + setOf("ko", "hai", "mujhe", "kya", "par", "mein", "phir", "ke", "kaun", "kahan", "kab", "kaisa", "kitna", "band", "wapas", "neeche", "upar", "peeche", "ruko", "bas", "jao", "aao", "chup", "nacho", "utho", "baith", "gaana", "awaaz", "yaad", "khud", "agla", "pichla", "thik", "nahi", "haan", "chalu", "rasta", "mausam", "namaste", "shukriya", "dhanyavad", "chutkula", "khabar", "tumhara", "dobara", "alvida", "dekhna", "sunna", "shabash", "gao", "batti", "mera", "ki", "ka", "main", "hoon", "tum", "lo", "lelo", "le", "ek", "koi", "kuch", "sabhi", "saari", "saare", "tareekh", "barish", "roz", "ghar", "aaj", "kal", "aap", "pehle", "bajay", "baje", "kam", "ghante", "namaskar", "maaf", "badhiya", "pranam")

    /** The words as they were said, next to the one spelling the rules are written in. */
    private fun words(raw: String): List<Pair<String, String>> {
        val said = raw.replace("¦", " ¦ ").replace(Regex("\\bwhats app\\b", RegexOption.IGNORE_CASE), "WhatsApp").replace(Regex("([,;।])"), " $1 ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = ArrayList<Pair<String, String>>(); var i = 0
        while (i < said.size) {
            val w = said[i]; if (w in setOf(",", ";", "¦", "।")) { out += w to "¦"; i++; continue }
            val plain = roman(w).lowercase().trim { !(it.isLetterOrDigit() || it == '%') }.replace("'", "").let { if (it.any(Char::isDigit)) it else it.replace(".", "") }; if (plain.isEmpty()) { i++; continue }
            // "App" and "aap" would be the same word otherwise.
            if (plain in EXACT) { out += w to EXACT.getValue(plain); i++; continue }
            val k = key(plain); val verb = VERBS[k]
            if (verb != null && !(k == "bhai")) {
                var j = i + 1; while (j < said.size) { val n = key(roman(said[j]).lowercase().trim { !it.isLetterOrDigit() }); if (n in HELPERS && !(n == "do" && j + 1 < said.size && unit(said[j + 1])) || n in AFTER) j++ else break }
                out += said.subList(i, j).joinToString(" ") to verb; i = j; continue
            }
            out += w to (SMALL[k] ?: if (devanagari(w)) USUAL.word(plain) else plain); i++
        }
        return out
    }
    private val EXACT = mapOf("app" to "app", "apps" to "apps", "aap" to "aap", "ap" to "aap", "back" to "back", "buck" to "back", "her" to "her", "pay" to "pay", "his" to "his", "him" to "him", "to" to "to", "may" to "may", "men" to "men", "hey" to "hey", "a" to "a", "i" to "i", "so" to "so", "on" to "on", "do" to "do", "due" to "due", "the" to "the", "see" to "see", "say" to "say", "die" to "die")
    private fun unit(w: String) = key(roman(w).lowercase()) in setOf("minute", "minat", "second", "sekand", "ghante", "ghanta", "baje", "din", "min", "mint")

    /** Whether [raw] is worth trying in Hindi before English. */
    fun likely(raw: String): Boolean {
        if (devanagari(raw)) return true
        val hits = words(raw).filter { it.second in SIGNALS }.map { it.first.lowercase().trim { c -> !c.isLetter() } }
        return hits.any { it !in ENGLISH }
    }
    /** English words that would pass for Hindi ones. */
    private val ENGLISH = "me he or our per par her may men main ha bus back so do on hi ho to pay pe ban band gem bad rat lag late bat sun kept kr ring send play open close call stop start tap lock our ours us is in am at as an it bond bund hum him ham jade tune gun gone ganna gain game dance home sham rate rut both kill kick kit chill chat china cool pool jam jar per pair pare hair hay khan done don down kia core care ko ke ki le len lend lean near new now know no nah nahi mere mary mero mera tik tick phir fir fur far for four sell pic pick talk took took tab tub".split(' ').toSet() - setOf("ko", "ki", "ke", "nahi", "mera", "phir", "ganna", "kia")

    // ---- Times and numbers ---------------------------------------------------------------------------

    private val NUM = "shunya ek do teen char paanch chhe saat aath nau das gyarah barah terah chaudah pandrah solah satrah atharah unnis bees ikkis bais teis chaubis pachis chhabbis sattais atthais untis tees".split(' ').mapIndexed { i, w -> key(w) to i }.toMap() +
        mapOf("tin" to 3, "chaar" to 4, "panch" to 5, "che" to 6, "chah" to 6, "cha" to 6, "chai" to 6, "cheh" to 6, "nou" to 9, "dus" to 10, "gyara" to 11, "bara" to 12, "tera" to 13, "chauda" to 14, "pandra" to 15, "sola" to 16, "pachees" to 25, "paintis" to 35, "chalis" to 40, "chalees" to 40, "paintalis" to 45, "pachas" to 50, "pachaas" to 50, "pachpan" to 55, "saath" to 60, "sattar" to 70, "assi" to 80, "nabbe" to 90, "sau" to 100).mapKeys { key(it.key) }
    private fun number(w: String): Int? = w.toIntOrNull() ?: NUM[key(w)]
    private val DAYS = mapOf("somvar" to "monday", "mangalvar" to "tuesday", "budhvar" to "wednesday", "guruvar" to "thursday", "brihaspativar" to "thursday", "shukravar" to "friday", "shanivar" to "saturday", "ravivar" to "sunday", "itvar" to "sunday", "monday" to "monday", "tuesday" to "tuesday", "wednesday" to "wednesday", "thursday" to "thursday", "friday" to "friday", "saturday" to "saturday", "sunday" to "sunday", "somwar" to "monday", "mangalwar" to "tuesday", "budhwar" to "wednesday", "guruwar" to "thursday", "shukrawar" to "friday", "shaniwar" to "saturday", "raviwar" to "sunday", "itwar" to "sunday").mapKeys { key(it.key) }

    /** "Ek ghanta bees minute", "dedh ghante": how long, in English, and how many words that takes. */
    private fun span(w: List<String>, from: Int): Pair<String, Int>? {
        var i = from; val out = ArrayList<String>()
        while (i < w.size) {
            var half = ""; var j = i
            when (w[j]) { "aadha", "aadhe", "adha", "adhe" -> { val u = w.getOrNull(j + 1); if (u == "ghante") { out += "30 minutes"; i = j + 2; continue }; if (u == "minute") { out += "30 seconds"; i = j + 2; continue }; break }
                "dedh", "derh" -> { if (w.getOrNull(j + 1) == "ghante") { out += "1 hour 30 minutes"; i = j + 2; continue }; if (w.getOrNull(j + 1) == "minute") { out += "90 seconds"; i = j + 2; continue }; break }
                "dhai", "dhaai" -> { if (w.getOrNull(j + 1) == "ghante") { out += "2 hours 30 minutes"; i = j + 2; continue }; if (w.getOrNull(j + 1) == "minute") { out += "150 seconds"; i = j + 2; continue }; break }
                "saade", "sade", "saadhe", "sadhe" -> { half = " 30 minutes"; j++ } }
            val n = w.getOrNull(j)?.let(::number) ?: break; val u = when (w.getOrNull(j + 1)) { "second", "seconds", "sec", "sekand" -> "second"; "minute", "minutes", "min", "mins", "mint", "minat" -> "minute"; "ghante", "hour", "hours" -> "hour"; "din", "day", "days" -> "day"; else -> break }
            out += "$n $u${if (n == 1) "" else "s"}" + if (u == "hour") half else ""; i = j + 2; if (w.getOrNull(i) == "aur" && w.getOrNull(i + 1)?.let(::number) != null) i++
        }
        return if (out.isEmpty()) null else out.joinToString(" ") to i - from
    }

    private class Time(val from: Int, val to: Int, val say: String, val span: Boolean)
    /** "Kal" is yesterday as well as tomorrow. These say which. */
    private val PAST = setOf("jeeta", "jita", "jeeti", "jiti", "tha", "thi", "hua", "hui", "gaya", "gayi", "aaya", "aayi", "ne")
    /** The first moment that is named in the clause: where it stands, and what it is in English. */
    private fun time(w: List<String>): Time? {
        for (i in w.indices) {
            span(w, i)?.let { (s, n) -> var j = i + n; if (w.getOrNull(j) == "ke" && w.getOrNull(j + 1) in setOf("baad", "bad")) j++
                return if (w.getOrNull(j) in setOf("baad", "bad", "mein", "later")) Time(i, j + 1, "in $s", false) else Time(i, i + n, s, true) }
            var j = i; var every = false; var day = ""; var part = ""; var clock = ""
            fun glue() { while (j > i && w.getOrNull(j) in setOf("ko", "ke", "ki", "mein", "ka") && w.getOrNull(j + 1)?.let { it in PARTS || number(it) != null || it in HALVES } == true) j++ }
            if (key(w[j]) == "roj" || key(w[j]) == "rojana" || w[j] == "daily") { every = true; day = "every day"; j++ } else if (w[j] == "har" || w[j] == "every") { val d = w.getOrNull(j + 1)?.let { DAYS[key(it)] }; if (d != null) { day = "every $d"; j += 2; every = true } else if (w.getOrNull(j + 1) in setOf("roz", "din", "day")) { day = "every day"; j += 2; every = true } else if (w.getOrNull(j + 1) in PARTS) { day = "every day"; j++; every = true } }
            else if (w[j] == "aaj") { day = "today"; j++ } else if (w[j] == "kal" && w.none { it in PAST }) { day = "tomorrow"; j++ } else if (key(w[j]) in setOf("parson", "parso")) { day = "the day after tomorrow"; j++ } else DAYS[key(w[j])]?.let { day = "on $it"; j++ }
            glue(); if (w.getOrNull(j) in PARTS) { part = w[j]; j++; glue() }
            var half = 0; if (w.getOrNull(j) in HALVES && w.getOrNull(j + 1)?.let { number(it) != null || it == "baje" } != false) { half = HALVES.getValue(w[j]); j++ }
            val t = w.getOrNull(j).orEmpty(); val hm = Regex("(\\d{1,2})[:.](\\d{2})").matchEntire(t); val n = hm?.groupValues?.get(1)?.toInt() ?: number(t)
            if (half == 200) { if (w.getOrNull(j) == "baje") { clock = at(1, 30, part); j++ } } else if (half == 300) { if (w.getOrNull(j) == "baje") { clock = at(2, 30, part); j++ } }
            else if (n != null && n in 0..23 && (w.getOrNull(j + 1) == "baje" || part.isNotEmpty() && (day.isNotEmpty() || j + 1 == w.size || hm != null) || hm != null || w.getOrNull(j + 1) in setOf("am", "pm") && (day.isNotEmpty() || part.isNotEmpty()))) {
                var h = n; var m = hm?.groupValues?.get(2)?.toInt() ?: 0; when (half) { 30 -> m = 30; 15 -> m = 15; -15 -> { h = (n + 23) % 24; if (h == 0 && n == 1) h = 12; m = 45 } }
                j++; if (w.getOrNull(j) == "baje") { j++; w.getOrNull(j)?.let(::number)?.takeIf { it in 1..59 && w.getOrNull(j + 1) == "minute" }?.let { m = it; j += 2 } }
                val half2 = w.getOrNull(j)?.takeIf { it == "am" || it == "pm" }; if (half2 != null) j++
                clock = if (half2 != null) "$h:${m.toString().padStart(2, '0')} $half2" else at(h, m, part)
            } else if (half != 0) continue
            if (day.isEmpty() && part.isEmpty() && clock.isEmpty()) continue
            // "Kal" can also be part of a name or a song; alone it only counts at the edge of a sentence.
            val say = if (clock.isNotEmpty()) listOf(day, "at $clock").filter { it.isNotEmpty() }.joinToString(" ") else when { part.isEmpty() -> day; day == "today" && part == "raat" -> "tonight"; day == "today" || day.isEmpty() -> if (part == "raat") "tonight" else "this " + PARTS.getValue(part); every -> "$day in the ${PARTS.getValue(part)}"; else -> "$day ${PARTS.getValue(part)}" }
            if (w.getOrNull(j) == "ko" || w.getOrNull(j) == "tak" && false) j++
            return Time(i, j, say, false)
        }
        return null
    }
    private val PARTS = mapOf("subah" to "morning", "dopahar" to "afternoon", "shaam" to "evening", "raat" to "night")
    private val HALVES = mapOf("saade" to 30, "sade" to 30, "saadhe" to 30, "sadhe" to 30, "sava" to 15, "sawa" to 15, "savaa" to 15, "paune" to -15, "pone" to -15, "dedh" to 200, "derh" to 200, "dhai" to 300, "dhaai" to 300)
    private fun at(h: Int, m: Int, part: String): String {
        val s = when { h > 12 -> ""; part == "subah" -> "am"; part == "dopahar" -> if (h in 10..11) "am" else "pm"; part == "shaam" -> "pm"; part == "raat" -> if (h == 12 || h in 1..4) "am" else "pm"; else -> "" }
        return "$h${if (m == 0) (if (s.isEmpty() && h > 12) ":00" else "") else ":" + m.toString().padStart(2, '0')} $s".trim()
    }

    // ---- Clauses -------------------------------------------------------------------------------------

    private class Rule(val texts: List<String>, val strong: Boolean, val say: (Found) -> String?) { /** No free words in it: what it says cannot hide a time. */ val bare = texts.none { '{' in it }; val patterns = texts.map(::Pattern) }
    private val rules = ArrayList<Rule>()
    private fun rule(vararg p: String, strong: Boolean = true, say: (Found) -> String?) { rules += Rule(p.toList(), strong, say) }
    private fun fixed(say: String, vararg p: String) = rule(*p) { say }

    /** How [rules] spell a word that came in Hindi letters: "दाम" is "daam" there, "हुआ" is "hua". */
    class Spelling(rules: List<String>) {
        private val all = rules.flatMap { l -> Regex("[a-z]+").findAll(l.replace(Regex("\\{[a-z]+\\}"), " ")).map { it.value } }.groupingBy { it }.eachCount()
        private val usual = all.entries.groupBy { key(it.key) }.mapValues { (_, l) -> l.maxBy { it.value }.key }
        fun word(w: String): String = if (w in all) w else usual[key(w)] ?: w
    }
    private val USUAL by lazy { Spelling(rules.flatMap { it.texts }) }

    private fun Found.name(n: String) = roman(raw(n)).replace(Regex(" (?:aur|और) ", RegexOption.IGNORE_CASE), " and ").trim()
    private fun Found.text(n: String) = raw(n).trim()
    /** "Happy birthday ka message" says "happy birthday". */
    private fun Found.words(n: String) = text(n).replace(Regex(" (?:ka|का|wala|वाला)$", RegexOption.IGNORE_CASE), "")
    /** A web search takes Hindi letters as they are, and better than any spelling of them. */
    private fun Found.web(n: String) = figures(text(n))
    private val SHOPS = Regex("(?i)amazon|flipkart|myntra|meesho|ajio|blinkit|zepto|instamart|basket|jiomart|nykaa|snapdeal|shopsy|croma|swiggy|zomato")
    private val WARES = ("joote shoes|joota shoe|jootiyan shoes|chappal slippers|chappalen slippers|kapde clothes|kapda cloth|kameez shirt|saree saree|ghadi watch|chashma glasses|chashme glasses|kitab book|kitabein books|khilona toy|khilone toys|bartan utensils|chadar bedsheet|takiya pillow|parda curtain|parde curtains|kursi chair|mez table|pankha fan|dawai medicine|dawa medicine|sabun soap|tel oil|cheeni sugar|doodh milk|chawal rice|aata flour|namak salt|sabzi vegetables|phal fruit|ande eggs|anda egg|pyaaz onion|aloo potato|tamatar tomato|" +
        "almari cupboard|gubbare balloons|mombatti candles|tohfa gift|aurat women|auraton women|mahila women|ladki girls|ladkiyon girls|ladka boys|ladkon boys|aadmi men|mard men|bachche kids|bachchon kids|sasta cheap|saste cheap|sasti cheap|accha good|achchhe good|acchi good|lal red|laal red|kala black|kaale black|kaali black|safed white|neela blue|neele blue|neeli blue|hara green|hare green|hari green|peela yellow|peele yellow|gulabi pink|bada big|bade big|badi big|chhota small|chhote small|chhoti small|naya new|naye new|nayi new|aur and").split('|').associate { key(it.substringBefore(' ')) to it.substringAfter(' ') }
    /** "Bachon ke liye lal joote" are "red shoes for kids" in a shop. */
    private fun wares(said: String): String {
        var l = figures(said).split(' ').filter { key(it) !in setOf("vala", "vale", "vali", "ek", "koi", "mujhe") }.joinToString(" "); var end = ""
        Regex("(?i)(\\d+) (?:rupa\\w+ |rs |ke |se |tak )*(?:andar|ander|kam|neeche|niche|nichay|tak)(?: (?:ka|ke|ki|mein|me))?").find(l)?.let { l = l.removeRange(it.range); end = " under ${it.groupValues[1]}" }
        l = l.replace(Regex("^(.+) ke (?:liye|lie) (.+)$")) { "${it.groupValues[2]} for ${it.groupValues[1]}" }
        return l.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { WARES[key(it)] ?: it } + end
    }
    /** "Bees hajar" in figures. */
    private fun figures(said: String): String {
        val w = said.split(' '); val out = ArrayList<String>(); var i = 0
        while (i < w.size) { val n = number(roman(w[i])); val by = when (w.getOrNull(i + 1)?.let { key(roman(it)) }) { "hajar", "thousand" -> 1000; "lakh" -> 100000; "sau", "hundred" -> 100; else -> 0 }; if (n != null && by > 0) { out += (n * by).toString(); i += 2 } else { out += w[i]; i++ } }
        return out.joinToString(" ")
    }
    /** "Koi achchha sa" says nothing about the thing itself. */
    private fun some(s: String) = s.split(' ').dropWhile { key(it) in ANY }.joinToString(" ").ifEmpty { s }.replace(Regex("(?i) (?:ka|ki|ke) (?:naya|nayi|naye)$"), " new song").replace(Regex("(?i) (?:ka|ki|ke) (?:naya|nayi|naye)(?= )"), " new").replace(Regex("(?i) (?:ka|ki|ke) (?=(?:latest|new|last|best|top|first|trending|funny|comedy|full|official|trailer|videos?|songs?|interview|vlogs?|episodes?|movies?|films?|podcast|live)(?: |$))"), " ")
    private val ANY = "koi ek kuch mujhe accha acchi acche achchha achchhi achchhe mast sa si se mera mere meri zara do".split(' ').map(::key).toSet()
    private val ME = setOf("mujhe", "hum", "sab", "sabko", "isko", "usko", "ise", "use", "isse", "yeh", "woh", "yah", "vah", "khud", "tum")
    /** Kinds of things people ask about, in English. */
    private val THINGS = mapOf("pradhan mantri" to "prime minister", "pradhanmantri" to "prime minister", "pm" to "prime minister", "rashtrapati" to "president", "mukhyamantri" to "chief minister", "mukhya mantri" to "chief minister", "rajdhani" to "capital", "aabadi" to "population", "abadi" to "population", "jansankhya" to "population", "kaptaan" to "captain", "kaptan" to "captain", "patni" to "wife", "biwi" to "wife", "pati" to "husband", "raja" to "king", "rani" to "queen", "malik" to "owner", "lekhak" to "author", "director" to "director", "ceo" to "ceo", "currency" to "currency", "mudra" to "currency", "bhasha" to "language", "founder" to "founder")
    private val TONGUES = "hindi english urdu punjabi marathi gujarati tamil telugu bengali japanese french german spanish chinese arabic russian korean italian portuguese".split(' ').toSet()
    private val PLACES = mapOf("dawai ki dukan" to "pharmacy", "dawa ki dukan" to "pharmacy", "medical" to "pharmacy", "medical store" to "pharmacy", "aspataal" to "hospital", "aspatal" to "hospital", "petrol pump" to "petrol station", "khana" to "restaurant", "dhaba" to "restaurant", "mandir" to "temple", "masjid" to "mosque", "bank" to "bank", "ghar" to "home", "mera ghar" to "home", "police thana" to "police station", "thana" to "police station")
    private fun place(s: String) = PLACES[s.lowercase()] ?: s

    init {
        val on = "(on karo|chalu karo|start karo|on|jalao|chalao|enable karo|kholo|lagao)"; val off = "(off karo|band karo|bujhao|off|band|stop karo|disable karo|roko|hatao)"; val see = "(dikhao|batao|bolo|sunao|kholo|padho)"
        // Stop, and off with you.
        fixed("close yourself", "(khud|apne aap|apne|tum|apna aap) [ko|apne aap ko|khud ko] band (karo|ho jao|ho|kar lo|karlo)", "band ho jao", "band ho", "[ab] [tum] [yahan se] jao", "tum (jao|ja sakte ho)", "(gayab|bahar) ho jao", "alvida", "(app|aap|doll|dolls) ko [puri tarah|poora|pura] band karo", "close karo khud ko", "shut down (karo|ho jao)")
        fixed("stop", "(ruko|roko|bas|bas karo|ruko jao|ruko zara|rehne do|rehno do|chhodo|chodo|chod do|chhod do|cancel karo|cancel|stop karo|mat karo|band karo|yeh band karo|ise band karo|isko band karo|nahi chahiye|kuch nahi|abhi nahi) [ise|isko|sab|yeh]")
        fixed("do it again", "(phir se|dobara|ek baar aur|ek baar phir) [se] [karo|chalao|bolo|batao|bajao]")
        // People.
        val via = "[ek] (whatsapp) [par|mein] [ek]"
        // Everyday wishes that would otherwise end up in somebody's message or as the name of an app.
        val chats = "(telegram|instagram|insta|messenger|facebook|signal|snapchat|discord|twitter|linkedin)"; fun chat(s: String) = s.split(' ').first { it in chats.trim('(', ')').split('|') }
        rule("{who} ko $chats (par|mein|pe) [message] (karo|bhejo|likho|bolo|batao) [bolo|batao] [ki] {text}", "$chats (par|mein|pe) {who} ko [message] (karo|bhejo|likho|bolo|batao) [bolo|batao] [ki] {text}", "{who} ko $chats (par|mein|pe) {text} (bhejo|likho|message karo|bolo)", "$chats (par|mein|pe) {who} ko {text} (bhejo|likho|message karo|bolo)") { m -> val t = m.words("text"); if (m["who"] in ME || m["text"] in setOf("message", "ek message", "ki")) null else "message ${m.name("who")} on ${chat(m.whole)} saying $t" }
        // Into the chat that is open: "hello likho aur bhej do", "is chat mein hello bhejo".
        rule("{text} likho [aur|phir|ke|karo] [ise|isko] bhejo", "[yahan] likho {text} (aur|phir) [ise|isko] bhejo") { m -> "write ${m.text("text")} and send it" }
        rule("(is|iss|yeh|ye|isi) (chat|group|conversation) (mein|par|ko) {text} (bhejo|likho|likho [ke|aur] bhejo|bolo|message karo)", "(yahan|yaha) {text} (bhejo|likho [ke|aur] bhejo)", "(is|iss|yeh|ye|isi) (chat|group|conversation) (mein|par) (bhejo|likho|bolo) [ki] {text}") { m -> if (m["text"] in setOf("message", "ek message")) "send a message" else "send ${m.words("text")} in this chat" }
        fixed("send it", "(ise|isko|yeh|ye|wo|woh) [message] (bhejo|send karo)", "(bhejo|send karo)", "(send|bhejo) (ka|ke|wala|wale) (button|icon) [ko|par] (dabao|tap karo|click karo)")
        rule("{who} ko reply (karo|bhejo|do|likho) [ki] {text}", "{who} ko {text} reply (karo|bhejo|do)") { m -> if (m["who"] in ME) null else "text ${m.name("who")} saying ${m.text("text")}" }; rule("reply (karo|bhejo|do|likho|mein likho) [ki] {text}", "{text} reply (karo|bhejo|do)") { m -> "reply ${m.text("text")}" }
        rule("{who} (ka|ki|ke) [whatsapp] [sabse] (aakhri|akhri|aakhiri|last|latest|naya|naye|nayi) (message|messages) (padho|sunao|batao|dikhao|kholo) [sunao]", "{who} ne kya (message|bheja|likha|bola) [kiya|karo] [hai]") { m -> if (m["who"] in ME || m["who"] == "mera" || m["who"] == "mujhe") null else "read the last message from ${m.name("who").replace(Regex("(?i) (?:ka|ki|ke)$"), "").replace(Regex("(?i)^(?:kal|aaj|abhi) "), "")}${if ("whatsapp" in m.whole) " on whatsapp" else ""}" }
        fixed("recharge my phone", "[mera|mere|mujhe] [phone|mobile|sim|number|jio|airtel|vi] [ka|ko|mein] recharge (karo|karna hai|karwao|karvao)")
        val fetch = "(order karo|mangao|mangvao|mangwao|manga do|mangva do|mangwa do|mangana hai|order karna hai)"; rule("(zomato|swiggy|blinkit|zepto|instamart|amazon|flipkart|dominos|bigbasket) (se|par|pe) [mera liye|mujhe] {what} $fetch", "[mera liye|mujhe] {what} (zomato|swiggy|blinkit|zepto|instamart|amazon|flipkart|dominos|bigbasket) (se|par|pe) $fetch") { m -> "order ${wares(m.name("what"))} from ${m.whole.split(' ').first { it in setOf("zomato", "swiggy", "blinkit", "zepto", "instamart", "amazon", "flipkart", "dominos", "bigbasket") }}" }
        rule("[mera liye|mujhe] [ek|do] {what} $fetch") { m -> "order ${wares(m.name("what"))}" }; rule("{p} [ke liye|jaane ke liye|tak ki|tak ke liye] [ek] (cab|taxi|auto|uber|ola) (book karo|bulao|mangao|karo|order karo)") { m -> "book a cab to ${m.name("p")}" }; fixed("book a cab", "[mera liye|mujhe] [ek] (cab|taxi|auto|uber|ola) (book karo|bulao|mangao|chahiye|karo)")
        fixed("restart my phone", "[mera] (phone|mobile) [ko] (restart|reboot) karo"); fixed("switch off the phone", "[mera] (phone|mobile) [ko] (switch off|off|band|power off) karo", "[mera] (phone|mobile) band karo")
        fixed("how much storage is left", "[phone ki|phone mein|phone ka|mera phone mein|mera phone ki] [kitna] (storage|jagah|space|memory) [kitna] [bacha|bachi|bache|baki|khali] [hai|hui hai]")
        for ((h, e) in listOf("(aage|aagay|forward|skip)" to "forward", "(peeche|piche|pichhe|rewind)" to "rewind")) { rule("[yeh|ye|is|iss] [video|gaana|song|film|movie] [ko] {n} (second|sekand|minute) $h [karo|badhao|le jao|jao]") { m -> (Numbers.all(m["n"])?.toInt() ?: number(m["n"]))?.let { "$e the video by $it ${if ("minute" in m.whole.split(' ')) "minutes" else "seconds"}" } }; fixed("$e the video", "[yeh|ye|is|iss] (video|gaana|song|film|movie) [ko] [thoda] [aur] $h [karo|badhao|le jao|jao]") }
        fixed("open the comments", "[saare|sab|sabhi] (comment|comments|comment section) (kholo|dikhao|padho|dekho)"); rule("comment (karo|likho|mein likho|bhejo) [ki] {text}", "{text} comment (karo|likho)") { m -> if (m["text"] in setOf("ek", "is par", "isme", "yahan")) null else "comment ${m.text("text")}" }
        fixed("who is calling", "kaun (call|phone) karo [raha|rahi] [hai]", "(kiska|kiski|kisne) (call|phone) (hai|aao [raha|rahi] [hai]|aaya hai|karo [hai])", "(call|phone) (kiska|kaun) [karo] hai")
        fixed("change the wallpaper", "[phone ka|mera] wallpaper (badlo|badal do|change karo|lagao|set karo)"); fixed("show my last photo", "[mera] (aakhri|akhri|aakhiri|last|latest) (photo|tasveer|pic|video|selfie|screenshot) (dikhao|kholo)"); fixed("keep scrolling", "[neeche] scroll (karte|karo) (raho|rehna)", "[neeche] scroll karo raho")
        fixed("im bored", "[mujhe|main] [bahut] bore ho (raha|rahi) (hai|hoon|hu|hun)", "[main] [bahut] bore (ho gaya|ho gayi|hoon|hu|hun) [hoon|hu|hun]")
        rule("{a} ka {b} (percent|%|feesadi) [kitna|kya] [hai|hota hai|hoga|batao|hua|nikalo]", "{b} (percent|%) {a} ka [kitna|kya] [hai|hota hai|hoga]") { m -> val a = Numbers.all(m["a"]) ?: number(m["a"])?.toDouble(); val b = Numbers.all(m["b"]) ?: number(m["b"])?.toDouble(); if (a == null || b == null) null else "what is ${Numbers.show(b)} percent of ${Numbers.show(a)}" }
        rule("{a} se {b} [ki doori|tak] kitna (door|dur|doori) [hai]", "{a} se {b} ki (doori|duri|distance) [kitna] [hai|batao]") { m -> if (m["a"] in setOf("yahan", "yaha", "ghar")) "how far is it to ${m.name("b")}" else "how far is ${m.name("b")} from ${m.name("a")}" }; rule("{b} [yahan se|yaha se] kitna (door|dur) [hai]") { m -> "how far is it to ${m.name("b")}" }
        rule("kal [ka|ki] {x} kaun (jeeta|jita|jeet gaya|jeeti)") { m -> "who won the ${m.name("x")} yesterday" }; rule("[aaj] [ka|ki] {x} kaun (jeeta|jita|jeet gaya|jeeti)", "kaun (jeeta|jita) {x}") { m -> "who won the ${m.name("x")}" }
        rule("{what} ko {lang} mein kya (bolte|bolta|kehte|kahte|bolo|bolenge|kahenge|kehna) [hai|hain]", "{what} ko {lang} mein (translate|anuvad) karo", "{what} ka {lang} [mein] (matlab|translation|anuvad|arth) [kya|batao|karo] [hai|hota hai]", "{lang} mein {what} ko kya (bolte|kehte|kahte|bolo) [hai|hain]") { m -> val l = m["lang"].let { if (it == "angrezi" || it == "angreji") "english" else it }; if (l in TONGUES) "translate ${m.name("what")} to $l" else null }
        rule("$chats (ke|ki|ka) {x} (dikhao|kholo|padho|batao)", "youtube (ke|ki|ka) {x} (dikhao|kholo)") { m -> val x = m.name("x").lowercase(); (if (Pick.known(x)) x else x + "s").takeIf { Pick.known(it) }?.let { "open $it on ${m.whole.substringBefore(' ')}" } }
        rule("{who} ko whatsapp [par] video call (karo|lagao)", "whatsapp par {who} ko video call (karo|lagao)") { m -> "video call ${m.name("who")} on whatsapp" }
        rule("{who} ko whatsapp [par] [voice] call (karo|lagao)", "whatsapp par {who} ko [voice] call (karo|lagao)", "{who} ko whatsapp [par] phone (karo|lagao)", "whatsapp par {who} ko phone (karo|lagao)") { m -> "call ${m.name("who")} on whatsapp" }
        rule("{who} ko [ek] video call (karo|lagao|milao)", "video call (karo|lagao) {who} ko") { m -> "video call ${m.name("who")}" }
        rule("{who} ko [ek] [abhi] (call|phone|ring) (karo|lagao|milao|kare)", "(call|phone) (karo|lagao|milao) {who} [ko]", "{who} (ka|ke|ki) (number|phone|no) (lagao|milao|dial karo)", "{who} se [meri|mera] (baat|bat) (karao|karwao|karvao|karani hai|karni hai|karo)", "{who} ko (call|phone)") { m -> if (m["who"] in ME) null else "call ${m.name("who")}" }
        rule("{who} ko {n} (rupaye|rupay|rupees|rupee|rs|rupiya|rupye) (bhejo|transfer karo|do|de do|pay karo|bhej do|send karo)", "{n} (rupaye|rupay|rupees|rupee|rs|rupiya|rupye) {who} ko (bhejo|transfer karo|do|de do|pay karo|bhej do|send karo)", "{who} ko (paise|paisa|payment) (bhejo|transfer karo|do|de do|karo|bhej do|send karo)") { m -> "pay money to ${m.name("who")}" }
        fixed("what about tomorrow", "kal ka [bhi] [batao|bolo|dikhao]", "aur kal", "kal ka kya", "kal"); fixed("can you hear me", "[kya] [tum|aap] (mera awaaz|mujhe|mera baat) (sun rahe ho|sun rahi ho|sun sakte ho|sun pa rahe ho|sunai de rahi hai|sunai de raha hai)", "[kya] [tum|aap] sun rahe ho [kya]", "[mera] awaaz (aao|aa rahi hai|aa rahi) [kya]")
        rule("{who} ko (speaker|loudspeaker) par (call|phone) (karo|lagao)") { m -> "call ${m.name("who")} on speaker" }; fixed("turn on the speaker", "[phone ka] (speaker|loudspeaker) [ko] (on karo|chalu karo|on)", "[phone ko|call ko|isko|ise] (speaker|loudspeaker) par (lagao|karo|dalo|rakho)"); fixed("turn off the speaker", "(speaker|loudspeaker) [ko] (band karo|off karo|off)")
        rule("(yahi|wahi|same|yehi|vahi) [message|baat|msg] {who} ko [bhi] (bhejo|karo|bolo|batao|likho|message karo|bhejo do)", "{who} ko [bhi] (yahi|wahi|same|yehi|vahi) [message|baat|msg] (bhejo|karo|bolo|batao|likho)", "{who} ko bhi (bhejo|bolo|batao|message karo|message bhejo)") { m -> "send the same to ${m.name("who")}" }
        fixed("make a call", "[kisi ko] (call|phone) (karo|lagao)")
        rule("{who} ko $via [message] (karo|bhejo|likho|dalo) [bolo|batao] [ki] {text}", "whatsapp (par|mein) {who} ko [ek] [message] (karo|bhejo|likho|bolo|batao) [bolo|batao] [ki] {text}") { m -> if (m["who"] in ME) null else "whatsapp ${m.name("who")} saying ${m.text("text")}" }
        rule("{who} ko (message|sms|text) (karo|bhejo|likho) whatsapp par [bolo|batao] [ki] {text}") { m -> "whatsapp ${m.name("who")} saying ${m.text("text")}" }
        rule("{who} ko [ek] (message|sms|text) (karo|bhejo|likho|dalo) [bolo|batao|likho] [ki] {text}", "(message|sms) (karo|bhejo|likho) {who} ko [ki] {text}") { m -> if (m["who"] in ME || Regex("^(?:whatsapp|ki)$").matches(m["text"])) null else "text ${m.name("who")} saying ${m.text("text")}" }
        rule("{who} ko $via {text} (bhejo|likho|likho bhejo|message karo|message bhejo)", "whatsapp (par|mein) {who} ko {text} (bhejo|likho|likho bhejo|message karo)") { m -> if (m["who"] in ME || m["text"] in setOf("message", "ek message")) null else "whatsapp ${m.name("who")} saying ${m.words("text")}" }
        rule("{who} ko $via [message] (karo|bhejo|likho)", "whatsapp (par|mein) {who} ko [ek] [message] (karo|bhejo|likho)", "{who} ko (message|sms) (karo|bhejo) whatsapp par") { m -> if (m["who"] in ME) null else "whatsapp ${m.name("who")}" }
        rule("{who} ko (bolo|batao) [dena] ki {text}", "{who} ko (bolo|batao) {text}") { m -> if (m["who"] in ME || m["who"].startsWith("mujhe")) null else "text ${m.name("who")} saying ${m.text("text")}" }
        rule("{who} ko [ek] (message|sms|text) (karo|bhejo|likho|dalo)", "(message|sms) (karo|bhejo|likho) {who} ko") { m -> if (m["who"] in ME) null else "text ${m.name("who")}" }
        rule("{who} ko {text} (message|sms) (karo|bhejo)", "{who} ko {text} (bhejo|likho bhejo|bolo)") { m -> if (m["who"] in ME || m["text"].split(' ').firstOrNull() in setOf("whatsapp", "call", "phone", "video", "email")) null else "text ${m.name("who")} saying ${m.words("text")}" }
        fixed("send a whatsapp", "(whatsapp) (karo|bhejo)", "whatsapp par message (karo|bhejo)"); fixed("send a message", "[ek] (message|sms) (karo|bhejo|likho)")
        fixed("read my messages", "[mera] [naya|naye|nayi|last] (message|messages|sms) (padho|sunao|batao) [sunao]", "(kiska|kisi ka|koi) (message) (aaya|aya) [hai]"); fixed("show notifications", "[mera] (notification|notifications) (dikhao|kholo|batao)"); fixed("read the notifications", "[mera] (notification|notifications) (padho|sunao) [sunao]")
        fixed("answer the phone", "(phone|call) (jagao|receive karo|pick karo|utho)"); fixed("decline the call", "(phone|call) (cut karo|kato|kaat do|kat do|reject karo|decline karo)"); fixed("hang up", "(phone|call) (rakho|band karo|khatam karo|end karo)")
        // Time.
        rule("(alarm|timer|reminder) (band karo|cancel karo|hatao|roko|off karo|delete karo)") { m -> "cancel the ${m.whole.substringBefore(' ')}" }; rule("(sabhi|saare|sab|sare) (alarm|timer|reminder) (band karo|cancel karo|hatao|roko|off karo|delete karo)") { m -> "cancel all ${m.whole.split(' ')[1]}s" }
        fixed("what time is it", "[abhi] (time|samay|waqt|taim) [kya] (hua|hua hai|ho raha hai|hai|batao|kya hai|kitna hua hai|kitna hua|bolo)", "[abhi] kitna baje [hai|hue hai|hue]", "kya (time|samay|waqt) (hua|ho raha|hai) [hai]", "[mujhe] (time|samay) (batao|bolo)")
        fixed("what is the date", "aaj [ki|ka] [kya|kaunsa|kaunsi|konsi|konsa] (tareekh|tarikh|date|din|day) [kya] [hai]", "aaj (kaunsa|konsa|kya) (din|day) hai", "(tareekh|tarikh|date) (batao|kya hai)")
        fixed("start a stopwatch", "stopwatch (chalu karo|start karo|chalao|lagao|kholo)"); fixed("stop the stopwatch", "stopwatch (band karo|roko|stop karo)")
        fixed("how full is the battery", "battery (kitna|kitna percent) [hai|bachi hai|baki hai|bacha hai|charge hai]", "[phone ki|mera phone ki|phone mein] [kitna] battery [kitna] [hai|bachi hai|batao|baki hai]", "(charge|charging) kitna hai")
        // Switches.
        val lamp = "(torch|flashlight|flash light|flash|light|batti|tarch|roshni)"
        fixed("turn on the torch", "[phone ki] $lamp $on", "$on $lamp", "[bahut] andhera hai"); fixed("turn off the torch", "[phone ki] $lamp $off")
        for ((h, e) in listOf("(wifi|wi-fi|wi fi)" to "wifi", "bluetooth" to "bluetooth", "(mobile data|data|net|internet|mobile internet)" to "mobile data", "hotspot" to "hotspot", "(airplane mode|flight mode|aeroplane mode)" to "airplane mode", "(location|gps)" to "location")) { fixed("turn on $e", "[phone ka|mera] $h $on"); fixed("turn off $e", "[phone ka|mera] $h $off") }
        fixed("mute my phone", "[mera] phone [ko] silent [mode] [par|mein] [karo|dalo|lagao|rakho]", "silent [mode] (karo|lagao|on karo|chalu karo)", "ringer band karo"); fixed("set my phone to vibrate", "[mera] phone [ko] (vibrate|vibration) [mode] [par|mein] [karo|dalo|lagao|rakho]", "(vibrate|vibration) (karo|lagao|on karo|chalu karo)"); fixed("turn the ringer on", "[mera] phone [ko] (ring|ringer|normal|general) [mode] [par|mein] [karo|dalo|on karo]", "[phone ka] silent [mode] (band karo|off karo|hatao)")
        fixed("turn on do not disturb", "(do not disturb|dnd) $on"); fixed("turn off do not disturb", "(do not disturb|dnd) $off")
        val vol = "[phone ka|phone ki|gaana ki|music ka|music ki|video ki|iski|iska] (awaaz|volume|sound)"; val more = "[thoda|thodi|aur|bahut|thoda aur] (badhao|zyada karo|tez karo|upar karo|jyada karo|unchi karo|badi karo)"; val less = "[thoda|thodi|aur|bahut|thoda aur] (ghatao|kam karo|dheere karo|dhire karo|dheemi karo|dhimi karo|neeche karo|halki karo|kam)"
        rule("$vol [ko] {n} [percent|%] (par|pe|tak) [karo|lagao|set karo|badhao|ghatao]", "$vol {n} (percent|%) (karo|lagao|set karo)", "$vol [ko] {n} (karo|set karo)") { m -> (Numbers.all(m["n"].removeSuffix("%").removeSuffix(" percent"))?.toInt() ?: number(m["n"].removeSuffix("%").removeSuffix(" percent")))?.let { "set the volume to $it percent" } ?: if (m["n"] in setOf("full", "poora", "puri", "poori", "max", "pura", "sabse zyada")) "full volume" else if (m["n"] == "aadha" || m["n"] == "aadhi") "set the volume to 50 percent" else null }
        fixed("full volume", "$vol (full|puri|poori|max|pura)"); fixed("turn up the volume", "$vol $more", "(tez karo|aur tez|sunai nahi de raha|sunai nahi de raha hai)"); fixed("turn down the volume", "$vol $less", "(dheere karo|thoda dheere|bahut tez hai)"); fixed("mute the volume", "$vol $off", "mute karo"); fixed("unmute", "unmute karo", "$vol $on")
        val bri = "[screen ki|phone ki|screen ka|display ki] (brightness|chamak|roshni)"
        rule("$bri [ko] {n} [percent|%] (par|pe|tak) [karo|lagao|set karo|badhao|ghatao]", "$bri {n} (percent|%) (karo|lagao|set karo)", "$bri [ko] {n} (karo|set karo)") { m -> (Numbers.all(m["n"].removeSuffix("%").removeSuffix(" percent"))?.toInt() ?: number(m["n"].removeSuffix("%").removeSuffix(" percent")))?.let { "set the brightness to $it percent" } ?: if (m["n"] in setOf("full", "poora", "puri", "poori", "max", "pura")) "full brightness" else null }
        fixed("turn up the brightness", "$bri $more"); fixed("turn down the brightness", "$bri $less")
        fixed("turn on night mode", "night mode $on"); fixed("turn off night mode", "night mode $off")
        val mine = "[mera|mere] [phone|mobile] [ka|ko|mein|par]"; fixed("turn on dark mode", "$mine dark (mode|theme) [mein|par] [$on|karo|dalo]", "$mine (black|kala) [karo]"); fixed("turn off dark mode", "$mine dark (mode|theme) $off"); fixed("turn on light mode", "$mine light (mode|theme) [mein|par] [$on|karo|dalo]")
        fixed("full screen", "[video|isko|ise|yeh|film|movie] [ko] (full screen|fullscreen|bada) [mein|par] [karo|chalao|dikhao|lagao]"); fixed("turn on subtitles", "(subtitles|subtitle|captions) $on"); fixed("turn off subtitles", "(subtitles|subtitle|captions) $off")
        // Whoever was spoken of last.
        val them = "(usko|use|unko|unhe|usse|unse)"; fixed("call them", "$them [phir se|wapas] (call|phone) [karo|lagao|milao]"); rule("$them (message|msg|text|sms) (karo|bhejo|likho) [ki] {text}", "$them (bolo|batao|bol do|bata do|likho) [ki] {text}") { m -> "text them ${m.text("text")}" }
        // The screen.
        fixed("turn on skydive mode", "(skydive|sky dive|skydiving|rocket) [mode] (on karo|chalu karo|on|lagao|start karo|enable karo)", "(rocket) (lagao|pehno|pahno)"); fixed("turn off skydive mode", "(skydive|sky dive|skydiving|rocket) [mode] (off karo|band karo|off|hatao|roko|disable karo|stop karo)")
        rule("[mujhe] [screen par] {x} (kahan|kaha|kidhar) hai [screen par|yahan]", "[mujhe] screen par {x} (dikhao|kahan hai)") { m -> val x = m.name("x"); if ("screen" in m.whole || Regex("(?i)\\b(?:button|icon|option)$").containsMatchIn(x)) "show me ${x.replace(Regex("(?i)^screen par "), "").replace(Regex("(?i) (?:ka|ki|ke) (?=(?:button|icon|option|tab)$)"), " ")} on the screen" else null }
        fixed("scroll to the bottom", "sabse neeche [tak] [jao|scroll karo|karo]", "[page|ekdum] ke (end|aakhir) (mein|par) jao"); fixed("scroll to the top", "sabse upar [tak] [jao|scroll karo|karo]")
        fixed("scroll down", "[thoda|aur|page|screen|thoda aur] neeche [scroll|swipe] [karo|jao|kijiye]", "[page|screen] [ko] scroll [neeche] karo", "scroll neeche"); fixed("scroll up", "[thoda|aur|page|screen|thoda aur] upar [scroll|swipe] [karo|jao]", "[page|screen] [ko] scroll upar karo", "scroll upar")
        fixed("go back", "(wapas|peeche|back) [jao|karo|aao|le jao]", "back button dabao"); fixed("go to the home screen", "home [screen|page|button] [par|pe] [jao|kholo|dabao]", "home screen dikhao")
        fixed("take a screenshot", "[ek] [screen ka] (screenshot|screen shot) (lo|le|lena|karo|khincho|le lo|lelo|le le)", "screen ki photo (lo|khincho|le lo)"); fixed("lock the phone", "[mera] (phone|screen) [ko] lock karo", "screen (band karo|off karo)")
        fixed("show recent apps", "recent [apps|app] (dikhao|kholo)"); fixed("close all apps", "(saari|sabhi|sab|sari|sare|saare) (app|apps|application) [ko] (band karo|close karo|hatao)", "sab [kuch] (band karo|close karo)"); fixed("close the app", "(yeh|ye|is|iss) (app|application|page|screen) [ko] (band karo|close karo)", "app [ko] (band karo|close karo)", "(ise|isko|isse|ye|yeh) (close karo|hatao)")
        fixed("show numbers", "(number|numbers) dikhao", "(button|buttons) par (number|numbers) (dikhao|lagao)"); fixed("hide the numbers", "(number|numbers) hatao"); fixed("read the screen", "screen (padho|par kya hai|par kya likha hai) [sunao]", "(yahan|yaha|isme|ismein) kya likha hai", "(yeh|ye|ise|isko) (padho|padho sunao) [sunao]")
        rule("(number|no) {n} (par|ko) [tap|click|press] (karo|dabao)", "(number|no) {n} (dabao|tap karo|click karo|press karo|chuno|select karo|wala|kholo)", "{n} number (dabao|par tap karo|par click karo|kholo|chuno)") { m -> (Numbers.all(m["n"])?.toInt() ?: number(m["n"]))?.let { "tap number $it" } }
        rule("[woh|wo|jo] {n} (wala|wali|video|gaana|song|result|link|movie|film|photo|chat|option|item) [ko|par] (chalao|bajao|play karo|play|lagao|sunao)", "[woh|wo] {n} (chalao|bajao|play karo)") { m -> ORDER[m["n"]]?.let { "play the $it ${if (it == "last") "video" else "one"}" } }
        rule("[woh|wo|jo] {n} (wala|wali|video|gaana|song|result|link|movie|film|photo|chat|option|item) [ko|par] (kholo|dabao|chuno|dikhao|select karo|click karo|tap karo|open karo|lo)", "[woh|wo] {n} (kholo|dabao|chuno)") { m -> ORDER[m["n"]]?.let { "open the $it result" } }
        fixed("skip the ad", "[yeh|ye|is] (ad|ads|advertisement|add|vigyapan) [ko] (hatao|skip karo|band karo|skip|roko)");
        fixed("press enter", "enter (dabao|karo|maro)"); fixed("like this video", "[is|yeh] [video|photo|post|reel] [ko] like karo"); fixed("subscribe", "[is|yeh] [channel] [ko] subscribe karo")
        rule("{x} (par|pe|ko) [button] (tap|click|press|touch|dabao) [karo]", "{x} (dabao|button dabao|wala button dabao|wale button ko dabao)", "(tap|click|press) karo {x} [par]") { m -> "tap ${m.name("x").removeSuffix(" button").removeSuffix(" wala").removeSuffix(" wale")}" }
        rule("(type karo|yahan likho|likho type karo) {text}", "{text} (type karo|yahan likho)") { m -> "type ${m.text("text")}" }
        // Music and films.
        val song = "(gaana|song|songs|music|gana|sangeet)"; val go = "(chalao|bajao|lagao|sunao|play karo|start karo|chalu karo|dikhao|play)"
        fixed("pause the music", "[yeh|ye|is] ($song|video|movie|film) [ko] (roko|band karo|pause karo|stop karo|ruko)", "pause karo"); fixed("next song", "(agla|next) ($song|wala|video|track) [$go|karo]", "($song) (badlo|change karo|badal do|skip karo)", "(agla|next|skip karo)"); fixed("previous song", "(pichla|previous|purana) ($song|wala|video|track) [$go|karo]")
        fixed("play some music", "[koi|ek|kuch|mera|mujhe] [achha sa|accha sa|acha sa|accha|achha|acha|mast|pasand ka|sa] $song $go", "[mujhe] [koi|kuch|ek] [accha|acha] $song (sunna|dekhna) hai"); fixed("resume the music", "[$song] (phir se|wapas) $go")
        rule("youtube par {what} (search karo|dhundo|khojo)", "youtube par (search karo|dhundo) {what}") { m -> "search youtube for ${m.name("what")}" }
        rule("{app} (par|mein) {what} (search karo|dhundo|khojo)", "{app} (par|mein) (search karo|dhundo) {what}") { m -> if (m["app"] in setOf("google", "net", "internet", "chrome", "web")) "search the web for ${m.web("what")}" else if (m["app"] in setOf("map", "maps", "google map", "google maps")) "find ${m.name("what")} on google maps" else "search ${m.name("app")} for ${if (SHOPS.containsMatchIn(m.name("app"))) wares(m.name("what")) else m.name("what")}" }
        fixed("play something", "[kuch|koi|kuchh|kuchi] (bhi|sa|accha|acha|mast) [sa|gaana|bhi] $go")
        // The name of the app may come last as well.
        rule("[koi|ek|kuch|mera|mujhe] [achha sa|accha sa|acha sa|accha|achha|acha|mast|pasand ka|sa|bhi] [$song] $go {app} (par|mein|pe)") { m -> "play some music on ${m.name("app")}" }
        rule("{what} $go {app} (par|mein|pe)") { m -> "play ${some(m.name("what")).replace(Regex("(?i) (?:gaana|gana|song|music)$"), "")} on ${m.name("app")}" }
        // Found and started in one go.
        val seek = "(dhundo|khojo|search karo|dhoondo|dhundho)"; val it2 = "[usko|use|ise|isko] $go"
        rule("{app} (par|mein|pe) {what} $seek (aur|phir) $it2") { m -> "find ${m.name("what")} on ${m.name("app")} and play it" }
        rule("[mujhe] {what} (movie|film|serial|show|episode|video) $seek (aur|phir) $it2") { m -> "watch ${some(m.name("what"))} ${m.whole.split(' ').first { it in setOf("movie", "film", "serial", "show", "episode", "video") }}" }
        rule("[mujhe] {what} [$song] $seek (aur|phir) $it2") { m -> "find ${m.name("what")} and play it" }
        rule("{app} (par|mein|pe) {what} (movie|film|serial|show|episode|video) $go", "{app} (par|mein) {what} (movie|film|serial|show|episode) [dekhna] [hai]") { m -> "watch ${some(m.name("what"))} ${m.whole.split(' ').first { it in setOf("movie", "film", "serial", "show", "episode", "video") }} on ${m.name("app")}" }
        rule("{app} (par|mein|pe) [mera|meri|mere|apna|apni] {what} (dikhao|kholo|chalao|lagao)", "{app} (par|mein|pe) [mera|meri|mere|apna|apni] {what} (par|mein) jao") { m -> val w = m.name("what").lowercase(); if (Pick.known(w)) "open $w on ${m.name("app")}" else if (SHOPS.containsMatchIn(m.name("app")) && "dikhao" in m.whole) "search ${m.name("app")} for ${wares(m.name("what"))}" else null }
        rule("{who} (ka|ki|ke) [whatsapp] (chat|message|messages) (kholo|dikhao)", "{who} (ka|ki|ke|se) [whatsapp] chat (kholo|dikhao)") { m -> if (m["who"] in ME || m["who"].startsWith("mera")) null else "open the chat with ${m.name("who")}" }
        rule("{app} (par|mein|pe) {what} $song $go", "{app} (par|mein|pe) {what} $go", "{app} (kholo|chalao) aur {what} (chalao|bajao|play karo)") { m -> if (m["what"] in setOf("koi", "koi accha sa", "ek", "kuch", "mera", "koi sa", "accha sa")) "play some music on ${m.name("app")}" else if (m["what"] in setOf("gaana", "song", "music", "koi gaana", "ek gaana", "koi accha gaana", "gaane")) "play some music on ${m.name("app")}" else "play ${some(m.name("what")).replace(Regex("(?i) (?:ka|ke|ki)$"), "")} on ${m.name("app")}" }
        rule("[mujhe] {what} (movie|film|serial|show|episode|video) (dekhna|dekhna hai|dekhna hai mujhe|$go)", "[mujhe] (movie|film) {what} (dekhna|$go) [hai] [mujhe]") { m -> if (m["what"].split(' ').all { it in setOf("koi", "ek", "accha", "acha", "achha", "si", "sa", "acchi", "achhi") }) "open youtube" else "watch ${some(m.name("what"))} ${m.whole.split(' ').first { it in setOf("movie", "film", "serial", "show", "episode", "video") }}" }
        rule("[mujhe] {what} dekhna hai [mujhe]", "[mujhe] {what} (dekhna|dekhna do)") { m -> "watch ${some(m.name("what"))}" }
        rule("[mujhe] {what} [$song] sunna hai [mujhe]", "{what} (ka|ke|ki|wala) $song $go", "{what} $song $go") { m -> "play ${some(m.name("what"))}" }
        rule("{what} (chalao|bajao|play karo|play)", "(play karo|chalao|bajao) {what}") { m -> if (m["what"] in setOf("app", "phone", "video")) "play" else "play ${some(m.name("what"))}" }
        // The camera.
        fixed("take a selfie", "[mera|meri|ek] selfie (lo|le|le lo|khincho|lelo|lena|kheench lo)"); fixed("take a photo", "[mera|meri|ek] (photo|tasveer|pic|picture) (lo|le|le lo|khincho|lelo|lena|kheench lo)"); fixed("take a video", "[ek] video (banao|record karo|shoot karo)"); fixed("record a voice note", "[mera|meri] awaaz record karo", "[voice|audio] recording (chalu karo|start karo|karo)")
        // Finding the way.
        rule("[mujhe] {p} (jao|jao hai|le jao|ka rasta (dikhao|batao)|ke liye rasta (dikhao|batao)|ka raasta (dikhao|batao)|kaisa (jao|jaye|jau|pahunche))", "[mujhe] {p} le jao", "(rasta|raasta) (dikhao|batao) {p} ka") { m -> if (m["p"] in setOf("ab", "wahan", "yahan", "wapas", "home", "back", "tum", "baith", "so", "uth", "utho", "ruko", "chup ho", "bas", "neeche", "upar") || m["p"].endsWith(" ho") || m["p"].endsWith(" par") || m["p"].endsWith(" mein") || m["p"].endsWith(" pe") || m["p"].split(' ').any { it in VERBS.values }) null else "navigate to ${place(m.name("p"))}" }
        rule("(paas|pass|aas paas|nazdeek|najdeek|sabse paas|sabse nazdeek|yahan paas) (ka|ki|ke|mein|wala|wali) [koi] {p} [kahan hai|dhundo|dikhao|batao|hai kya]", "(nazdeeki|najdiki|nazdiki) {p} [kahan hai|dhundo|dikhao|batao]", "{p} (paas|nazdeek|aas paas) mein [kahan hai|dhundo|dikhao|batao|hai kya]") { m -> "find the nearest ${place(m.name("p"))}" }
        // Questions.
        rule("[aaj|abhi] [ka|bahar] mausam [kaisa|kya|kaisa hai|kya hai|batao|dikhao|ka haal] [hai|batao]", "mausam (batao|dikhao)") { "what's the weather" }
        val heat = "(tapman|taapman|temperature|garmi|thand|sardi)"; val much = "[kya|kitna] [hai|batao|rahega|hoga|padh rahi hai|ho rahi hai]"
        fixed("what's the temperature", "[aaj|abhi|bahar|yahan] [ka|bahar|mein] [kitna|bahut] $heat $much"); rule("[abhi] {p} (ka|mein) [abhi|aaj] [kitna|bahut] $heat $much") { m -> "what's the temperature in ${m.name("p")}" }
        rule("{p} (ka|mein|ke) mausam [kaisa|kya] [hai|batao|dikhao|rahega|hoga]", "{p} mein mausam [kaisa|kya] [hai|batao|rahega]") { m -> "what's the weather in ${m.name("p")}" }
        fixed("what's the weather", "[ka] mausam kaisa (rahega|hoga|hai)"); fixed("will it rain", "[kya] (barish|baarish) (hogi|hone wali hai|aayegi) [kya]"); fixed("what's the news", "[aaj ki|aaj ka|taza|nayi] (news|khabar|khabre|khabrein|samachar) [$see|kya hai]")
        rule("{a} (ka|ke|ki) {b} (kaun|kya|kitna) (hai|tha|the|thi)") { m -> THINGS[m["b"]]?.let { b -> "${if (m.whole.endsWith("kaun hai") || " kaun " in m.whole) "who" else "what"} is the $b of ${m.name("a").replace(Regex("(?i)^(?:bharat|hindustan)$"), "India")}" } }
        rule("{a} (ka|ke|ki) (matlab|arth|meaning) [kya] [hai|hota hai|batao]", "{a} ka (matlab|meaning)") { m -> "define ${m.name("a")}" }
        rule("{a} (ki|ka) (height|unchai|lambai|oonchai) [kitna] [hai|batao]", "{a} kitna (uncha|lamba|unchi|lambi) hai") { m -> "how tall is ${m.name("a")}" }
        rule("{a} (ki|ka) (umar|age|umra|umr) [kitna|kya] [hai|batao]") { m -> "how old is ${m.name("a")}" }
        rule("{a} (ka|ki) (score|price|rate|daam|kimat|keemat|bhav) [kya|kitna|batao] [hai|batao|chal raha hai|hua]", "{a} kitna ka hai") { m -> "what is the ${if ("score" in m.whole) "score" else "price"} of ${m.name("a")}" }
        rule("{a} ke bare mein [$see|kuch batao]", "{a} ke baare mein [$see|kuch batao]") { m -> "who or what is ${m.name("a")}" }
        rule("{a} aur {b} (kitna|kya) (hota hai|hua|hota|hai)", "{a} (plus|jod) {b} (kitna|kya) (hota hai|hua|hai)") { m -> sum(m, "plus") }; rule("{a} (guna|times|into|multiply) {b} (kitna|kya) (hota hai|hua|hai)") { m -> sum(m, "times") }; rule("{a} (minus|ghatao|ghata) {b} (kitna|kya) (hota hai|hua|hai|bacha)") { m -> sum(m, "minus") }; rule("{a} (divided by|bhag|bhaag|divide) {b} (kitna|kya) (hota hai|hua|hai)") { m -> sum(m, "divided by") }
        fixed("how are you", "[tum|aap] kaisa ho [tum|aap]", "(kya|kaisa) (haal|hal|chal raha) [chal] [hai] [tumhara|aapka]", "sab (thik|badhiya) [hai]", "aur (kya haal hai|batao|sunao)"); fixed("who are you", "(tum|aap) kaun ho [tum]", "(tumhara|aapka|tera|tumara) (naam|nam) [kya] [hai]"); fixed("what are you doing", "[tum] kya kar (rahe|rahi|raha) ho", "kya karo (rahe|rahi|raha) (ho|hai)", "kya chal raha hai")
        fixed("what can you do", "[tum|aap] kya [kya] (kar|karo) sakte ho", "[meri] (madad|help) karo", "kya karo sakte ho", "tumhein kya aata hai", "tumhe kya aata hai")
        rule("{a} (kaun) (hai|tha|the|thi)", "kaun hai {a}", strong = false) { m -> if (m["a"] in setOf("tum", "yeh", "woh", "ye", "wo")) null else THINGS[m["a"]]?.let { "who is the $it of India" } ?: "who is ${m.name("a")}" }
        rule("{a} kahan (hai|par hai|milega|mein hai)", "kahan hai {a}", strong = false) { m -> if (m["a"] in setOf("tum", "yeh", "main")) null else if (m["a"] in setOf("mera phone", "phone")) "find my phone" else "where is ${m.name("a")}" }
        rule("{a} kab (hai|tha|hoga|hogi|aayega|aayegi|ayega)", strong = false) { m -> "when is ${m.name("a")}" }
        rule("{a} kya (hai|hota hai|hoti hai|hota|hai batao)", "kya hai {a}", strong = false) { m -> if (m["a"] in setOf("yeh", "ye", "woh", "yahan", "yaha")) null else "what is ${m.name("a")}" }
        // Lists and notes.
        rule("[mera] [shopping|kharidari ki] list (mein|me) {x} (dalo|likho|add karo|jodo)", "{x} [ko] [mera] [shopping] list mein (dalo|likho|add karo|jodo)") { m -> "add ${wares(m.name("x"))} to my list" }
        fixed("show my list", "[mera] [shopping] list (dikhao|padho|batao|sunao)"); fixed("clear my list", "[mera] [shopping] list (khali karo|saaf karo|delete karo|clear karo|hatao)")
        rule("(note karo|note likho|note banao|likho lo|likho|yaad rakho) [ki] {x}", "{x} note karo") { m -> "take a note ${m.text("x")}" }
        // Apps.
        rule("{app} (download karo|install karo)") { m -> "download ${m.name("app")}" }; rule("{app} (uninstall karo|delete karo)") { m -> "uninstall ${m.name("app").removeSuffix(" app").removeSuffix(" ko")}" }
        rule("[mera] {app} [ko] (kholo|open karo|chalu karo|start karo|launch karo|open)", "(kholo|open karo|open) {app}", "{app} (par|mein) jao", "{app} dikhao") { m -> if (m["app"] in setOf("home", "wapas", "neeche", "upar")) null else "open ${m.name("app").replace(Regex("(?i)(^mera |^meri | app$| ko$)"), "")}" }
        rule("{app} [ko] (band karo|close karo)") { m -> if (m["app"] in ME) null else "close ${m.name("app").removeSuffix(" ko").removeSuffix(" app")}" }
        // Out into the web.
        rule("(google|net|internet|web|chrome) par {what} (search karo|dhundo|dekho|khojo)", "{what} (search karo|google karo|dhundo|khojo)", "(search karo|dhundo|google karo) {what}") { m -> "search for ${m.web("what")}" }
        // The dolls themselves.
        fixed("tell me a joke", "[mujhe] [ek|koi|aur ek] (joke|chutkula|chutkule|mazak|mazedar baat) [sunao|bolo|batao|karo]", "[mujhe] hasao"); fixed("tell me a fun fact", "[mujhe] (kuch|koi) (naya|nayi|interesting|mazedar) [baat|cheez|fact] [batao|sunao|bolo]", "[ek] fact (batao|sunao)"); fixed("tell me a story", "[mujhe] [ek|koi] (kahani|story) (sunao|bolo|batao)", "[main] bore ho raha (hu|hoon|hun|hai)", "(kuch|mujhse) [baat] (bolo|baat karo)")
        fixed("dance", "[thoda|zara|mera liye] nacho [jao]", "[ek] dance (karo|dikhao)", "naach [ke] dikhao", "nacho [ke] dikhao"); fixed("sing", "[ek] [gaana] gao", "gaana ga (do|ke sunao)"); fixed("jump", "(kudo|koodo|jump karo|uchlo)"); fixed("sit down", "baith [jao]"); fixed("go to sleep", "so [jao]", "[tum] aaram karo"); fixed("wake up", "utho [jao]", "[ab] utho"); fixed("come here", "[yahan|idhar|yaha|mere paas|paas] aao", "(yahan|idhar) aao"); fixed("walk around", "(ghumo|ghoomo|tehlo|idhar udhar ghumo)"); fixed("do a flip", "(palti maro|gulati maro|flip karo)")
        fixed("be quiet", "[tum] chup [raho|ho jao|karo|jao|baith]", "(shant|shaant) (raho|ho jao)", "(mat bolo|bolna band karo|bolo mat|bakwas band karo)"); fixed("you can talk again", "[ab] [tum] bolo sakte ho", "[ab] bolo", "baat karo")
        fixed("hello", "(namaste|namaskar|pranam|ram ram|salaam|adaab|sat sri akal) [ji]"); fixed("thank you", "[bahut] [bahut] (shukriya|dhanyavad|dhanyawad|meherbani|thanks) [ji|tumhara|aapka]"); fixed("good job", "(shabash|bahut badhiya|badhiya|bahut accha|bahut achha|bahut acha|mast|kamaal|wah|waah|kya baat hai|zabardast)"); fixed("i love you", "main tumse (pyar|pyaar) (karta|karti) (hu|hoon|hun)", "tum bahut (pyare|pyari|cute|acche|achhe) ho"); fixed("sorry", "(maaf|maf) karo", "galti ho gayi")
        fixed("im sad", "(main|mein) [bahut|thoda] (dukhi|udaas|udas|pareshan|akela|tired|thak gaya) [hu|hoon|hun]", "mood (kharab|off) hai"); fixed("im happy", "(main|mein) [bahut] (khush) [hu|hoon|hun]"); fixed("good night", "shubh ratri"); fixed("good morning", "(suprabhat|shubh prabhat)")
        fixed("yes", "(haan|ji haan|haan ji|thik hai|bilkul|sahi hai|ha|theek)"); fixed("no", "(nahi|ji nahi|na|mat)")
    }
    private fun sum(m: Found, op: String): String? { val a = Numbers.all(m["a"]) ?: number(m["a"])?.toDouble(); val b = Numbers.all(m["b"]) ?: number(m["b"])?.toDouble(); return if (a == null || b == null) null else "what is ${Numbers.show(a)} $op ${Numbers.show(b)}" }

    /** Never part of what is asked for. */
    private val FRONT = setOf("pehle", "zara", "please", "yaar", "arre", "acha", "accha", "achha", "suno", "hey", "ok", "okay", "toh", "to", "plz", "kripya", "phir", "aur", "first", "then", "¦")
    private val LEAD = FRONT + setOf("sabse", "are", "ab", "abhi", "jaldi", "se", "bhai", "main", "chahta", "hoon", "ki", "tum", "aap", "kya")
    private val TAIL = setOf("please", "yaar", "na", "bhai", "zara", "ji", "jaldi", "se", "abhi", "ab", "toh", "plz", "mujhe", "hai", "kya", "sakte", "ho", "thik", "ok", "okay", "mere", "liye", "to", "do", "dena")
    private val JOINS = listOf("aur uske saath saath", "aur uske saath", "uske saath saath", "aur iske saath", "aur saath saath", "uske saath", "iske saath", "saath saath", "aur phir", "aur uske baad", "aur iske baad", "uske baad", "iske baad", "phir uske baad", "aur saath mein", "aur saath hi", "saath mein", "saath hi", "saath hi saath", "tab tak", "aur haan", "phir", "aur", "and then", "then", "and", "¦")

    private fun phrase(w: List<Pair<String, String>>) = Phrase(w.map { it.first }, w.map { it.second })
    /** One clause in English, or null. [strong]: it cannot be anything but a command. */
    private fun clause(w0: List<Pair<String, String>>): Pair<String, Boolean>? {
        var w = w0.filter { it.second != "¦" }; if (w.isEmpty()) return null
        fun hit(p: Phrase): Hit? { for (r in rules) for (q in r.patterns) { val m = q.match(p) ?: continue; val s = r.say(m) ?: continue; return Hit(s, r.strong, r.bare) }; return null }
        if (w.size > 2 && w[0].second == "sabse" && w[1].second == "pehle") w = w.drop(2)
        while (w.size > 1 && w[0].second in FRONT) { if (w[0].second == "aur" && w[1].second in setOf("neeche", "upar", "badhao", "kam", "tez")) break; w = w.drop(1) }
        // "Teen baar neeche scroll karo."
        for (i in 0 until w.size - 1) if (w[i + 1].second in setOf("baar", "bar", "dafa", "times")) { val n = number(w[i].second)?.takeIf { it in 2..20 } ?: continue; val r = w.subList(0, i) + w.subList(i + 2, w.size); if (r.isNotEmpty()) clause(r)?.takeIf { it.second }?.let { return "${it.first} $n times" to true } }
        // As said, then without the small talk around it, then with the time taken out.
        var a = 0; var b = w.size; val tries = ArrayList<List<Pair<String, String>>>(); tries += w
        while (a < b - 1 && w[a].second in LEAD) { a++; tries += w.subList(a, b) }
        while (b - 1 > a && w[b - 1].second in TAIL) { b--; tries += w.subList(a, b); if (a > 0) tries += w.subList(0, b) }
        for (t in tries) timed(t, ::hit)?.let { return it }
        return null
    }
    private class Hit(val first: String, val second: Boolean, val bare: Boolean)
    private fun timed(w: List<Pair<String, String>>, hit: (Phrase) -> Hit?): Pair<String, Boolean>? {
        val plain = w.map { it.second }
        // A note is a note, whatever time is in it.
        if (Regex("^(?:note (?:karo|likho|banao)|likho|yaad rakho|type karo|(?:mera )?(?:shopping )?list mein) .*").matches(plain.joinToString(" "))) hit(phrase(w))?.let { return it.first to it.second }
        val t = time(plain)?.let { t -> if (t.span && plain.getOrNull(t.to) == "ke" && plain.getOrNull(t.to + 1) == "liye") Time(t.from, t.to + 2, t.say, true) else if (t.span && plain.getOrNull(t.to) == "tak") Time(t.from, t.to + 1, t.say, true) else t }
        // Alarms, timers and reminders are about the time itself.
        val rest = if (t == null) w else (w.subList(0, t.from) + w.subList(t.to, w.size)); val r = rest.map { it.second }; val line = " " + r.joinToString(" ") + " "
        if (Regex(" yaad (?:dilao|karo|karao|rakho) ").containsMatchIn(line)) {
            val i = r.indexOf("yaad"); val before = rest.subList(0, i).filterNot { it.second in setOf("mujhe", "ko", "ki", "ke", "liye", "ka") && (rest.indexOf(it) == 0 || rest.indexOf(it) == i - 1) }; val after = rest.drop(i + 2).let { q -> if (q.firstOrNull()?.second in setOf("ki", "ke")) q.drop(1) else q }
            val what = (if (after.isNotEmpty()) after else before).joinToString(" ") { it.first }.trim().removePrefix("mujhe ").removePrefix("Mujhe ")
            return (if (what.isBlank()) "remind me" else if (t == null) "remind me to $what" else if (t.span) "remind me in ${t.say} to $what" else "remind me ${t.say} to $what") to true
        }
        if (" alarm " in line && Regex(" (?:lagao|karo|rakho|chahiye|bajao|chalu|dalo|jodo) ").containsMatchIn(line) && Regex(" (?:band|cancel|hatao|off|roko|delete) ").find(line) == null) return (if (t == null) "set an alarm" else if (t.span) "set an alarm in ${t.say}" else "set an alarm for ${t.say.removePrefix("at ")}") to true
        if ((" timer " in line || " countdown " in line) && Regex(" (?:lagao|karo|chalu|chalao|rakho|chahiye) ").containsMatchIn(line) && Regex(" (?:band|cancel|hatao|off|roko|delete) ").find(line) == null) return (if (t == null) "set a timer" else "set a timer for ${t.say.removePrefix("in ")}") to true
        if (t != null && Regex("^ (?:mujhe )?(?:ko )?(?:jagao|utho) $").matches(line)) return (if (t.span) "wake me up in ${t.say}" else "wake me up ${t.say}") to true
        hit(phrase(w))?.let { h -> if (h.bare) return h.first to h.second; if (t == null || !Regex(" (?:mausam|weather|barish|baarish) ").containsMatchIn(line)) if (t == null || h.first.startsWith("text ") || h.first.startsWith("whatsapp ") || h.first.startsWith("play ") || h.first.startsWith("watch ") || h.first.startsWith("search ") || h.first.startsWith("take a note") || h.first.startsWith("add ") || h.first.startsWith("type ") || Regex("^(?:forward|rewind|order|translate|send|reply|read|how|comment|pay|recharge) ").containsMatchIn(h.first) || h.first.startsWith("what") || h.first.startsWith("who") || h.first.startsWith("set the ")) { if (t == null || t.from > 0 || rest.isEmpty() || h.first.startsWith("search ")) return h.first to h.second } }
        if (t == null || rest.isEmpty()) return null
        val h = hit(phrase(rest)) ?: return null
        if (t.span) return (if (Regex("^(?:turn (?:on|off)|play|mute|be quiet)").containsMatchIn(h.first)) "${h.first} for ${t.say}" else return hit(phrase(w))?.let { it.first to it.second }) to h.second
        return "${h.first} ${t.say}" to h.second
    }

    /** [raw] as English commands, one after another. Null if it is not Hindi, or nothing the rules know. */
    fun english(raw: String): List<String>? { return all(calm(words(raw)), 0)?.map { it.first } }

    /** "Jab time mile": whenever it suits. Says nothing about what to do. */
    private fun calm(w: List<Pair<String, String>>): List<Pair<String, String>> { for (g in ANYTIME) { val i = (0..w.size - g.size).firstOrNull { i -> g.indices.all { w[i + it].second == g[it] } } ?: continue; if (w.size > g.size) return w.subList(0, i) + w.subList(i + g.size, w.size) }; return w }
    private val ANYTIME = listOf("jab time mile", "jab time ho", "jab bhi time mile", "jab fursat ho", "time mile to", "ho sake to", "agar ho sake to", "jitni jaldi ho sake", "jaldi se", "jaldi jaldi").map { it.split(' ').map(::key) }.sortedByDescending { it.size }

    private fun all(w0: List<Pair<String, String>>, depth: Int): List<Pair<String, Boolean>>? {
        var w = w0; while (w.isNotEmpty() && w[0].second == "¦") w = w.drop(1)
        // "Uske baad …" at the very start only links it to what was said before.
        for (g in JOINS) { val q = g.split(' '); if (q.size > 1 && w.size > q.size + 1 && q.indices.all { w[it].second == q[it] }) { w = w.drop(q.size); break } }
        while (w.isNotEmpty() && w.last().second == "¦") w = w.dropLast(1); if (w.isEmpty()) return null
        if (depth < 6) for (i in 1 until w.size - 1) for (g in JOINS) {
            val q = g.split(' '); if (i + q.size >= w.size || q.indices.any { w[i + it].second != q[it] }) continue
            val right = all(w.subList(i + q.size, w.size), depth + 1) ?: continue
            val split = unmarked(w.subList(0, i), depth + 1); var left = split?.last() ?: clause(w.subList(0, i))
            // "Torch aur wifi band karo": the first half borrows the verb of the second.
            if (left == null && g in setOf("aur", "and", "¦")) { val v = w.subList(i + q.size, w.size); val k = v.indexOfFirst { it.second in VERBS.values || it.second in setOf("on", "off", "band", "chalu") }; if (k > 0 && w.subList(0, i).none { it.second in VERBS.values }) left = clause(w.subList(0, i) + v.drop(k)) }
            if (left == null) continue
            // Inside a message only a clear command ends the message.
            if (Regex("^(?:text|whatsapp|take a note|type) .*").matches(left.first) && !right[0].second) continue
            if (right[0].first in EMPTY) continue
            return (split ?: listOf(left)) + right
        }
        return unmarked(w, depth) ?: clause(w)?.let { listOf(it) } ?: if (depth == 0) torn(w) else null
    }
    /** One part of it makes no sense. The others are done all the same, and that one is asked about. */
    private fun torn(w: List<Pair<String, String>>): List<Pair<String, Boolean>>? {
        fun raw(l: List<Pair<String, String>>) = l.filter { it.second != "¦" }.joinToString(" ") { it.first } to true
        // "Mom ko call karo, agar wo na uthaye to …": the first half now, and nobody can tell when the second comes true.
        for (i in 2 until w.size - 1) if (w[i].second in setOf("agar", "jab", "jaise")) clause(w.subList(0, i))?.takeIf { it.second && !OPEN.matches(it.first) }?.let { return listOf("${it.first} and if something happens" to true) }
        for (i in 1 until w.size - 1) for (g in JOINS) {
            val q = g.split(' '); if (i + q.size >= w.size || q.indices.any { w[i + it].second != q[it] }) continue
            val left = clause(w.subList(0, i))?.takeIf { it.second && !OPEN.matches(it.first) }; val rest = w.subList(i + q.size, w.size); val right = all(rest, 1)
            if (left != null && right == null) return listOf(left, raw(rest)); if (left == null && right != null && right[0].second && right[0].first !in EMPTY && g != "¦") return listOf(raw(w.subList(0, i))) + right
        }
        return null
    }
    /** Speech has no commas: in "wifi band karo bluetooth on karo" the first verb is the border, as long as both sides stand on their own. */
    private fun unmarked(w: List<Pair<String, String>>, depth: Int): List<Pair<String, Boolean>>? {
        if (depth < 7) for (i in 1 until w.size - 1) {
            if (w[i].second !in ENDS || w[i + 1].second in LINKS) continue
            val left = clause(w.subList(0, i + 1)) ?: continue; if (!left.second || OPEN.matches(left.first)) continue
            val right = all(w.subList(i + 1, w.size), depth + 1) ?: continue; if (right[0].first in EMPTY || !right[0].second) continue
            return listOf(left) + right
        }
        return null
    }
    private val ENDS = VERBS.values.toSet() + setOf("jao", "aao", "lo", "hai", "on", "off")
    private val LINKS = setOf("aur", "phir", "and", "then", "uske", "iske", "saath", "ki", "¦")
    private val EMPTY = setOf("yes", "no", "hello", "good job", "thank you", "how are you", "im happy", "im sad", "stop")
    /** Something is still missing here, or these words are just as likely part of a name. */
    private val OPEN = Regex("(?:remind me|text|whatsapp|take a note|note|type|say|write|email) ?.*|make a call|send a message|stop|close yourself|yes|no|hello|play")

    /** What "haan" and "nahi" and the like mean as an answer. */
    fun yes(raw: String): Boolean? { val l = words(raw).joinToString(" ") { it.second }; return when { l in HALF -> null; YES.matches(l) -> true; NO.matches(l) -> false; else -> null } }
    /** They belong to an answer, "that one" or "do it", but are none by themselves. */
    private val HALF = "one that it do hai karo kar of course ahead you mind".split(' ').toSet()
    private val YES = Regex("(?:(?:yes|yeah|yep|yup|ya|ok|okay|sure|please|right|correct|exactly|haan|ha|ji|bilkul|thik|sahi|hai|do|it|karo|that|one|wahi|go|ahead|absolutely|of|course|kar) ?)+")
    private val NO = Regex("(?:(?:no|nope|nah|not|nahi|na|mat|wrong|galat|hai|that|one|karo|dont|never|mind|rehne|do|ji|thanks|thank|you) ?)+")
}
