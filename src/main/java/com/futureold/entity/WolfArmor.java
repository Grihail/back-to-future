package com.futureold.entity;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.futureold.FutureOld;
import com.futureold.item.ItemWolfArmor;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Wolf armor: put on, sheared off, repaired with scutes, absorbs damage and cracks. */
public final class WolfArmor {

    /** The wolf's watcher slot of its armor (vanilla's take 16 to 20). */
    public static final int DATA = 21;
    /** Crackiness.WOLF_ARMOR: low, medium, high below these fractions of the uses left. */
    private static final float[] CRACKS = { 0.95F, 0.69F, 0.32F };
    /** bypasses_wolf_armor, as 1.7.10's damage types. */
    private static final java.util.Set<String> BYPASSES = new java.util.HashSet<>(java.util.Arrays.asList(
        "outOfWorld",
        "generic",
        "drown",
        "inWall",
        "magic",
        "indirectMagic",
        "starve",
        "thorns",
        "wither",
        "freeze"));

    /** The wolves whose last hurt the armor took (their hurt sound is the armor's). */
    static final Map<EntityWolf, Boolean> ABSORBED = new WeakHashMap<>();

    private WolfArmor() {}

    /** The wolf's last hurt was its armor's (once: the hurt sound asks). */
    public static boolean tookHurt(EntityWolf wolf) {
        return ABSORBED.remove(wolf) != null;
    }

    public static ItemStack get(EntityWolf wolf) {
        return wolf.getDataWatcher()
            .getWatchableObjectItemStack(DATA);
    }

    public static void set(EntityWolf wolf, ItemStack armor) {
        wolf.getDataWatcher()
            .updateObject(DATA, armor == null ? null : armor.copy());
        if (armor == null) {
            wolf.getDataWatcher()
                .setObjectWatched(DATA);
        }
    }

    private static boolean isScute(ItemStack s) {
        ItemStack scute = ModItems.stack("armadillo_scute", 1);
        return s != null && scute != null && s.getItem() == scute.getItem() && s.getItemDamage() == scute.getItemDamage();
    }

    /** Crackiness's level 0 (none) to 3 (high). */
    public static int crackiness(ItemStack armor) {
        if (armor == null || !armor.isItemStackDamageable()) {
            return 0;
        }
        float left = (float) (armor.getMaxDamage() - armor.getItemDamage()) / armor.getMaxDamage();
        return left < CRACKS[2] ? 3 : left < CRACKS[1] ? 2 : left < CRACKS[0] ? 1 : 0;
    }

    private static void sound(Entity e, String name) {
        e.worldObj.playSoundAtEntity(e, FutureOld.MOD_ID + ":" + name, 1.0F, 1.0F);
    }

    public static final class Events {

        /** Wolf.mobInteract's armor branches, and shearing it off (Mob: canShearEquipment, its owner). */
        @SubscribeEvent
        public void onInteract(EntityInteractEvent event) {
            if (!(event.target instanceof EntityWolf)) {
                return;
            }
            EntityWolf wolf = (EntityWolf) event.target;
            EntityPlayer player = event.entityPlayer;
            ItemStack held = player.getHeldItem();
            if (held == null || !wolf.isTamed() || !wolf.func_152114_e(player)) {
                return;
            }
            ItemStack armor = get(wolf);
            // player_interacted_with_entity: the cancelled event keeps 1.7.10's interactWith from firing it
            ItemStack used = held.copy();
            boolean done = false;
            if (held.getItem() == Items.shears && armor != null && !player.isSneaking()) {
                if (!wolf.worldObj.isRemote) {
                    wolf.entityDropItem(armor.copy(), 0.0F);
                    com.futureold.advancement.Triggers.shearedEquipment(player, armor.copy(), wolf);
                    set(wolf, null);
                    sound(wolf, "item.armor.unequip_wolf");
                    held.damageItem(1, player);
                }
                done = true;
            } else if (held.getItem() instanceof ItemWolfArmor && armor == null && !wolf.isChild()) {
                if (!wolf.worldObj.isRemote) {
                    ItemStack one = held.copy();
                    one.stackSize = 1;
                    set(wolf, one);
                    sound(wolf, "item.armor.equip_wolf");
                    if (!player.capabilities.isCreativeMode) {
                        held.stackSize--;
                    }
                }
                done = true;
            } else if (isScute(held) && wolf.isSitting() && armor != null && armor.getItemDamage() > 0) {
                if (!wolf.worldObj.isRemote) {
                    held.stackSize--;
                    sound(wolf, "item.wolf_armor.repair");
                    ItemStack mended = armor.copy();
                    mended.setItemDamage(Math.max(0, mended.getItemDamage() - (int) (mended.getMaxDamage() * 0.125F)));
                    set(wolf, mended);
                }
                done = true;
            }
            if (done) {
                if (!wolf.worldObj.isRemote) {
                    com.futureold.advancement.Triggers.interactedWithEntity(player, used, wolf);
                }
                if (held.stackSize <= 0) {
                    player.destroyCurrentEquippedItem();
                }
                event.setCanceled(true);
            }
        }

        /** Wolf.actuallyHurt: the armor takes it. */
        @SubscribeEvent(priority = EventPriority.LOW)
        public void onHurt(LivingHurtEvent event) {
            if (!(event.entityLiving instanceof EntityWolf) || event.entityLiving.worldObj.isRemote) {
                return;
            }
            EntityWolf wolf = (EntityWolf) event.entityLiving;
            ItemStack armor = get(wolf);
            DamageSource source = event.source;
            if (armor == null || !(armor.getItem() instanceof ItemWolfArmor) || BYPASSES.contains(source.damageType)) {
                return;
            }
            int before = crackiness(armor);
            ItemStack worn = armor.copy();
            // hurtAndBreak (Unbreaking counts)
            if (worn.attemptDamageItem((int) Math.ceil(event.ammount), wolf.getRNG())) {
                sound(wolf, "item.wolf_armor.break");
                set(wolf, null);
            } else {
                set(wolf, worn);
                if (crackiness(worn) != before) {
                    sound(wolf, "item.wolf_armor.crack");
                    ItemStack scute = ModItems.stack("armadillo_scute", 1);
                    if (scute != null) {
                        String particle = "iconcrack_" + Item.getIdFromItem(scute.getItem()) + "_" + scute.getItemDamage();
                        for (int i = 0; i < 20; i++) {
                            ((net.minecraft.world.WorldServer) wolf.worldObj).func_147487_a(
                                particle,
                                wolf.posX,
                                wolf.posY + 1.0D,
                                wolf.posZ,
                                1,
                                0.2D,
                                0.1D,
                                0.2D,
                                0.1D);
                        }
                    }
                }
            }
            ABSORBED.put(wolf, Boolean.TRUE);
            event.setCanceled(true);
        }

        /** setItemSlotAndDropWhenKilled: it drops. */
        @SubscribeEvent
        public void onDeath(LivingDeathEvent event) {
            if (event.entityLiving instanceof EntityWolf && !event.entityLiving.worldObj.isRemote) {
                ItemStack armor = get((EntityWolf) event.entityLiving);
                if (armor != null) {
                    event.entityLiving.entityDropItem(armor.copy(), 0.0F);
                    set((EntityWolf) event.entityLiving, null);
                }
            }
        }
    }
}
