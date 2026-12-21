package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import com.futureold.FutureOld;
import com.google.gson.Gson;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Baked 26.3 block models (quads from models.json) for blocks 1.7.10 cannot draw. */
public final class BakedModels {

    /** Render type of the client's model renderer (set by the client). */
    public static int renderType = -1;

    /** A block drawn from a baked model. */
    public interface Holder {

        /** Its block id's name in models.json. */
        String modelName();
    }

    /** A block moved off the middle of its place, as 26.3's OffsetType.XZ (bamboo). */
    /** A block whose model parts are picked by its tile. */
    public interface Keyed {

        /** The keys of the parts to draw at a place. */
        String[] modelKeys(net.minecraft.world.IBlockAccess world, int x, int y, int z);
    }

    public interface Offset {

        double offsetX(int x, int y, int z);

        double offsetZ(int x, int y, int z);
    }

    private static final class File {

        List<String> sprites;
        Map<String, Map<String, float[][]>> blocks;
        Map<String, List<PartFile>> parts;
        /** Parts by key, for blocks whose look depends on their tile (Keyed). */
        Map<String, Map<String, float[][]>> keyed;
    }

    private static final class PartFile {

        Map<String, Boolean> when;
        float[][] quads;
    }

    /** A multipart shape part, drawn when the masked connections equal the value. */
    public static final class Part {

        public final int mask;
        public final int value;
        public final float[][] quads;

        Part(int mask, int value, float[][] quads) {
            this.mask = mask;
            this.value = value;
            this.quads = quads;
        }
    }

    private static final Map<String, Part[]> PARTS = new HashMap<>();

    private static File file;
    private static final Map<String, float[][][]> BY_BLOCK = new HashMap<>();
    @SideOnly(Side.CLIENT)
    private static IIcon[] icons;

    private BakedModels() {}

    private static synchronized File file() {
        if (file == null) {
            String path = "/assets/futureold/models.json";
            try (InputStream in = BakedModels.class.getResourceAsStream(path);
                Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                file = new Gson().fromJson(r, File.class);
            } catch (java.io.IOException | NullPointerException e) {
                throw new IllegalStateException("Cannot read " + path, e);
            }
            for (Map.Entry<String, Map<String, float[][]>> e : file.blocks.entrySet()) {
                float[][][] metas = new float[16][][];
                for (Map.Entry<String, float[][]> m : e.getValue()
                    .entrySet()) {
                    metas[Integer.parseInt(m.getKey())] = m.getValue();
                }
                for (int i = 1; i < 16; i++) {
                    if (metas[i] == null) {
                        metas[i] = metas[0];
                    }
                }
                BY_BLOCK.put(e.getKey(), metas);
            }
            String[] sides = { "north", "east", "south", "west" };
            for (Map.Entry<String, List<PartFile>> e : file.parts.entrySet()) {
                Part[] out = new Part[e.getValue()
                    .size()];
                for (int i = 0; i < out.length; i++) {
                    PartFile pf = e.getValue()
                        .get(i);
                    int mask = 0;
                    int value = 0;
                    for (int k = 0; k < 4; k++) {
                        Boolean b = pf.when.get(sides[k]);
                        if (b != null) {
                            mask |= 1 << k;
                            value |= b ? 1 << k : 0;
                        }
                    }
                    out[i] = new Part(mask, value, pf.quads);
                }
                PARTS.put(e.getKey(), out);
            }
        }
        return file;
    }

    /** The parts of a multipart shape: "pane" or "bars". */
    public static Part[] parts(String name) {
        file();
        return PARTS.get(name);
    }

    /** The quads of a part by key (Keyed), or none. */
    public static float[][] quads(String name, String key) {
        file();
        Map<String, float[][]> k = file.keyed == null ? null : file.keyed.get(name);
        float[][] q = k == null ? null : k.get(key);
        return q == null ? new float[0][] : q;
    }

    /** The quads of a block id at a meta. */
    public static float[][] quads(String name, int meta) {
        file();
        float[][][] metas = BY_BLOCK.get(name);
        float[][] q = metas == null ? null : metas[meta & 15];
        return q == null ? new float[0][] : q;
    }

    /** Registers the baked models' sprites; safe to call again. */
    @SideOnly(Side.CLIENT)
    public static void registerIcons(IIconRegister register) {
        List<String> sprites = file().sprites;
        IIcon[] out = new IIcon[sprites.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = register.registerIcon(FutureOld.MOD_ID + ":" + sprites.get(i));
        }
        icons = out;
    }

    @SideOnly(Side.CLIENT)
    public static IIcon icon(int sprite) {
        return icons[sprite];
    }

    /** The first sprite of a block's model (its particles); of its item's, if it has no model by meta (keyed). */
    @SideOnly(Side.CLIENT)
    public static IIcon particle(String name) {
        float[][] q = quads(name, 0);
        if (q.length == 0) {
            q = quads(name, "item");
        }
        return q.length > 0 ? icons[(int) q[0][0]] : null;
    }

    /** The first sprite of a block's model for the meta (the creaking heart's by its state), else as particle. */
    @SideOnly(Side.CLIENT)
    public static IIcon particle(String name, int meta) {
        float[][] q = quads(name, meta);
        return q.length > 0 ? icons[(int) q[0][0]] : particle(name);
    }

}
