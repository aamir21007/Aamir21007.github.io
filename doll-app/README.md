# Dolls

An Android app with ten little pixel dolls that live on the phone's screen. They wander, climb, nap, chat in
mumbles, and carry out spoken commands. Everything is set up on the phone itself: no computer, no account, and
the app has no internet permission.

## Install

Open one of these on the phone and tap the finished download:

* **[Dolls.apk](download/Dolls.apk)**: everything, including pressing buttons in other apps.
* **[Dolls-lite.apk](download/Dolls-lite.apk)**: the same without the part that presses buttons. Some phones
  refuse to install apps that ask for that.

Either one can be installed over the other later; nothing is lost.

## Where things are

| Folder | What it is |
| --- | --- |
| `engine/` | Pure Kotlin, no Android. Doll models and painter (`art`), animation (`motion`), behaviour (`mind`), mumbling (`voice`), understanding commands (`brain`), jokes and facts (`talk`), landscape (`scene`). Has the tests. |
| `app/` | The Android app. `ui` screens, `stage` dolls on the real screen, `doer` carrying out commands, `core` settings. |
| `app/src/full/` | The accessibility service, only in the full edition. |
| `preview/` | Draws the app's screens to pictures on a computer without any Android tools. |
| `tools/` | Launcher entries, icons, signing, and the robot that tests the app on emulators. |

## Common changes

* **A new doll**: add it to `engine/.../art/Cast.kt`, its character to `motion/Soul.kt`, its lines to `talk/`.
* **A new animation**: add a clip in `engine/.../motion/Clips.kt`; behaviour picks it up in `mind/Critter.kt`.
* **A new command**: add a pattern in `brain/Grammar.kt`, an example in `brain/Examples.kt`, and carry it out in
  `app/.../doer/Doer.kt`.
* **A new name or icon**: `tools/looks.py` and `engine/.../studio/Icons.kt`. Existing entries must keep their names.
* **Colours of the app**: `app/.../ui/Theme.kt`.

## Build and test

```
gradle -p engine test                                # behaviour, commands, animation, sounds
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

Fonts: Onest and Jersey 10, both under the SIL Open Font License. Everything else, including all dolls, sounds,
animations and texts, was made for this app.
