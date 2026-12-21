package com.futureold;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ContainerFurnace;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.futureold.block.BlockGrindstone;
import com.futureold.block.BlockLoom;
import com.futureold.block.BlockModFurnace;
import com.futureold.block.BlockShulkerBox;
import com.futureold.block.BlockStonecutter;

import cpw.mods.fml.common.network.IGuiHandler;

/** GUI handler for the mod's containers: shulker box, furnaces, workstations, llama, nautilus and merchant. */
public final class Guis implements IGuiHandler {

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == com.futureold.entity.EntityLlama.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityLlama
                ? new com.futureold.entity.ContainerLlama(player.inventory, (com.futureold.entity.EntityLlama) e)
                : null;
        }
        if (id == com.futureold.entity.EntityModNautilus.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityModNautilus
                ? new com.futureold.entity.ContainerNautilus(
                    player.inventory,
                    (com.futureold.entity.EntityModNautilus) e)
                : null;
        }
        if (id == com.futureold.entity.EntityCamel.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityCamel
                ? new com.futureold.entity.ContainerCamel(player.inventory, (com.futureold.entity.EntityCamel) e)
                : null;
        }
        if (id == com.futureold.entity.Villagers.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.trade.Merchant
                ? new com.futureold.trade.ContainerMerchant(player.inventory, (com.futureold.trade.Merchant) e)
                : null;
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (id == BlockShulkerBox.GUI && te instanceof BlockShulkerBox.Tile) {
            return new BlockShulkerBox.ContainerBox(player.inventory, (BlockShulkerBox.Tile) te);
        }
        if (id == BlockModFurnace.GUI && te instanceof BlockModFurnace.Tile) {
            return new ContainerFurnace(player.inventory, (BlockModFurnace.Tile) te);
        }
        if (id == com.futureold.block.BlockLectern.GUI && te instanceof com.futureold.block.BlockLectern.Tile) {
            return new com.futureold.block.BlockLectern.ContainerLectern(
                player.inventory,
                (com.futureold.block.BlockLectern.Tile) te);
        }
        if (id == BlockStonecutter.GUI) {
            return new BlockStonecutter.ContainerCutter(player.inventory, world, x, y, z);
        }
        if (id == BlockGrindstone.GUI) {
            return new BlockGrindstone.ContainerGrind(player.inventory, world, x, y, z);
        }
        if (id == BlockLoom.GUI) {
            return new BlockLoom.ContainerLoom(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.SmithingTable.GUI) {
            return new com.futureold.block.SmithingTable.ContainerSmithing(player.inventory, world, x, y, z);
        }
        if (id == com.futureold.block.BlockCrafter.GUI && te instanceof com.futureold.block.BlockCrafter.Tile) {
            return new com.futureold.block.BlockCrafter.ContainerCrafter(
                player.inventory,
                (com.futureold.block.BlockCrafter.Tile) te);
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == com.futureold.entity.EntityLlama.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityLlama
                ? FutureOld.proxy.llamaGui(player, (com.futureold.entity.EntityLlama) e)
                : null;
        }
        if (id == com.futureold.entity.EntityModNautilus.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityModNautilus
                ? FutureOld.proxy.nautilusGui(player, (com.futureold.entity.EntityModNautilus) e)
                : null;
        }
        if (id == com.futureold.entity.EntityCamel.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e instanceof com.futureold.entity.EntityCamel
                ? FutureOld.proxy.camelGui(player, (com.futureold.entity.EntityCamel) e)
                : null;
        }
        if (id == com.futureold.entity.Villagers.GUI) {
            net.minecraft.entity.Entity e = world.getEntityByID(x);
            return e == null ? null : FutureOld.proxy.merchantGui(player, e);
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (id == BlockShulkerBox.GUI && te instanceof BlockShulkerBox.Tile) {
            return FutureOld.proxy.shulkerGui(player, (BlockShulkerBox.Tile) te);
        }
        return FutureOld.proxy.stationGui(id, player, world, x, y, z);
    }

}
