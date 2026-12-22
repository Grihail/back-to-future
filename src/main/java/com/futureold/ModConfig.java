package com.futureold;

import java.io.File;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** The mod's settings (config/futureold.cfg). */
public final class ModConfig {

    /** Rebuild 26.3's ring of ten pillars on dragon respawn instead of the old 1.7.10 ones. */
    public static boolean respawnRingPillars;

    /** Chunk fade-in time in 1/20 s steps (0..40); set in the video settings. */
    public static int chunkFadeSteps = 15;

    /** Bedrock's snowy leaves: cold-biome leaves whiten while it snows. */
    public static boolean snowyLeaves = true;

    /** Free elytra flight (loops, rolls); the actual setting lives in options.txt. */
    public static boolean elytraFreeFlight;
    /** Free flight: the mouse's left and right rolls (the strafing keys turn); false — it turns (the keys roll). */
    public static boolean elytraMouseRoll;
    /** Free flight, mouse rolling: how hard a rolled glider turns toward its lower wing (0: not at all). */
    public static double elytraBanking = 1.0D;
    /** Free flight: seconds the mouse's turn is smoothed over (0: none). */
    public static double elytraSmoothing = 0.06D;
    /** Free flight: the rush of air past blocks (client/FlightWind), times the players' volume (0: none). */
    public static double elytraWindVolume = 1.0D;

    /** Use 26.4's menus, font and effect cards; false keeps 1.7.10's interface. */
    public static boolean modernInterface = true;

    /** Show the Realms button on the title screen; off by default. */
    public static boolean realmsButton = false;

    /** Not 26.3: the mouse wheel zooms a spyglass in and out while looking through it (client/SpyglassClient). */
    public static boolean spyglassScrollZoom = true;
    /** A new world of the type "Default" is 26.4's, with ExtendedHeight too (worldgen/platform/WorldTypes26). */
    public static boolean newDefaultWorld = true;

    /** Discord shows "Playing Back to Future" with the mod's icon (client/DiscordPresence). */
    public static boolean discordPresence = true;

    /** The game's window and taskbar show the mod's icon (client/ModBranding). */
    public static boolean windowIcon = true;

    /** Max minutes between songs: 20 default, 10 frequent, 0 constant. */
    public static int musicFrequency = 20;

    /** Download Minecraft 26.4's assets the mod builds its textures, sounds and fonts from (assets/RemoteAssets). */
    public static boolean assetDownload = true;
    /** Where asset objects are downloaded from, in order: each is a folder of xx/sha1. */
    public static String[] assetObjectMirrors = { "https://resources.download.minecraft.net/",
        "https://bmclapi2.bangbang93.com/assets/" };
    /** Where the client jar is downloaded from, in order: each replaces https://piston-data.mojang.com/ in its address. */
    public static String[] assetJarMirrors = { "https://piston-data.mojang.com/", "https://bmclapi2.bangbang93.com/" };

    private static Configuration config;
    private static Property chunkFade;
    private static Property snowy;

    private ModConfig() {}

