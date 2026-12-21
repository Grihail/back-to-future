package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Doors with their own upper and lower sprites and item; copper doors open by hand. */
public class BlockModDoor extends BlockDoor {

    private final boolean hand;
    /** Set when the item is registered. */
    Item item;

    BlockModDoor(Spec.BlockSpec spec, Material material) {
        super(material);
        Spec.VariantSpec v = spec.variants.get(0);
        this.hand = v.hand;
        setBlockTextureName(FutureOld.MOD_ID + ":" + Variants.sprites(v)[0]);
    }

    /** DoorBlock.type().canOpenByHand: a wooden one, or a copper one. */
    public boolean openByHand() {
        return this.hand || this.blockMaterial != Material.iron;
    }

    /** Whether this is a copper door, which opens by hand though it's metal. */
    public boolean isCopperLike() {
        return this.hand && this.blockMaterial == Material.iron;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return (meta & 8) != 0 ? null : this.item;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return this.item;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!this.hand || this.blockMaterial != Material.iron) {
            return super.onBlockActivated(world, x, y, z, player, side, hx, hy, hz);
        }
        // As vanilla's wooden door: toggle the open bit of the lower half
        int meta = func_150012_g(world, x, y, z);
        int open = (meta & 7) ^ 4;
        if ((meta & 8) == 0) {
            world.setBlockMetadataWithNotify(x, y, z, open, 2);
            world.markBlockRangeForRenderUpdate(x, y, z, x, y, z);
        } else {
            world.setBlockMetadataWithNotify(x, y - 1, z, open, 2);
            world.markBlockRangeForRenderUpdate(x, y - 1, z, x, y, z);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_door." + ((open & 4) != 0 ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, y, z, player);
        return true;
    }

    /** A copper door toggled by a signal plays its own sound instead of the wooden one. */
    @Override
    public void func_150014_a(World world, int x, int y, int z, boolean open) {
        if (!isCopperLike()) {
            super.func_150014_a(world, x, y, z, open);
            return;
        }
        int meta = func_150012_g(world, x, y, z);
        if (((meta & 4) != 0) == open) {
            return;
        }
        int next = (meta & 7) ^ 4;
        int ly = (meta & 8) == 0 ? y : y - 1;
        world.setBlockMetadataWithNotify(x, ly, z, next, 2);
        world.markBlockRangeForRenderUpdate(x, ly, z, x, ly + 1, z);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.copper_door." + (open ? "open" : "close"),
            1.0F,
            world.rand.nextFloat() * 0.1F + 0.9F);
        Vibrations.toggled(world, x, ly, z, null);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

}
