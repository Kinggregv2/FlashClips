Clips kills and totem pops, and saves the last 15 seconds when you press the clip key (F7 by default; change it in Options > Controls > Key Binds > Clips, and the length in the mod's settings).

Clips show the game world with the hotbar, health, hunger, armor, XP bar and crosshair, plus any inventory you open. Chat, titles, the action bar, the scoreboard sidebar, boss bars, potion icons, the tab list, toasts, F3 and HUD overlays from other mods or servers (minimaps, ability icons) are left out of the video; your screen looks the same as always.

For Minecraft 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 and 26.4: each release has one jar per version, `clips-VERSION+MINECRAFT-fabric.jar`. On MC OS, the launcher installs the right one by itself.

Requires Fabric API, and Java 21 (1.21.11) or 25 (26.x).

## Montage Generator

Turns the clips the mod saves (in `montage clips`) into a montage.

1. Download `montage-generator.jar` from the release and put it in your Minecraft instance folder (the one with `mods`).
2. Double-click it. It opens in your browser.
3. Set how many seconds to keep before and after each pop/kill, the video length, and the music (an mp3 file or a YouTube link).
4. Press Generate. The video is saved in `montage clips/montages`.

Videos shorter than 3 minutes are made vertical (9:16). The first time you use a YouTube link, yt-dlp is downloaded into a `montage-generator` folder.

## Building

Needs Java 25 to run Gradle. [Stonecutter](https://stonecutter.kikugie.dev/) builds one jar per Minecraft version:

```bash
./gradlew build
```

The mod jars are written to `versions/<minecraft>/build/libs/`, the montage generator to `montage-generator/build/libs/`. Version-specific code is marked with `//? if >=26.2 {` comments; Fabric API, Mod Menu and Cloth Config versions for each Minecraft version are in `stonecutter.properties.toml`. Every merge to `main` publishes a release.
