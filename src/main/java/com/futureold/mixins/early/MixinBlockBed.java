package com.futureold.mixins.early;

import net.minecraft.block.BlockBed;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.Villagers;

/** Clicking an occupied bed wakes the sleeping villager instead of letting the player lie down. */
@Mixin(BlockBed.class)
public abstract class MixinBlockBed {

    /** A villager was woken by this use (the server's thread). */
    @Unique
    private static boolean futureold$kicked;

    @Redirect(
        method = "onBlockActivated",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/block/BlockBed;func_149979_a(Lnet/minecraft/world/World;IIIZ)V",
            ordinal = 0))
    private void futureold$kickVillager(World world, int x, int y, int z, boolean occupied) {
        for (Object o : world.getEntitiesWithinAABB(EntityVillager.class,
            AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1))) {
            EntityVillager v = (EntityVillager) o;
            if (Villagers.isSleeping(v)) {
                Villagers.stopSleeping(v);
                futureold$kicked = true;
                return;
            }
        }
        BlockBed.func_149979_a(world, x, y, z, occupied);
    }

    @Redirect(
        method = "onBlockActivated",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;sleepInBedAt(III)Lnet/minecraft/entity/player/EntityPlayer$EnumStatus;"))
    private EntityPlayer.EnumStatus futureold$noSleepAfterKick(EntityPlayer player, int x, int y, int z) {
        if (futureold$kicked) {
            futureold$kicked = false;
            return EntityPlayer.EnumStatus.OTHER_PROBLEM;
        }
        return player.sleepInBedAt(x, y, z);
    }
}
