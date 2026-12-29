package dolls.brain

/** Things to try, by subject. Every one of them is checked against the real grammar in the tests. */
class Subject(val title: String, val icon: String, val note: String, val says: List<String>, /** Needs to press buttons in other apps. */ val hands: Boolean = false)

object Examples {
    val subjects = listOf(
        Subject("Messages & calls", "chat", "Written, shown to you, then sent", listOf("Text Mom I’m running late", "WhatsApp Sara where are you?", "Tell Sam I’ll be there at five", "Call Dad", "Video call Sara on WhatsApp", "Write an email to Sam")),
        Subject("Apps & web", "map", "Anything that is on your phone", listOf("Open the camera", "Search YouTube for sourdough", "Search the web for high tide times", "Navigate to the nearest pharmacy", "Find Italian restaurants nearby", "What’s the weather tomorrow?", "Translate good morning into Spanish", "Show me pictures of red pandas", "Open the settings")),
        Subject("Time", "clock", "They ring a little bell", listOf("Set a timer for ten minutes", "Wake me up at 6:30", "Remind me to water the plants at six", "Remind me to stretch every 30 minutes", "Start a stopwatch", "Cancel the timer", "Put dentist in my calendar for Friday at 3", "What time is it?")),
        Subject("Your phone", "phone", "Light, sound and switches", listOf("Turn on the torch", "Turn the volume up", "Set the brightness to 40 percent", "Turn on do not disturb", "Open the Wi-Fi settings", "How full is the battery?", "Make the letters bigger", "Find my phone", "Take a selfie")),
        Subject("Press & scroll", "hand", "In whatever app is open", listOf("Show numbers", "Tap number 7", "Tap Send", "Scroll down", "Go back", "Take a screenshot", "Type see you soon", "Read the screen"), hands = true),
        Subject("Music", "note", "In your own music app", listOf("Play some lo-fi music", "Pause the music", "Next song", "Turn the volume down")),
        Subject("Lists & sums", "book", "Little things to remember", listOf("Add milk and eggs to my list", "Take milk off my list", "Show my list", "Take a note: call the plumber back", "What’s 18 percent of 64?", "How many cups are in a litre?", "Clear my list")),
        Subject("Just for fun", "heart", "They love an audience", listOf("Let’s play a game", "Do a flip!", "Dance!", "Tell me a joke", "Tell me a fun fact", "Count down from five", "Put on a crown", "Change your clothes", "Make yourself bigger", "Go to the left", "Take a nap", "Do your special move")),
    )

    /** For the line on the home page. Nothing in here calls or writes to anybody when tapped. */
    val ideas = listOf("Set a timer for ten minutes", "Tell me a joke", "Play some lo-fi music", "Remind me to water the plants at six", "Open the camera", "What’s 18 percent of 64?", "Turn on the torch", "Navigate to the nearest pharmacy", "Add milk and eggs to my list", "Turn the volume down", "Do a flip!", "Put on a crown", "Count down from five")
}
