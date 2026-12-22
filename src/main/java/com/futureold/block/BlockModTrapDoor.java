package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Trapdoors of 26.3 drawn from their model; placement as 26.3 for every trapdoor is MixinBlockTrapDoor. */
public class BlockModTrapDoor extends BlockTrapDoor implements BakedModels.Holder {

    private final String name;
    private final boolean hand;

    BlockModTrapDoor(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.hand = spec.variants.get(0).hand;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!this.hand || this.blockMaterial != Material.iron) {
            return super.onBlockActivated(world, x, y, z, player, side, hx, hy, hz);
        }
        int meta = world.getBlockMetadata(x, y, z) ^ 4;
        world.setBlockMetadataWithNotify(x, y, z, meta, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_trapdoor." + ((meta & 4) != 0 ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, y, z, player);
        return true;
    }

    /** A copper trapdoor toggled by redstone plays its own sound, not the wooden one. */
    @Override
    public void func_150120_a(World world, int x, int y, int z, boolean open) {
        if (!this.hand || this.blockMaterial != Material.iron) {
            super.func_150120_a(world, x, y, z, open);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (((meta & 4) != 0) == open) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta ^ 4, 2);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_trapdoor." + (open ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, y, z, null);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
