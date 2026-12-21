package com.futureold.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.OminousBanner;
import com.futureold.compat.Height;
import com.futureold.network.SignNet;

/** A village raid: omen level, waves of raiders, horn, boss bar, and win or loss. */
public final class Raid {

    public static final int VALID_RAID_RADIUS_SQR = 9216;
    public static final int RAID_REMOVAL_THRESHOLD_SQR = 12544;
    public static final int MAX_NO_ACTION_TIME = 2400;
    public static final int MAX_CELEBRATION_TICKS = 600;
    private static final int RAID_TIMEOUT_TICKS = 48000;
    private static final int POST_RAID_TICK_LIMIT = 40;
    private static final int DEFAULT_PRE_RAID_TICKS = 300;
    private static final int OUTSIDE_RAID_BOUNDS_TIMEOUT = 30;
    private static final int HERO_OF_THE_VILLAGE_DURATION = 48000;
    private static final int MAX_RAID_OMEN_LEVEL = 5;

    /** Raid.RaidStatus. */
    public enum Status {

        ONGOING("ongoing"),
        VICTORY("victory"),
        LOSS("loss"),
        STOPPED("stopped");

        final String name;

        Status(String name) {
            this.name = name;
        }

        static Status byName(String name) {
            for (Status s : values()) {
                if (s.name.equals(name)) {
                    return s;
                }
            }
            return ONGOING;
        }
    }

    /** Raid.RaiderType: each kind's raiders a wave (index: the wave, 1 to 7). */
    enum RaiderType {

        VINDICATOR(EntityVindicator::new, new int[] { 0, 0, 2, 0, 1, 4, 2, 5 }),
        EVOKER(EntityEvoker::new, new int[] { 0, 0, 0, 0, 0, 1, 1, 2 }),
        PILLAGER(EntityPillager::new, new int[] { 0, 4, 3, 3, 4, 4, 4, 2 }),
        WITCH(EntityWitch::new, new int[] { 0, 0, 0, 0, 3, 0, 0, 1 }),
        RAVAGER(EntityRavager::new, new int[] { 0, 0, 0, 1, 0, 1, 0, 2 });

        final Function<World, EntityLiving> factory;
        final int[] spawnsPerWaveBeforeBonus;

        RaiderType(Function<World, EntityLiving> factory, int[] spawnsPerWaveBeforeBonus) {
            this.factory = factory;
            this.spawnsPerWaveBeforeBonus = spawnsPerWaveBeforeBonus;
        }

        Raider create(World world) {
            EntityLiving mob = this.factory.apply(world);
            return mob instanceof Raider ? (Raider) mob : null;
        }
    }

    private final Map<Integer, Raider> groupToLeaderMap = new HashMap<>();
    private final Map<Integer, Set<Raider>> groupRaiderMap = new HashMap<>();
    private final Set<UUID> heroesOfTheVillage = new HashSet<>();
    private long ticksActive;
    private int centerX;
    private int centerY;
    private int centerZ;
    private boolean started;
    private float totalHealth;
    private int raidOmenLevel;
    private boolean active;
    private int groupsSpawned;
    private int postRaidTicks;
    private int raidCooldownTicks;
    private final Random random = new Random();
    private final Bar raidEvent = new Bar(new UUID(this.random.nextLong(), this.random.nextLong()));
    private final int numGroups;
    private Status status;
    private int celebrationTicks;
    private int[] waveSpawnPos;

    public Raid(int x, int y, int z, EnumDifficulty difficulty) {
        this.active = true;
        this.raidCooldownTicks = DEFAULT_PRE_RAID_TICKS;
        this.raidEvent.setProgress(0.0F);
        this.centerX = x;
        this.centerY = y;
        this.centerZ = z;
        this.numGroups = getNumGroups(difficulty);
        this.status = Status.ONGOING;
    }

