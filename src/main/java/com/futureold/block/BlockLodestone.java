package com.futureold.block;

import net.minecraft.block.material.Material;

import com.futureold.content.Spec;

/** Lodestone: a plain block pistons can't move; a compass used on it points to it. */
public class BlockLodestone extends BlockCube {

    BlockLodestone(Spec.BlockSpec spec, Material material) {
        super(spec, material);
    }

    @Override
    public int getMobilityFlag() {
        return 2;
    }
}
