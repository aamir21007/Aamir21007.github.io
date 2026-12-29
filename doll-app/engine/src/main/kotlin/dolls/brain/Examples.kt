package dolls.brain

/** Things to try, by subject. Every one of them is checked against the real grammar in the tests. */
class Subject(val title: String, val icon: String, val note: String, val says: List<String>, /** Needs to press buttons in other apps. */ val hands: Boolean = false, /** Reaches other people: a tap only writes the example down, it does not send anything. */ val people: Boolean = false)

object Examples {
    val subjects = listOf(
        Subject("Messages & calls", "chat", "Sent straight away. Say stop to call one off", listOf("Text Mom I’m running late", "Text Mom good morning every day at 8", "WhatsApp Sara where are you?", "Tell Sam I’ll be there at five", "Call Dad", "Call Dad at 5 pm", "Video call Sara on WhatsApp", "Write an email to Sam"), people = true),
        Subject("Ask me anything", "bulb", "I look it up and tell you", listOf("What’s the weather tomorrow?", "How tall is Mount Everest?", "What’s the news?", "Who invented the telephone?", "What time is it in Tokyo?", "How far is the moon?", "Translate good morning into Spanish", "How many rupees are 20 dollars?")),
        Subject("All in one go", "spark", "One breath, several wishes: they do them one after another", listOf("First turn on the torch, and while you’re at it play some music, then set a timer for ten minutes", "Search YouTube for sourdough and play the first one", "Tell Mom I’m running late and then play some lo-fi music", "Turn the volume down, turn on do not disturb and wake me up at 7", "Watch cat videos on YouTube"), people = true),
        Subject("Hindi, too", "chat", "Speak Hindi, they answer in English", listOf("Torch jala do", "YouTube kholo", "Mummy ko message karo ki main late aaunga", "Papa ko call karo", "Subah 7 baje ka alarm laga do", "Paanch minute ka timer lagao", "Koi gaana bajao", "Awaaz thodi kam karo", "Kal mausam kaisa rahega?", "Pehle torch jalao, phir gaana bajao aur 10 minute ka timer lagao"), people = true),
        Subject("Apps & web", "map", "Anything that is on your phone", listOf("Open the camera", "Search YouTube for sourdough", "Search the web for high tide times", "Navigate to the nearest pharmacy", "Find Italian restaurants nearby", "Show me pictures of red pandas", "Open the settings")),
        Subject("Time", "clock", "They ring a little bell", listOf("Set a timer for ten minutes", "Wake me up at 6:30", "Remind me to water the plants at six", "Remind me to stretch every 30 minutes", "Start a stopwatch", "Cancel the timer", "Put dentist in my calendar for Friday at 3", "What’s on my calendar tomorrow?", "What time is it?")),
        Subject("Your phone", "phone", "Light, sound and switches", listOf("Turn on the torch", "Turn off the torch in ten minutes", "Turn the volume up", "Set the brightness to 40 percent", "Turn on do not disturb", "Open the Wi-Fi settings", "How full is the battery?", "Make the letters bigger", "Find my phone", "Take a selfie", "Record a voice note")),
        Subject("Press & scroll", "hand", "In whatever app is open", listOf("Show numbers", "Tap number 7", "Tap Send", "Open the second one", "Skip the ad", "Search for headphones here", "Scroll down", "Go back", "Take a screenshot", "Type see you soon", "Read the screen"), hands = true),
        Subject("Music", "note", "In your own music app", listOf("Play some lo-fi music", "Play rain sounds on YouTube", "Pause the music", "Next song", "Turn the volume down")),
        Subject("Lists & sums", "book", "Little things to remember", listOf("Add milk and eggs to my list", "Take milk off my list", "Show my list", "Take a note: call the plumber back", "What’s 18 percent of 64?", "How many cups are in a litre?", "Clear my list")),
        Subject("Just for fun", "heart", "They love an audience", listOf("Let’s play a game", "Do a flip!", "Dance!", "Tell me a joke", "Tell me a fun fact", "Count down from five", "Put on a crown", "Change your clothes", "Make yourself bigger", "Go to the left", "Stay there", "Walk around", "Turn on doll physics", "Take a nap", "Do your special move")),
    )

    /** For the line on the home page. Nothing in here calls or writes to anybody when tapped. */
    val ideas = listOf("Set a timer for ten minutes", "What’s the weather tomorrow?", "Tell me a joke", "Play some lo-fi music", "Remind me to water the plants at six", "Open the camera", "What’s 18 percent of 64?", "Turn on the torch", "Navigate to the nearest pharmacy", "Add milk and eggs to my list", "Turn the volume down", "Do a flip!", "Put on a crown", "Count down from five")
}