    /** MAP_CODEC's read. */
    Raid(NBTTagCompound tag) {
        this.started = tag.getBoolean("started");
        this.active = tag.getBoolean("active");
        this.ticksActive = tag.getLong("ticks_active");
        this.raidOmenLevel = tag.getInteger("raid_omen_level");
        this.groupsSpawned = tag.getInteger("groups_spawned");
        this.raidCooldownTicks = tag.getInteger("cooldown_ticks");
        this.postRaidTicks = tag.getInteger("post_raid_ticks");
        this.totalHealth = tag.getFloat("total_health");
        this.numGroups = tag.getInteger("group_count");
        this.status = Status.byName(tag.getString("status"));
        int[] c = tag.getIntArray("center");
        if (c.length == 3) {
            this.centerX = c[0];
            this.centerY = c[1];
            this.centerZ = c[2];
        }
        NBTTagList heroes = tag.getTagList("heroes_of_the_village", 11);
        for (int i = 0; i < heroes.tagCount(); i++) {
            int[] u = heroes.func_150306_c(i);
            if (u.length == 4) {
                this.heroesOfTheVillage.add(
                    new UUID((long) u[0] << 32 | u[1] & 0xFFFFFFFFL, (long) u[2] << 32 | u[3] & 0xFFFFFFFFL));
            }
        }
    }

