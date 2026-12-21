package com.futureold.mixins.early;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockMobSpawner;
import net.minecraft.block.material.Material;

import org.spongepowered.asm.mixin.Mixin;

import com.futureold.block.TrialSpawners;

/** Vanilla's spawner drawn with inner faces, so the cage's far side shows through. */
@Mixin(BlockMobSpawner.class)
public abstract class MixinBlockMobSpawner extends BlockContainer {

    protected MixinBlockMobSpawner(Material material) {
        super(material);
    }

    @Override
    public int getRenderType() {
        return TrialSpawners.spawnerRenderType;
    }
}
