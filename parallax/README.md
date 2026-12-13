# PARALLAX — 1000-level impossible-geometry puzzle

Turn the structure until two paths **look** joined on screen. Then they **are** joined, and the ball can roll across.

* **Drag** to turn the structure freely (pinch or mouse wheel to zoom).
* **▶** rolls the ball. Tap again (**❚❚**) to stop it. While the ball rolls the structure is locked, and while you turn the structure the ball stays still.
* When the view lines up exactly (straight down from above, from a corner, or from a side at 45°) it clicks into place and shows **LINED UP**. Only then can gaps be crossed.
* The ball follows the track. At a dead end it tries the gap in front, and if nothing is there it rolls back.
* Top-right: **↻** restart, **▦** level select (10 packs of 100; replay any level you have unlocked).
* Bottom-left: **💡 hint** tells you the next move: which way to turn, and which tiles to stop on (they glow). Ask again for the next step. A level that needs several moves gives several hints.

## Files

| file | what |
|---|---|
| `index.html` | page, layout, buttons |
| `game.js` | 3D rendering (three.js), controls, ball movement, hints, level select, ending |
| `engine.js` | game rules + solver (shared by the game and the generator) |
| `levels.js` | the 1000 levels (generated) |
| `audio.js` | all sounds, synthesised in the browser (no audio files) |
| `three.min.js` | three.js r159 (bundled so the game works offline) |
| `manifest.webmanifest`, `sw.js`, `icons/` | makes it installable / an APK, and playable offline |
| `tools/gen.js` | level generator: `node tools/gen.js` rewrites `levels.js` |

Every level was checked by the solver, and the levels are sorted so the minimum number of moves never goes down: 1 at level 1, the first illusion at level 6, two illusions from level 45, and 10 illusions (about 20 moves) at the end.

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
