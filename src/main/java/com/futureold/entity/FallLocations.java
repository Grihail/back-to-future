package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import com.futureold.block.BlockScaffolding;
import com.futureold.block.ModBlocks;

/** Death message fall locations for climbables 1.7.10 does not name: trapdoors, vines, scaffolding. */
public final class FallLocations {

    private FallLocations() {}

    /** Where the fighter on a climbable block falls from, if 1.7.10 has not named it. */
    public static String of(EntityLivingBase fighter) {
        Block b = fighter.worldObj.getBlock(
            MathHelper.floor_double(fighter.posX),
            MathHelper.floor_double(fighter.boundingBox.minY),
            MathHelper.floor_double(fighter.posZ));
        if (b instanceof BlockTrapDoor) {
            return "ladder";
        }
        if (b == ModBlocks.get("weeping_vines") || b == ModBlocks.get("weeping_vines_plant")) {
            return "weeping_vines";
        }
        if (b == ModBlocks.get("twisting_vines") || b == ModBlocks.get("twisting_vines_plant")) {
            return "twisting_vines";
        }
        return b instanceof BlockScaffolding ? "scaffolding" : "other_climbable";
    }
}
