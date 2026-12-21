package com.futureold.item;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.entity.EntitySulfurCube;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Sulfur cube bucket: releases the stored cube on a block, also from a dispenser. */
public class ItemSulfurCubeBucket extends Item {

    @SideOnly(Side.CLIENT)
    public static IIcon goo;

    public ItemSulfurCubeBucket() {
        setMaxStackSize(1);
        setContainerItem(Items.bucket);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister register) {
        super.registerIcons(register);
        goo = register.registerIcon(FutureOld.MOD_ID + ":sulfur_cube_goo");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        // MobBucketItem.getFluidContext: NONE
        MovingObjectPosition hit = getMovingObjectPositionFromPlayer(world, player, false);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        int x = hit.blockX + Facing.offsetsXForSide[hit.sideHit];
        int y = hit.blockY + Facing.offsetsYForSide[hit.sideHit];
        int z = hit.blockZ + Facing.offsetsZForSide[hit.sideHit];
        if (!world.canMineBlock(player, hit.blockX, hit.blockY, hit.blockZ)
            || !player.canPlayerEdit(x, y, z, hit.sideHit, stack)) {
            return stack;
        }
        release(world, x, y, z, stack, player);
        return player.capabilities.isCreativeMode ? stack : new ItemStack(Items.bucket);
    }

    /** Empties the bucket and spawns the stored cube at the block. */
    public static void release(World world, int x, int y, int z, ItemStack stack, EntityPlayer player) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":item.bucket.empty_sulfur_cube",
            1.0F,
            1.0F);
        if (world.isRemote) {
            return;
        }
        EntitySulfurCube cube = new EntitySulfurCube(world);
        cube.setLocationAndAngles(x + 0.5D, y, z + 0.5D, world.rand.nextFloat() * 360.0F, 0.0F);
        if (stack.hasDisplayName()) {
            cube.setCustomNameTag(stack.getDisplayName());
        }
        ItemStack content = content(stack);
        if (content != null) {
            cube.setContent(content);
        }
        cube.onSpawnWithEgg(null);
        if (stack.hasTagCompound()) {
            cube.loadFromBucketTag(
                stack.getTagCompound()
                    .getCompoundTag("BucketEntityData"));
        }
        cube.setFromBucket(true);
        world.spawnEntityInWorld(cube);
        cube.playLivingSound();
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 14, player);
    }

    /** SULFUR_CUBE_CONTENT: the block in it. */
    private static ItemStack content(ItemStack stack) {
        if (!stack.hasTagCompound() || !stack.getTagCompound()
            .hasKey("sulfur_cube_content")) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound()
            .getCompoundTag("sulfur_cube_content");
        return ItemStack.loadItemStackFromNBT(tag);
    }

    /** SulfurCubeContent.addToTooltip: "Contains: <block>", gray and italic. */
    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        ItemStack content = content(stack);
        if (content != null) {
            lines.add(
                EnumChatFormatting.GRAY.toString() + EnumChatFormatting.ITALIC
                    + StatCollector.translateToLocalFormatted(
                        FutureOld.MOD_ID + ".sulfur_cube.content",
                        content.getDisplayName()));
        }
    }
}
