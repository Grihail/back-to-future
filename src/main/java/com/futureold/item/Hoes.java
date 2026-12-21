package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.google.gson.Gson;

/** Hoes as real tools: enchantability, mining speed on mineable/hoe blocks and durability use. */
public final class Hoes {

    private static final class Data {

        List<String> vanilla = Collections.emptyList();
    }

    /** The mod's blocks of mineable/hoe and their metas. */
    private static final Map<Block, Set<Integer>> MOD = new HashMap<>();
    /** 1.7.10's, any meta. */
    private static Set<Block> vanilla;

    private Hoes() {}

    public static void addMineable(Block block, int meta) {
        Set<Integer> metas = MOD.get(block);
        if (metas == null) {
            MOD.put(block, metas = new HashSet<>());
        }
        metas.add(meta);
    }

    private static Set<Block> vanilla() {
        if (vanilla == null) {
            Set<Block> out = new HashSet<>();
            try (InputStream in = Hoes.class.getResourceAsStream("/assets/futureold/hoes.json")) {
                for (String name : new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class).vanilla) {
                    Object b = Block.blockRegistry.getObject(name);
                    if (b instanceof Block) {
                        out.add((Block) b);
                    }
                }
            } catch (Exception e) {
                FutureOld.LOGGER.error("hoes.json", e);
            }
            vanilla = out;
        }
        return vanilla;
    }

    public static boolean mineable(Block block, int meta) {
        Set<Integer> metas = MOD.get(block);
        return metas != null ? metas.contains(meta) : vanilla().contains(block);
    }

    /** Tool.getMiningSpeed: the material's speed on mineable/hoe, else 1. */
    public static float digSpeed(Item.ToolMaterial material, Block block, int meta) {
        return mineable(block, meta) ? material.getEfficiencyOnProperMaterial() : 1.0F;
    }

    /** Tool.mineBlock: damage_per_block 1 for a block of some hardness. */
    public static void mined(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase by) {
        if (block.getBlockHardness(world, x, y, z) != 0.0F) {
            stack.damageItem(1, by);
        }
    }
}
