package com.futureold.block;

import java.util.List;

import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

/** Pressure plates 1.7.10 lacks: every wood type and polished blackstone, with their own sounds. */
public class BlockModPressurePlate extends BlockBasePressurePlate {

    private final boolean mobsOnly;
    /** 26.3's sound set: block.<sounds>.click_on and click_off. */
    private final String sounds;

    BlockModPressurePlate(Spec.BlockSpec spec, Material material) {
        super(FutureOld.MOD_ID + ":" + Variants.sprites(spec.variants.get(0))[0], material);
        String name = spec.name;
        this.mobsOnly = name.startsWith("polished_blackstone");
        if (this.mobsOnly) {
            this.sounds = "stone_pressure_plate";
        } else if (name.startsWith("cherry")) {
            this.sounds = "cherry_wood_pressure_plate";
        } else if (name.startsWith("bamboo")) {
            this.sounds = "bamboo_wood_pressure_plate";
        } else if (name.startsWith("crimson") || name.startsWith("warped")) {
            this.sounds = "nether_wood_pressure_plate";
        } else {
            this.sounds = "wooden_pressure_plate";
        }
    }

    @Override
    protected int func_150065_e(World world, int x, int y, int z) {
        List<?> list = this.mobsOnly ? world.getEntitiesWithinAABB(EntityLivingBase.class, func_150061_a(x, y, z))
            : world.getEntitiesWithinAABBExcludingEntity(null, func_150061_a(x, y, z));
        for (Object o : list) {
            if (!((Entity) o).doesEntityNotTriggerPressurePlate()) {
                return 15;
            }
        }
        return 0;
    }

    @Override
    protected int func_150060_c(int meta) {
        return meta == 1 ? 15 : 0;
    }

    @Override
    protected int func_150066_d(int power) {
        return power > 0 ? 1 : 0;
    }

    /** Vanilla's, with 26.3's sounds of the plate's set. */
    @Override
    protected void func_150062_a(World world, int x, int y, int z, int power) {
        int now = func_150065_e(world, x, y, z);
        boolean was = power > 0;
        boolean is = now > 0;
        if (power != now) {
            world.setBlockMetadataWithNotify(x, y, z, func_150066_d(now), 2);
            func_150064_a_(world, x, y, z);
            world.markBlockRangeForRenderUpdate(x, y, z, x, y, z);
        }
        if (is != was) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.1D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block." + this.sounds + ".click_" + (is ? "on" : "off"),
                1.0F,
                1.0F);
        }
        if (is) {
            world.scheduleBlockUpdate(x, y, z, this, tickRate(world));
        }
    }

}
