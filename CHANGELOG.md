# Changelog

## [Unreleased]

### Fixed
- New chunks of 26.4 worlds with ExtendedHeight had light cut off at chunk borders.

## [1.1.3] - 2026-12-24

### Added
- All 145 languages of Minecraft 26.4. The chosen one downloads when needed (under 2 MB).
- The mod's own texts, such as the NEI tabs, are translated into all of them.
- Chests and trapped chests can stand side by side without joining: sneak while placing.

### Changed
- Download addresses can no longer be changed in the config.

### Fixed
- The descriptions of the "A Throwaway Joke" and "Voluntary Exile" advancements are no longer cut off.
- A shulker box's tooltip says how many more items are inside.
- 26.4 worlds had plain stone instead of granite and polished andesite, and slabs instead of smooth stone and smooth sandstone.

### Removed
- The `/elytraspeed` test command.

## [1.1.2] - 2026-12-22

### Added
- Discord shows "Playing Back to Future" with the time played. Turn it off with discordPresence in the config.
- The mod's icon on the game window and its version on the title screen.
- Leaf litter, petals, carpets and other thin blocks have their own step sounds.

### Changed
- The mod is much smaller: Minecraft's textures, sounds and music download on the first start (about 390 MB).
- Trapdoors can be placed on any face and no longer need support.
- Trapdoors, carpets, pressure plates and snow are easier to see in hand.
- Armor stands are no longer destroyed by other mods' radiation, and potion effects no longer affect them.

### Fixed
- Sheep and wolf collars can be dyed with any dye.
- Wandering traders spawn again.
- Generating chunks with sea pickles no longer crashes the server.
- Opening the video settings on Java 17+ with lwjgl3ify no longer crashes the game.
- With Angelica, fog no longer turns black when you look straight down.
- With Angelica, blocks in caves no longer glow.
- With EndlessIDs, blocks with high IDs break with the right particles and sounds.
- Fire drives bees out of a nearby hive when it is lit, and dispensers fill bottles with honey.
- Pieces of snowy leaves match the color of the leaves.
- Steps on anvils are heard again.

## [1.1.1] - 2026-12-20

### Added

![](https://media.forgecdn.net/attachments/1794203/changelog/changelog_77e8568c-466a-4382-a240-3a8d993c7666.png)

- Simplified Chinese translation.

### Fixed
- Dedicated servers no longer crash on client-only code.
- No longer crashes with EndlessIDs.
- No longer crashes with the unofficial Dynamic Surroundings update, whose rain and snow are now used.
- Leather horse armor color no longer conflicts with Bookshelf.
- With Hodgepodge, the inventory layout and the offhand slot look right again.
- Xaero's World Map shows the right grass, leaves and water colors, including leaf litter and mangrove leaves.
- Xaero's Minimap and World Map show the real Y, and teleporting to waypoints lands at the right height.
- Rain no longer turns into snow in warm biomes when another mod draws the weather.

## [1.1.0] - 2026-12-19

### Added

![](https://media.forgecdn.net/attachments/1794203/changelog/changelog_b24d1c5e-04fc-4849-9b8d-fced7bbb68f7.png)

- The 26.4 menus: title screen, world list, options, world creation, multiplayer, controls, statistics and more. Turn them off with modernInterface in the config.
- Each world keeps its own difficulty, and the world options screen can lock it.
- 26.4 fonts in every language, readable glowing signs, and effect cards beside the inventory.

### Changed
- Falling leaves appear within 32 blocks, so cherry petals fall across the whole grove.
- Other mods now see hills on slopes and plateaus in 26.3 worlds, so their structures sit on flat ground.
- Other mods' caves, ravines and oil now generate in new "Default (26.3)" worlds.
- The order of NEI's item panel now matches the creative tabs, and the mod's discs and spawn eggs join vanilla's groups.
- Effect and enchantment IDs are kept in the config. Client and server IDs must match, or the client is disconnected.
- New worlds of the Default type now use the 26.4 generator with ExtendedHeight installed too.

### Fixed
- The game no longer freezes after you leave and re-enter worlds several times.
- Generating a chunk with a spawner in a 26.3 world no longer crashes the game.
- With Angelica, mobs and block entities now fade into the fog.
- With Angelica, tall grass, vines and reeds no longer change color at chunk borders.
- Bedrock no longer drops by the exit portal after the dragon dies.

## [1.0.1] - 2026-12-17

### Changed
- NEI items now follow the creative tab order, with new discs and spawn eggs grouped with vanilla ones.

### Fixed

![](https://media.forgecdn.net/attachments/1794203/changelog/changelog_63a2a0f4-1e3d-47ee-a48b-2b6f67d29391.png)

- Huge red mushrooms no longer look inside out.
- Effect and enchantment IDs no longer shift when you add or remove mods. Client and server IDs must match.

## [1.0.0] - 2026-12-16

First release.
