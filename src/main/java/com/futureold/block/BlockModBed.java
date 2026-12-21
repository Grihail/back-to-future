package com.futureold.block;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.BlockBed;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Beds of every color: vanilla's bed with the 26.3 model, bouncing falls back up. */
public class BlockModBed extends BlockBed implements BakedModels.Holder {

    /** The items of the beds, by color (red: vanilla's). */
    static final Map<String, Item> ITEMS = new HashMap<>();

    private final Variants variants;
    private final String name;
    final String color;

    BlockModBed(Spec.BlockSpec spec) {
        this.variants = new Variants(spec);
        this.name = spec.name;
        this.color = spec.variants.get(0).special;
    }

    public static Map<String, Item> itemsByColor() {
        return ITEMS;
    }

    /** The bed an item places. */
    public static BlockModBed blockOf(Item item) {
        if (item == net.minecraft.init.Items.bed) {
            // Vanilla's bed puts the mod's red one (MixinItemBed)
            return (BlockModBed) ModBlocks.get("red_bed");
        }
        for (Map.Entry<String, Item> e : ITEMS.entrySet()) {
            if (e.getValue() == item) {
                return (BlockModBed) ModBlocks.get(e.getKey() + "_bed");
            }
        }
        return null;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(0, 0);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isBed(IBlockAccess world, int x, int y, int z, EntityLivingBase player) {
        return true;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return isBlockHeadOfBed(meta) ? null : ITEMS.get(this.color);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ITEMS.get(this.color);
    }

    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float distance) {
        entity.fallDistance *= 0.5F;
        if (!entity.isSneaking() && entity.motionY < 0.0D) {
            ((Stuck) entity)
                .futureold$bounce(-entity.motionY * 0.66D * (entity instanceof EntityLivingBase ? 1.0D : 0.8D));
        }
    }

    /** Places a bed of a color as vanilla's ItemBed does: the foot here, the head the way the placer looks. */
    public static boolean place(String color, ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        int side) {
        // On both sides at once (vanilla's waits for the server, and its two blocks come one after the other)
        if (side != 1) {
            return false;
        }
        y++;
        BlockModBed bed = (BlockModBed) ModBlocks.get(color + "_bed");
        int facing = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int hx = x + Direction.offsetX[facing];
        int hz = z + Direction.offsetZ[facing];
        if (!player.canPlayerEdit(x, y, z, side, stack) || !player.canPlayerEdit(hx, y, hz, side, stack)) {
            return false;
        }
        if (!isFree(world, x, y, z) || !isFree(world, hx, y, hz)
            || !World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)
            || !World.doesBlockHaveSolidTopSurface(world, hx, y - 1, hz)) {
            return false;
        }
        // Both halves first, then the neighbors told: neither sees the other missing
        world.setBlock(x, y, z, bed, facing, 2);
        world.setBlock(hx, y, hz, bed, facing + 8, 2);
        world.notifyBlockChange(x, y, z, bed);
        world.notifyBlockChange(hx, y, hz, bed);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            bed.stepSound.func_150496_b(),
            (bed.stepSound.getVolume() + 1.0F) / 2.0F,
            bed.stepSound.getPitch() * 0.8F);
        stack.stackSize--;
        return true;
    }

    /** Air, or water (a bed's halves hold it). */
    private static boolean isFree(World world, int x, int y, int z) {
        return world.isAirBlock(x, y, z) || world.getBlock(x, y, z)
            .getMaterial() == Material.water;
    }

    /** A bed of one color (the red one is vanilla's item, MixinItemBed). */
    public static class ItemModBed extends Item {

        private final String color;

        ItemModBed(String color) {
            this.color = color;
            setMaxStackSize(1);
        }

        /** Drawn in 3D (ContainerRenders); vanilla's bed is the sprite where a flat one is needed. */
        @Override
        @SideOnly(Side.CLIENT)
        public void registerIcons(net.minecraft.client.renderer.texture.IIconRegister register) {
            this.itemIcon = register.registerIcon("bed");
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return getUnlocalizedName();
        }

        @Override
        public String getUnlocalizedName() {
            return ModBlocks.get(this.color + "_bed")
                .getUnlocalizedName();
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            return place(this.color, stack, player, world, x, y, z, side);
        }
    }

}
