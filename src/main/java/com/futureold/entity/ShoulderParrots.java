package com.futureold.entity;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.futureold.FutureOld;
import com.futureold.block.BlockPowderSnow;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Parrots sit on the owner's shoulders, saved in player data, and jump off on falls, water or hurt. */
public final class ShoulderParrots {

    private static final String LEFT = "ShoulderEntityLeft";
    private static final String RIGHT = "ShoulderEntityRight";
    /** The game time a parrot last sat on a player (ServerPlayer.timeEntitySatOnShoulder; not saved, as in 26.3). */
    private static final Map<EntityPlayer, Long> SAT = new WeakHashMap<>();
    /** The client's: a player's entity id to its parrots' variants {left, right} (-1 none). */
    public static final Map<Integer, int[]> CLIENT = new ConcurrentHashMap<>();

    private static NBTTagCompound persisted(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(EntityPlayer.PERSISTED_NBT_TAG)) {
            data.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    private static NBTTagCompound get(EntityPlayer player, String key) {
        NBTTagCompound p = persisted(player);
        return p.hasKey(key) ? p.getCompoundTag(key) : new NBTTagCompound();
    }

    private static void set(EntityPlayer player, String key, NBTTagCompound tag) {
        NBTTagCompound p = persisted(player);
        if (tag.hasNoTags()) {
            p.removeTag(key);
        } else {
            p.setTag(key, tag);
        }
    }

    /** ServerPlayer.setEntityOnShoulder: on the free shoulder (the left first), if the player may carry one now. */
    static boolean setEntityOnShoulder(EntityPlayerMP player, NBTTagCompound entityTag) {
        if (player.ridingEntity != null || !player.onGround || player.isInWater() || BlockPowderSnow.wasIn(player)) {
            return false;
        }
        String key = get(player, LEFT).hasNoTags() ? LEFT : get(player, RIGHT).hasNoTags() ? RIGHT : null;
        if (key == null) {
            return false;
        }
        set(player, key, entityTag);
        SAT.put(player, player.worldObj.getTotalWorldTime());
        sync(player, null);
        return true;
    }

    /** ServerPlayer.removeEntitiesOnShoulder: both back in the world, unless one sat within 20 ticks. */
    public static void removeEntitiesOnShoulder(EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP)) {
            return;
        }
        Long sat = SAT.get(player);
        if (sat != null && sat + 20L >= player.worldObj.getTotalWorldTime()) {
            return;
        }
        NBTTagCompound left = get(player, LEFT);
        NBTTagCompound right = get(player, RIGHT);
        if (left.hasNoTags() && right.hasNoTags()) {
            return;
        }
        respawnEntityOnShoulder(player, left);
        set(player, LEFT, new NBTTagCompound());
        respawnEntityOnShoulder(player, right);
        set(player, RIGHT, new NBTTagCompound());
        sync(player, null);
    }

    /** ServerPlayer.respawnEntityOnShoulder: the saved mob, its UUID kept, 0.7 over the feet; the player its owner. */
    private static void respawnEntityOnShoulder(EntityPlayer player, NBTTagCompound tag) {
        if (tag.hasNoTags()) {
            return;
        }
        World world = player.worldObj;
        Entity e = EntityList.createEntityFromNBT(tag, world);
        if (e == null) {
            return;
        }
        if (e instanceof EntityModTamable) {
            ((EntityModTamable) e).setOwnerUUID(
                player.getUniqueID()
                    .toString());
        }
        e.setPosition(player.posX, player.boundingBox.minY + 0.7F, player.posZ);
        world.spawnEntityInWorld(e);
    }

    /** The variant of a parrot's saved tag (Player.extractParrotVariant), -1 for none. */
    private static int variant(NBTTagCompound tag) {
        if (tag.hasNoTags() || !(FutureOld.MOD_ID + ".parrot").equals(tag.getString("id"))) {
            return -1;
        }
        return EntityParrot.Variant.byId(tag.getInteger("Variant")).ordinal();
    }

    /** The player's shoulders to the clients that see it and its own (or only one). */
    private static void sync(EntityPlayer player, EntityPlayerMP only) {
        SignNet.sendShoulders(player, variant(get(player, LEFT)), variant(get(player, RIGHT)), only);
    }

    /** The variants on a player's shoulders on this client: {left, right}, -1 for none. */
    public static int[] onShoulders(EntityPlayer player) {
        return CLIENT.get(player.getEntityId());
    }

    // ------------------------------------------------------------------ events

    /** ServerPlayer.handleShoulderEntities (Player.aiStep's end). */
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.worldObj.isRemote) {
            return;
        }
        EntityPlayer player = event.player;
        NBTTagCompound left = get(player, LEFT);
        NBTTagCompound right = get(player, RIGHT);
        if (left.hasNoTags() && right.hasNoTags()) {
            return;
        }
        playShoulderEntityAmbientSound(player, left);
        playShoulderEntityAmbientSound(player, right);
        if (player.fallDistance > 0.5F || player.isInWater()
            || player.capabilities.isFlying
            || player.isPlayerSleeping()
            || BlockPowderSnow.wasIn(player)) {
            removeEntitiesOnShoulder(player);
        }
    }

    /** ServerPlayer.playShoulderEntityAmbientSound: 1 in 200, a nearby mob imitated, else its call at 1. */
    private static void playShoulderEntityAmbientSound(EntityPlayer player, NBTTagCompound tag) {
        if (tag.hasNoTags() || player.getRNG()
            .nextInt(200) != 0) {
            return;
        }
        if ((FutureOld.MOD_ID + ".parrot").equals(tag.getString("id"))
            && !EntityParrot.imitateNearbyMobs(player.worldObj, player)) {
            player.worldObj.playSoundEffect(
                player.posX,
                player.boundingBox.minY,
                player.posZ,
                EntityParrot.getAmbient(player.worldObj, player.getRNG()),
                1.0F,
                EntityParrot.getPitch(player.getRNG()));
        }
    }

    /** A hurt player drops the parrots off the shoulders. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onAttack(LivingAttackEvent event) {
        if (!(event.entityLiving instanceof EntityPlayerMP) || event.isCanceled()) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.entityLiving;
        if (player.isEntityInvulnerable() || player.capabilities.disableDamage && !event.source.canHarmInCreative()
            || player.getHealth() <= 0.0F) {
            return;
        }
        removeEntitiesOnShoulder(player);
    }

    /** ServerPlayer.die. */
    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (event.entityLiving instanceof EntityPlayerMP) {
            removeEntitiesOnShoulder((EntityPlayer) event.entityLiving);
        }
    }

    /** A player comes into another's view: it learns of its shoulders. */
    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.target instanceof EntityPlayer && event.entityPlayer instanceof EntityPlayerMP) {
            EntityPlayer target = (EntityPlayer) event.target;
            if (!get(target, LEFT).hasNoTags() || !get(target, RIGHT).hasNoTags()) {
                sync(target, (EntityPlayerMP) event.entityPlayer);
            }
        }
    }

    /** Joined, respawned or through a portal: a new entity on its own client, told of its shoulders. */
    @SubscribeEvent
    public void onLogin(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        syncSelf(event.player);
    }

    @SubscribeEvent
    public void onRespawn(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        syncSelf(event.player);
    }

    @SubscribeEvent
    public void onChangedDimension(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        syncSelf(event.player);
    }

    private static void syncSelf(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            sync(player, (EntityPlayerMP) player);
        }
    }
}
