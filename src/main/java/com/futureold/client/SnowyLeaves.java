package com.futureold.client;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.util.EnumHelper;

import com.futureold.FutureOld;
import com.futureold.ModConfig;
import com.futureold.block.CaveBlocks;
import com.futureold.compat.Height;
import com.futureold.worldgen.platform.Biomes3D;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Bedrock's snowy leaves (not 26.3's), as the wiki tells them (Leaves, "Snowy leaves"; Snowfall, "Effects"): in a
 * biome of base temperature below 0.15 (not the temperature at the height: warm biomes' leaves stay green where it
 * snows up high), the biome-tinted leaves (oak, spruce, birch, jungle, acacia, dark oak, mangrove; not cherry, azalea,
 * pale oak or poplar, whose color is their texture's) open to the sky are blended toward white in eight steps while it
 * snows and back after it (the phase — block/SnowyLeaves, from the server); the leaves' falling particles take the same
 * color. Only with fancy graphics: with fast ones the leaves stay green though the phase goes on, and switched back
 * they are at the phase of the time. Off by the video setting "Snowy Leaves" (config/futureold.cfg snowyLeaves).
 *
 * <p>
 * How white: Bedrock's terrain shader colors leaves (its SEASONS branch) by its season texture times two —
 * {@code diffuse.rgb *= mix(vec3(1.0), texture2D(TEXTURE_2, uv).rgb * 2.0, color.b)} — so fully frosted leaves are
 * their texture twice as light, cut at white, not the bare texture a white tint gives. A vertex color here goes up to
 * 1 only: frosted leaves are drawn with their texture made twice as light ({@link Sprites}, RenderBlocks.getBlockIcon)
 * and a tint of half the blend toward that double white ({@link #blendBright}).
 * <p>
 * The color: RenderBlocks.renderStandardBlock (MixinRenderBlocksSnowyLeaves); under Angelica the vertex colors of its
 * blended foliage (MixinCeleritasSnowyLeaves), for the block the renderer last asked about ({@link #rendering}).
 * Bedrock's frost at its full (the white of the season texture) is not published: twice the texture is the shader's
 * most, what the wiki's screenshots show.
 * "Open to the sky": up the column to where snow lies only leaves and what lets snow through (Bedrock's snow passes
 * leaves), read from the client's world ({@link #openToSky}).
 */
public final class SnowyLeaves {

    /** The phase from the server, 0..8. */
    private static volatile int step;

    /** The block the renderer of this thread is at and its frost, 0..8 (Angelica's vertex colors ask). */
    private static final ThreadLocal<int[]> RENDERING = ThreadLocal.withInitial(() -> new int[5]);

    /** The frosted twin of each leaves sprite, by the leaves sprite's name ({@link Sprites}). */
    private static final Map<String, IIcon> FROSTED = new HashMap<>();

    /** Leaves blocks the renderers drew frosted (the F3 line: that the frost reaches them). */
    private static final java.util.concurrent.atomic.AtomicLong DRAWN = new java.util.concurrent.atomic.AtomicLong();

    private SnowyLeaves() {}

    /** The video setting (GameSettings, MixinGameSettingsChunkFade): its own GameSettings.Options, a switch. */
    public static final class Option {

        public static final GameSettings.Options OPTION = EnumHelper.addEnum(
            GameSettings.Options.class,
            "FUTUREOLD_SNOWY_LEAVES",
            new Class<?>[] { String.class, boolean.class, boolean.class },
            new Object[] { "options.futureold.snowyLeaves", false, true });

        private Option() {}
    }

    public static boolean isOption(GameSettings.Options option) {
        return option != null && "FUTUREOLD_SNOWY_LEAVES".equals(option.name());
    }

    /** The setting switched (the video settings): the cold chunks are drawn again. */
    public static void setEnabled(boolean on) {
        if (ModConfig.snowyLeaves != on) {
            ModConfig.snowyLeaves = on;
            if (step > 0) {
                redraw();
            }
        }
    }

    /** The server's phase came: the cold chunks are drawn again if the leaves look otherwise. */
    public static void setStep(int s) {
        int clamped = Math.max(0, Math.min(com.futureold.block.SnowyLeaves.STEPS, s));
        if (clamped != step) {
            step = clamped;
            if (shown()) {
                redraw();
            }
        }
    }

    /** The F3 screen's line (ClientProxy.DebugLines): the phase, and what decides the frost of the leaves looked at. */
    public static String debug(IBlockAccess world, int x, int y, int z) {
        StringBuilder b = new StringBuilder("[Snowy leaves] phase ").append(step)
            .append("/8, drawn frosted ")
            .append(DRAWN.get());
        if (!ModConfig.snowyLeaves) {
            b.append(", off");
        } else if (!Minecraft.getMinecraft().gameSettings.fancyGraphics) {
            b.append(", hidden (fast graphics)");
        }
        if (world != null) {
            Block block = world.getBlock(x, y, z);
            if (frostable(block)) {
                BiomeGenBase biome = Biomes3D.point(world, x, y, z);
                b.append(", looked at: ")
                    .append(biome == null ? "?" : biome.biomeName)
                    .append(" base t ")
                    .append(biome == null ? "?" : String.format(java.util.Locale.ROOT, "%.2f", biome.temperature))
                    .append(biome != null && cold(biome) ? " (cold)" : " (warm)")
                    .append(openToSky(world, x, y, z) ? ", open to the sky" : ", covered")
                    .append(", frost ")
                    .append(frost(world, block, x, y, z))
                    .append("/8");
            }
        }
        return b.toString();
    }

    private static boolean shown() {
        return ModConfig.snowyLeaves && Minecraft.getMinecraft().gameSettings.fancyGraphics;
    }

    /** The leaves Bedrock's snow frosts: vanilla's and the mod's tinted ones. */
    public static boolean frostable(Block block) {
        return block == Blocks.leaves || block == Blocks.leaves2 || CaveBlocks.isTintedLeaves(block);
    }

    /** The frost of leaves at a place, 0..8. */
    public static int frost(IBlockAccess world, Block block, int x, int y, int z) {
        int s = step;
        if (s == 0 || !frostable(block) || !shown()) {
            return 0;
        }
        BiomeGenBase biome = Biomes3D.point(world, x, y, z);
        if (biome == null || !cold(biome) || !openToSky(world, x, y, z)) {
            return 0;
        }
        return s;
    }

    /** The biome's base temperature is below 0.15: it snows there at any height (Biome, "Precipitation"). */
    private static boolean cold(BiomeGenBase biome) {
        return biome.temperature < 0.15F;
    }

    /**
     * Snow comes down to the leaves: up the column to its precipitation height (1.7.10's: snow lies on the top leaves)
     * only leaves and what lets snow through. Read from the client's chunk, not the renderer's access: Angelica builds a
     * section from a copy of it and two blocks about, beyond which it is air in the dark. In ExtendedHeight's cubic
     * world (no precipitation height) — at or above its index's surface (leaves under leaves stay green there).
     */
    private static boolean openToSky(IBlockAccess access, int x, int y, int z) {
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            return false;
        }
        if (Height.isCubic(world)) {
            int top = Height.cubicSurfaceTop(world, x, z);
            return top == Integer.MIN_VALUE || y + 1 >= top;
        }
        Chunk chunk = world.getChunkFromBlockCoords(x, z);
        int cx = x & 15;
        int cz = z & 15;
        int top = chunk.getPrecipitationHeight(cx, cz);
        for (int yy = y + 1; yy < top; yy++) {
            Material m = chunk.getBlock(cx, yy, cz)
                .getMaterial();
            if (m != Material.leaves && (m.blocksMovement() || m.isLiquid())) {
                return false;
            }
        }
        return true;
    }

    /**
     * A tint for the frosted twin of the texture (twice as light): half the color blended toward Bedrock's twice-white
     * by the frost 0..8, (c (8 - f) + 510 f) / 16 — at 8 the twin as it is.
     */
    public static int blendBright(int color, int frost) {
        if (frost <= 0) {
            return color;
        }
        int n = com.futureold.block.SnowyLeaves.STEPS;
        int out = color & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int c = color >> shift & 255;
            out |= Math.min(255, (c * (n - frost) + 510 * frost) / (2 * n)) << shift;
        }
        return out;
    }

    /** The frosted twin of a leaves sprite, or null. */
    public static IIcon frosted(IIcon icon) {
        return icon == null ? null : FROSTED.get(icon.getIconName());
    }

    /** A color blended toward white by a frost 0..8 (the alpha byte kept). */
    public static int blend(int color, int frost) {
        if (frost <= 0) {
            return color;
        }
        int n = com.futureold.block.SnowyLeaves.STEPS;
        int out = color & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int c = color >> shift & 255;
            out |= (c + (255 - c) * frost / n) << shift;
        }
        return out;
    }

    /** The color of leaves at a place with the frost (renderStandardBlock, the falling leaves). */
    public static int tint(IBlockAccess world, Block block, int x, int y, int z, int color) {
        return blend(color, frost(world, block, x, y, z));
    }

    /** renderStandardBlock of this thread draws this block now, with this frost, by the frosted texture or not. */
    public static void rendering(int x, int y, int z, int frost, boolean bright) {
        int[] r = RENDERING.get();
        r[0] = x;
        r[1] = y;
        r[2] = z;
        r[3] = frost;
        r[4] = bright ? 1 : 0;
        if (frost > 0) {
            DRAWN.incrementAndGet();
        }
    }

    /** The frost of the block this thread draws, if it is this one (Angelica's blender), else 0. */
    public static int renderingFrost(int x, int y, int z) {
        int[] r = RENDERING.get();
        return r[0] == x && r[1] == y && r[2] == z ? r[3] : 0;
    }

    /** The block this thread draws is drawn by its frosted texture (it is this one, frosted). */
    public static boolean renderingBright(int x, int y, int z) {
        int[] r = RENDERING.get();
        return r[0] == x && r[1] == y && r[2] == z && r[3] > 0 && r[4] != 0;
    }

    /** renderStandardBlock of this thread is done with its block. */
    public static void renderingDone() {
        RENDERING.get()[3] = 0;
    }

    // ------------------------------------------------------------------ the frosted textures

    /** Adds to the blocks' atlas a twice-as-light twin of each frostable leaves' fancy sprite (ClientProxy). */
    public static final class Sprites {

        @SubscribeEvent
        public void onStitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() != 0) {
                return;
            }
            FROSTED.clear();
            boolean fancy = Minecraft.getMinecraft().gameSettings.fancyGraphics;
            for (Object o : Block.blockRegistry) {
                Block block = (Block) o;
                if (!frostable(block)) {
                    continue;
                }
                // the blocks' icons are registered before the stitch; the fancy ones are the leaves' with holes
                if (block instanceof BlockLeaves) {
                    ((BlockLeaves) block).setGraphicsLevel(true);
                }
                for (int meta = 0; meta < 16; meta++) {
                    IIcon icon;
                    try {
                        icon = block.getIcon(1, meta);
                    } catch (RuntimeException e) {
                        continue;
                    }
                    if (icon == null || FROSTED.containsKey(icon.getIconName())) {
                        continue;
                    }
                    String base = icon.getIconName();
                    String name = FutureOld.MOD_ID + ":snowy_leaves/" + base.replace(':', '/');
                    event.map.setTextureEntry(name, new FrostedSprite(name, base));
                    FROSTED.put(base, event.map.getTextureExtry(name));
                }
                if (block instanceof BlockLeaves) {
                    ((BlockLeaves) block).setGraphicsLevel(fancy);
                }
            }
        }
    }

    /** A leaves sprite twice as light, cut at white (Bedrock's season color at its whitest: client/SnowyLeaves). */
    private static final class FrostedSprite extends TextureAtlasSprite {

        private final String base;

        FrostedSprite(String name, String base) {
            super(name);
            this.base = base;
        }

        @Override
        public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
            return true;
        }

        /** False: loaded, to be stitched. */
        @Override
        public boolean load(IResourceManager manager, ResourceLocation location) {
            ResourceLocation name = new ResourceLocation(this.base);
            ResourceLocation file = new ResourceLocation(
                name.getResourceDomain(),
                "textures/blocks/" + name.getResourcePath() + ".png");
            BufferedImage image;
            try (InputStream in = manager.getResource(file)
                .getInputStream()) {
                image = ImageIO.read(in);
            } catch (Exception e) {
                FutureOld.LOGGER.warn("No texture {} for its snowy leaves", file, e);
                return true;
            }
            int w = image.getWidth();
            // an animated strip keeps its first frame
            BufferedImage frame = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < w; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = image.getRGB(x, y);
                    int out = argb & 0xFF000000;
                    for (int shift = 0; shift <= 16; shift += 8) {
                        out |= Math.min(255, (argb >> shift & 255) * 2) << shift;
                    }
                    frame.setRGB(x, y, out);
                }
            }
            BufferedImage[] images = new BufferedImage[1 + Minecraft.getMinecraft().gameSettings.mipmapLevels];
            images[0] = frame;
            loadSprite(images, null, Minecraft.getMinecraft().gameSettings.anisotropicFiltering > 1);
            return false;
        }
    }

    /**
     * The chunks about the player with a cold biome are built again (only they can have frosted leaves), as far as
     * they are drawn.
     */
    private static void redraw() {
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.theWorld;
        EntityPlayer player = mc.thePlayer;
        if (world == null || player == null || mc.renderGlobal == null) {
            return;
        }
        int r = mc.gameSettings.renderDistanceChunks + 1;
        int pcx = MathHelper.floor_double(player.posX) >> 4;
        int pcz = MathHelper.floor_double(player.posZ) >> 4;
        int py = MathHelper.floor_double(player.posY);
        int minY = Height.isCubic(world) ? Math.max(Height.minY(world), py - r * 16) : Height.minY(world);
        int maxY = Height.isCubic(world) ? Math.min(Height.maxY(world), py + r * 16) : Height.maxY(world);
        for (int cx = pcx - r; cx <= pcx + r; cx++) {
            for (int cz = pcz - r; cz <= pcz + r; cz++) {
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    continue;
                }
                if (hasCold(world, world.getChunkFromChunkCoords(cx, cz))) {
                    mc.renderGlobal.markBlockRangeForRenderUpdate(cx << 4, minY, cz << 4, (cx << 4) + 15, maxY, (cz << 4) + 15);
                }
            }
        }
    }

    /** A biome of the chunk is cold: 26.3's of a world "Default (26.3)" (Biomes3D), else its columns'. */
    private static boolean hasCold(World world, Chunk chunk) {
        byte[] quarts = Biomes3D.quartsOf(world, chunk.xPosition, chunk.zPosition);
        int[] biomes;
        if (quarts != null) {
            biomes = new int[quarts.length];
            for (int i = 0; i < quarts.length; i++) {
                biomes[i] = quarts[i] & 255;
            }
        } else {
            biomes = com.futureold.compat.ChunkBiomes.ids(chunk);
        }
        int last = -1;
        for (int id : biomes) {
            if (id == last) {
                continue;
            }
            last = id;
            BiomeGenBase biome = BiomeGenBase.getBiome(id);
            if (biome != null && cold(biome)) {
                return true;
            }
        }
        return false;
    }
}
