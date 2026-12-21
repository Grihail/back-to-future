package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Stairs with their own sprites, strength and sound; the base block only gives the material. */
public class BlockModStairs extends BlockStairs {

    /** Vanilla's stairs in the world; the item drawn by BlockRenderers.Stairs. */
    public static int renderType = 10;

    private final String[] tex;
    private final float resistance;
    @SideOnly(Side.CLIENT)
    private IIcon[] icons;

    BlockModStairs(Spec.BlockSpec spec, Material material) {
        super(base(material), 0);
        Spec.VariantSpec v = spec.variants.get(0);
        this.tex = Variants.sprites(v);
        this.resistance = v.resistance;
        this.useNeighborBrightness = true;
    }

    /** A block of the given material, not registered: what BlockStairs and BlockWall need of their base. */
    static Block base(Material material) {
        return new Block(material) {};
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.icons = new IIcon[this.tex.length];
        for (int i = 0; i < this.tex.length; i++) {
            this.icons[i] = register.registerIcon(FutureOld.MOD_ID + ":" + this.tex[i]);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.icons[Math.min(side, 2)];
    }

    @Override
    public int getRenderType() {
        return renderType;
    }

    @Override
    public float getExplosionResistance(Entity exploder) {
        return this.resistance;
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
