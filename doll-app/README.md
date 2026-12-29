# Dolls

An Android app with eleven little pixel dolls that live on the phone's screen. They wander, climb, nap, chat in
mumbles, answer to their names, and carry out what you say or type. Everything is set up on the phone itself: no
computer and no account.

## Install

Open one of these on the phone and tap the finished download:

* **[Dolls.apk](download/Dolls.apk)**: everything, including pressing buttons in other apps.
* **[Dolls-lite.apk](download/Dolls-lite.apk)**: the same without the part that presses buttons. Some phones
  refuse to install apps that ask for that.

Either one can be installed over the other later; nothing is lost. From version 3.0 on both are about 110 MB, most of it
the ears and the voice, so that neither needs the internet.

## How a command is carried out

No AI service is involved. What the dolls understand, they understand on the phone, with rules that are part of the app.

0. **Being called** (`stage/Mic.kt`, `brain/Names.kt`). "Hey, Pom!" is noticed by a small listener that runs on the
   phone and knows nothing but the names of the dolls that are out. It hears through the phone, or through earphones
   when the phone is out of reach (`stage/Phones.kt`). Nothing is recorded or sent. A new name works at once.
1. **Listening** (`stage/Ear.kt`, `stage/Scribe.kt`, `brain/Heard.kt`). A scribe inside the app writes down English, on
   the phone alone. The sound of the last half minute is kept in memory (`stage/Mic.kt`), so it begins with the very
   first word, and names from the contacts, the apps and the screen are told to it as hints (`voice/Script.kt`). The
   phone's own speech service listens to the same sound, for Hindi and as a second opinion. `Heard` decides when
   somebody has finished: a complete command needs a short pause, a sentence that ends in "and" or "aur" a long one, a
   message that is being dictated something in between. "That's all" ends it at once. A pause is a moment without new
   words, not without sound: a fan, a television or a machine in the background would otherwise never let a sentence end
   (`end` in `voice/Breaths.kt`). What the dolls hear appears in a thought cloud while it is being said. To a scribe
   every sound a doll makes looks like a little word, "so" or "who". `Voice` remembers when there was one, and `ways` in
   `voice/Script.kt` hands the brain every way to read the sentence without it.
2. **Understanding** (`brain/Brain.kt`, `brain/Grammar.kt`). A sentence may hold several wishes: "first do this, and
   while you're at it play some music, then ...". The border between two wishes is also found when no word marks it
   ("turn off the wifi open YouTube"). Hindi is turned into the same steps (`brain/Hindi.kt`); the dolls
   always answer in English. Messages are put into the right words on the way (`brain/Relay.kt`): "ask Ali if he is
   coming" is sent as "Are you coming?". What cannot be put safely is not sent.
   For anything about money the payment app opens; paying stays with the person.
   `brain/Post.kt` is about writing: "write a message to Ali that ..." is a message to Ali, never the word "message". With
   somebody's chat on the screen, "write that I'm late" goes to that somebody. `brain/Mend.kt` repairs words that were
   nearly heard right, going by the names on the phone and what stands on the screen.
3. **Doing** (`doer/Doer.kt`, `stage/Show.kt`). One step after the other, without asking back. The full edition also
   presses buttons, types and scrolls in other apps (`app/src/full/`). It has not been told how those apps work: it
   looks for the search, writes, picks the entry that fits and presses play, going by what a person would see
   (`brain/Pick.kt`, `brain/Find.kt`). A step that fails takes only those with it that build on it.
4. **Looking things up** (`core/Finder.kt`). Weather, news, exchange rates, translations and facts come from free
   services that need no account. Anything else opens as a web search.
5. **Asking.** What makes no sense, lacks something or gets stuck halfway is asked about, and the job goes on with the
   answer. If the answer explains a new way of saying something, the dolls remember it; it is listed on the Tricks page.
6. **Speaking** (`stage/Talker.kt`). Mumbles for everything that is fun, real words where they matter: a question, or
   an answer that nobody can see. The voice is made on the phone. With earphones in the dolls chat like a friend
   (`talk/Pal.kt`) and can be answered without another "hey".