    public static void load(File file) {
        config = new Configuration(file);
        respawnRingPillars = config.getBoolean(
            "respawnRingPillars",
            "dragon",
            false,
            "Dragon respawn: rebuild 26.3's ring of ten pillars around 0,0 instead of the pillars already in the End (always the ring in a world \"Default (26.3)\": its End is 26.3's).");
        chunkFade = config.get(
            "client",
            "chunkFadeTime",
            0.75,
            "How long in seconds chunks fade in when they are first rendered (0 to 2, by 0.05; 0: at once). Also in the video settings.",
            0.0,
            2.0);
        snowy = config.get(
            "client",
            "snowyLeaves",
            true,
            "Bedrock's snowy leaves: while it snows, the leaves of cold biomes open to the sky whiten in eight steps, and green again after (only with fancy graphics). Also in the video settings.");
        snowyLeaves = snowy.getBoolean(true);
        // the first switch, on by default
        config.getCategory("client")
            .remove("elytraFreeFlight");
        // the elytra controls moved to the game's options (client/ElytraControls): the config's old value, once
        Property oldControls = config.getCategory("client")
            .remove("elytraControls");
        if (oldControls != null && FMLCommonHandler.instance()
            .getSide()
            .isClient() && !com.futureold.client.ElytraControls.fromOptions) {
            elytraFreeFlight = "realistic".equals(oldControls.getString());
            com.futureold.client.ElytraControls.moved();
        }
        // the first free flight's key, rolling by default
        config.getCategory("client")
            .remove("elytraMouseRoll");
        elytraMouseRoll = config.getBoolean(
            "elytraMouseRolls",
            "client",
            false,
            "Free flight: moving the mouse left and right rolls and the strafing keys turn. False: the mouse turns, the keys roll.");
        elytraBanking = config.get(
            "client",
            "elytraBanking",
            1.0,
            "Free flight with the mouse rolling: how hard a rolled glider turns toward its lower wing (0 to 3; 0: no turn from rolling).",
            0.0,
            3.0)
            .getDouble(1.0);
        // the levelling of the wings is gone
        config.getCategory("client")
            .remove("elytraAutoLevel");
        elytraSmoothing = config.get(
            "client",
            "elytraSmoothing",
            0.06,
            "Free flight: seconds the mouse's turn is smoothed over (0 to 0.5; 0: none).",
            0.0,
            0.5)
            .getDouble(0.06);
        elytraWindVolume = config.get(
            "client",
            "elytraWindVolume",
            1.0,
            "Free flight: how loud the rush of air past nearby blocks is, heard from their side (0 to 2; 0: none).",
            0.0,
            2.0)
            .getDouble(1.0);
        modernInterface = config.getBoolean(
            "modernInterface",
            "client",
            true,
            "Minecraft 26.4's interface: the title screen (its panorama, logo, splash and buttons where 26.4 has them), the world list (search, the worlds' icons, keyboard control), 26.4's font, the effect cards to the right of the inventory. false: all of it as in 1.7.10. Restart the game after changing it.");
        realmsButton = config.getBoolean(
            "realmsButton",
            "client",
            false,
            "The title screen's Minecraft Realms button. false: hidden, and the Mods button takes its row. Wins over Hodgepodge's disableRealmsButton.");
        spyglassScrollZoom = config.getBoolean(
            "spyglassScrollZoom",
            "client",
            true,
            "Not 26.3: while looking through a spyglass the mouse wheel zooms it in and out (2x to 50x; 26.3's is 10x), with the spyglass's sounds; the hotbar does not scroll then.");
        discordPresence = config.getBoolean(
            "discordPresence",
            "client",
            true,
            "Discord shows \"Playing Back to Future\" with the mod's icon and the time played, in any launcher (Discord's desktop app on this computer). false: nothing is sent to Discord.");
        windowIcon = config.getBoolean(
            "windowIcon",
            "client",
            true,
            "The game's window and its taskbar button show the mod's icon. false: Minecraft's icon.");
        newDefaultWorld = config.getBoolean(
            "newDefaultWorld",
            "worldgen",
            true,
            "New worlds of the type Default, with ExtendedHeight too (a dedicated server's level-type=default too), are Minecraft 26.4's in 1.7.10's height (0 to 255). Worlds made before keep their generator. false: Default is 1.7.10's, and without ExtendedHeight 26.4's is a type of its own (level-type=normal_26_3).");
        String frequency = config.getString(
            "musicFrequency",
            "client",
            "default",
            "How often music plays, as 26.3's Music Frequency. default: a song at most every 20 minutes; frequent: at most every 10; constant: one after another.",
            new String[] { "default", "frequent", "constant" });
        musicFrequency = "constant".equals(frequency) ? 0 : "frequent".equals(frequency) ? 10 : 20;
        chunkFadeSteps = Math.max(0, Math.min(40, (int) Math.round(chunkFade.getDouble(0.75) * 20.0)));
        assetDownload = config.getBoolean(
            "download",
            "assets",
            true,
            "Download the files of Minecraft 26.4 the mod builds its textures, sounds, music and fonts from (into the launcher's assets folder, futureold). false: only the launcher's files and the folder futureold/drop of the game are used.");
        assetObjectMirrors = config.getStringList(
            "objectMirrors",
            "assets",
            assetObjectMirrors,
            "Where Minecraft's asset objects are downloaded from, tried in order: each address is followed by xx/<sha1>.");
        assetJarMirrors = config.getStringList(
            "jarMirrors",
            "assets",
            assetJarMirrors,
            "Where Minecraft 26.4's client jar is downloaded from, tried in order: each address takes the place of https://piston-data.mojang.com/ in Mojang's.");
        com.futureold.waterlog.WaterlogConfig.load(config);
        if (config.hasChanged()) {
            config.save();
        }
    }

    /** 1.7.10 id of a 26.3 biome; saved in chunks, so never change it for an existing world. */
    public static int biomeId(String name, int fallback) {
        return config.get(
            "biomes26",
            name,
            fallback,
            "Biome id of 26.3's " + name + " (worlds \"Default (26.3)\"). Must not be another biome's. Not to change for a world made.",
            0,
            255)
            .getInt(fallback);
    }

    /** A number kept in a section (FixedIds), or -1. */
    static int fixedId(String section, String name) {
        return config.hasKey(section, name) ? config.get(section, name, -1)
            .getInt(-1) : -1;
    }

    /** All the numbers kept in a section. */
    static java.util.Set<Integer> fixedIds(String section) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Property p : config.getCategory(section)
            .values()) {
            out.add(p.getInt(-1));
        }
        return out;
    }

    /** Keeps a number; its comment, or null for the one it has. */
    static void setFixedId(String section, String name, int id, String comment) {
        Property p = config.get(section, name, id);
        p.set(id);
        if (comment != null) {
            p.comment = comment;
        }
    }

    public static void saveIfChanged() {
        if (config.hasChanged()) {
            config.save();
        }
    }

    public static void setChunkFadeSteps(int steps) {
        chunkFadeSteps = Math.max(0, Math.min(40, steps));
    }

    /** Writes the client's settings changed in the game (the video settings closing). */
    public static void saveClient() {
        if (chunkFade == null) {
            return;
        }
        boolean changed = false;
        double seconds = chunkFadeSteps / 20.0;
        if (chunkFade.getDouble() != seconds) {
            chunkFade.set(seconds);
            changed = true;
        }
        if (snowy != null && snowy.getBoolean() != snowyLeaves) {
            snowy.set(snowyLeaves);
            changed = true;
        }
        if (changed) {
            config.save();
        }
    }
}
