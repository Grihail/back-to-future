package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockTorch;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Soul and copper torches: vanilla's torch with their own light and flame. */
public class BlockModTorch extends BlockTorch {

    private final String flame;
    @SideOnly(Side.CLIENT)
    private IIcon flameIcon;

    BlockModTorch(Spec.BlockSpec spec) {
        Spec.VariantSpec v = spec.variants.get(0);
        this.flame = v.special;
        setBlockTextureName(FutureOld.MOD_ID + ":" + Variants.sprites(v)[0]);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        super.registerBlockIcons(register);
        this.flameIcon = register.registerIcon(FutureOld.MOD_ID + ":" + this.flame);
    }

    /** Vanilla's smoke and flame where 1.7.10 (and 26.3) puts them, the flame its own. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        double px = x + 0.5D;
        double py = y + 0.7D;
        double pz = z + 0.5D;
        double up = 0.22D;
        double out = 0.27D;
        if (meta == 1) {
            px -= out;
            py += up;
        } else if (meta == 2) {
            px += out;
            py += up;
        } else if (meta == 3) {
            pz -= out;
            py += up;
        } else if (meta == 4) {
            pz += out;
            py += up;
        }
        world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
        FutureOld.proxy.torchFlame(world, px, py, pz, this.flameIcon);
    }
}
