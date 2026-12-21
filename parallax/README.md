# PARALLAX — 1000-level impossible-geometry puzzle

Turn the structure until two paths **look** joined on screen. Then they **are** joined, and the ball can roll across.

## How to play

* **Drag** to turn the structure freely (pinch or mouse wheel to zoom).
* **▶** rolls the ball. Tap again (**❚❚**) to stop it. While the ball rolls the structure is locked, and while you turn the structure the ball stays still.
* **Lined-up views.** When you turn the structure to one of the special angles, it clicks into place and shows **LINED UP**. Only then can the ball cross a gap. All of these angles are 3D views, and none of them looks straight down. There are four kinds, which you meet one after the other:
  from a corner a little above, from one side halfway up, from a corner high above, and from one side low down.
* **The ball follows the track:** straight on if it can, otherwise it turns. At a dead end it tries the gap in front of it (in a lined-up view), else it drops onto lower track if there is some, else it rolls back.
* **Ramps** take the ball up and down.
* New things keep appearing (each one comes with a short tip the first time):

| first level | what |
|---|---|
| 3 | the first gap: line up a view to cross it |
| 8 | a second kind of angle: from one side |
| 13 | **glass gates** and **buttons**: roll over the button of the same colour to open the gate |
| 32 | **turning platforms**: tap one to give it a quarter turn |
| 43 | **bridges**: a dashed outline rises into a real bridge when you press its button |
| 60 | **riding** a platform: stop the ball on it, then tap it to carry the ball round |
| 144 | from a corner, high above |
| 167 | **drops**: the ball can fall onto lower track (there is no way back up) |
| 167 | from one side, low down |
| 261 | **gems**: collect them all to open the glass case around the pin |

* Top right: **↻** restart, **▦** level select (10 packs of 100; replay any level you have unlocked).
* Bottom left: **💡 hint** gives only the **next step**: which kind of view to use, which tile to stop on (it glows), or which platform to tap. **Show me** turns the structure to that view for you. Ask again for the following step. Long levels need several hints.
* Top left: sound on/off.

## Difficulty

Every level was built by the generator and solved by the solver (`engine.js`), so every level can be cleared. Each level is harder than the one before it:

* the **fewest moves** needed (rolls, stops and platform turns) **never goes down**, from 1 move at the start to 12 at the end,
* and a **difficulty score** goes **up at every single level**. It counts the moves, how many lined-up views and which kinds, platform turns, buttons and gems, how many places the ball can get to, and how many of those are dead ends.

Next-door levels are always built in different styles: plain, flat, towers, zigzags, stairs, long beams, islands, tight knots.

## Files

| file | what |
|---|---|
| `index.html` | page, layout, buttons |
| `game.js` | 3D rendering (three.js), controls, ball movement, platforms, buttons, gems, hints, level select, ending |
| `engine.js` | game rules + solver (shared by the game and the generator) |
| `levels.js` | the 1000 levels (generated) |
| `audio.js` | all sounds, synthesised in the browser (no audio files) |
| `three.min.js` | three.js r159 (bundled so the game works offline) |
| `manifest.webmanifest`, `sw.js`, `icons/` | makes it installable / an APK, and playable offline |
| `tools/gen.js` | level generator: `node tools/gen.js pool …` builds candidate levels, `node tools/gen.js select …` picks the 1000 and writes `levels.js` |

## Turning it into an APK (free)

1. Put the game online with GitHub Pages: merge this branch into `main`. This repository is `aamir21007.github.io`, so after a minute or two the game is live at **https://aamir21007.github.io/parallax/**. Open it on your phone and check it works.
2. Go to **https://www.pwabuilder.com** (works from a phone browser too), paste `https://aamir21007.github.io/parallax/` and press **Start**.
3. Choose **Package for stores → Android → Generate package**. The defaults are fine. You can change the app name and colours there.
4. Download the `.zip` and unzip it. Inside you'll find:
   * a **`.apk`**: install this one on your phone,
   * a `.aab`: only needed for the Google Play Store,
   * a **signing key** + `assetlinks.json`: keep the key safe, you need it to publish updates.
5. Copy the `.apk` to your phone, tap it, allow *“Install unknown apps”* when Android asks, and install.
6. Optional, hides the browser address bar inside the app: in this repository, create the folder `.well-known` at the top level, put PWABuilder's `assetlinks.json` in it, and commit. It must be reachable at `https://aamir21007.github.io/.well-known/assetlinks.json`. The `.nojekyll` file at the top of the repo is already there, so GitHub serves that folder.

The app needs internet the very first time it opens. After that the game is cached and works offline.

**Quick alternative, no APK file:** open the game link in Chrome on Android → ⋮ menu → **Add to Home screen / Install app**. It installs like an app, full screen and offline.