A command with a time waits for it: "call Mom at 5 pm", "text Mom good morning every day at 8", "silence my phone
until 7". The phone's alarm clock wakes the dolls (`doer/Laters.kt`). If the phone is locked or nobody is out just
then, a note waits on the screen, and it is done as soon as the phone is opened. Everything that is planned is listed
on the Tricks page under "Coming up".

Commands wait for each other, but never behind a question: if the next one has been said already, the doll says what is
the matter and goes on (`question` in `stage/Show.kt`). "Stop", the cross in the cloud, or "Stop it" in the doll's menu
ends everything.
"Close yourself" shuts the whole app down. A few seconds to change one's mind before calls and messages can be
switched on in the settings.

**What leaves the phone.** A lookup sends the question itself to the service that answers it. The app's own ears never
send anything. What the phone's speech service gets to hear goes wherever it sends it: many phones can do it offline, and
"Only on this phone" insists on that. In Skydive Mode it is asked only about what made no sense in English. Nothing
else leaves. What the dolls read on the screen
stays in the app, password fields are never read, and the last tap on "Pay", "Delete" and the like is left to a human
finger (`core/Guard.kt`).

## Skydive Mode

A switch in the settings, on the home page and in the doll's menu, or "turn on Skydive Mode". Off: everything is as
described above. On, with the full edition and its hands:

* **Rockets.** Every doll gets one strapped on (`art/Rocket.kt`, `suitUp` in `mind/Critter.kt`) and flies to whatever is
  about to be pressed (`press`, and `aim` in `stage/Show.kt`): 0.2 to 0.45 seconds from anywhere. Android does not let
  touches through another app's window, so while a doll is in the air it is drawn on the sheet of the hands.
* **Ears that never close.** No "hey" is needed. Dolls only mumble then when somebody talks to them or touches them. One second of quiet ends a command (`Heard(brisk = true)`). What makes no
  sense as a command is left alone (`Brain.overhear`, `judge` in `stage/Show.kt`): people also talk to each other.
* **Apps are opened from their own picture**, on the home screen or in the list of all apps (`launch` in
  `doer/Doer.kt`). To recognise the home screen on Android 11 and later, the manifest has to ask for it in `<queries>`.
* **Eyes on the screen.** The page is read again whenever something on it changes (`watch` in `HandsService.kt`), so the
  next command starts from what is there now.
* **Suggestions.** "Shall we fly to YouTube?" A yes is enough. They go by which apps are opened when (`brain/Hunch.kt`),
  which is remembered on the phone only while suggestions are on.
* **The flight bar** (`ui/Bar.kt`) shows what is heard and done, with buttons to close the ears, to write, to stop, and to
  end the mode.
* **In the phone's settings too.** Android hides everything that floats there. While they are open, dolls and bar move to
  the layer that belongs to the hands (`Loft` in `stage/Pane.kt`), and back again afterwards.

## Doll physics

Off: a doll stays exactly where it is put, even in mid-air. On: it falls, gets hurt and cries. One that is bothered
too often walks off, and somebody else stands in for five minutes (`mind/Critter.kt`, `mind/Rota.kt`).

## Where things are

| Folder | What it is |
| --- | --- |
| `engine/` | Pure Kotlin, no Android. Doll models and painter (`art`), animation (`motion`), behaviour (`mind`), mumbling (`voice`), understanding commands (`brain`), jokes and facts (`talk`), landscape (`scene`). Has the tests. |
| `app/` | The Android app. `ui` screens, `stage` dolls on the real screen, `doer` carrying out commands, `core` settings and lookups. |
| `app/src/full/` | The accessibility service, only in the full edition. |
| `preview/` | Draws the app's screens to pictures on a computer without any Android tools, and tests `core`. |
| `tools/` | Launcher entries, icons, the parts for ears and voice, signing, and the robot that tests the app on emulators. |

## Common changes

