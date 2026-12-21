package com.futureold.entity;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Golden dandelion on a baby stops or restarts its growing up. */
public final class AgeLock {

    /** EntityAgeable, as MixinEntityAgeable makes it. */
    public interface Lockable {

        boolean futureold$isAgeLocked();

        void futureold$setAgeLocked(boolean locked);
    }

    /** A mob growing up by an age of its own, not EntityAgeable's (the tadpole, squids). */
    public interface Grows extends Lockable {

        /** Whether it takes a golden dandelion now (a baby; a tadpole always). */
        boolean futureold$lockable();

        /** setAgeLockedData: locked or not, it starts growing up again from the start. */
        void futureold$lockAge(boolean locked);
    }

    /** AgeableMob.BABY_START_AGE. */
    private static final int BABY_START_AGE = -24000;
    private static final int COOLDOWN = 40;

    /** When each was last given one (server), for the cooldown. */
    private final Map<Entity, Long> last = new WeakHashMap<>();

    public static boolean isLocked(Entity e) {
        return e instanceof Lockable && ((Lockable) e).futureold$isAgeLocked();
    }

    /** canAgeUp's: a baby whose age is not locked. */
    public static boolean canAgeUp(EntityAgeable e) {
        return e.isChild() && !isLocked(e);
    }

    private static boolean golden(ItemStack s) {
        return s != null && Block.getBlockFromItem(s.getItem()) == ModBlocks.get("golden_dandelion")
            && s.getItemDamage() == ModBlocks.metaOf("golden_dandelion");
    }

    /** cannot_be_age_locked: zombie and skeleton horses, villagers. */
    private static boolean cannotBeLocked(Entity e) {
        return e instanceof EntityVillager || e instanceof EntityHorse && ((EntityHorse) e).func_110256_cu();
    }

    @SubscribeEvent
    public void onInteract(EntityInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        Entity mob = event.target;
        boolean baby = mob instanceof Grows ? ((Grows) mob).futureold$lockable()
            : mob instanceof EntityAgeable && ((EntityAgeable) mob).isChild();
        if (!golden(held) || !baby || cannotBeLocked(mob)) {
            return;
        }
        // Nothing else of the mob's then (26.3's mobs pass it on to AgeableMob's)
        event.setCanceled(true);
        long now = mob.worldObj.getTotalWorldTime();
        Long at = this.last.get(mob);
        if (mob.worldObj.isRemote || at != null && now - at < COOLDOWN) {
            return;
        }
        this.last.put(mob, now);
        boolean locked = !isLocked(mob);
        if (mob instanceof Grows) {
            ((Grows) mob).futureold$lockAge(locked);
        } else {
            ((Lockable) mob).futureold$setAgeLocked(locked);
            ((EntityAgeable) mob).setGrowingAge(BABY_START_AGE);
        }
        if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
        if (locked && mob instanceof EntityLiving) {
            ((EntityLiving) mob).func_110163_bv();
        }
        mob.worldObj.playSoundEffect(
            Math.floor(mob.posX) + 0.5D,
            Math.floor(mob.posY) + 0.5D,
            Math.floor(mob.posZ) + 0.5D,
            FutureOld.MOD_ID + ":item.golden_dandelion." + (locked ? "use" : "unuse"),
            1.0F,
            1.0F);
        SignNet.sendAgeLock(mob, locked);
    }
}
