package com.futureold.block;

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

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.TrialSpawners.Config;
import com.futureold.block.TrialSpawners.Weighted;
import com.futureold.entity.EntityOminousItemSpawner;
import com.futureold.entity.Omens;

/** Trial spawner tile: spawns its mobs for nearby players, ejects rewards when all die, then cools down. */
public class TrialSpawner extends TileEntity {

    private static final int DEFAULT_TARGET_COOLDOWN_LENGTH = 36000;
    private static final int DEFAULT_PLAYER_SCAN_RANGE = 14;
    private static final int MAX_MOB_TRACKING_DISTANCE_SQR = 47 * 47;
    private static final float SPAWNING_AMBIENT_SOUND_CHANCE = 0.02F;
    private static final int TRIAL_OMEN_PER_BAD_OMEN_LEVEL = 18000;
    private static final int DETECT_PLAYER_SPAWN_BUFFER = 40;
    private static final float DELAY_BEFORE_EJECT_AFTER_KILLING_LAST_MOB = 40.0F;
    private static final int TIME_BETWEEN_EACH_EJECTION = 30;
    /** TrialSpawnerConfig.ticksBetweenItemSpawners. */
    private static final long TICKS_BETWEEN_ITEM_SPAWNERS = 160L;

    /** Level events (LevelEventHandler's; their data a FlameParticle, or the players' count). */
    public static final int SPAWN_PARTICLES = 3011, SPAWN_MOB = 3012, DETECT_PLAYER = 3013, EJECT_ITEM = 3014,
        DETECT_PLAYER_OMINOUS = 3019, BECOME_OMINOUS = 3020, SPAWN_ITEM = 3021;
    /** FlameParticle: NORMAL (flame), OMINOUS (soul fire flame). */
    public static final int FLAME_NORMAL = 0, FLAME_OMINOUS = 1;
    /** The particles of 26.3 the client makes for it (CommonProxy.trialParticle). */
    public static final int SMALL_FLAME = 0, SOUL_FIRE_FLAME = 1, TRIAL_OMEN = 2, DETECTED_PLAYER = 3,
        DETECTED_PLAYER_OMINOUS = 4, OMINOUS_SPAWNING = 5, VAULT_CONNECTION = 6;

    /** TrialSpawnerState: its light, particles, spinning mob's speed (negative: none), whether it can spawn. */
    public enum State {

        INACTIVE(0, 0, -1.0D, false),
        WAITING_FOR_PLAYERS(4, 1, 200.0D, true),
        ACTIVE(8, 2, 1000.0D, true),
        WAITING_FOR_REWARD_EJECTION(8, 1, -1.0D, false),
        EJECTING_REWARD(8, 1, -1.0D, false),
        COOLDOWN(0, 3, -1.0D, false);

        public final int lightLevel;
        /** ParticleEmission: NONE, SMALL_FLAMES, FLAMES_AND_SMOKE, SMOKE_INSIDE_AND_TOP_FACE. */
        final int emission;
        public final double spinningMobSpeed;
        public final boolean capableOfSpawning;

        State(int lightLevel, int emission, double spinningMobSpeed, boolean capableOfSpawning) {
            this.lightLevel = lightLevel;
            this.emission = emission;
            this.spinningMobSpeed = spinningMobSpeed;
            this.capableOfSpawning = capableOfSpawning;
        }

        public boolean hasSpinningMob() {
            return this.spinningMobSpeed >= 0.0D;
        }
    }

    // ------------------------------------------------------------------ the full config
    private String normalName;
    private Config normal = Config.DEFAULT;
    private String ominousName;
    private Config ominous = Config.DEFAULT;
    private int targetCooldownLength = DEFAULT_TARGET_COOLDOWN_LENGTH;
    private int requiredPlayerRange = DEFAULT_PLAYER_SCAN_RANGE;

    // ------------------------------------------------------------------ the state's data
    final Set<UUID> detectedPlayers = new LinkedHashSet<>();
    final Set<UUID> currentMobs = new HashSet<>();
    long cooldownEndsAt;
    long nextMobSpawnsAt;
    int totalMobsSpawned;
    /** The next SpawnData (its entity tag under "entity"), or null. */
    NBTTagCompound nextSpawnData;
    String ejectingLootTable;
    public double spin;
    public double oSpin;
    private Entity displayEntity;
    private List<Weighted<ItemStack>> dispensing;
    private boolean isOminous;
    /** The tracked mobs found (1.7.10 finds no entity by its UUID). */
    private final Map<UUID, Entity> found = new HashMap<>();

    public static State state(int meta) {
        State[] all = State.values();
        return all[Math.min(meta & 7, all.length - 1)];
    }

    public static boolean ominous(int meta) {
        return (meta & 8) != 0;
    }