* **A new doll**: add it to `engine/.../art/Cast.kt`, its character to `motion/Soul.kt`, its lines to `talk/`.
* **A new animation**: add a clip in `engine/.../motion/Clips.kt`; behaviour picks it up in `mind/Critter.kt`.
* **A new command**: add a pattern in `brain/Grammar.kt`, an example in `brain/Examples.kt`, and carry it out in
  `app/.../doer/Doer.kt`.
* **A new name or icon**: `tools/looks.py` and `engine/.../studio/Icons.kt`. Existing entries must keep their names.
* **Something new to look up**: `app/.../core/Finder.kt`, with a made-up answer in `preview/src/test/.../CoreTest.kt`.
* **More questions a minute from Wikipedia**: it answers more often if the app names a contact, a website or an e-mail
  address. There is none in it; add yours to `AGENT` in `app/.../core/Net.kt` if you want to.
* **More Hindi**: `brain/Hindi.kt`, with new sentences in `HindiTest.kt`.
* **How long the dolls wait for the next word**: `patience()` in `brain/Heard.kt`. In Skydive Mode it is always one second.
* **What a rocket looks like**: `art/Rocket.kt`. **How fast it flies**: `fly()` in `mind/Critter.kt`.
* **How easily they answer to their names**: the numbers after `#` in `calls()` in `voice/Sounds.kt`. Lower ones notice
  more, and get it wrong more often.
* **Who speaks with which voice**: `OWN` and `PACE` in `stage/Talker.kt`. **What they say in a chat**: `talk/Pal.kt`.
* **What to press in an app**: the words for search, play, skip and close are in `brain/Pick.kt`, with pages to try them
  on in `PickTest.kt`.
* **Colours of the app**: `app/.../ui/Theme.kt`. The glass itself: `ui/Lens.kt` (Android 13 and newer), `ui/Glass.kt`.

## Build and test

```
python3 tools/parts.py app                           # fetches the parts for ears and voice, once, and checks them
gradle -p engine test                                # behaviour, commands, animation, sounds
gradle -p preview test                               # lookups, against pretend servers
gradle -p preview live                               # the same questions to the real services
gradle -p preview shots --args="/tmp/out home-day"   # pictures of the screens; names are in Shots.kt
gradle -p . :app:assembleFullRelease                 # needs the Android SDK
```

GitHub Actions does all of this on every push. It also uses the app on Android 8, 11, 15 and 16 emulators
(`tools/phonetest.py`) and puts pictures of every step into the log. The hands practise there on two
pretend apps (`tools/standin/`): a messenger, and a film app with profiles, an offer and advertisements in the way. They
are built for the test phone alone.

## Releases

Android only installs an update over the old app if both are signed with the same key. From version 2.0 on that is
`tools/key2.enc`, encrypted; the owner of the app has the passphrase. `tools/sign.py` signs a build with it. Version 1.0
was signed with `tools/key.enc` and has to be uninstalled before a newer one goes on.
Raise `versionCode` in `app/build.gradle.kts` for every release.

A commit message with `[release]` in it prints both editions into the build log, without the big parts for ears and voice.
`tools/pack.py whole` puts those back in, from the same files that `tools/parts.py` fetched, and leaves out processors
that no phone has. Then the file is signed.

## Third-party parts

Fonts: Onest and Jersey 10, both under the SIL Open Font License. Answers come from Open-Meteo, ExchangeRate-API,
Google News, the BBC, Wikipedia, Wiktionary, Wikidata and MyMemory; the app names the source.

Ears and voice run on [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache License 2.0) with
[ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT License). The names are spotted by a model that the
sherpa-onnx project publishes, with its English word list; the voices are
[KittenTTS](https://github.com/KittenML/KittenTTS) nano (Apache License 2.0). `tools/parts.py` lists every file with the
place it comes from and its fingerprint. The scribe is the English zipformer that the
[icefall](https://github.com/k2-fsa/icefall) project trained on GigaSpeech, as published by sherpa-onnx (Apache License
2.0). [Silero VAD](https://github.com/snakers4/silero-vad) (MIT License) tells it when somebody is speaking.

Everything else, including all dolls, their mumbles, animations and texts, was made for this app.
