package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** 26.3 blocks sharing one block id, told apart by part of the meta. */
public final class Variants {

    public final Spec.BlockSpec spec;
    private final Spec.VariantSpec[] variants;
    /** Variant = (meta >> shift) & mask. */
    private final int shift;
    private final int mask;
    @SideOnly(Side.CLIENT)
    private IIcon[][][] icons;

    Variants(Spec.BlockSpec spec) {
        this.spec = spec;
        switch (spec.kind) {
            case "glazed":
            case "wall_fan":
            case "bulb":
            case "wall_sign":
            case "wall_hanging_sign":
            case "hanging_loose":
            case "copper_chest":
            case "wall_banner":
            case "item_shelf":
                this.shift = 2;
                this.mask = 3;
                break;
            case "pillar":
                this.shift = 0;
                this.mask = 3;
                break;
            case "lantern":
            case "candle_cake":
                // variant << 1 | hanging (lit)
                this.shift = 1;
                this.mask = 7;
                break;
            case "shulker":
                // variant << 3 | facing
            case "candle":
                // variant << 3 | lit << 2 | candles - 1
                this.shift = 3;
                this.mask = 1;
                break;
            case "slab":
                this.shift = 0;
                this.mask = 7;
                break;
            case "cube":
            case "falling":
            case "wall":
            case "coral":
            case "coral_fan":
            case "plant":
                this.shift = 0;
                this.mask = 15;
                break;
            default:
                this.shift = 0;
                this.mask = 0;
                break;
        }
        this.variants = new Spec.VariantSpec[this.mask + 1];
        for (Spec.VariantSpec v : spec.variants) {
            this.variants[v.meta] = v;
        }
    }

    /** Variant index of a meta. */
    public int index(int meta) {
        int i = (meta >> this.shift) & this.mask;
        Spec.VariantSpec v = this.variants[i];
        return v != null && v.base != null ? v.base : i;
    }

    /** Variant row of a meta, falling back to the first for unused metas. */
    public Spec.VariantSpec get(int meta) {
        Spec.VariantSpec v = this.variants[(meta >> this.shift) & this.mask];
        return v != null ? v : this.spec.variants.get(0);
    }

    /** The meta of the state kept in a meta of its own whose variant is that of a meta, with its state; -1 if none. */
    public int stateRow(int meta) {
        int index = index(meta);
        for (Spec.VariantSpec v : this.spec.variants) {
            if (v.base != null && v.base == index) {
                return withVariant(v.meta, state(meta));
            }
        }
        return -1;
    }

    /** The part of a meta that is the block's state, not its variant. */
    public int state(int meta) {
        return meta & ~(this.mask << this.shift);
    }

    /** The meta of a variant (by index) with a state. */
    public int withVariant(int index, int state) {
        return index << this.shift | state;
    }

    /** The item damage (and block meta when placed) of a variant. */
    public int itemMeta(int meta) {
        return index(meta) << this.shift;
    }

    /** All the block metas a variant can have. */
    public List<Integer> metas(Spec.VariantSpec v) {
        List<Integer> out = new ArrayList<>();
        for (int meta = 0; meta < 16; meta++) {
            if (this.variants[index(meta)] == v) {
                out.add(meta);
            }
        }
        return out;
    }

    public float hardness(int meta) {
        return get(meta).hardness;
    }

    public float resistance(int meta) {
        return get(meta).resistance;
    }

    public int light(int meta) {
        return get(meta).light;
    }

    public void subBlocks(Item item, List<ItemStack> list) {
        for (Spec.VariantSpec v : this.spec.variants) {
            if (v.base == null) {
                list.add(new ItemStack(item, 1, v.meta << this.shift));
            }
        }
    }

    // ------------------------------------------------------------------ drops

    private static final Random RANDOM = new Random();

    public boolean dropsItself(int meta) {
        return get(meta).drop == null;
    }

    public boolean dropsNothing(int meta) {
        JsonElement d = get(meta).drop;
        return d != null && d.isJsonPrimitive();
    }

    public ArrayList<ItemStack> drops(Block block, int meta, int fortune, Random random) {
        ArrayList<ItemStack> out = new ArrayList<>();
        Spec.VariantSpec v = get(meta);
        if (v.drop == null) {
            out.add(new ItemStack(Item.getItemFromBlock(block), 1, itemMeta(meta)));
            return out;
        }
        if (v.drop.isJsonPrimitive()) {
            return out;
        }
        Spec.DropSpec d = Spec.parse(v.drop, Spec.DropSpec.class);
        Random r = random != null ? random : RANDOM;
        int count = d.min + (d.max > d.min ? r.nextInt(d.max - d.min + 1) : 0);
        if (fortune > 0 && "ore".equals(d.fortune)) {
            count *= Math.max(0, r.nextInt(fortune + 2) - 1) + 1;
        } else if (fortune > 0 && "uniform".equals(d.fortune)) {
            count += r.nextInt(fortune + 1);
        }
        ItemStack stack = Refs.stack(d.item, count);
        if (stack == null) {
            FutureOld.LOGGER.error("{} drops {}, which the game does not have", v.id, d.item);
        } else if (count > 0) {
            out.add(stack);
        }
        return out;
    }

    public int xp(int meta, Random random) {
        int[] xp = get(meta).xp;
        if (xp == null) {
            return 0;
        }
        return xp[0] + random.nextInt(xp[1] - xp[0] + 1);
    }

    // ------------------------------------------------------------------ sprites

    /** The sprite names of a variant (its first set, for glazed terracotta). */
    static String[] sprites(Spec.VariantSpec v) {
        return names(v.tex)[0];
    }

    /** Sprite names per variant: a list of names, or (glazed terracotta) a list of lists. */
    private static String[][] names(JsonElement tex) {
        JsonArray a = tex.getAsJsonArray();
        if (a.size() > 0 && a.get(0)
            .isJsonArray()) {
            String[][] out = new String[a.size()][];
            for (int i = 0; i < a.size(); i++) {
                out[i] = strings(
                    a.get(i)
                        .getAsJsonArray());
            }
            return out;
        }
        return new String[][] { strings(a) };
    }

    private static String[] strings(JsonArray a) {
        String[] out = new String[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i)
                .getAsString();
        }
        return out;
    }

    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        this.icons = new IIcon[this.variants.length][][];
        for (Spec.VariantSpec v : this.spec.variants) {
            String[][] n = names(v.tex);
            IIcon[][] out = new IIcon[n.length][];
            for (int i = 0; i < n.length; i++) {
                out[i] = new IIcon[n[i].length];
                for (int j = 0; j < n[i].length; j++) {
                    out[i][j] = register.registerIcon(FutureOld.MOD_ID + ":" + n[i][j]);
                }
            }
            this.icons[v.meta] = out;
        }
    }

    /** Sprite {@code i} of the variant (for glazed terracotta, of the facing in the meta's low bits). */
    @SideOnly(Side.CLIENT)
    public IIcon icon(int meta, int i) {
        IIcon[][] v = this.icons[index(meta)];
        if (v == null) {
            v = this.icons[this.spec.variants.get(0).meta];
        }
        IIcon[] set = v.length > 1 ? v[meta & 3] : v[0];
        return set[Math.min(i, set.length - 1)];
    }

}
