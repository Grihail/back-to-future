package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.google.gson.Gson;

/** A player's steps as 26.4's Player.playStepSound: leaf litter, petals, carpets and the like over the ground are heard. */
public final class StepSounds {

    /** step_sounds.json, made by the generator from 26.4's tags. */
    private static final class Data {

        List<String> inside = Collections.emptyList();
        List<String> combination = Collections.emptyList();
    }

    /** Heard instead of the ground under them. */
    private static Set<Block> inside;
    /** Heard with the ground under them, muffled. */
    private static Set<Block> combination;

    private StepSounds() {}

    private static synchronized void load() {
        if (inside != null) {
            return;
        }
        Data data = new Data();
        try (InputStream in = StepSounds.class.getResourceAsStream("/assets/futureold/step_sounds.json")) {
            data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
        } catch (Exception e) {
            FutureOld.LOGGER.error("step_sounds.json", e);
        }
        combination = blocks(data.combination);
        inside = blocks(data.inside);
    }

    /** The blocks of the references, with every part of those kept in several (glow lichen, sculk veins). */
    private static Set<Block> blocks(List<String> refs) {
        Set<Block> out = Collections.newSetFromMap(new IdentityHashMap<>());
        for (String ref : refs) {
            Block block = Refs.block(ref);
            if (block == null) {
                continue;
            }
            out.add(block);
            Spec.BlockSpec spec = ModBlocks.all()
                .get(block);
            if (spec != null) {
                for (Map.Entry<Block, Spec.BlockSpec> e : ModBlocks.all()
                    .entrySet()) {
                    if (e.getValue() == spec) {
                        out.add(e.getKey());
                    }
                }
            }
        }
        return out;
    }

    /** The step on ground at x, y, z: true if it was played here, false to leave it to 1.7.10. */
    public static boolean play(EntityPlayer player, int x, int y, int z, Block ground) {
        load();
        if (player.isInWater()) {
            muffled(player, ground); // 1.7.10 has played the swim sound
            return true;
        }
        // On a fence 1.7.10 gives the cell over it
        int above = player.worldObj.getBlock(x, y, z) == ground ? y + 1 : y;
        Block over = player.worldObj.getBlock(x, above, z);
        if (combination.contains(over)) {
            step(player, over);
            muffled(player, ground);
            return true;
        }
        if (inside.contains(over)) {
            step(player, over);
            return true;
        }
        return false;
    }

    private static void step(EntityPlayer player, Block block) {
        Block.SoundType type = block.stepSound;
        player.playSound(type.getStepResourcePath(), type.getVolume() * 0.15F, type.getPitch());
    }

    private static void muffled(EntityPlayer player, Block block) {
        if (!block.getMaterial()
            .isLiquid()) {
            Block.SoundType type = block.stepSound;
            player.playSound(type.getStepResourcePath(), type.getVolume() * 0.05F, type.getPitch() * 0.8F);
        }
    }
}
