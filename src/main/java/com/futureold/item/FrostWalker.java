package com.futureold.item;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.futureold.block.BlockCampfire;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.entity.SulfurCubes;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Frost Walker: freezes water under the wearer and blocks damage from hot floors. */
public final class FrostWalker {

    /** LivingEntity.lastPos (and the boots it last had: equipping them runs the effect too). */
    private final Map<EntityLivingBase, Object[]> last = new WeakHashMap<>();

    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.entityLiving;
        if (e.worldObj.isRemote || ModEnchantments.FROST_WALKER == null) {
            return;
        }
        ItemStack boots = e.getEquipmentInSlot(1);
        int level = ModEnchantments.level(ModEnchantments.FROST_WALKER, boots);
        if (level <= 0) {
            this.last.remove(e);
            return;
        }
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.posY);
        int z = MathHelper.floor_double(e.posZ);
        Object[] was = this.last.get(e);
        long pos = ((long) x & 0x3FFFFFF) << 38 | ((long) y & 0xFFF) << 26 | (long) z & 0x3FFFFFF;
        if (was != null && (Long) was[0] == pos && was[1] == boots) {
            return;
        }
        this.last.put(e, new Object[] { pos, boots });
        if (e.onGround && e.ridingEntity == null) {
            freeze(e, level);
        }
    }

    /** Radius clamp(3 + (level - 1), 0, 16). */
    private static void freeze(EntityLivingBase e, int level) {
        freezeDisk(e, MathHelper.clamp_float(3.0F + (level - 1), 0.0F, 16.0F));
    }

    /** Freezes a disk of water under the entity into frosted ice. */
    public static void freezeDisk(EntityLivingBase e, float radius) {
        Block ice = ModBlocks.get("frosted_ice");
        if (ice == null) {
            return;
        }
        World w = e.worldObj;
        int dist = (int) radius;
        int cx = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.posY) - 1;
        int cz = MathHelper.floor_double(e.posZ);
        for (int x = cx - dist; x <= cx + dist; x++) {
            for (int z = cz - dist; z <= cz + dist; z++) {
                double dx = x + 0.5D - e.posX;
                double dz = z + 0.5D - e.posZ;
                if (dx * dx + dz * dz < dist * dist && canFreeze(w, x, y, z)) {
                    w.setBlock(x, y, z, ice, 0, 3);
                    Vibrations.emit(w, x + 0.5D, y + 0.5D, z + 0.5D, 13, e);
                }
            }
        }
    }

    /** Whether a block can freeze: still water with air above and nothing in the way. */
    private static boolean canFreeze(World w, int x, int y, int z) {
        if (!w.isAirBlock(x, y + 1, z)) {
            return false;
        }
        Block b = w.getBlock(x, y, z);
        if (b != Blocks.water && b != Blocks.flowing_water || w.getBlockMetadata(x, y, z) != 0) {
            return false;
        }
        return w.checkNoEntityCollision(AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1));
    }

    /** damage_immunity of #burn_from_stepping (campfire, hot_floor, sulfur_cube_hot). */
    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        if (burnsFromStepping(event.source)
            && ModEnchantments.level(ModEnchantments.FROST_WALKER, event.entityLiving.getEquipmentInSlot(1)) > 0) {
            event.setCanceled(true);
        }
    }

    private static boolean burnsFromStepping(DamageSource s) {
        return s == BlockCampfire.CAMPFIRE || "hotFloor".equals(s.damageType) || SulfurCubes.HOT.equals(s.damageType);
    }
}