    public State getState() {
        return state(this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord));
    }

    private boolean metaOminous() {
        return ominous(this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord));
    }

    private void setMeta(State state, boolean ominous) {
        int old = this.worldObj.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord);
        int meta = state.ordinal() | (ominous ? 8 : 0);
        if (meta == old) {
            return;
        }
        this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, meta, 3);
        if (state(old).lightLevel != state.lightLevel) {
            this.worldObj.func_147451_t(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    /** TrialSpawnerBlockEntity.setState. */
    void setState(State state) {
        markDirty();
        setMeta(state, metaOminous());
    }

    /** markUpdated: saved, and its update tag sent (by the server). */
    void markUpdated() {
        if (this.worldObj != null && !this.worldObj.isRemote) {
            markDirty();
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    public Config activeConfig() {
        return this.isOminous ? this.ominous : this.normal;
    }

    public Config ominousConfig() {
        return this.ominous;
    }

    public boolean isOminous() {
        return this.isOminous;
    }

    private long time() {
        return this.worldObj.getTotalWorldTime();
    }

    /** canSpawnInLevel: not in peaceful, mobs spawning (1.7.10 has no rule for spawner blocks). */
    private boolean canSpawnInLevel() {
        return this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL && this.worldObj.getGameRules()
            .getGameRuleBooleanValue("doMobSpawning");
    }

    // ------------------------------------------------------------------ ticks

    @Override
    public void updateEntity() {
        if (this.worldObj.isRemote) {
            tickClient();
        } else {
            tickServer();
        }
    }

    private void tickServer() {
        this.isOminous = metaOminous();
        State current = getState();
        boolean removed = false;
        for (Iterator<UUID> it = this.currentMobs.iterator(); it.hasNext();) {
            if (shouldMobBeUntracked(it.next())) {
                it.remove();
                removed = true;
            }
        }
        if (removed) {
            this.nextMobSpawnsAt = time() + activeConfig().ticksBetweenSpawn;
        }
        State next = tickAndGetNext(current);
        if (next != current) {
            setState(next);
        }
    }

    private boolean shouldMobBeUntracked(UUID id) {
        Entity e = entity(id);
        if (e == null || e.isDead || e instanceof net.minecraft.entity.EntityLivingBase
            && ((net.minecraft.entity.EntityLivingBase) e).getHealth() <= 0.0F) {
            this.found.remove(id);
            return true;
        }
        int dx = MathHelper.floor_double(e.posX) - this.xCoord;
        int dy = MathHelper.floor_double(e.posY) - this.yCoord;
        int dz = MathHelper.floor_double(e.posZ) - this.zCoord;
        return dx * dx + dy * dy + dz * dz > MAX_MOB_TRACKING_DISTANCE_SQR;
    }

    /** ServerLevel.getEntity by UUID: a loaded entity of this world, or null. */
    private Entity entity(UUID id) {
        Entity e = this.found.get(id);
        if (e != null && !e.isDead && e.worldObj == this.worldObj) {
            return e;
        }
        for (Object o : this.worldObj.loadedEntityList) {
            Entity c = (Entity) o;
            if (id.equals(c.getUniqueID()) && !c.isDead) {
                this.found.put(id, c);
                return c;
            }
        }
        return null;
    }

    private State tickAndGetNext(State state) {
        Config config = activeConfig();
        Random random = this.worldObj.rand;
        long time = time();
        switch (state) {
            case INACTIVE:
                return getOrCreateDisplayEntity(State.WAITING_FOR_PLAYERS) == null ? state : State.WAITING_FOR_PLAYERS;
            case WAITING_FOR_PLAYERS:
                if (!canSpawnInLevel()) {
                    resetStatistics();
                    return state;
                }
                if (!hasMobToSpawn()) {
                    return State.INACTIVE;
                }
                tryDetectPlayers(state);
                return this.detectedPlayers.isEmpty() ? state : State.ACTIVE;
            case ACTIVE: {
                if (!canSpawnInLevel()) {
                    resetStatistics();
                    return State.WAITING_FOR_PLAYERS;
                }
                if (!hasMobToSpawn()) {
                    return State.INACTIVE;
                }
                int additionalPlayers = Math.max(0, this.detectedPlayers.size() - 1);
                tryDetectPlayers(state);
                if (this.isOminous) {
                    spawnOminousItemSpawner();
                }
                if (this.totalMobsSpawned >= config.targetTotalMobs(additionalPlayers)) {
                    if (this.currentMobs.isEmpty()) {
                        this.cooldownEndsAt = time + this.targetCooldownLength;
                        this.totalMobsSpawned = 0;
                        this.nextMobSpawnsAt = 0L;
                        return State.WAITING_FOR_REWARD_EJECTION;
                    }
                } else if (time >= this.nextMobSpawnsAt
                    && this.currentMobs.size() < config.targetSimultaneousMobs(additionalPlayers)) {
                        UUID id = spawnMob();
                        if (id != null) {
                            this.currentMobs.add(id);
                            this.totalMobsSpawned++;
                            this.nextMobSpawnsAt = time + config.ticksBetweenSpawn;
                            NBTTagCompound next = TrialSpawners.pick(config.spawnPotentials, random);
                            if (next != null) {
                                this.nextSpawnData = next;
                                this.displayEntity = null;
                                markUpdated();
                            }
                        }
                    }
                return state;
            }
            case WAITING_FOR_REWARD_EJECTION:
                if ((float) time >= (float) (this.cooldownEndsAt - this.targetCooldownLength)
                    + DELAY_BEFORE_EJECT_AFTER_KILLING_LAST_MOB) {
                    playSound("block.trial_spawner.open_shutter");
                    return State.EJECTING_REWARD;
                }
                return state;
            case EJECTING_REWARD:
                if ((float) (time - (this.cooldownEndsAt - this.targetCooldownLength)) % TIME_BETWEEN_EACH_EJECTION
                    != 0.0F) {
                    return state;
                }
                if (this.detectedPlayers.isEmpty()) {
                    playSound("block.trial_spawner.close_shutter");
                    this.ejectingLootTable = null;
                    return State.COOLDOWN;
                }
                if (this.ejectingLootTable == null) {
                    this.ejectingLootTable = TrialSpawners.pick(config.lootTablesToEject, random);
                }
                if (this.ejectingLootTable != null) {
                    ejectReward(this.ejectingLootTable);
                }
                Iterator<UUID> first = this.detectedPlayers.iterator();
                first.next();
                first.remove();
                return state;
            case COOLDOWN:
                tryDetectPlayers(state);
                if (!this.detectedPlayers.isEmpty()) {
                    this.totalMobsSpawned = 0;
                    this.nextMobSpawnsAt = 0L;
                    return State.ACTIVE;
                }
                if (time >= this.cooldownEndsAt) {
                    removeOminous();
                    reset();
                    return State.WAITING_FOR_PLAYERS;
                }
                return state;
            default:
                return state;
        }
    }

    private void playSound(String sound) {
        this.worldObj.playSoundEffect(
            this.xCoord + 0.5D,
            this.yCoord + 0.5D,
            this.zCoord + 0.5D,
            FutureOld.MOD_ID + ":" + sound,
            1.0F,
            1.0F);
    }

    // ------------------------------------------------------------------ the state's data

    public void reset() {
        this.currentMobs.clear();
        this.nextSpawnData = null;
        this.displayEntity = null;
        resetStatistics();
    }

    public void resetStatistics() {
        this.detectedPlayers.clear();
        this.totalMobsSpawned = 0;
        this.nextMobSpawnsAt = 0L;
        this.cooldownEndsAt = 0L;
    }

    private boolean hasMobToSpawn() {
        boolean next = !getOrCreateNextSpawnData().getCompoundTag("entity")
            .getString("id")
            .isEmpty();
        return next || !activeConfig().spawnPotentials.isEmpty();
    }

    /** getOrCreateNextSpawnData: the next one, else one of the config's (an empty one for none). */
    NBTTagCompound getOrCreateNextSpawnData() {
        if (this.nextSpawnData != null) {
            return this.nextSpawnData;
        }
        NBTTagCompound selected = TrialSpawners.pick(activeConfig().spawnPotentials, this.worldObj.rand);
        this.nextSpawnData = selected != null ? selected : new NBTTagCompound();
        markUpdated();
        return this.nextSpawnData;
    }

    /** getOrCreateDisplayEntity: the mob it shows spinning (in a state with one), not in the world. */
    public Entity getOrCreateDisplayEntity(State state) {
        if (!state.hasSpinningMob()) {
            return null;
        }
        if (this.displayEntity == null) {
            NBTTagCompound entity = getOrCreateNextSpawnData().getCompoundTag("entity");
            if (!entity.getString("id")
                .isEmpty()) {
                this.displayEntity = TrialSpawners.create(this.worldObj, entity);
            }
        }
        return this.displayEntity;
    }

    /** The detection's throttle: BlockPos.asLong of its place plus the game time, every 20 ticks. */
    private long asLong() {
        return ((long) this.xCoord & 0x3FFFFFFL) << 38 | ((long) this.zCoord & 0x3FFFFFFL) << 12
            | (long) this.yCoord & 0xFFFL;
    }

    private void tryDetectPlayers(State state) {
        long time = time();
        if ((asLong() + time) % 20L != 0L) {
            return;
        }
        if (state == State.COOLDOWN && this.isOminous) {
            return;
        }
        List<UUID> inSight = detect(true);
        boolean becameOminous = false;
        if (!this.isOminous && !inSight.isEmpty()) {
            EntityPlayer player = null;
            boolean trialOmen = false;
            for (UUID id : inSight) {
                EntityPlayer p = this.worldObj.func_152378_a(id);
                if (p == null) {
                    continue;
                }
                if (Omens.TRIAL_OMEN != null && p.isPotionActive(Omens.TRIAL_OMEN)) {
                    player = p;
                    trialOmen = true;
                    break;
                }
                if (Omens.BAD_OMEN != null && p.isPotionActive(Omens.BAD_OMEN)) {
                    player = p;
                }
            }
            if (player != null) {
                if (!trialOmen) {
                    transformBadOmenIntoTrialOmen(player);
                }
                this.worldObj.playAuxSFX(
                    BECOME_OMINOUS,
                    MathHelper.floor_double(player.posX),
                    MathHelper.floor_double(player.boundingBox.minY + player.getEyeHeight()),
                    MathHelper.floor_double(player.posZ),
                    0);
                applyOminous();
                becameOminous = true;
            }
        }
        if (getState() != State.COOLDOWN || becameOminous) {
            List<UUID> foundPlayers = this.detectedPlayers.isEmpty() ? inSight : detect(false);
            if (this.detectedPlayers.addAll(foundPlayers)) {
                this.nextMobSpawnsAt = Math.max(time + DETECT_PLAYER_SPAWN_BUFFER, this.nextMobSpawnsAt);
                if (!becameOminous) {
                    this.worldObj.playAuxSFX(
                        this.isOminous ? DETECT_PLAYER_OMINOUS : DETECT_PLAYER,
                        this.xCoord,
                        this.yCoord,
                        this.zCoord,
                        this.detectedPlayers.size());
                }
            }
        }
    }

    /** Non-creative players within range, optionally only those in sight of its middle. */
    private List<UUID> detect(boolean lineOfSight) {
        List<UUID> out = new ArrayList<>();
        double r2 = (double) this.requiredPlayerRange * this.requiredPlayerRange;
        for (Object o : this.worldObj.playerEntities) {
            EntityPlayer p = (EntityPlayer) o;
            if (com.futureold.spectator.Spectators.creativeOrSpectator(p)) {
                continue;
            }
            int dx = MathHelper.floor_double(p.posX) - this.xCoord;
            int dy = MathHelper.floor_double(p.boundingBox.minY) - this.yCoord;
            int dz = MathHelper.floor_double(p.posZ) - this.zCoord;
            if (dx * dx + dy * dy + dz * dz >= r2) {
                continue;
            }
            if (lineOfSight && !inLineOfSight(p.posX, p.boundingBox.minY + p.getEyeHeight(), p.posZ)) {
                continue;
            }
            out.add(p.getUniqueID());
        }
        return out;
    }

    /** inLineOfSight: from a point to its middle, the first block hit (by its shape, no fluids) is itself, or none. */
    private boolean inLineOfSight(double x, double y, double z) {
        MovingObjectPosition hit = this.worldObj.func_147447_a(
            Vec3.createVectorHelper(x, y, z),
            Vec3.createVectorHelper(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D),
            false,
            true,
            false);
        return hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || hit.blockX == this.xCoord && hit.blockY == this.yCoord && hit.blockZ == this.zCoord;
    }

    private static void transformBadOmenIntoTrialOmen(EntityPlayer player) {
        PotionEffect bad = player.getActivePotionEffect(Omens.BAD_OMEN);
        if (bad != null && Omens.TRIAL_OMEN != null) {
            int amplifier = bad.getAmplifier() + 1;
            player.removePotionEffect(Omens.BAD_OMEN.id);
            player.addPotionEffect(new PotionEffect(Omens.TRIAL_OMEN.id, TRIAL_OMEN_PER_BAD_OMEN_LEVEL * amplifier, 0));
        }
    }

    /** applyOminous: ominous, its event, and its mobs gone (resetAfterBecomingOminous). */
    private void applyOminous() {
        setMeta(getState(), true);
        this.worldObj.playAuxSFX(BECOME_OMINOUS, this.xCoord, this.yCoord, this.zCoord, 1);
        this.isOminous = true;
        long time = time();
        for (UUID id : this.currentMobs) {
            Entity e = entity(id);
            if (e == null) {
                continue;
            }
            this.worldObj.playAuxSFX(
                SPAWN_MOB,
                MathHelper.floor_double(e.posX),
                MathHelper.floor_double(e.posY),
                MathHelper.floor_double(e.posZ),
                FLAME_NORMAL);
            if (e instanceof EntityLiving) {
                dropPreservedEquipment((EntityLiving) e);
            }
            e.setDead();
        }
        if (!this.ominous.spawnPotentials.isEmpty()) {
            this.nextSpawnData = null;
            this.displayEntity = null;
        }
        this.totalMobsSpawned = 0;
        this.currentMobs.clear();
        this.nextMobSpawnsAt = time + this.ominous.ticksBetweenSpawn;
        markUpdated();
        this.cooldownEndsAt = time + TICKS_BETWEEN_ITEM_SPAWNERS;
    }

    /** Mob.dropPreservedEquipment: what it picked up (a drop chance over 1) dropped, its slot emptied. */
    private static void dropPreservedEquipment(EntityLiving mob) {
        NBTTagCompound tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        NBTTagList chances = tag.getTagList("DropChances", 5);
        for (int i = 0; i < 5 && i < chances.tagCount(); i++) {
            ItemStack s = mob.getEquipmentInSlot(i);
            if (s != null && chances.func_150308_e(i) > 1.0F) {
                mob.entityDropItem(s, 0.0F);
                mob.setCurrentItemOrArmor(i, null);
            }
        }
    }

    private void removeOminous() {
        setMeta(getState(), false);
        this.isOminous = false;
    }

    // ------------------------------------------------------------------ spawning

    /** spawnMob: the next spawn data's mob somewhere in the range in sight, by its rules; its UUID, or null. */
    private UUID spawnMob() {
        Random random = this.worldObj.rand;
        NBTTagCompound spawnData = getOrCreateNextSpawnData();
        NBTTagCompound entityTag = spawnData.getCompoundTag("entity");
        Entity entity = TrialSpawners.create(this.worldObj, entityTag);
        if (entity == null) {
            return null;
        }
        double x;
        double y;
        double z;
        NBTTagList pos = entityTag.getTagList("Pos", 6);
        if (pos.tagCount() == 3) {
            x = pos.func_150309_d(0);
            y = pos.func_150309_d(1);
            z = pos.func_150309_d(2);
        } else {
            Config config = activeConfig();
            x = this.xCoord + (random.nextDouble() - random.nextDouble()) * config.spawnRange + 0.5D;
            y = this.yCoord + random.nextInt(3) - 1;
            z = this.zCoord + (random.nextDouble() - random.nextDouble()) * config.spawnRange + 0.5D;
        }
        entity.setLocationAndAngles(x, y, z, random.nextFloat() * 360.0F, 0.0F);
        // noCollision of its spawn box
        if (!this.worldObj.getCollidingBoundingBoxes(entity, entity.boundingBox)
            .isEmpty()) {
            return null;
        }
        if (!inLineOfSight(x, y, z)) {
            return null;
        }
        int bx = MathHelper.floor_double(x);
        int by = MathHelper.floor_double(y);
        int bz = MathHelper.floor_double(z);
        if (!checkSpawnRules(entity)) {
            return null;
        }
        if (spawnData.hasKey("custom_spawn_rules", 10)
            && !customRulesHold(spawnData.getCompoundTag("custom_spawn_rules"), bx, by, bz)) {
            return null;
        }
        if (entity instanceof EntityLiving) {
            EntityLiving mob = (EntityLiving) entity;
            // checkSpawnObstruction
            if (this.worldObj.isAnyLiquid(mob.boundingBox) || !this.worldObj.checkNoEntityCollision(mob.boundingBox)) {
                return null;
            }
            boolean noConfiguration = entityTag.func_150296_c()
                .size() == 1;
            if (noConfiguration) {
                mob.onSpawnWithEgg(null);
                TrialSpawners.finishSpawn(mob, entityTag);
            }
            mob.func_110163_bv();
            if (spawnData.hasKey("equipment", 10)) {
                TrialSpawners.equip(mob, spawnData.getCompoundTag("equipment"), random);
            }
        }
        if (!this.worldObj.spawnEntityInWorld(entity)) {
            return null;
        }
        int flame = this.isOminous ? FLAME_OMINOUS : FLAME_NORMAL;
        this.worldObj.playAuxSFX(SPAWN_PARTICLES, this.xCoord, this.yCoord, this.zCoord, flame);
        this.worldObj.playAuxSFX(SPAWN_MOB, bx, by, bz, flame);
        Vibrations.emit(this.worldObj, x, y, z, 14, entity);
        this.found.put(entity.getUniqueID(), entity);
        return entity.getUniqueID();
    }

    /** A trial spawner's spawn rules: monsters need non-peaceful, others use their own 1.7.10 rules. */
    private static boolean checkSpawnRules(Entity entity) {
        if (entity instanceof IMob || !(entity instanceof EntityLiving)) {
            return true;
        }
        return ((EntityLiving) entity).getCanSpawnHere();
    }

    /** SpawnData.CustomSpawnRules.isValidPosition: the block and sky light in their ranges. */
    private boolean customRulesHold(NBTTagCompound rules, int x, int y, int z) {
        return inRange(rules, "block_light_limit", this.worldObj.getSavedLightValue(EnumSkyBlock.Block, x, y, z))
            && inRange(rules, "sky_light_limit", this.worldObj.getSavedLightValue(EnumSkyBlock.Sky, x, y, z));
    }

    private static boolean inRange(NBTTagCompound rules, String key, int value) {
        if (!rules.hasKey(key)) {
            return true;
        }
        if (rules.hasKey(key, 10)) {
            NBTTagCompound r = rules.getCompoundTag(key);
            return value >= r.getInteger("min_inclusive") && value <= r.getInteger("max_inclusive");
        }
        if (rules.hasKey(key, 11)) {
            int[] r = rules.getIntArray(key);
            return r.length < 2 || value >= r[0] && value <= r[1];
        }
        int v = rules.getInteger(key);
        return value >= v && value <= v;
    }

    /** Shoots the loot table's items out of its top. */
    private void ejectReward(String table) {
        List<ItemStack> drops = TrialSpawners.roll(table, this.worldObj.rand);
        if (drops.isEmpty()) {
            return;
        }
        Random random = this.worldObj.rand;
        for (ItemStack item : drops) {
            EntityItem e = new EntityItem(
                this.worldObj,
                this.xCoord + 0.5D,
                this.yCoord + 1.2D - 0.125D,
                this.zCoord + 0.5D,
                item);
            double spread = 0.0172275D * 2;
            e.motionX = spread * (random.nextDouble() - random.nextDouble());
            e.motionY = 0.2D + spread * (random.nextDouble() - random.nextDouble());
            e.motionZ = spread * (random.nextDouble() - random.nextDouble());
            this.worldObj.spawnEntityInWorld(e);
        }
        this.worldObj.playAuxSFX(EJECT_ITEM, this.xCoord, this.yCoord, this.zCoord, 0);
    }

    // ------------------------------------------------------------------ ominous item spawners

    /** TrialSpawnerState.spawnOminousOminousItemSpawner: one of its dropped items over a player or mob, in time. */
    private void spawnOminousItemSpawner() {
        List<Weighted<ItemStack>> items = getDispensingItems();
        ItemStack item = TrialSpawners.pick(items, this.worldObj.rand);
        if (item == null || time() < this.cooldownEndsAt) {
            return;
        }
        double[] pos = positionToSpawnSpawner();
        if (pos == null) {
            return;
        }
        EntityOminousItemSpawner spawner = EntityOminousItemSpawner.create(this.worldObj, item.copy());
        spawner.setPosition(pos[0], pos[1], pos[2]);
        this.worldObj.spawnEntityInWorld(spawner);
        Random r = this.worldObj.rand;
        float pitch = (r.nextFloat() - r.nextFloat()) * 0.2F + 1.0F;
        this.worldObj.playSoundEffect(
            MathHelper.floor_double(pos[0]) + 0.5D,
            MathHelper.floor_double(pos[1]) + 0.5D,
            MathHelper.floor_double(pos[2]) + 0.5D,
            FutureOld.MOD_ID + ":block.trial_spawner.spawn_item_begin",
            1.0F,
            pitch);
        this.cooldownEndsAt = time() + TICKS_BETWEEN_ITEM_SPAWNERS;
    }

    /** The ominous config's items to drop, rolled once by a seed of the world and its place. */
    private List<Weighted<ItemStack>> getDispensingItems() {
        if (this.dispensing != null) {
            return this.dispensing;
        }
        long lx = MathHelper.floor_float(this.xCoord / 30.0F);
        long ly = MathHelper.floor_float(this.yCoord / 20.0F);
        long lz = MathHelper.floor_float(this.zCoord / 30.0F);
        long low = (lx & 0x3FFFFFFL) << 38 | (lz & 0x3FFFFFFL) << 12 | ly & 0xFFFL;
        Random random = new Random(this.worldObj.getSeed() + low);
        List<Weighted<ItemStack>> out = new ArrayList<>();
        for (ItemStack drop : TrialSpawners.roll(activeConfig().itemsToDropWhenOminous, random)) {
            ItemStack one = drop.copy();
            one.stackSize = 1;
            out.add(new Weighted<>(one, drop.stackSize));
        }
        this.dispensing = out;
        return out;
    }

    /** calculatePositionToSpawnSpawner: over one of its mobs or players (as detect) in range, at random. */
    private double[] positionToSpawnSpawner() {
        double cx = this.xCoord + 0.5D, cy = this.yCoord + 0.5D, cz = this.zCoord + 0.5D;
        double r2 = (double) this.requiredPlayerRange * this.requiredPlayerRange;
        List<Entity> players = new ArrayList<>();
        for (UUID id : this.detectedPlayers) {
            EntityPlayer p = this.worldObj.func_152378_a(id);
            if (p != null && !com.futureold.spectator.Spectators.creativeOrSpectator(p)
                && p.isEntityAlive()
                && p.getDistanceSq(cx, cy, cz) <= r2) {
                players.add(p);
            }
        }
        if (players.isEmpty()) {
            return null;
        }
        Random random = this.worldObj.rand;
        List<Entity> eligible;
        if (random.nextBoolean()) {
            eligible = new ArrayList<>();
            for (UUID id : this.currentMobs) {
                Entity e = entity(id);
                if (e != null && e.isEntityAlive() && e.getDistanceSq(cx, cy, cz) <= r2) {
                    eligible.add(e);
                }
            }
        } else {
            eligible = players;
        }
        if (eligible.isEmpty()) {
            return null;
        }
        Entity e = eligible.size() == 1 ? eligible.get(0) : eligible.get(random.nextInt(eligible.size()));
        return positionAbove(e);
    }

    /** Point 2 to 5 blocks above the entity's head, or under the first block in the way. */
    private double[] positionAbove(Entity e) {
        double top = e.posY + e.height + 2.0F + this.worldObj.rand.nextInt(4);
        MovingObjectPosition hit = this.worldObj.func_147447_a(
            Vec3.createVectorHelper(e.posX, e.posY, e.posZ),
            Vec3.createVectorHelper(e.posX, top, e.posZ),
            false,
            true,
            false);
        int hx, hy, hz;
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            hx = hit.blockX;
            hy = hit.blockY;
            hz = hit.blockZ;
        } else {
            hx = MathHelper.floor_double(e.posX);
            hy = MathHelper.floor_double(top);
            hz = MathHelper.floor_double(e.posZ);
        }
        int dy = hy - 1;
        Block below = this.worldObj.getBlock(hx, dy, hz);
        if (below.getCollisionBoundingBoxFromPool(this.worldObj, hx, dy, hz) != null) {
            return null;
        }
        return new double[] { hx + 0.5D, dy + 0.5D, hz + 0.5D };
    }

    // ------------------------------------------------------------------ the client

    private void tickClient() {
        State state = getState();
        boolean ominous = metaOminous();
        emitParticles(state, ominous);
        if (state.hasSpinningMob()) {
            double spawnDelay = Math.max(0L, this.nextMobSpawnsAt - time());
            this.oSpin = this.spin;
            this.spin = (this.spin + state.spinningMobSpeed / (spawnDelay + 200.0D)) % 360.0D;
        }
        Random random = this.worldObj.rand;
        if (state.capableOfSpawning && random.nextFloat() <= SPAWNING_AMBIENT_SOUND_CHANCE) {
            this.worldObj.playSound(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block.trial_spawner." + (ominous ? "ambient_ominous" : "ambient"),
                random.nextFloat() * 0.25F + 0.75F,
                random.nextFloat() + 0.5F,
                false);
        }
    }

    /** TrialSpawnerState.ParticleEmission. */
    private void emitParticles(State state, boolean ominous) {
        Random random = this.worldObj.rand;
        double cx = this.xCoord + 0.5D, cy = this.yCoord + 0.5D, cz = this.zCoord + 0.5D;
        switch (state.emission) {
            case 1:
                if (random.nextInt(2) == 0) {
                    double[] v = offsetRandom(random, cx, cy, cz, 0.9F);
                    FutureOld.proxy.trialParticle(this.worldObj, ominous ? SOUL_FIRE_FLAME : SMALL_FLAME, v[0], v[1], v[2], 0.0D, 0.0D, 0.0D);
                }
                break;
            case 2: {
                double[] v = offsetRandom(random, cx, cy, cz, 1.0F);
                this.worldObj.spawnParticle("smoke", v[0], v[1], v[2], 0.0D, 0.0D, 0.0D);
                if (ominous) {
                    FutureOld.proxy.trialParticle(this.worldObj, SOUL_FIRE_FLAME, v[0], v[1], v[2], 0.0D, 0.0D, 0.0D);
                } else {
                    this.worldObj.spawnParticle("flame", v[0], v[1], v[2], 0.0D, 0.0D, 0.0D);
                }
                break;
            }
            case 3: {
                double[] v = offsetRandom(random, cx, cy, cz, 0.9F);
                if (random.nextInt(3) == 0) {
                    this.worldObj.spawnParticle("smoke", v[0], v[1], v[2], 0.0D, 0.0D, 0.0D);
                }
                if (time() % 20L == 0L) {
                    int count = random.nextInt(4) + 20;
                    for (int i = 0; i < count; i++) {
                        this.worldObj.spawnParticle("smoke", cx, cy + 0.5D, cz, 0.0D, 0.0D, 0.0D);
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    /** Vec3.offsetRandom. */
    private static double[] offsetRandom(Random random, double x, double y, double z, float spread) {
        return new double[] { x + (random.nextFloat() - 0.5F) * spread, y + (random.nextFloat() - 0.5F) * spread,
            z + (random.nextFloat() - 0.5F) * spread };
    }

    // ------------------------------------------------------------------ spawn eggs

    /** overrideEntityToSpawn: both configs spawning only it, its data reset, inactive. */
    public void overrideEntityToSpawn(NBTTagCompound entity) {
        reset();
        this.normal = this.normal.withSpawning((NBTTagCompound) entity.copy());
        this.normalName = null;
        this.ominous = this.ominous.withSpawning((NBTTagCompound) entity.copy());
        this.ominousName = null;
        setState(State.INACTIVE);
        markUpdated();
    }

    /** Sets its configs by 26.3 trial_spawner names; an unknown name leaves the config as it is. */
    public void setConfigs(String normalName, String ominousName) {
        Config n = TrialSpawners.named(normalName);
        if (n != null) {
            this.normal = n;
            this.normalName = normalName;
        }
        Config o = TrialSpawners.named(ominousName);
        if (o != null) {
            this.ominous = o;
            this.ominousName = ominousName;
        }
        reset();
        markUpdated();
    }

    // ------------------------------------------------------------------ NBT

    static NBTTagList uuids(Set<UUID> set) {
        NBTTagList l = new NBTTagList();
        for (UUID id : set) {
            long m = id.getMostSignificantBits(), lo = id.getLeastSignificantBits();
            l.appendTag(new NBTTagIntArray(new int[] { (int) (m >> 32), (int) m, (int) (lo >> 32), (int) lo }));
        }
        return l;
    }

    static void readUuids(NBTTagList l, Set<UUID> set) {
        set.clear();
        for (int i = 0; i < l.tagCount(); i++) {
            int[] a = l.func_150306_c(i);
            if (a.length == 4) {
                set.add(
                    new UUID(
                        (long) a[0] << 32 | a[1] & 0xFFFFFFFFL,
                        (long) a[2] << 32 | a[3] & 0xFFFFFFFFL));
            }
        }
    }

    private static Config readConfig(NBTTagCompound tag, String key, String[] name) {
        if (tag.hasKey(key, 8)) {
            Config c = TrialSpawners.named(tag.getString(key));
            if (c != null) {
                name[0] = tag.getString(key);
                return c;
            }
        } else if (tag.hasKey(key, 10)) {
            return Config.fromNBT(tag.getCompoundTag(key));
        }
        return Config.DEFAULT;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readUuids(tag.getTagList("registered_players", 11), this.detectedPlayers);
        readUuids(tag.getTagList("current_mobs", 11), this.currentMobs);
        this.cooldownEndsAt = tag.getLong("cooldown_ends_at");
        this.nextMobSpawnsAt = tag.getLong("next_mob_spawns_at");
        this.totalMobsSpawned = Math.max(0, tag.getInteger("total_mobs_spawned"));
        this.nextSpawnData = tag.hasKey("spawn_data", 10) ? tag.getCompoundTag("spawn_data") : null;
        this.ejectingLootTable = tag.hasKey("ejecting_loot_table", 8) ? tag.getString("ejecting_loot_table") : null;
        String[] name = new String[1];
        this.normal = readConfig(tag, "normal_config", name);
        this.normalName = name[0];
        name[0] = null;
        this.ominous = readConfig(tag, "ominous_config", name);
        this.ominousName = name[0];
        this.targetCooldownLength = tag.hasKey("target_cooldown_length") ? Math.max(0, tag.getInteger("target_cooldown_length"))
            : DEFAULT_TARGET_COOLDOWN_LENGTH;
        this.requiredPlayerRange = tag.hasKey("required_player_range")
            ? MathHelper.clamp_int(tag.getInteger("required_player_range"), 1, 128)
            : DEFAULT_PLAYER_SCAN_RANGE;
        this.displayEntity = null;
        this.dispensing = null;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("registered_players", uuids(this.detectedPlayers));
        tag.setTag("current_mobs", uuids(this.currentMobs));
        tag.setLong("cooldown_ends_at", this.cooldownEndsAt);
        tag.setLong("next_mob_spawns_at", this.nextMobSpawnsAt);
        tag.setInteger("total_mobs_spawned", this.totalMobsSpawned);
        if (this.nextSpawnData != null) {
            tag.setTag("spawn_data", this.nextSpawnData.copy());
        }
        if (this.ejectingLootTable != null) {
            tag.setString("ejecting_loot_table", this.ejectingLootTable);
        }
        if (this.normalName != null) {
            tag.setString("normal_config", this.normalName);
        } else {
            tag.setTag("normal_config", this.normal.toNBT());
        }
        if (this.ominousName != null) {
            tag.setString("ominous_config", this.ominousName);
        } else {
            tag.setTag("ominous_config", this.ominous.toNBT());
        }
        tag.setInteger("target_cooldown_length", this.targetCooldownLength);
        tag.setInteger("required_player_range", this.requiredPlayerRange);
    }

    /** getUpdateTag: when active, when the next mob comes; the next spawn data (the spinning mob). */
    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        if (getState() == State.ACTIVE) {
            tag.setLong("next_mob_spawns_at", this.nextMobSpawnsAt);
        }
        if (this.nextSpawnData != null) {
            tag.setTag("spawn_data", this.nextSpawnData);
        }
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound tag = packet.func_148857_g();
        this.nextMobSpawnsAt = tag.getLong("next_mob_spawns_at");
        NBTTagCompound data = tag.hasKey("spawn_data", 10) ? tag.getCompoundTag("spawn_data") : null;
        String was = this.nextSpawnData == null ? "" : this.nextSpawnData.getCompoundTag("entity")
            .toString();
        String now = data == null ? "" : data.getCompoundTag("entity")
            .toString();
        if (!was.equals(now)) {
            this.displayEntity = null;
        }
        this.nextSpawnData = data;
    }

    /** The whole block is drawn; the spinning mob over it reaches out of it. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(this.xCoord - 1, this.yCoord, this.zCoord - 1, this.xCoord + 2, this.yCoord + 2,
            this.zCoord + 2);
    }
}
