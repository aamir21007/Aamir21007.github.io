package dolls.brain

/** Things to try, by subject. Every one of them is checked against the real grammar in the tests. */
class Subject(val title: String, val icon: String, val note: String, val says: List<String>, /** Needs to press buttons in other apps. */ val hands: Boolean = false, /** Too free for the built-in grammar: these go to the AI. */ val ai: Boolean = false)

object Examples {
    val subjects = listOf(
        Subject("Messages & calls", "chat", "Sent straight away. Say stop to call one off", listOf("Text Mom I’m running late", "Text Mom good morning every day at 8", "WhatsApp Sara where are you?", "Tell Sam I’ll be there at five", "Call Dad", "Call Dad at 5 pm", "Video call Sara on WhatsApp", "Write an email to Sam")),
        Subject("Ask me anything", "bulb", "I look it up and tell you", listOf("What’s the weather tomorrow?", "How tall is Mount Everest?", "What’s the news?", "Who invented the telephone?", "What time is it in Tokyo?", "How far is the moon?", "Translate good morning into Spanish", "How many rupees are 20 dollars?")),
        Subject("In your own words", "spark", "With a free Gemini key: whole errands, any way you say them", listOf("Let Mom know I’m running late and put on something calm", "Find a quick pasta recipe and add what I need to my list", "I can’t sleep, sort my phone out for the night", "Look up when the next full moon is and remind me that evening", "Open my messages and tell me who wrote last"), ai = true),
        Subject("Apps & web", "map", "Anything that is on your phone", listOf("Open the camera", "Search YouTube for sourdough", "Search the web for high tide times", "Navigate to the nearest pharmacy", "Find Italian restaurants nearby", "Show me pictures of red pandas", "Open the settings")),
        Subject("Time", "clock", "They ring a little bell", listOf("Set a timer for ten minutes", "Wake me up at 6:30", "Remind me to water the plants at six", "Remind me to stretch every 30 minutes", "Start a stopwatch", "Cancel the timer", "Put dentist in my calendar for Friday at 3", "What’s on my calendar tomorrow?", "What time is it?")),
        Subject("Your phone", "phone", "Light, sound and switches", listOf("Turn on the torch", "Turn off the torch in ten minutes", "Turn the volume up", "Set the brightness to 40 percent", "Turn on do not disturb", "Open the Wi-Fi settings", "How full is the battery?", "Make the letters bigger", "Find my phone", "Take a selfie", "Record a voice note")),
        Subject("Press & scroll", "hand", "In whatever app is open", listOf("Show numbers", "Tap number 7", "Tap Send", "Scroll down", "Go back", "Take a screenshot", "Type see you soon", "Read the screen"), hands = true),
        Subject("Music", "note", "In your own music app", listOf("Play some lo-fi music", "Pause the music", "Next song", "Turn the volume down")),
        Subject("Lists & sums", "book", "Little things to remember", listOf("Add milk and eggs to my list", "Take milk off my list", "Show my list", "Take a note: call the plumber back", "What’s 18 percent of 64?", "How many cups are in a litre?", "Clear my list")),
        Subject("Just for fun", "heart", "They love an audience", listOf("Let’s play a game", "Do a flip!", "Dance!", "Tell me a joke", "Tell me a fun fact", "Count down from five", "Put on a crown", "Change your clothes", "Make yourself bigger", "Go to the left", "Stay there", "Walk around", "Turn on doll physics", "Take a nap", "Do your special move")),
    )

    /** For the line on the home page. Nothing in here calls or writes to anybody when tapped. */
    val ideas = listOf("Set a timer for ten minutes", "What’s the weather tomorrow?", "Tell me a joke", "Play some lo-fi music", "Remind me to water the plants at six", "Open the camera", "What’s 18 percent of 64?", "Turn on the torch", "Navigate to the nearest pharmacy", "Add milk and eggs to my list", "Turn the volume down", "Do a flip!", "Put on a crown", "Count down from five")
}
