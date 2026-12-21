package com.futureold.waterlog.client;

import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.waterlog.FluidKeys;

/** Block access for fluid rendering where a waterlogged cell looks like a fluid source; one per RenderBlocks. */
public final class FluidView implements IBlockAccess {

    private IBlockAccess delegate;

    public FluidView wrap(IBlockAccess access) {
        this.delegate = access;
        return this;
    }

    public IBlockAccess delegate() {
        return this.delegate;
    }

    private Block fluidAt(Block real, int x, int y, int z) {
        return FluidKeys.isFluidBlock(real) ? null : ClientIndex.fluidBlockAt(x, y, z);
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        Block real = this.delegate.getBlock(x, y, z);
        Block fluid = fluidAt(real, x, y, z);
        return fluid != null ? fluid : real;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        return fluidAt(this.delegate.getBlock(x, y, z), x, y, z) != null ? 0 : this.delegate.getBlockMetadata(x, y, z);
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        return this.delegate.getTileEntity(x, y, z);
    }

    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int minLight) {
        return this.delegate.getLightBrightnessForSkyBlocks(x, y, z, minLight);
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        return this.delegate.isBlockProvidingPowerTo(x, y, z, side);
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        return this.delegate.isAirBlock(x, y, z) && ClientIndex.fluidBlockAt(x, y, z) == null;
    }

    @Override
    public BiomeGenBase getBiomeGenForCoords(int x, int z) {
        return this.delegate.getBiomeGenForCoords(x, z);
    }

    @Override
    public int getHeight() {
        return this.delegate.getHeight();
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return this.delegate.extendedLevelsInChunkCache();
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean _default) {
        return this.delegate.isSideSolid(x, y, z, side, _default);
    }
}
