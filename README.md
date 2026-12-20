# Back to Future

A Forge mod for Minecraft 1.7.10 that brings in Minecraft 26.4: its blocks, items, mobs, world generation and
mechanics.

This page is for programmers. What the mod gives players is in [DESCRIPTION.md](DESCRIPTION.md).

## What you need

- [Git](https://git-scm.com/downloads)
- [JDK 21](https://adoptium.net/temurin/releases/?version=21) (or any JDK from 17 up). The other Java versions the
  build uses download by themselves.
- About 6 GB of free disk space.

## Build

```sh
git clone https://github.com/Grihail/back-to-future.git
cd back-to-future
./gradlew assemble
```

In PowerShell on Windows, type `.\gradlew` instead of `./gradlew`.

The first build downloads Gradle, Minecraft, Forge and the libraries, and takes about 10 minutes. The mod appears in
`build/libs/back-to-future-<version>.jar`. The version is `modVersion` in `gradle.properties`.

## Run the game

```sh
./gradlew runClient
```

Minecraft starts with the mod and with [Modern Poses](https://www.curseforge.com/minecraft/mc-mods/modern-poses),
which the mod needs.

To try the mod in your own game:

1. Make a Minecraft 1.7.10 instance with Forge 10.13.4.1614, for example in
   [Prism Launcher](https://prismlauncher.org/download/).
2. Put into its `mods` folder [UniMixins](https://github.com/LegacyModdingMC/UniMixins/releases)
   (`+unimixins-all-1.7.10-<version>.jar`) and [Modern Poses](https://www.curseforge.com/minecraft/mc-mods/modern-poses/files).
3. Run `./gradlew deployMod -PmodsDir="<instance>/.minecraft/mods"`. It builds the mod and puts it into the folder in
   place of the older version.

We recommend installing [Extended Height](https://github.com/Grihail/extended-height) as well. Without it the 26.4
world is squeezed into heights 0 to 255; with it the world has its real height, from −64 to 319.

## Optional mods

The mod works without them. Each one is called only from its own place in the code, so keep it that way.

| Mod | Download | Code |
| --- | --- | --- |
| Extended Height: the world from −64 to 319 | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/extended-height/files) | `compat/Height`, `worldgen/platform` |
| NotEnoughItems: recipes, trades, mob drops | [GitHub](https://github.com/GTNewHorizons/NotEnoughItems/releases) | `compat/nei` |
| Angelica: performance, shaders | [GitHub](https://github.com/GTNewHorizons/Angelica/releases) | `compat/angelica`, `mixins/early/client/angelica` |
| MobsInfo: drops of other mods' mobs | [GitHub](https://github.com/kuba6000/Mobs-Info/releases) | `compat/MobsInfo` |

The build compiles against Angelica 2.2.35, but the mod has to work with its latest release too.

## Where things are

Code is in `src/main/java/com/futureold`; the mod starts in `FutureOld.java`.

| Folder | What is there |
| --- | --- |
| `block`, `item`, `recipe`, `trade` | blocks, items, recipes, villager trades |
| `entity` | mobs; `entity/ai` is their AI, ported from 26.4 |
| `client` | rendering, models, particles, sounds; `client/menu` is the 26.4 menus |
| `worldgen` | 26.4's world generation; `worldgen/platform` connects it to 1.7.10 |
| `waterlog` | blocks that hold water |
| `spectator` | spectator mode |
| `advancement`, `command` | advancements, commands |
| `network` | the mod's packets |
| `compat` | other mods |
| `mixins` | changes to Minecraft's code (`early`) and to other mods' code (`late`) |

The lists of mixins are `src/main/resources/mixins.futureold.json` and `mixins.futureold.late.json`.

## Don't edit by hand

- everything in `src/main/resources/assets`: data, translations, textures, sounds;
- the classes in `worldgen` that begin with `Ported from`.

Tools that are not in this repository make them from Minecraft 26.4's files, and the next run overwrites any hand
edits. If your change needs other data or a new text, write it in the issue or the pull request. A new text needs
English, Russian and Simplified Chinese.

## Rules

- Code that runs on a server must not call client-only methods (`@SideOnly(Side.CLIENT)`): a dedicated server crashes
  with `NoSuchMethodError`.
- Don't write the world's height limits as numbers (`0`, `255`, `256`). Use `compat/Height`.
- Other mods see an ordinary 1.7.10 world: old biomes, height from 0. The mod's own code gets 26.4's biome from
  `worldgen/platform/Biomes3D` and converts the height with `Height.to26` and `Height.from26`.
- Don't keep a world, an entity, a tile entity or the server in a static field after you are done with it.
- "26.3" in class and file names is only the version the mod started from. The code follows 26.4.

## Problems

Open an [issue](https://github.com/Grihail/back-to-future/issues) with the crash report or
`logs/fml-client-latest.log`.

## License

[PolyForm Shield 1.0.0](LICENSE.md). Minecraft's textures, sounds and names belong to Mojang.
