package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Dirt path: a pixel lower than full, drops dirt, turns to dirt under a solid block. */
public class BlockPath extends Block implements ModBlocks.HasVariants {

    private final Variants variants;

    BlockPath(Spec.BlockSpec spec) {
        super(Material.ground);
        this.variants = new Variants(spec);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 15.0F / 16.0F, 1.0F);
        setLightOpacity(255);
        this.useNeighborBrightness = true;
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, Math.min(side, 2));
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** PathBlock.getStateForPlacement: placed under a solid block, it is dirt. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (!world.isRemote && !DirtCovers.pathSurvives(world, x, y, z)) {
            DirtCovers.turnToDirt(world, x, y, z);
        }
    }

    /** PathBlock.updateShape: a solid block over it turns it to dirt a tick later. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!world.isRemote && !DirtCovers.pathSurvives(world, x, y, z)) {
            world.scheduleBlockUpdate(x, y, z, this, 1);
        }
    }

    /** PathBlock.tick: it is scheduled only to turn to dirt. */
    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        DirtCovers.turnToDirt(world, x, y, z);
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return this.variants.drops(this, meta, fortune, world.rand);
    }

}
