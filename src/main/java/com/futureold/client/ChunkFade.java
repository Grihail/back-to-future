package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;

import com.futureold.ModConfig;
import com.futureold.compat.Height;

import cpw.mods.fml.common.Loader;

/** Chunk fade: a newly built section fades in from the fog color over the set time. */
public final class ChunkFade {

    /** 26.3's slider: 0..40 steps of 1/20 s. */
    public static final int STEPS = 40;

    private static Boolean angelica;

    /** Section (packed) -> when it was first built, in ms of {@link #now()}. */
    private static final Map<Long, Long> BUILT = new HashMap<>();

    private ChunkFade() {}

    /** Angelica draws the terrain (Celeritas): its chunk fade, not {@link TerrainShader}. */
    public static boolean angelica() {
        if (angelica == null) {
            angelica = Loader.isModLoaded("angelica");
        }
        return angelica;
    }

    /** The chunk fade option in the vanilla video settings. */
    public static final class Option {

        public static final GameSettings.Options OPTION = EnumHelper.addEnum(
            GameSettings.Options.class,
            "FUTUREOLD_CHUNK_FADE",
            new Class<?>[] { String.class, boolean.class, boolean.class, float.class, float.class, float.class },
            new Object[] { "options.chunkFade", true, false, 0.0F, STEPS / 20.0F, 1.0F / 20.0F });

        private Option() {}
    }

    /** The option, told by its name (so that asking about vanilla's does not make it). */
    public static boolean isOption(GameSettings.Options option) {
        return option != null && "FUTUREOLD_CHUNK_FADE".equals(option.name());
    }

    /** The fade time in ms (0: none). */
    public static float fadeMs() {
        return ModConfig.chunkFadeSteps * 50.0F;
    }

    public static float seconds() {
        return ModConfig.chunkFadeSteps / 20.0F;
    }

    public static void setSeconds(float seconds) {
        ModConfig.setChunkFadeSteps(Math.round(seconds * 20.0F));
    }

    /** 26.3's caption: "Chunk Fade: None" or "Chunk Fade: 0.75 second(s)". */
    public static String caption(int steps) {
        return steps <= 0 ? I18n.format("options.chunkFade.none")
            : I18n.format("options.chunkFade.seconds", String.format(java.util.Locale.ROOT, "%.2f", steps / 20.0F));
    }

    /** ms since the game started, above 0 (0 means "not built"); a float holds it to the ms for 4 h. */
    public static float now() {
        return (System.nanoTime() - EPOCH) / 1.0E6F + 1.0F;
    }

    private static final long EPOCH = System.nanoTime();

    public static long key(int sectionX, int sectionY, int sectionZ) {
        return ((long) sectionX & 0x3FFFFFL) << 42 | ((long) sectionY & 0xFFFFFL) << 22 | (long) sectionZ & 0x3FFFFFL;
    }

    /** A section was built for the first time in its place (or, given 0, left it). */
    public static void built(int sectionX, int sectionY, int sectionZ, float when) {
        long key = key(sectionX, sectionY, sectionZ);
        if (when <= 0.0F) {
            BUILT.remove(key);
        } else {
            BUILT.put(key, (long) when);
        }
    }

    /** 1.7.10's sections' display lists (ids) -> first build time (client/TerrainShader's uniform). */
    private static float[] builtByList = new float[0];

    public static void listBuilt(int list, float when) {
        if (list < 0) {
            return;
        }
        if (list >= builtByList.length) {
            if (when <= 0.0F) {
                return;
            }
            builtByList = java.util.Arrays.copyOf(builtByList, Math.max(list + 1, builtByList.length * 2));
        }
        builtByList[list] = when;
    }

    public static float builtOfList(int list) {
        return list >= 0 && list < builtByList.length ? builtByList[list] : 0.0F;
    }

    /** Every section is gone (the renderers were made anew, another world). */
    public static void clear() {
        BUILT.clear();
    }

    /** How clear a section is, 1 for one the mod knows nothing of. */
    public static float visibility(int sectionX, int sectionY, int sectionZ) {
        Long when = BUILT.get(key(sectionX, sectionY, sectionZ));
        float fade = fadeMs();
        if (when == null || fade <= 0.0F) {
            return 1.0F;
        }
        return Math.min(1.0F, Math.max(0.0F, (now() - when) / fade));
    }

    /** 26.3's LevelExtractor.isEntityVisible: in a section 0.3 clear, outside the world's height, or carrying us. */
    public static boolean drawn(Entity entity) {
        Minecraft mc = Minecraft.getMinecraft();
        for (Entity e = mc.thePlayer; e != null; e = e.ridingEntity) {
            if (e.ridingEntity == entity) {
                return true;
            }
        }
        int y = MathHelper.floor_double(entity.posY);
        if (entity.worldObj == null || Height.isOutside(entity.worldObj, y)) {
            return true;
        }
        return visibility(MathHelper.floor_double(entity.posX) >> 4, y >> 4, MathHelper.floor_double(entity.posZ) >> 4)
            >= 0.3F;
    }

    public static boolean drawn(TileEntity tile) {
        World world = tile.getWorldObj();
        return world == null || Height.isOutside(world, tile.yCoord)
            || visibility(tile.xCoord >> 4, tile.yCoord >> 4, tile.zCoord >> 4) >= 0.3F;
    }
}
