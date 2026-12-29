# Dolls

An Android app with eleven little pixel dolls that live on the phone's screen. They wander, climb, nap, chat in
mumbles, and carry out what you say or type. Everything is set up on the phone itself: no computer and no account.

## Install

Open one of these on the phone and tap the finished download:

* **[Dolls.apk](download/Dolls.apk)**: everything, including pressing buttons in other apps.
* **[Dolls-lite.apk](download/Dolls-lite.apk)**: the same without the part that presses buttons. Some phones
  refuse to install apps that ask for that.

Either one can be installed over the other later; nothing is lost.

## How a command is carried out

No AI service is involved. What the dolls understand, they understand on the phone, with rules that are part of the app.

1. **Listening** (`stage/Ear.kt`, `brain/Heard.kt`). The phone's own speech service turns speech into text, in English
   and Hindi. `Heard` decides when somebody has finished: a complete command needs a short pause, a sentence that
   ends in "and" or "aur" a long one, a message that is being dictated something in between. "That's all" ends it at
   once. What the dolls hear appears in a thought cloud while it is being said.
2. **Understanding** (`brain/Brain.kt`, `brain/Grammar.kt`). A sentence may hold several wishes: "first do this, and
   while you're at it play some music, then ...". Hindi is turned into the same steps (`brain/Hindi.kt`); the dolls
   always answer in English. Messages are put into the right words on the way (`brain/Relay.kt`): "ask Ali if he is
   coming" is sent as "Are you coming?". What cannot be put safely is not sent.
3. **Doing** (`doer/Doer.kt`, `stage/Show.kt`). One step after the other, without asking back. The full edition also
   presses buttons, types and scrolls in other apps (`app/src/full/`).
4. **Looking things up** (`core/Finder.kt`). Weather, news, exchange rates, translations and facts come from free
   services that need no account. Anything else opens as a web search.
5. **Asking.** What makes no sense, lacks something or gets stuck halfway is asked about, and the job goes on with the
   answer. If the answer explains a new way of saying something, the dolls remember it; it is listed on the Tricks page.

A command with a time waits for it: "call Mom at 5 pm", "text Mom good morning every day at 8", "silence my phone
until 7". The phone's alarm clock wakes the dolls (`doer/Laters.kt`). If the phone is locked or nobody is out just
then, a note waits on the screen, and it is done as soon as the phone is opened. Everything that is planned is listed
on the Tricks page under "Coming up".

Commands wait for each other. "Stop", the cross in the cloud, or "Stop it" in the doll's menu ends everything.
"Close yourself" shuts the whole app down. A few seconds to change one's mind before calls and messages can be
switched on in the settings.

**What leaves the phone.** A lookup sends the question itself to the service that answers it. Speech goes wherever the
phone's speech service sends it; many phones can do it offline. Nothing else leaves. What the dolls read on the screen
stays in the app, password fields are never read, and the last tap on "Pay", "Delete" and the like is left to a human
finger (`core/Guard.kt`).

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
| `tools/` | Launcher entries, icons, signing, and the robot that tests the app on emulators. |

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
* **How long the dolls wait for the next word**: `patience()` in `brain/Heard.kt`.
* **Colours of the app**: `app/.../ui/Theme.kt`. The glass itself: `ui/Lens.kt` (Android 13 and newer), `ui/Glass.kt`.

## Build and test

```
gradle -p engine test                                # behaviour, commands, animation, sounds
gradle -p preview test                               # lookups, against pretend servers
gradle -p preview live                               # the same questions to the real services
gradle -p preview shots --args="/tmp/out home-day"   # pictures of the screens; names are in Shots.kt
gradle -p . :app:assembleFullRelease                 # needs the Android SDK
```

GitHub Actions does all of this on every push. It also uses the app on Android 8, 11, 15 and 16 emulators
(`tools/phonetest.py`) and puts pictures of every step into the log.

## Releases

Android only installs an update over the old app if both are signed with the same key. From version 2.0 on that is
`tools/key2.enc`, encrypted; the owner of the app has the passphrase. `tools/sign.py` signs a build with it. Version 1.0
was signed with `tools/key.enc` and has to be uninstalled before a newer one goes on.
Raise `versionCode` in `app/build.gradle.kts` for every release.

## Third-party parts

Fonts: Onest and Jersey 10, both under the SIL Open Font License. Answers come from Open-Meteo, ExchangeRate-API,
Google News, the BBC, Wikipedia, Wiktionary, Wikidata and MyMemory; the app names the source. Everything else,
including all dolls, sounds, animations and texts, was made for this app.
