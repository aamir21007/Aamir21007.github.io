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

What the dolls hear appears in a thought cloud while it is being said. Then, without asking back:

1. The phone itself understands most commands (`brain/Grammar.kt`). This works without internet. Messages are put
   into the right words on the way (`brain/Relay.kt`): "ask Ali if he is coming" is sent as "Are you coming?". What
   cannot be put safely is not sent.
2. Weather, news, exchange rates, translations and facts are looked up on free services that need no account
   (`core/Finder.kt`).
3. Anything else goes to Gemini, if there is a key in the settings (`doer/Mind.kt`). It can use the dolls' commands,
   look things up, and work in other apps by reading the screen and pressing buttons, step by step until it is done.
4. Without internet or a key, the closest command the phone knows is offered instead.

A command with a time waits for it: "call Mom at 5 pm", "text Mom good morning every day at 8", "silence my phone
until 7". The phone's alarm clock wakes the dolls (`doer/Laters.kt`). If the phone is locked or nobody is out just
then, a note waits on the screen, and it is done as soon as the phone is opened. Everything that is planned is listed
on the Tricks page under "Coming up".

Commands wait for each other. "Stop", the cross in the cloud, or "Stop it" in the doll's menu ends everything. A
few seconds to change one's mind before calls and messages can be switched on in the settings.

**What leaves the phone.** Lookups send the question itself. Gemini gets the request, up to three exchanges of the
last five minutes, the names of apps and contacts that fit, and, when it works inside another app, what the screen
shows. On Google's free plan that may be used to improve Google's products. The key stays on the phone and out of
backups. `core/Guard.kt` holds the limits that Gemini cannot talk its way around: password fields are never read,
card numbers and codes are blanked out, messages and calls only go to people the request names, and the last tap on
"Pay", "Delete" and the like is left to a human finger.

## Doll physics

Off: a doll stays exactly where it is put, even in mid-air. On: it falls, gets hurt and cries. One that is bothered
too often walks off, and somebody else stands in for five minutes (`mind/Critter.kt`, `mind/Rota.kt`).

## Where things are

| Folder | What it is |
| --- | --- |
| `engine/` | Pure Kotlin, no Android. Doll models and painter (`art`), animation (`motion`), behaviour (`mind`), mumbling (`voice`), understanding commands (`brain`), jokes and facts (`talk`), landscape (`scene`). Has the tests. |
| `app/` | The Android app. `ui` screens, `stage` dolls on the real screen, `doer` carrying out commands, `core` settings, lookups and the conversation with Gemini. |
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
* **What Gemini may do**: the list of tools in `app/.../doer/Mind.kt`; its limits in `core/Guard.kt`.
* **Colours of the app**: `app/.../ui/Theme.kt`. The glass itself: `ui/Lens.kt` (Android 13 and newer), `ui/Glass.kt`.

## Build and test

```
gradle -p engine test                                # behaviour, commands, animation, sounds
gradle -p preview test                               # lookups and Gemini, against pretend servers
gradle -p preview live                               # the same questions to the real services
gradle -p preview shots --args="/tmp/out home-day"   # pictures of the screens; names are in Shots.kt
gradle -p . :app:assembleFullRelease                 # needs the Android SDK
```

GitHub Actions does all of this on every push. It also uses the app on Android 8, 11, 15 and 16 emulators
(`tools/phonetest.py`) and puts pictures of every step into the log.

## Releases

Android only installs an update over the old app if both are signed with the same key. The key is
`tools/key.enc`, encrypted; the owner of the app has the passphrase. `tools/sign.py` signs a build with it.
Raise `versionCode` in `app/build.gradle.kts` for every release.

## Third-party parts

Fonts: Onest and Jersey 10, both under the SIL Open Font License. Answers come from Open-Meteo, ExchangeRate-API,
Google News, the BBC, Wikipedia, Wiktionary, Wikidata, MyMemory and Gemini; the app names the source. Everything else, including
all dolls, sounds, animations and texts, was made for this app.
