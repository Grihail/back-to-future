package com.futureold.entity;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatBasic;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.village.Village;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;

/** The raids of a dimension, saved and ticked with it; the raids game rule stops them. */
public final class Raids extends WorldSavedData {

    public static final String NAME = "raids";
    public static final String RULE = "raids";
    /** The mod's level event of a villager sweating in a raid (26.3's entity event 42; data: its entity id). */
    public static final int VILLAGER_SWEAT = 3110;

    public static StatBase raidTrigger;
    public static StatBase raidWin;

    private final Map<Integer, Raid> raidMap = new LinkedHashMap<>();
    private int nextId = 1;
    private int tick;

    public Raids(String name) {
        super(name);
    }

    /** The dimension's raids (server). */
    public static Raids get(World world) {
        Raids raids = (Raids) world.perWorldStorage.loadData(Raids.class, NAME);
        if (raids == null) {
            raids = new Raids(NAME);
            world.perWorldStorage.setData(NAME, raids);
            raids.markDirty();
        }
        return raids;
    }

    /** Call in init: the statistics, the ticks, the game rule. */
    public static void register() {
        raidTrigger = new StatBasic("stat.futureold.raid_trigger", new ChatComponentTranslation("futureold.raid_trigger"))
            .registerStat();
        raidWin = new StatBasic("stat.futureold.raid_win", new ChatComponentTranslation("futureold.raid_win"))
            .registerStat();
        Events events = new Events();
        FMLCommonHandler.instance()
            .bus()
            .register(events);
        MinecraftForge.EVENT_BUS.register(events);
    }

    static void awardRaidTrigger(EntityPlayer p) {
        if (raidTrigger != null) {
            p.addStat(raidTrigger, 1);
        }
    }

    static void awardRaidWin(EntityPlayer p) {
        if (raidWin != null) {
            p.addStat(raidWin, 1);
        }
    }

    private static boolean raidsEnabled(World world) {
        GameRules rules = world.getGameRules();
        return !rules.hasRule(RULE) || rules.getGameRuleBooleanValue(RULE);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        this.raidMap.clear();
        NBTTagList list = tag.getTagList("raids", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound r = list.getCompoundTagAt(i);
            this.raidMap.put(r.getInteger("id"), new Raid(r));
        }
        this.nextId = tag.hasKey("next_id") ? tag.getInteger("next_id") : 1;
        this.tick = tag.getInteger("tick");
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Integer, Raid> e : this.raidMap.entrySet()) {
            NBTTagCompound r = e.getValue()
                .save();
            r.setInteger("id", e.getKey());
            list.appendTag(r);
        }
        tag.setTag("raids", list);
        tag.setInteger("next_id", this.nextId);
        tag.setInteger("tick", this.tick);
    }

    // ------------------------------------------------------------------ raids

    public Raid get(int raidId) {
        return this.raidMap.get(raidId);
    }

    /** getId: the raid's id, or -1. */
    public int getId(Raid raid) {
        for (Map.Entry<Integer, Raid> e : this.raidMap.entrySet()) {
            if (e.getValue() == raid) {
                return e.getKey();
            }
        }
        return -1;
    }

    public void tick(World world) {
        this.tick++;
        boolean enabled = raidsEnabled(world);
        for (Iterator<Raid> it = this.raidMap.values()
            .iterator(); it.hasNext();) {
            Raid raid = it.next();
            if (!enabled) {
                raid.stop();
            }
            if (raid.isStopped()) {
                it.remove();
                markDirty();
            } else {
                raid.tick(world);
            }
        }
        if (this.tick % 200 == 0) {
            markDirty();
        }
    }

    /** canJoinRaid: alive, allowed to, and not idle for more than 2400 ticks. */
    public static boolean canJoinRaid(Raider raider) {
        return raider.raiderMob()
            .isEntityAlive() && raider.canJoinRaid() && raider.getNoActionTime() <= Raid.MAX_NO_ACTION_TIME;
    }

    /** Starts or extends the raid at the village near the player, absorbing their raid omen. */
    public Raid createOrExtendRaid(EntityPlayerMP player, int x, int y, int z) {
        World world = player.worldObj;
        if (!raidsEnabled(world) || world.provider.dimensionId == -1
            || com.futureold.spectator.Spectators.is(player)) {
            return null;
        }
        List<Pois.Poi> places = Pois.inRange(world, x, y, z, 64, t -> true, Pois.Occupancy.IS_OCCUPIED);
        int cx = x, cy = y, cz = z;
        if (!places.isEmpty()) {
            double sx = 0.0D, sy = 0.0D, sz = 0.0D;
            for (Pois.Poi p : places) {
                sx += p.x;
                sy += p.y;
                sz += p.z;
            }
            int n = places.size();
            cx = net.minecraft.util.MathHelper.floor_double(sx / n);
            cy = net.minecraft.util.MathHelper.floor_double(sy / n);
            cz = net.minecraft.util.MathHelper.floor_double(sz / n);
        }
        Raid raid = getRaidAt(world, cx, cy, cz);
        if (raid == null) {
            raid = new Raid(cx, cy, cz, world.difficultySetting);
        }
        if (!raid.isStarted() && !this.raidMap.containsValue(raid)) {
            this.raidMap.put(++this.nextId, raid);
        }
        if (!raid.isStarted() || raid.getRaidOmenLevel() < raid.getMaxRaidOmenLevel()) {
            raid.absorbRaidOmen(player);
        }
        markDirty();
        return raid;
    }

    /** getNearbyRaid: the nearest active raid whose center is nearer than the distance. */
    public Raid getNearbyRaid(int x, int y, int z, int maxDistSqr) {
        Raid closest = null;
        double closestDistanceSqr = maxDistSqr;
        for (Raid raid : this.raidMap.values()) {
            double d = raid.distSqrToCenter(x, y, z);
            if (raid.isActive() && d < closestDistanceSqr) {
                closest = raid;
                closestDistanceSqr = d;
            }
        }
        return closest;
    }

    /** ServerLevel.getRaidAt: the raid within 96 blocks (server; null on clients). */
    public static Raid getRaidAt(World world, int x, int y, int z) {
        if (world == null || world.isRemote) {
            return null;
        }
        return get(world).getNearbyRaid(x, y, z, Raid.VALID_RAID_RADIUS_SQR);
    }

    /** ServerLevel.isRaided. */
    public static boolean isRaided(World world, int x, int y, int z) {
        return getRaidAt(world, x, y, z) != null;
    }

    /** True if this is a village by 26.3's POIs or a 1.7.10 village with villagers. */
    public static boolean isVillage(World world, int x, int y, int z) {
        if (Pois.isVillage(world, x, y, z)) {
            return true;
        }
        if (world.villageCollectionObj == null) {
            return false;
        }
        Village v = world.villageCollectionObj.findNearestVillage(x, y, z, 0);
        return v != null && v.getNumVillagers() > 0;
    }

    // ------------------------------------------------------------------ events

    public static final class Events {

        @SubscribeEvent
        public void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase == TickEvent.Phase.START && event.side == Side.SERVER && !event.world.isRemote) {
                get(event.world).tick(event.world);
            }
        }

        /** The raids game rule, on by default, in a world that has it not. */
        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            GameRules rules = event.world.getGameRules();
            if (!event.world.isRemote && !rules.hasRule(RULE)) {
                rules.addGameRule(RULE, "true");
            }
        }
    }
}
