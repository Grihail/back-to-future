package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockBush;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

/** Saplings: a stage on random ticks or bone meal, then the tree. */
public class BlockModSapling extends BlockBush implements IGrowable {

    private final Spec.VariantSpec spec;

    BlockModSapling(Spec.BlockSpec spec, Material material) {
        super(material);
        this.spec = spec.variants.get(0);
        setBlockTextureName(FutureOld.MOD_ID + ":" + Variants.sprites(this.spec)[0]);
        setTickRandomly(true);
        // 26.3's shape: 12 wide, 12 high
        float p = 1.0F / 16;
        setBlockBounds(2 * p, 0, 2 * p, 14 * p, 12 * p, 14 * p);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z) && ModBlocks.isAny(this.spec.support, world, x, y - 1, z);
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return ModBlocks.isAny(this.spec.support, world, x, y - 1, z);
    }

    /** 26.3's randomTick: in light 9 above it, one time in 7. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        super.updateTick(world, x, y, z, random);
        if (!world.isRemote && world.getBlock(x, y, z) == this
            && world.getBlockLightValue(x, y + 1, z) >= 9
            && random.nextInt(7) == 0) {
            advance(world, x, y, z, random);
        }
    }

    /** 26.3's advanceTree: stage 1 first, then the tree. */
    private void advance(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 1) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, meta | 1, 4);
        } else if ("cherry".equals(this.spec.special)) {
            CherryTree.grow(world, x, y, z, random, this, meta, this.spec.tree);
        } else if ("poplar".equals(this.spec.special)) {
            PoplarTree.grow(world, x, y, z, random, this, meta, this.spec.tree);
        } else if ("pale_oak".equals(this.spec.special)) {
            PaleOakTree.grow(world, x, y, z, random, this, this.spec.tree);
        }
    }

    /** Bone meal works only if the shortest tree fits, and pale oak only from four in a square. */
    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        if ("pale_oak".equals(this.spec.special)) {
            return y + 6 <= com.futureold.compat.Height.maxY(world) && PaleOakTree.square(world, x, y, z, this) != null;
        }
        return y + 7 <= com.futureold.compat.Height.maxY(world);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return world.rand.nextFloat() < 0.45F;
    }

    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        advance(world, x, y, z, random);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }
}
