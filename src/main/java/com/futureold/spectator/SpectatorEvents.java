package com.futureold.spectator;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** A spectator touches nothing and nothing touches it; its actions are cancelled first (HIGHEST). */
public final class SpectatorEvents {

    // ------------------------------------------------------------------ its state

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        // the client's own player is SpectatorClient's
        if (event.phase == TickEvent.Phase.START && !event.side.isClient() && Spectators.is(event.player)) {
            Spectators.hold(event.player);
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        restore(event.player);
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        restore(event.player);
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        restore(event.player);
    }

    /** The game type was just set anew, and with it the abilities. */
    private static void restore(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        if (Spectators.is(player)) {
            Spectators.set((EntityPlayerMP) player, true);
        } else {
            Spectators.sync((EntityPlayerMP) player);
        }
    }

    /** The player's new body (after a death, back from the End) is a spectator if the old one was. */
    @SubscribeEvent
    public void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        if (event.entityPlayer instanceof EntityPlayerMP && event.original.getEntityData()
            .getBoolean(Spectators.TAG)) {
            event.entityPlayer.getEntityData()
                .setBoolean(Spectators.TAG, true);
        }
    }

    // ------------------------------------------------------------------ what it does

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (Spectators.is(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityInteract(EntityInteractEvent event) {
        if (Spectators.is(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttack(AttackEntityEvent event) {
        if (Spectators.is(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() != null && Spectators.is(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPickup(EntityItemPickupEvent event) {
        if (Spectators.is(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    /** The item is out of the inventory already: it goes back there, and only what does not fit is thrown. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onToss(ItemTossEvent event) {
        if (!Spectators.is(event.player)) {
            return;
        }
        ItemStack stack = event.entityItem.getEntityItem();
        event.player.inventory.addItemStackToInventory(stack);
        if (stack.stackSize <= 0) {
            event.setCanceled(true);
        }
    }

    /** Its steps, splashes and every other sound. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onSound(PlaySoundAtEntityEvent event) {
        if (Spectators.is(event.entity)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ what is done to it

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onDamage(LivingAttackEvent event) {
        if (Spectators.is(event.entityLiving)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onSetAttackTarget(LivingSetAttackTargetEvent event) {
        if (event.entityLiving instanceof EntityLiving && Spectators.is(event.target)) {
            ((EntityLiving) event.entityLiving).setAttackTarget(null);
        }
    }

    /** A player that becomes a spectator is let go by the mobs after it, those of 1.7.10's old AI too. */
    @SubscribeEvent
    public void onMobUpdate(LivingEvent.LivingUpdateEvent event) {
        if (event.entityLiving.worldObj.isRemote || !(event.entityLiving instanceof EntityLiving)) {
            return;
        }
        EntityLiving mob = (EntityLiving) event.entityLiving;
        if (Spectators.is(mob.getAttackTarget())) {
            mob.setAttackTarget(null);
        }
        if (mob instanceof EntityCreature && Spectators.is(((EntityCreature) mob).getEntityToAttack())) {
            ((EntityCreature) mob).setTarget(null);
        }
    }

    /** Within this many chunks of a player 1.7.10 spawns mobs. */
    private static final int SPAWN_CHUNK_RADIUS = 8;

    /** No natural spawns near players who are all spectators (1.7.10 spawning in other mods' dimensions). */
    @SubscribeEvent
    public void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        World world = event.world;
        if (world.isRemote) {
            return;
        }
        int chunkX = MathHelper.floor_float(event.x) >> 4;
        int chunkZ = MathHelper.floor_float(event.z) >> 4;
        boolean spectatorNearby = false;
        for (Object o : world.playerEntities) {
            EntityPlayer player = (EntityPlayer) o;
            if (Math.abs((MathHelper.floor_double(player.posX) >> 4) - chunkX) > SPAWN_CHUNK_RADIUS
                || Math.abs((MathHelper.floor_double(player.posZ) >> 4) - chunkZ) > SPAWN_CHUNK_RADIUS) {
                continue;
            }
            if (!Spectators.is(player)) {
                return;
            }
            spectatorNearby = true;
        }
        if (spectatorNearby) {
            event.setResult(Event.Result.DENY);
        }
    }
}
