package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Per-player warden warning level: shriekers raise it, it decays every 10 min, a warden spawns at 4. */
public final class WardenSpawnTracker implements IExtendedEntityProperties {

    private static final String KEY = "warden_spawn_tracker";
    public static final int MAX_WARNING_LEVEL = 4;

    private int ticksSinceLastWarning;
    private int warningLevel;
    private int cooldownTicks;

    public static WardenSpawnTracker of(EntityPlayer player) {
        WardenSpawnTracker t = (WardenSpawnTracker) player.getExtendedProperties(KEY);
        if (t == null) {
            t = new WardenSpawnTracker();
            player.registerExtendedProperties(KEY, t);
        }
        return t;
    }

    public void tick() {
        if (this.ticksSinceLastWarning >= 12000) {
            setWarningLevel(this.warningLevel - 1);
            this.ticksSinceLastWarning = 0;
        } else {
            this.ticksSinceLastWarning++;
        }
        if (this.cooldownTicks > 0) {
            this.cooldownTicks--;
        }
    }

    /** tryWarn: the warning level reached (the trigger and the players within 16 sharing it), or -1 for none. */
    @SuppressWarnings("unchecked")
    public static int tryWarn(World world, int x, int y, int z, EntityPlayerMP trigger) {
        double cx = x + 0.5D, cy = y + 0.5D, cz = z + 0.5D;
        if (!world.getEntitiesWithinAABB(
            EntityWarden.class,
            AxisAlignedBB.getBoundingBox(cx - 24.0D, cy - 24.0D, cz - 24.0D, cx + 24.0D, cy + 24.0D, cz + 24.0D))
            .isEmpty()) {
            return -1;
        }
        List<EntityPlayer> players = new ArrayList<>();
        for (EntityPlayer p : (List<EntityPlayer>) world.playerEntities) {
            if (p.isEntityAlive() && !com.futureold.spectator.Spectators.is(p)
                && p.getDistanceSq(cx, cy, cz) < 256.0D) {
                players.add(p);
            }
        }
        if (!players.contains(trigger)) {
            players.add(trigger);
        }
        WardenSpawnTracker highest = null;
        for (EntityPlayer p : players) {
            WardenSpawnTracker t = of(p);
            if (t.cooldownTicks > 0) {
                return -1;
            }
            if (highest == null || t.warningLevel > highest.warningLevel) {
                highest = t;
            }
        }
        if (highest == null) {
            return -1;
        }
        highest.increaseWarningLevel();
        for (EntityPlayer p : players) {
            of(p).copyData(highest);
        }
        return highest.warningLevel;
    }

    private void increaseWarningLevel() {
        if (this.cooldownTicks <= 0) {
            this.ticksSinceLastWarning = 0;
            this.cooldownTicks = 200;
            setWarningLevel(this.warningLevel + 1);
        }
    }

    public void setWarningLevel(int level) {
        this.warningLevel = Math.max(0, Math.min(MAX_WARNING_LEVEL, level));
    }

    public int getWarningLevel() {
        return this.warningLevel;
    }

    private void copyData(WardenSpawnTracker from) {
        this.warningLevel = from.warningLevel;
        this.cooldownTicks = from.cooldownTicks;
        this.ticksSinceLastWarning = from.ticksSinceLastWarning;
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("ticks_since_last_warning", this.ticksSinceLastWarning);
        t.setInteger("warning_level", this.warningLevel);
        t.setInteger("cooldown_ticks", this.cooldownTicks);
        tag.setTag(KEY, t);
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        NBTTagCompound t = tag.getCompoundTag(KEY);
        this.ticksSinceLastWarning = Math.max(0, t.getInteger("ticks_since_last_warning"));
        setWarningLevel(t.getInteger("warning_level"));
        this.cooldownTicks = Math.max(0, t.getInteger("cooldown_ticks"));
    }

    @Override
    public void init(Entity entity, World world) {}

    /** The players' trackers: made with them, ticked on the server, kept through death. */
    public static final class Events {

        @SubscribeEvent
        public void onConstruct(EntityEvent.EntityConstructing event) {
            if (event.entity instanceof EntityPlayer) {
                event.entity.registerExtendedProperties(KEY, new WardenSpawnTracker());
            }
        }

        /** The game rule spawn_wardens (doWardenSpawning), on unless set. */
        @SubscribeEvent
        public void onWorldLoad(net.minecraftforge.event.world.WorldEvent.Load event) {
            net.minecraft.world.GameRules rules = event.world.getGameRules();
            if (!rules.hasRule(com.futureold.block.BlockSculkShrieker.SPAWN_WARDENS)) {
                rules.addGameRule(com.futureold.block.BlockSculkShrieker.SPAWN_WARDENS, "true");
            }
        }

        @SubscribeEvent
        public void onClone(PlayerEvent.Clone event) {
            of(event.entityPlayer).copyData(of(event.original));
        }

        @SubscribeEvent
        public void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase == TickEvent.Phase.START && !event.player.worldObj.isRemote) {
                of(event.player).tick();
            }
        }
    }
}