    /** MAP_CODEC's write. */
    NBTTagCompound save() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("started", this.started);
        tag.setBoolean("active", this.active);
        tag.setLong("ticks_active", this.ticksActive);
        tag.setInteger("raid_omen_level", this.raidOmenLevel);
        tag.setInteger("groups_spawned", this.groupsSpawned);
        tag.setInteger("cooldown_ticks", this.raidCooldownTicks);
        tag.setInteger("post_raid_ticks", this.postRaidTicks);
        tag.setFloat("total_health", this.totalHealth);
        tag.setInteger("group_count", this.numGroups);
        tag.setString("status", this.status.name);
        tag.setIntArray("center", new int[] { this.centerX, this.centerY, this.centerZ });
        NBTTagList heroes = new NBTTagList();
        for (UUID u : this.heroesOfTheVillage) {
            long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
            heroes.appendTag(new NBTTagIntArray(new int[] { (int) (m >> 32), (int) m, (int) (l >> 32), (int) l }));
        }
        tag.setTag("heroes_of_the_village", heroes);
        return tag;
    }

    // ------------------------------------------------------------------ state

    public boolean isOver() {
        return isVictory() || isLoss();
    }

    public boolean isBetweenWaves() {
        return hasFirstWaveSpawned() && getTotalRaidersAlive() == 0 && this.raidCooldownTicks > 0;
    }

    public boolean hasFirstWaveSpawned() {
        return this.groupsSpawned > 0;
    }

    public boolean isStopped() {
        return this.status == Status.STOPPED;
    }

    public boolean isVictory() {
        return this.status == Status.VICTORY;
    }

    public boolean isLoss() {
        return this.status == Status.LOSS;
    }

    public float getTotalHealth() {
        return this.totalHealth;
    }

    public Set<Raider> getAllRaiders() {
        Set<Raider> raiders = new HashSet<>();
        for (Set<Raider> set : this.groupRaiderMap.values()) {
            raiders.addAll(set);
        }
        return raiders;
    }

    public boolean isStarted() {
        return this.started;
    }

    public int getGroupsSpawned() {
        return this.groupsSpawned;
    }

    public boolean isActive() {
        return this.active;
    }

    public int getMaxRaidOmenLevel() {
        return MAX_RAID_OMEN_LEVEL;
    }

    public int getRaidOmenLevel() {
        return this.raidOmenLevel;
    }

    public void setRaidOmenLevel(int raidOmenLevel) {
        this.raidOmenLevel = raidOmenLevel;
    }

    public int centerX() {
        return this.centerX;
    }

    public int centerY() {
        return this.centerY;
    }

    public int centerZ() {
        return this.centerZ;
    }

    /** BlockPos.distSqr of the center (the blocks' corners). */
    public double distSqrToCenter(int x, int y, int z) {
        double dx = x - this.centerX, dy = y - this.centerY, dz = z - this.centerZ;
        return dx * dx + dy * dy + dz * dz;
    }

    // ------------------------------------------------------------------ players

    /** validPlayer: alive, and this the raid where they stand. */
    private boolean validPlayer(World world, EntityPlayerMP player) {
        return player.isEntityAlive() && Raids.getRaidAt(
            world,
            MathHelper.floor_double(player.posX),
            MathHelper.floor_double(player.posY),
            MathHelper.floor_double(player.posZ)) == this;
    }

    /** updatePlayers: the bar shown to the players now in the raid, and to them only. */
    @SuppressWarnings("unchecked")
    private void updatePlayers(World world) {
        Set<EntityPlayerMP> current = new HashSet<>(this.raidEvent.players);
        List<EntityPlayerMP> now = new ArrayList<>();
        for (EntityPlayer p : (List<EntityPlayer>) world.playerEntities) {
            if (p instanceof EntityPlayerMP && validPlayer(world, (EntityPlayerMP) p)) {
                now.add((EntityPlayerMP) p);
            }
        }
        for (EntityPlayerMP p : now) {
            if (!current.contains(p)) {
                this.raidEvent.addPlayer(p);
            }
        }
        for (EntityPlayerMP p : current) {
            if (!now.contains(p)) {
                this.raidEvent.removePlayer(p);
            }
        }
    }

    /** Adds the player's raid omen level to the raid's, up to 5. */
    public boolean absorbRaidOmen(EntityPlayerMP player) {
        PotionEffect effect = Omens.RAID_OMEN == null ? null : player.getActivePotionEffect(Omens.RAID_OMEN);
        if (effect == null) {
            return false;
        }
        this.raidOmenLevel = MathHelper
            .clamp_int(this.raidOmenLevel + effect.getAmplifier() + 1, 0, getMaxRaidOmenLevel());
        if (!hasFirstWaveSpawned()) {
            Raids.awardRaidTrigger(player);
            com.futureold.advancement.Triggers.player(player, "voluntary_exile");
        }
        return true;
    }

    public void stop() {
        this.active = false;
        this.raidEvent.removeAllPlayers();
        this.status = Status.STOPPED;
    }

    // ------------------------------------------------------------------ ticks

    public void tick(World world) {
        if (isStopped()) {
            return;
        }
        if (this.status == Status.ONGOING) {
            boolean oldActive = this.active;
            this.active = world.getChunkProvider()
                .chunkExists(this.centerX >> 4, this.centerZ >> 4);
            if (world.difficultySetting == EnumDifficulty.PEACEFUL) {
                stop();
                return;
            }
            if (oldActive != this.active) {
                this.raidEvent.setVisible(this.active);
            }
            if (!this.active) {
                return;
            }
            if (!Raids.isVillage(world, this.centerX, this.centerY, this.centerZ)) {
                moveRaidCenterToNearbyVillageSection(world);
            }
            if (!Raids.isVillage(world, this.centerX, this.centerY, this.centerZ)) {
                if (this.groupsSpawned > 0) {
                    this.status = Status.LOSS;
                } else {
                    stop();
                }
            }
            this.ticksActive++;
            if (this.ticksActive >= RAID_TIMEOUT_TICKS) {
                stop();
                return;
            }
            int raidersAlive = getTotalRaidersAlive();
            if (raidersAlive == 0 && hasMoreWaves()) {
                if (this.raidCooldownTicks <= 0) {
                    if (this.raidCooldownTicks == 0 && this.groupsSpawned > 0) {
                        this.raidCooldownTicks = DEFAULT_PRE_RAID_TICKS;
                        this.raidEvent.setName(name());
                        return;
                    }
                } else {
                    boolean hasCachedWaveSpawnPos = this.waveSpawnPos != null;
                    boolean shouldTryToFindSpawnPos = !hasCachedWaveSpawnPos && this.raidCooldownTicks % 5 == 0;
                    if (hasCachedWaveSpawnPos && !isPositionEntityTicking(world, this.waveSpawnPos[0], this.waveSpawnPos[2])) {
                        shouldTryToFindSpawnPos = true;
                    }
                    if (shouldTryToFindSpawnPos) {
                        this.waveSpawnPos = findRandomSpawnPos(world, 8);
                    }
                    if (this.raidCooldownTicks == DEFAULT_PRE_RAID_TICKS || this.raidCooldownTicks % 20 == 0) {
                        updatePlayers(world);
                    }
                    this.raidCooldownTicks--;
                    this.raidEvent.setProgress(
                        MathHelper.clamp_float((DEFAULT_PRE_RAID_TICKS - this.raidCooldownTicks) / 300.0F, 0.0F, 1.0F));
                }
            }
            if (this.ticksActive % 20L == 0L) {
                updatePlayers(world);
                updateRaiders(world);
                if (raidersAlive > 0 && raidersAlive <= 2) {
                    this.raidEvent.setName(
                        name().appendText(" - ")
                            .appendSibling(
                                new ChatComponentTranslation(
                                    "event.minecraft.raid.raiders_remaining",
                                    Integer.valueOf(raidersAlive))));
                } else {
                    this.raidEvent.setName(name());
                }
            }
            boolean soundPlayed = false;
            int attempt = 0;
            while (shouldSpawnGroup()) {
                int[] spawnPos = this.waveSpawnPos != null ? this.waveSpawnPos : findRandomSpawnPos(world, 20);
                if (spawnPos != null) {
                    this.started = true;
                    spawnGroup(world, spawnPos);
                    if (!soundPlayed) {
                        playSound(world, spawnPos);
                        soundPlayed = true;
                    }
                } else {
                    attempt++;
                }
                if (attempt > 5) {
                    stop();
                    break;
                }
            }
            if (isStarted() && !hasMoreWaves() && raidersAlive == 0) {
                if (this.postRaidTicks < POST_RAID_TICK_LIMIT) {
                    this.postRaidTicks++;
                } else {
                    this.status = Status.VICTORY;
                    rewardHeroes(world);
                }
            }
            setDirty(world);
        } else if (isOver()) {
            this.celebrationTicks++;
            if (this.celebrationTicks >= MAX_CELEBRATION_TICKS) {
                stop();
                return;
            }
            if (this.celebrationTicks % 20 == 0) {
                updatePlayers(world);
                this.raidEvent.setVisible(true);
                if (isVictory()) {
                    this.raidEvent.setProgress(0.0F);
                    this.raidEvent.setName(new ChatComponentTranslation("event.minecraft.raid.victory.full"));
                } else {
                    this.raidEvent.setName(new ChatComponentTranslation("event.minecraft.raid.defeat.full"));
                }
            }
        }
    }

    private static IChatComponent name() {
        return new ChatComponentTranslation("event.minecraft.raid");
    }

    /** The heroes (alive, in this world): hero of the village of the raid's level, raid_win, hero_of_the_village. */
    @SuppressWarnings("unchecked")
    private void rewardHeroes(World world) {
        for (UUID heroUUID : this.heroesOfTheVillage) {
            for (EntityPlayer hero : (List<EntityPlayer>) world.playerEntities) {
                if (!hero.getUniqueID()
                    .equals(heroUUID) || com.futureold.spectator.Spectators.is(hero)) {
                    continue;
                }
                if (HeroOfTheVillage.HERO != null) {
                    hero.addPotionEffect(
                        new PotionEffect(
                            HeroOfTheVillage.HERO.id,
                            HERO_OF_THE_VILLAGE_DURATION,
                            this.raidOmenLevel - 1,
                            true));
                }
                if (hero instanceof EntityPlayerMP) {
                    Raids.awardRaidWin(hero);
                    com.futureold.advancement.Triggers.player(hero, "hero_of_the_village");
                }
            }
        }
    }

    /** moveRaidCenterToNearbyVillageSection: the middle of the nearest section within 2 that is a village. */
    private void moveRaidCenterToNearbyVillageSection(World world) {
        int sx = this.centerX >> 4, sy = this.centerY >> 4, sz = this.centerZ >> 4;
        int[] best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = sx - 2; x <= sx + 2; x++) {
            for (int y = sy - 2; y <= sy + 2; y++) {
                for (int z = sz - 2; z <= sz + 2; z++) {
                    int cx = (x << 4) + 8, cy = (y << 4) + 8, cz = (z << 4) + 8;
                    if (Raids.isVillage(world, cx, cy, cz)) {
                        double d = distSqrToCenter(cx, cy, cz);
                        if (d < bestDist) {
                            bestDist = d;
                            best = new int[] { cx, cy, cz };
                        }
                    }
                }
            }
        }
        if (best != null) {
            this.centerX = best[0];
            this.centerY = best[1];
            this.centerZ = best[2];
        }
    }

    private boolean hasMoreWaves() {
        return hasBonusWave() ? !hasSpawnedBonusWave() : !isFinalWave();
    }

    private boolean isFinalWave() {
        return this.groupsSpawned == this.numGroups;
    }

    private boolean hasBonusWave() {
        return this.raidOmenLevel > 1;
    }

    private boolean hasSpawnedBonusWave() {
        return this.groupsSpawned > this.numGroups;
    }

    private boolean shouldSpawnBonusGroup() {
        return isFinalWave() && getTotalRaidersAlive() == 0 && hasBonusWave();
    }

    /** Drops raiders that are gone, too far, or idle outside the village too long. */
    private void updateRaiders(World world) {
        Set<Raider> toRemove = new HashSet<>();
        for (Set<Raider> set : this.groupRaiderMap.values()) {
            for (Raider raider : set) {
                EntityLiving mob = raider.raiderMob();
                int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.posY),
                    z = MathHelper.floor_double(mob.posZ);
                // an unloaded raider only leaves the world's entity list, so check that too or the raid never ends
                if (mob.isDead || mob.worldObj != world || world.getEntityByID(mob.getEntityId()) != mob
                    || distSqrToCenter(x, y, z) >= RAID_REMOVAL_THRESHOLD_SQR) {
                    toRemove.add(raider);
                } else if (mob.ticksExisted > 600) {
                    if (!Raids.isVillage(world, x, y, z) && raider.getNoActionTime() > MAX_NO_ACTION_TIME) {
                        raider.setTicksOutsideRaid(raider.getTicksOutsideRaid() + 1);
                    }
                    if (raider.getTicksOutsideRaid() >= OUTSIDE_RAID_BOUNDS_TIMEOUT) {
                        toRemove.add(raider);
                    }
                }
            }
        }
        for (Raider raider : toRemove) {
            removeFromRaid(world, raider, true);
            if (raider.isPatrolLeader()) {
                removeLeader(raider.getWave());
            }
        }
    }

    /** Plays the raid horn to each player within 64 blocks, from the wave's direction. */
    @SuppressWarnings("unchecked")
    private void playSound(World world, int[] origin) {
        Set<EntityPlayerMP> inRaid = this.raidEvent.players;
        double rx = origin[0] + 0.5D, rz = origin[2] + 0.5D;
        for (EntityPlayer p : (List<EntityPlayer>) world.playerEntities) {
            if (!(p instanceof EntityPlayerMP)) {
                continue;
            }
            double dist = Math.sqrt((rx - p.posX) * (rx - p.posX) + (rz - p.posZ) * (rz - p.posZ));
            if (dist <= 64.0D || inRaid.contains(p)) {
                double x = p.posX, z = p.posZ;
                if (dist > 0.0D) {
                    x += 13.0D / dist * (rx - p.posX);
                    z += 13.0D / dist * (rz - p.posZ);
                }
                ((EntityPlayerMP) p).playerNetServerHandler.sendPacket(
                    new S29PacketSoundEffect(FutureOld.MOD_ID + ":event.raid.horn", x, p.posY, z, 64.0F, 1.0F));
            }
        }
    }

    /** Spawns the next wave with its leader and ravager riders. */
    private void spawnGroup(World world, int[] pos) {
        boolean leaderSet = false;
        int groupNumber = this.groupsSpawned + 1;
        this.totalHealth = 0.0F;
        boolean isBonusGroup = shouldSpawnBonusGroup();
        for (RaiderType raiderType : RaiderType.values()) {
            int numSpawns = getDefaultNumSpawns(raiderType, groupNumber, isBonusGroup)
                + getPotentialBonusSpawns(raiderType, groupNumber, world.difficultySetting, isBonusGroup);
            int ravagersSpawned = 0;
            for (int i = 0; i < numSpawns; i++) {
                Raider raider = raiderType.create(world);
                if (raider == null) {
                    break;
                }
                if (!leaderSet && raider.canBeLeader()) {
                    raider.setPatrolLeader(true);
                    setLeader(groupNumber, raider);
                    leaderSet = true;
                }
                joinRaid(world, groupNumber, raider, pos, false);
                if (raiderType == RaiderType.RAVAGER) {
                    Raider ridingRaider = null;
                    if (groupNumber == getNumGroups(EnumDifficulty.NORMAL)) {
                        ridingRaider = RaiderType.PILLAGER.create(world);
                    } else if (groupNumber >= getNumGroups(EnumDifficulty.HARD)) {
                        ridingRaider = ravagersSpawned == 0 ? RaiderType.EVOKER.create(world)
                            : RaiderType.VINDICATOR.create(world);
                    }
                    ravagersSpawned++;
                    if (ridingRaider != null) {
                        joinRaid(world, groupNumber, ridingRaider, pos, false);
                        EntityLiving rider = ridingRaider.raiderMob();
                        rider.setLocationAndAngles(pos[0], pos[1], pos[2], 0.0F, 0.0F);
                        rider.mountEntity(raider.raiderMob());
                    }
                }
            }
        }
        this.waveSpawnPos = null;
        this.groupsSpawned++;
        updateBossbar();
        setDirty(world);
    }

    /** Adds a raider to the wave; a new one is spawned with the raid's buffs. */
    public void joinRaid(World world, int groupNumber, Raider raider, int[] pos, boolean exists) {
        boolean added = addWaveMob(world, groupNumber, raider);
        if (added) {
            raider.setCurrentRaid(this);
            raider.setWave(groupNumber);
            raider.setCanJoinRaid(true);
            raider.setTicksOutsideRaid(0);
            if (!exists && pos != null) {
                EntityLiving mob = raider.raiderMob();
                mob.setPosition(pos[0] + 0.5D, pos[1] + 1.0D, pos[2] + 0.5D);
                if (mob instanceof EntityModRaider) {
                    ((EntityModRaider) mob).spawnReason = EntityModRaider.SpawnReason.EVENT;
                }
                mob.onSpawnWithEgg(null);
                raider.applyRaidBuffs(groupNumber, false);
                mob.onGround = true;
                world.spawnEntityInWorld(mob);
            }
        }
    }

    public void updateBossbar() {
        this.raidEvent.setProgress(
            this.totalHealth <= 0.0F ? 0.0F
                : MathHelper.clamp_float(getHealthOfLivingRaiders() / this.totalHealth, 0.0F, 1.0F));
    }

    public float getHealthOfLivingRaiders() {
        float health = 0.0F;
        for (Set<Raider> set : this.groupRaiderMap.values()) {
            for (Raider raider : set) {
                health += raider.raiderMob()
                    .getHealth();
            }
        }
        return health;
    }

    private boolean shouldSpawnGroup() {
        return this.raidCooldownTicks == 0 && (this.groupsSpawned < this.numGroups || shouldSpawnBonusGroup())
            && getTotalRaidersAlive() == 0;
    }

    public int getTotalRaidersAlive() {
        int n = 0;
        for (Set<Raider> set : this.groupRaiderMap.values()) {
            n += set.size();
        }
        return n;
    }

    public void removeFromRaid(World world, Raider raider, boolean removeFromTotalHealth) {
        Set<Raider> raiders = this.groupRaiderMap.get(raider.getWave());
        if (raiders != null && raiders.remove(raider)) {
            if (removeFromTotalHealth) {
                this.totalHealth -= raider.raiderMob()
                    .getHealth();
            }
            raider.setCurrentRaid(null);
            updateBossbar();
            setDirty(world);
        }
    }

    private void setDirty(World world) {
        Raids.get(world)
            .markDirty();
    }

    public Raider getLeader(int wave) {
        return this.groupToLeaderMap.get(wave);
    }

    // ------------------------------------------------------------------ the waves' place

    /** A random spawn spot around the village, farther the longer the wait. */
    private int[] findRandomSpawnPos(World world, int maxTries) {
        int secondsRemaining = this.raidCooldownTicks / 20;
        float howFar = 0.22F * secondsRemaining - 0.24F;
        float startAngle = this.random.nextFloat() * (float) (Math.PI * 2);
        for (int i = 0; i < maxTries; i++) {
            float angle = startAngle + (float) Math.PI * i / 8.0F;
            int spawnX = this.centerX + MathHelper.floor_float(MathHelper.cos(angle) * 32.0F * howFar)
                + this.random.nextInt(3) * MathHelper.floor_float(howFar);
            int spawnZ = this.centerZ + MathHelper.floor_float(MathHelper.sin(angle) * 32.0F * howFar)
                + this.random.nextInt(3) * MathHelper.floor_float(howFar);
            if (!world.getChunkProvider()
                .chunkExists(spawnX >> 4, spawnZ >> 4)) {
                continue;
            }
            int spawnY = worldSurfaceHeight(world, spawnX, spawnZ);
            if (Math.abs(spawnY - this.centerY) <= 96) {
                if (!Raids.isVillage(world, spawnX, spawnY, spawnZ) || secondsRemaining <= 7) {
                    if (hasChunksAt(world, spawnX - 10, spawnZ - 10, spawnX + 10, spawnZ + 10)
                        && isPositionEntityTicking(world, spawnX, spawnZ)
                        && (ravagerCanSpawn(world, spawnX, spawnY, spawnZ)
                            || world.getBlock(spawnX, spawnY - 1, spawnZ) == Blocks.snow_layer
                                && world.isAirBlock(spawnX, spawnY, spawnZ))) {
                        return new int[] { spawnX, spawnY, spawnZ };
                    }
                }
            }
        }
        return null;
    }

    /** Heightmap.Types.WORLD_SURFACE: one above the highest block that is not air. */
    static int worldSurfaceHeight(World world, int x, int z) {
        int minY = Height.minY(world);
        if (Height.isCubic(world)) {
            int top = Height.cubicSurfaceTop(world, x, z);
            return top == Integer.MIN_VALUE ? minY : top;
        }
        for (int y = Height.maxY(world); y >= minY; y--) {
            if (!world.isAirBlock(x, y, z)) {
                return y + 1;
            }
        }
        return minY;
    }

    private static boolean hasChunksAt(World world, int x0, int z0, int x1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!world.getChunkProvider()
                    .chunkExists(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** isPositionEntityTicking: 1.7.10 ticks an entity whose chunks 32 about are loaded (updateEntityWithOptionalForce). */
    private static boolean isPositionEntityTicking(World world, int x, int z) {
        return hasChunksAt(world, x - 32, z - 32, x + 32, z + 32);
    }

    /** Whether a ravager can spawn here: solid ground below and room above. */
    private static boolean ravagerCanSpawn(World world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        if (below == Blocks.bedrock || below instanceof com.futureold.block.BlockBarrier
            || !World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
            return false;
        }
        return Monsters.isValidEmptySpawnBlock(world, x, y, z) && Monsters.isValidEmptySpawnBlock(world, x, y + 1, z);
    }

    // ------------------------------------------------------------------ waves

    private boolean addWaveMob(World world, int wave, Raider raider) {
        return addWaveMob(world, wave, raider, true);
    }

    /** addWaveMob: into its wave (a copy of the same mob - by uuid - replaced), its health counted. */
    public boolean addWaveMob(World world, int wave, Raider raider, boolean updateHealth) {
        Set<Raider> raiders = this.groupRaiderMap.computeIfAbsent(wave, v -> new LinkedHashSet<>());
        Raider existingCopy = null;
        UUID uuid = raider.raiderMob()
            .getUniqueID();
        for (Raider r : raiders) {
            if (r.raiderMob()
                .getUniqueID()
                .equals(uuid)) {
                existingCopy = r;
                break;
            }
        }
        if (existingCopy != null) {
            raiders.remove(existingCopy);
        }
        raiders.add(raider);
        if (updateHealth) {
            this.totalHealth += raider.raiderMob()
                .getHealth();
        }
        updateBossbar();
        setDirty(world);
        return true;
    }

    /** setLeader: the wave's leader, wearing the ominous banner (always dropped). */
    public void setLeader(int wave, Raider raider) {
        this.groupToLeaderMap.put(wave, raider);
        equipBanner(raider.raiderMob());
    }

    /** Raid.getOminousBannerInstance on a raider's head, always dropped (setLeader, Raider.pickUpItem). */
    static void equipBanner(EntityLiving mob) {
        net.minecraft.item.ItemStack banner = OminousBanner.create();
        if (banner != null) {
            mob.setCurrentItemOrArmor(4, banner);
            mob.setEquipmentDropChance(4, 2.0F);
        }
    }

    public void removeLeader(int wave) {
        this.groupToLeaderMap.remove(wave);
    }

    private int getDefaultNumSpawns(RaiderType type, int wave, boolean isBonusWave) {
        int[] n = type.spawnsPerWaveBeforeBonus;
        int i = isBonusWave ? this.numGroups : wave;
        return i >= 0 && i < n.length ? n[i] : 0;
    }

    private int getPotentialBonusSpawns(RaiderType type, int wave, EnumDifficulty difficulty, boolean isBonusWave) {
        boolean isEasy = difficulty == EnumDifficulty.EASY;
        boolean isNormal = difficulty == EnumDifficulty.NORMAL;
        int bonusSpawns;
        switch (type) {
            case VINDICATOR:
            case PILLAGER:
                if (isEasy) {
                    bonusSpawns = this.random.nextInt(2);
                } else if (isNormal) {
                    bonusSpawns = 1;
                } else {
                    bonusSpawns = 2;
                }
                break;
            case WITCH:
                if (isEasy || wave <= 2 || wave == 4) {
                    return 0;
                }
                bonusSpawns = 1;
                break;
            case RAVAGER:
                bonusSpawns = !isEasy && isBonusWave ? 1 : 0;
                break;
            default:
                return 0;
        }
        return bonusSpawns > 0 ? this.random.nextInt(bonusSpawns + 1) : 0;
    }

    /** getNumGroups: peaceful 0, easy 3, normal 5, hard 7. */
    public int getNumGroups(EnumDifficulty difficulty) {
        switch (difficulty) {
            case EASY:
                return 3;
            case NORMAL:
                return 5;
            case HARD:
                return 7;
            default:
                return 0;
        }
    }

    /** getEnchantOdds: by the raid's level, 0, 0.1, 0.25, 0.5, 0.75. */
    public float getEnchantOdds() {
        switch (this.raidOmenLevel) {
            case 2:
                return 0.1F;
            case 3:
                return 0.25F;
            case 4:
                return 0.5F;
            case 5:
                return 0.75F;
            default:
                return 0.0F;
        }
    }

    public void addHeroOfTheVillage(Entity killer) {
        this.heroesOfTheVillage.add(killer.getUniqueID());
    }

    // ------------------------------------------------------------------ the boss bar

    /** The raid's boss bar, sent to its players through the mod's packet. */
    static final class Bar {

        final UUID id;
        final Set<EntityPlayerMP> players = new LinkedHashSet<>();
        private IChatComponent name = new ChatComponentTranslation("event.minecraft.raid");
        private float progress;
        private boolean visible = true;

        Bar(UUID id) {
            this.id = id;
        }

        void setProgress(float progress) {
            if (progress != this.progress) {
                this.progress = progress;
                if (this.visible) {
                    for (EntityPlayerMP p : this.players) {
                        SignNet.sendRaidBar(p, SignNet.RaidBar.PROGRESS, this.id, this.name, this.progress);
                    }
                }
            }
        }

        void setName(IChatComponent name) {
            if (!IChatComponent.Serializer.func_150696_a(name)
                .equals(IChatComponent.Serializer.func_150696_a(this.name))) {
                this.name = name;
                if (this.visible) {
                    for (EntityPlayerMP p : this.players) {
                        SignNet.sendRaidBar(p, SignNet.RaidBar.NAME, this.id, this.name, this.progress);
                    }
                }
            }
        }

        void addPlayer(EntityPlayerMP p) {
            if (this.players.add(p) && this.visible) {
                SignNet.sendRaidBar(p, SignNet.RaidBar.ADD, this.id, this.name, this.progress);
            }
        }

        void removePlayer(EntityPlayerMP p) {
            if (this.players.remove(p) && this.visible) {
                SignNet.sendRaidBar(p, SignNet.RaidBar.REMOVE, this.id, this.name, this.progress);
            }
        }

        void removeAllPlayers() {
            for (Iterator<EntityPlayerMP> it = new ArrayList<>(this.players).iterator(); it.hasNext();) {
                removePlayer(it.next());
            }
        }

        void setVisible(boolean visible) {
            if (visible != this.visible) {
                this.visible = visible;
                for (EntityPlayerMP p : this.players) {
                    SignNet.sendRaidBar(
                        p,
                        visible ? SignNet.RaidBar.ADD : SignNet.RaidBar.REMOVE,
                        this.id,
                        this.name,
                        this.progress);
                }
            }
        }
    }
}
