> ## ⚠️ INSTALL [EXTENDED HEIGHT](https://www.curseforge.com/minecraft/mc-mods/extended-height)! ⚠️
>
> 🙏 **Please install it to get the full experience.** With it, the 26.4 world has its real height, from -64 to 319. Without it, the world is squeezed into 0 to 255.
>
> **But be warned: most other mods will NOT work correctly at negative Y coordinates.** They were made for 1.7.10, where the world ends at Y 0. For example, their ores don't generate below it.

***

# Back to Future

This mod brings Minecraft 26.4 to 1.7.10: its blocks, items, mobs, world generation and mechanics.

## What's inside

- **Blocks and items.** Over 900 blocks and 300 items with their recipes: copper, sculk, netherite, shulker boxes, bundles, elytra, the trident, the mace, spears.
- **Mobs.** Over 50 new ones, from bees and foxes to the warden, the breeze and the happy ghast. Villagers, farm animals and the ender dragon are updated too.
- **World.** The Overworld, the Nether and the End of 26.4 with their biomes, caves and structures.
- **Mechanics.** Raids, villager professions, trial chambers, archaeology, armor trims, waterlogging, spectator mode, new enchantments, potions and advancements.
- **Look and sound.** Textures, sounds and music of 26.4, for the old blocks and mobs as well. No resource pack needed.

## Not only Java Edition

Most of the mod follows Java Edition 26.4. Some things don't.

**From Bedrock Edition:**

- Armor stands have arms and 13 poses. Sneak and right-click to change the pose, or use a redstone signal.
- Leaves in cold biomes turn white while it snows. Can be turned off in the video settings.
- Rain and snow bring thick gray fog.
- Anything set on fire by soul fire burns blue.

**Added by me:**

- Free elytra flight with loops and rolls. Off by default: `elytraControls=realistic`.
- The mouse wheel zooms the spyglass from 2x to 50x. To turn it off: `spyglassScrollZoom=false`.
- Milk can be poured out of a bucket, onto the ground or into a cauldron. It flows like water, and diving into it clears effects just like drinking it.
- A lead can be stretched between two fences.
- Crossbows accept Power and Flame.
- More blocks can hold water: doors, beds, buttons, carpets and others. Exceptions go in `excludedBlocks`.

These settings are in `config/futureold.cfg`.

**Don't like one of these? Write a comment and tell me why.**

## Installation

You need Minecraft 1.7.10 with Forge 10.13.4.1614. Install the mod on both the client and the server.

| Mod | Required | What for |
| --- | --- | --- |
| [UniMixins](https://github.com/LegacyModdingMC/UniMixins) | Yes | Lets the mod change the game's code |
| [Modern Poses](https://github.com/Grihail/Modern-Poses) Last | Yes | Swimming, crawling, off hand, modern combat |
| [ExtendedHeight](https://github.com/Grihail/extended-height) Last | No | 26.4 world generation at its full height (-64 to 319); without it the world is 0 to 255 |
| [NotEnoughItems](https://github.com/GTNewHorizons/NotEnoughItems) (GTNH) | No | Recipes, villager trades, mob drops |
| [Angelica](https://github.com/GTNewHorizons/Angelica) | No | Better performance and shaders |

A new world of the **Default** type gets the 26.4 terrain; with ExtendedHeight, choose **Default (26.4)**. Other world types and the worlds you already have keep the 1.7.10 terrain.

Back up your world before adding the mod to it.

## First start

Minecraft's own files are not inside the mod, so the client gets them on the first start:

1. **Sounds, music, fonts and other asset files** (about 390 MB) download from Mojang's server, `resources.download.minecraft.net`. If it doesn't answer, the mod uses the BMCLAPI mirror, `bmclapi2.bangbang93.com`. Every file is checked. If you choose a language other than English, its file (under 2 MB) downloads the same way. Files your launcher already has are not downloaded.
2. **Most textures** come from the Minecraft 26.4 client jar (43 MB). If your launcher doesn't have it, it downloads from Mojang's server, `piston-data.mojang.com`. The mod only takes textures and other resources from it and never runs it.

It all happens by itself. If something could not be downloaded, the title screen tells you what to do and has a Retry button. To turn downloads off: `download=false` in `config/futureold.cfg`. A server downloads nothing.

## Discord

If Discord is running on your computer, it shows "Playing Back to Future", the mod's version and the time played. The mod also passes Discord the game's process number, which Discord needs, and doesn't use or store anything about your account. To turn it off: `discordPresence=false` in `config/futureold.cfg`.

## License

The code is under [PolyForm Shield 1.0.0](https://github.com/Grihail/back-to-future/blob/main/LICENSE.md). Minecraft's textures, sounds and names belong to Mojang.