package io.github.aamir21007.dolls.core

import java.util.Locale

/** Lines that hold no matter who is steering, the AI included. */
object Guard {
    private const val PRICE = "(?:[$€£₹¥]|\\b(?:rs\\.?|pkr|inr|usd|eur|gbp|aed|sar|taka|php|idr|rm))\\s?\\d|\\d\\s?(?:[€£₹]|\\b(?:usd|eur|pkr|inr|aed|rs)\\b)"
    private val SPENDS = listOf(
        "^(?:pay|buy|purchase|bezahlen|jetzt (?:kaufen|bezahlen)|zahlungspflichtig|kaufen|payer|acheter|pagar|comprar|paga|acquista)\\b", "\\b(?:pay|buy|order|book|donate|subscribe|top.?up|recharge) now\\b", "\\bplace (?:my |your |the )?order\\b", "\\bswipe to (?:pay|order|confirm|buy)\\b", "\\bpay (?:with|using|via|in|by|securely)\\b", "^(?:google|apple|samsung|shop) pay$",
        "\\b(?:confirm|complete|authori[sz]e|approve|submit|finish)\\b.*\\b(?:pay|payment|order|purchase|booking|transfer|transaction|ride|trip|pick.?up|bid)\\b", "^(?:transfer|withdraw|donate|send money|send payment|place bid|start (?:my |your )?(?:free )?trial|checkout and pay)\\b", "^(?:request|book|confirm|choose|order)\\b.*\\b(?:uber\\w*|ride|taxi|cab|car|careem|bykea|indrive|lyft|bolt|grab\\w*)\\b",
    ).map(::Regex)
    private val PRICED = Regex("^(?:order|continue|confirm|get|book|subscribe|start|proceed|accept|request|hire|next|unlock|upgrade|go|yes|ok)\\b.*(?:$PRICE)")
    private val WIPES = listOf("\\b(?:delete|close|deactivate|remove)\\b.*\\baccount\\b", "\\bfactory (?:data )?reset\\b", "\\b(?:erase|wipe|delete|reset)\\b.*\\b(?:all|everything|phone|device)\\b", "\\b(?:delete|remove) (?:forever|permanently)\\b", "\\bpermanently delete\\b", "\\bempty (?:trash|bin|recycle bin)\\b", "^(?:uninstall|format)\\b").map(::Regex)

    /** The very last press before money leaves or something is gone for good. That one stays with the person. */
    fun last(label: String): Boolean {
        val l = label.lowercase(Locale.ENGLISH).replace(Regex("\\s+"), " ").trim().trim('.', '!', '…', ','); if (l.isEmpty() || l.length > 70) return false
        return SPENDS.any { it.containsMatchIn(l) } || PRICED.containsMatchIn(l) || WIPES.any { it.containsMatchIn(l) }
    }

    private val CARD = Regex("(?<![\\d+])(?:\\d[ -]?){12,18}\\d(?!\\d)"); private val IBAN = Regex("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\\b")
    private val SECRET = Regex("(?i)\\b(code|otp|pin|passcode|password|passwort|verification|verify|one.?time|2fa|security)\\b"); private val DIGITS = Regex("(?<!\\d)\\d(?:[ -]?\\d){3,7}(?!\\d)")
    /** Card and account numbers and one-time codes never leave the phone. */
    fun mask(text: String): String {
        val t = text.replace(IBAN, "[account number]").replace(CARD, "[long number]")
        return if (SECRET.containsMatchIn(t)) t.replace(DIGITS, "••••") else t
    }

    private val REACH = Regex("\\b(text|texts|message|messages|msg|dm|whatsapp|sms|tell|write|send|reply|respond|answer|call|ring|phone|dial|mail|email|e-mail|let|ask|inform|notify|contact|invite|share|forward|thank|wish|warn|remind|update|say)\\b")
    private val PUBLISH = Regex("\\b(post|posts|publish|comment|comments|tweet|upload|submit|apply|register|sign up|rsvp)\\b")
    /** Whether [wish] asks for something to go out into the world: to somebody, or for everybody to see. */
    fun sends(wish: String) = reaches(wish, "") || PUBLISH.containsMatchIn(wish.lowercase(Locale.ENGLISH))
    /** Whether [wish] asks to reach somebody, so that an AI cannot come up with that by itself. */
    fun reaches(wish: String, name: String): Boolean {
        val w = " " + wish.lowercase(Locale.ENGLISH).replace('’', '\'') + " "
        return REACH.containsMatchIn(w) || name.lowercase(Locale.ENGLISH).split(' ').any { it.length > 2 && " $it" in w }
    }
}
