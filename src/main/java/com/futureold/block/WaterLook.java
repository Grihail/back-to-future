package com.futureold.block;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.init.Blocks;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.terraingen.BiomeEvent;

import com.futureold.FutureOld;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Water look: its color and fog per biome, dimming light by 1 a block, and 26.3 swim sounds. */
public final class WaterLook {

    /** Water color, fog color (RGB), fog end (blocks). */
    public static final class Look {

        public final int water;
        public final int fog;
        public final float end;

        Look(int water, int fog, float end) {
            this.water = water;
            this.fog = fog;
            this.end = end;
        }

        Look(JsonArray a) {
            this.water = Integer.parseInt(
                a.get(0)
                    .getAsString()
                    .substring(1),
                16);
            this.fog = Integer.parseInt(
                a.get(1)
                    .getAsString()
                    .substring(1),
                16);
            this.end = a.get(2)
                .getAsFloat();
        }
    }

    /** 26.3's water_fog_start_distance. */
    public static float fogStart = -8.0F;
    private static Look plain;
    private static final Map<Integer, Look> BY_ID = new HashMap<>();
    private static final Map<String, Look> BY_TYPE = new HashMap<>();
    /** 26.3's own biomes (worlds "Default (26.3)"): theirs. */
    private static final Map<BiomeGenBase, Look> LEGACY = new java.util.concurrent.ConcurrentHashMap<>();

    public WaterLook() {}

    public static void load() {
        try (Reader r = new InputStreamReader(
            WaterLook.class.getResourceAsStream("/assets/futureold/water.json"),
            StandardCharsets.UTF_8)) {
            JsonObject o = new Gson().fromJson(r, JsonObject.class);
            fogStart = o.get("start")
                .getAsFloat();
            plain = new Look(o.getAsJsonArray("default"));
            for (Map.Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("biomes")
                .entrySet()) {
                BY_ID.put(
                    Integer.parseInt(e.getKey()),
                    new Look(
                        e.getValue()
                            .getAsJsonArray()));
            }
            for (Map.Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("types")
                .entrySet()) {
                BY_TYPE.put(
                    e.getKey(),
                    new Look(
                        e.getValue()
                            .getAsJsonArray()));
            }
        } catch (Exception e) {
            throw new RuntimeException("water.json", e);
        }
        Blocks.water.setLightOpacity(1);
        Blocks.flowing_water.setLightOpacity(1);
    }

    /** The water of a biome. */
    public static Look of(BiomeGenBase biome) {
        if (biome == null) {
            return plain;
        }
        if (biome instanceof com.futureold.worldgen.platform.LegacyBiome) {
            com.futureold.worldgen.platform.LegacyBiome b = (com.futureold.worldgen.platform.LegacyBiome) biome;
            return LEGACY.computeIfAbsent(b, k -> new Look(b.water, b.waterFog, b.waterFogEnd));
        }
        // Vanilla's ids are vanilla's biomes; other mods' are found by type
        if (biome.biomeID < 256 && BY_ID.containsKey(biome.biomeID)
            && biome.getClass()
                .getName()
                .startsWith("net.minecraft.")) {
            return BY_ID.get(biome.biomeID);
        }
        if (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SWAMP)) {
            return BY_TYPE.get("SWAMP");
        }
        boolean snowy = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SNOWY);
        if (snowy && (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.OCEAN)
            || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.RIVER))) {
            return BY_TYPE.get("SNOWY_WATER");
        }
        return snowy ? BY_TYPE.get("SNOWY") : plain;
    }

    /** Replaces swimming and splashing sounds with 26.3's. */
    @SubscribeEvent
    public void onSound(PlaySoundAtEntityEvent event) {
        String to;
        switch (event.name == null ? "" : event.name) {
            case "game.player.swim":
                to = "entity.player.swim";
                break;
            case "game.player.swim.splash":
                to = event.volume >= 0.25F ? "entity.player.splash.high_speed" : "entity.player.splash";
                break;
            case "game.neutral.swim":
            case "game.hostile.swim":
                to = "entity.generic.swim";
                break;
            case "game.neutral.swim.splash":
            case "game.hostile.swim.splash":
                to = "entity.generic.splash";
                break;
            default:
                return;
        }
        event.name = FutureOld.MOD_ID + ":" + to;
    }

    /** The color water takes in a biome (BlockLiquid.colorMultiplier asks it). */
    @SubscribeEvent
    public void onWaterColor(BiomeEvent.GetWaterColor event) {
        event.newColor = of(event.biome).water;
    }

}
