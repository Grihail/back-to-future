package com.futureold.entity.spawn;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.IExtendedEntityProperties;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.futureold.compat.Height;
import com.futureold.entity.EntityModRaider;
import com.futureold.entity.EntityWanderingTrader;
import com.futureold.entity.Monsters;
import com.futureold.entity.Pois;
import com.futureold.mixins.early.AccessorWorld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Overworld custom spawners: phantoms, patrols, village sieges, wandering traders. */
public final class CustomSpawners26 {

    public static final String SPAWN_PHANTOMS = "doInsomnia";
    public static final String SPAWN_PATROLS = "doPatrolSpawning";
    public static final String SPAWN_WANDERING_TRADERS = "doTraderSpawning";

    private static final Map<World, State> STATES = new WeakHashMap<>();

    /** Where these run: the server's overworld (not ExtendedHeight's cubic world). */
    public static boolean runsIn(World world) {
        return world instanceof WorldServer && !world.isRemote && world.provider.dimensionId == 0 && !Height.isCubic(world);
    }

    private static final class State {

        int phantomTick;
        int patrolTick;
        boolean hasSetupSiege;
        boolean siegeTonight;
        int zombiesToSpawn;
        int nextSpawnTime;
        int spawnX, spawnY, spawnZ;
        final Random traderRandom = new Random();
        int traderTickDelay = 1200;
        TraderData traderData;
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !runsIn(event.world)) {
            return;
        }
        WorldServer world = (WorldServer) event.world;
        if (!world.getGameRules()
            .getGameRuleBooleanValue("doMobSpawning")) {
            return;
        }
        State s = STATES.computeIfAbsent(world, w -> new State());
        boolean spawnEnemies = ((AccessorWorld) world).futureold$spawnHostileMobs();
        phantoms(world, s, spawnEnemies);
        patrols(world, s, spawnEnemies);
        siege(world, s, spawnEnemies);
        traders(world, s);
    }

    /** The game rules, on unless set. */
    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        GameRules rules = event.world.getGameRules();
        for (String rule : new String[] { SPAWN_PHANTOMS, SPAWN_PATROLS, SPAWN_WANDERING_TRADERS }) {
            if (!rules.hasRule(rule)) {
                rules.addGameRule(rule, "true");
            }
        }
    }

    private static boolean rule(World world, String rule) {
        GameRules rules = world.getGameRules();
        return !rules.hasRule(rule) || rules.getGameRuleBooleanValue(rule);
    }

    /** Level.isBrightOutside: a dimension with a day and the sky darkened by less than 4. */
    private static boolean isBrightOutside(World world) {
        return !world.provider.hasNoSky && world.skylightSubtracted < 4;
    }

    /** Whether a place is near a village. */
    public static boolean isCloseToVillage(World world, int x, int y, int z) {
        if (Pois.sectionsToVillage(world, x >> 4, y >> 4, z >> 4) <= 2) {
            return true;
        }
        if (world.villageCollectionObj == null) {
            return false;
        }
        net.minecraft.village.Village v = world.villageCollectionObj.findNearestVillage(x, y, z, 32);
        return v != null && v.getNumVillagers() > 0;
    }

    @SuppressWarnings("unchecked")
    private static List<EntityPlayer> players(World world) {
        return world.playerEntities;
    }

    // ------------------------------------------------------------------ PhantomSpawner

    private static void phantoms(WorldServer world, State s, boolean spawnEnemies) {
        if (!spawnEnemies || !rule(world, SPAWN_PHANTOMS)) {
            return;
        }
        Random random = world.rand;
        if (--s.phantomTick > 0) {
            return;
        }
        s.phantomTick += (60 + random.nextInt(60)) * 20;
        boolean skyLight = !world.provider.hasNoSky;
        if (world.skylightSubtracted < 5 && skyLight) {
            return;
        }
        MobTypes26.Type type = MobTypes26.get("phantom");
        for (EntityPlayer player : players(world)) {
            int px = MathHelper.floor_double(player.posX), py = MathHelper.floor_double(player.posY), pz = MathHelper.floor_double(player.posZ);
            if (com.futureold.spectator.Spectators.is(player)) {
                continue;
            }
            if (skyLight && (py < Dimensions.seaLevel(world) || !world.canBlockSeeTheSky(px, py, pz))) {
                continue;
            }
            float difficulty = Monsters.effectiveDifficulty(world, px, pz);
            if (!(difficulty > random.nextFloat() * 3.0F)) {
                continue;
            }
            int value = Math.max(1, Rest.of(player).ticks);
            if (random.nextInt(value) < 72000) {
                continue;
            }
            int x = px - 10 + random.nextInt(21);
            int y = py + 20 + random.nextInt(15);
            int z = pz - 10 + random.nextInt(21);
            if (!MobTypes26.isValidEmptySpawnBlock(world, x, y, z, type)) {
                continue;
            }
            int groupSize = 1 + random.nextInt(world.difficultySetting.getDifficultyId() + 1);
            net.minecraft.entity.IEntityLivingData groupData = null;
            for (int i = 0; i < groupSize; i++) {
                EntityLiving phantom = MobTypes26.create("phantom", world);
                if (phantom != null) {
                    phantom.setLocationAndAngles(x + 0.5D, y, z + 0.5D, 0.0F, 0.0F);
                    groupData = phantom.onSpawnWithEgg(groupData);
                    MobTypes26.finish("phantom", phantom);
                    world.spawnEntityInWorld(phantom);
                }
            }
        }
    }

    // ------------------------------------------------------------------ PatrolSpawner

    private static void patrols(WorldServer world, State s, boolean spawnEnemies) {
        if (!spawnEnemies || !rule(world, SPAWN_PATROLS)) {
            return;
        }
        Random random = world.rand;
        if (--s.patrolTick > 0) {
            return;
        }
        s.patrolTick += 12000 + random.nextInt(1200);
        if (!isBrightOutside(world) || random.nextInt(5) != 0) {
            return;
        }
        List<EntityPlayer> players = players(world);
        if (players.isEmpty()) {
            return;
        }
        EntityPlayer player = players.get(random.nextInt(players.size()));
        if (com.futureold.spectator.Spectators.is(player)) {
            return;
        }
        int px = MathHelper.floor_double(player.posX), py = MathHelper.floor_double(player.posY), pz = MathHelper.floor_double(player.posZ);
        if (isCloseToVillage(world, px, py, pz)) {
            return;
        }
        int x = px + (24 + random.nextInt(24)) * (random.nextBoolean() ? -1 : 1);
        int z = pz + (24 + random.nextInt(24)) * (random.nextBoolean() ? -1 : 1);
        if (!hasChunksAt(world, x - 10, z - 10, x + 10, z + 10)) {
            return;
        }
        // can_pillager_patrol_spawn: false only in mushroom fields
        if ("minecraft:mushroom_fields".equals(com.futureold.advancement.Biomes26.name(world, x, py, z))) {
            return;
        }
        int groupSize = (int) Math.ceil(Monsters.effectiveDifficulty(world, x, z)) + 1;
        for (int i = 0; i < groupSize; i++) {
            int y = NaturalSpawner26.motionBlocking(world, x, z, false);
            boolean spawned = spawnPatrolMember(world, x, y, z, i == 0);
            if (i == 0 && !spawned) {
                break;
            }
            x += random.nextInt(5) - random.nextInt(5);
            z += random.nextInt(5) - random.nextInt(5);
        }
    }

    private static boolean spawnPatrolMember(World world, int x, int y, int z, boolean isLeader) {
        if (!MobTypes26.isValidEmptySpawnBlock(world, x, y, z, MobTypes26.get("pillager"))) {
            return false;
        }
        EntityLiving mob = MobTypes26.create("pillager", world);
        return mob instanceof EntityModRaider && EntityModRaider.spawnPatrolMember((EntityModRaider) mob, world, x, y, z, isLeader);
    }

    private static boolean hasChunksAt(WorldServer world, int x0, int z0, int x1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!world.theChunkProviderServer.chunkExists(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ VillageSiege

    private static void siege(WorldServer world, State s, boolean spawnEnemies) {
        if (isBrightOutside(world) || !spawnEnemies) {
            s.siegeTonight = false;
            s.hasSetupSiege = false;
            return;
        }
        // the overworld clock's time marker roll_village_siege: 18000 of the day
        if (!world.provider.hasNoSky && world.getWorldTime() % 24000L == 18000L) {
            s.siegeTonight = world.rand.nextInt(10) == 0;
        }
        if (!s.siegeTonight) {
            return;
        }
        if (!s.hasSetupSiege) {
            if (!tryToSetupSiege(world, s)) {
                return;
            }
            s.hasSetupSiege = true;
        }
        if (s.nextSpawnTime > 0) {
            s.nextSpawnTime--;
        } else {
            s.nextSpawnTime = 2;
            if (s.zombiesToSpawn > 0) {
                trySpawnZombie(world, s);
                s.zombiesToSpawn--;
            } else {
                s.siegeTonight = false;
            }
        }
    }

    private static boolean tryToSetupSiege(WorldServer world, State s) {
        Random random = world.rand;
        for (EntityPlayer player : players(world)) {
            int px = MathHelper.floor_double(player.posX), py = MathHelper.floor_double(player.posY), pz = MathHelper.floor_double(player.posZ);
            if (!com.futureold.spectator.Spectators.is(player)
                && com.futureold.entity.Raids.isVillage(world, px, py, pz)
                && !BiomeSpawns26.biomeTag(world, px, py, pz, "without_zombie_sieges")) {
                for (int i = 0; i < 10; i++) {
                    float angle = random.nextFloat() * (float) (Math.PI * 2);
                    s.spawnX = px + MathHelper.floor_float(MathHelper.cos(angle) * 32.0F);
                    s.spawnY = py;
                    s.spawnZ = pz + MathHelper.floor_float(MathHelper.sin(angle) * 32.0F);
                    if (findRandomSpawnPos(world, s.spawnX, s.spawnZ) != null) {
                        s.nextSpawnTime = 0;
                        s.zombiesToSpawn = 20;
                        break;
                    }
                }
                return true;
            }
        }
        return false;
    }

    private static void trySpawnZombie(WorldServer world, State s) {
        int[] at = findRandomSpawnPos(world, s.spawnX, s.spawnZ);
        if (at == null) {
            return;
        }
        EntityLiving zombie = MobTypes26.create("zombie", world);
        if (zombie == null) {
            return;
        }
        zombie.setLocationAndAngles(at[0] + 0.5D, at[1], at[2] + 0.5D, world.rand.nextFloat() * 360.0F, 0.0F);
        zombie.onSpawnWithEgg(null);
        MobTypes26.finish("zombie", zombie);
        world.spawnEntityInWorld(zombie);
    }

    private static int[] findRandomSpawnPos(WorldServer world, int px, int pz) {
        Random random = world.rand;
        MobTypes26.Type zombie = MobTypes26.get("zombie");
        for (int i = 0; i < 10; i++) {
            int x = px + random.nextInt(16) - 8;
            int z = pz + random.nextInt(16) - 8;
            int y = NaturalSpawner26.worldSurface(world, x, z);
            if (com.futureold.entity.Raids.isVillage(world, x, y, z) && zombie.checkSpawnRules(world, x, y, z, random)) {
                return new int[] { x, y, z };
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ WanderingTraderSpawner

    private static void traders(WorldServer world, State s) {
        if (!rule(world, SPAWN_WANDERING_TRADERS) || --s.traderTickDelay > 0) {
            return;
        }
        s.traderTickDelay = 1200;
        TraderData data = traderData(world, s);
        int spawnDelay = data.spawnDelay - 1200;
        data.set(spawnDelay, data.spawnChance);
        if (spawnDelay > 0) {
            return;
        }
        int chance = data.spawnChance;
        data.set(24000, Math.max(25, Math.min(75, chance + 25)));
        if (s.traderRandom.nextInt(100) <= chance && spawnTrader(world, s.traderRandom)) {
            data.set(24000, 25);
        }
    }

    private static TraderData traderData(WorldServer world, State s) {
        if (s.traderData == null) {
            TraderData d = (TraderData) world.perWorldStorage.loadData(TraderData.class, TraderData.NAME);
            if (d == null) {
                d = new TraderData(TraderData.NAME);
                world.perWorldStorage.setData(TraderData.NAME, d);
            }
            s.traderData = d;
        }
        return s.traderData;
    }

    private static boolean spawnTrader(WorldServer world, Random random) {
        List<EntityPlayer> players = players(world);
        if (players.isEmpty()) {
            return true;
        }
        EntityPlayer player = players.get(world.rand.nextInt(players.size()));
        if (random.nextInt(10) != 0) {
            return false;
        }
        int px = MathHelper.floor_double(player.posX), py = MathHelper.floor_double(player.posY), pz = MathHelper.floor_double(player.posZ);
        Pois.Poi meeting = Pois.find(world, px, py, pz, 48, t -> t == Pois.MEETING, p -> true, Pois.Occupancy.ANY);
        int rx = meeting != null ? meeting.x : px, ry = meeting != null ? meeting.y : py, rz = meeting != null ? meeting.z : pz;
        int[] at = findSpawnPositionNear(world, random, rx, rz, 48);
        if (at == null || !hasEnoughSpace(world, at[0], at[1], at[2])) {
            return false;
        }
        if (BiomeSpawns26.biomeTag(world, at[0], at[1], at[2], "without_wandering_trader_spawns")) {
            return false;
        }
        EntityLiving trader = spawnAt(world, "wandering_trader", at);
        if (!(trader instanceof EntityWanderingTrader)) {
            return false;
        }
        for (int i = 0; i < 2; i++) {
            int[] la = findSpawnPositionNear(world, random, MathHelper.floor_double(trader.posX), MathHelper.floor_double(trader.posZ), 4);
            if (la != null) {
                EntityLiving llama = spawnAt(world, "trader_llama", la);
                if (llama != null) {
                    llama.setLeashedToEntity(trader, true);
                }
            }
        }
        EntityWanderingTrader t = (EntityWanderingTrader) trader;
        t.setDespawnDelay(48000);
        t.setWanderTarget(rx, ry, rz);
        ((EntityCreature) t).setHomeArea(rx, ry, rz, 16);
        return true;
    }

    /** EntityType.spawn: a new mob at the bottom middle of a block, turned at random, finalized and in the world. */
    private static EntityLiving spawnAt(World world, String id, int[] at) {
        EntityLiving mob = MobTypes26.create(id, world);
        if (mob == null) {
            return null;
        }
        mob.setLocationAndAngles(at[0] + 0.5D, at[1], at[2] + 0.5D, MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F), 0.0F);
        mob.rotationYawHead = mob.rotationYaw;
        mob.renderYawOffset = mob.rotationYaw;
        mob.onSpawnWithEgg(null);
        MobTypes26.finish(id, mob);
        world.spawnEntityInWorld(mob);
        return mob;
    }

    /** findSpawnPositionNear: 10 tries on the wandering trader's heightmap and placement. */
    private static int[] findSpawnPositionNear(World world, Random random, int rx, int rz, int radius) {
        MobTypes26.Type type = MobTypes26.get("wandering_trader");
        for (int i = 0; i < 10; i++) {
            int x = rx + random.nextInt(radius * 2) - radius;
            int z = rz + random.nextInt(radius * 2) - radius;
            int y = NaturalSpawner26.motionBlocking(world, x, z, false);
            if (MobTypes26.isSpawnPositionOk(type, world, x, y, z)) {
                return new int[] { x, y, z };
            }
        }
        return null;
    }

    /** hasEnoughSpace: nothing to collide with in the 2x3x2 from the place. */
    private static boolean hasEnoughSpace(World world, int x, int y, int z) {
        for (int dx = 0; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = 0; dz <= 1; dz++) {
                    if (world.getBlock(x + dx, y + dy, z + dz)
                        .getCollisionBoundingBoxFromPool(world, x + dx, y + dy, z + dz) != null) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** WanderingTraderData: the delay to the next roll and its chance. */
    public static final class TraderData extends WorldSavedData {

        static final String NAME = "wandering_trader";
        int spawnDelay = 24000;
        int spawnChance = 25;

        public TraderData(String name) {
            super(name);
        }

        void set(int delay, int chance) {
            if (delay != this.spawnDelay || chance != this.spawnChance) {
                this.spawnDelay = delay;
                this.spawnChance = chance;
                markDirty();
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            this.spawnDelay = tag.hasKey("spawn_delay") ? tag.getInteger("spawn_delay") : 24000;
            this.spawnChance = tag.hasKey("spawn_chance") ? tag.getInteger("spawn_chance") : 25;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            tag.setInteger("spawn_delay", this.spawnDelay);
            tag.setInteger("spawn_chance", this.spawnChance);
        }
    }

    // ------------------------------------------------------------------ TIME_SINCE_REST

    /** A player's time since rest: grows while awake, reset by sleep and death. */
    public static final class Rest implements IExtendedEntityProperties {

        private static final String KEY = "futureold:time_since_rest";
        int ticks;

        public static Rest of(EntityPlayer player) {
            Rest r = (Rest) player.getExtendedProperties(KEY);
            if (r == null) {
                r = new Rest();
                player.registerExtendedProperties(KEY, r);
            }
            return r;
        }

        @Override
        public void saveNBTData(NBTTagCompound tag) {
            tag.setInteger(KEY, this.ticks);
        }

        @Override
        public void loadNBTData(NBTTagCompound tag) {
            this.ticks = tag.getInteger(KEY);
        }

        @Override
        public void init(Entity entity, World world) {}

        public static final class Events {

            @SubscribeEvent
            public void onConstruct(EntityEvent.EntityConstructing event) {
                if (event.entity instanceof EntityPlayer) {
                    event.entity.registerExtendedProperties(KEY, new Rest());
                }
            }

            @SubscribeEvent
            public void onClone(PlayerEvent.Clone event) {
                if (!event.wasDeath) {
                    of(event.entityPlayer).ticks = of(event.original).ticks;
                }
            }

            @SubscribeEvent
            public void onPlayerTick(TickEvent.PlayerTickEvent event) {
                EntityPlayer p = event.player;
                if (event.phase == TickEvent.Phase.START && !p.worldObj.isRemote) {
                    Rest r = of(p);
                    if (p.isPlayerSleeping()) {
                        r.ticks = 0;
                    } else if (p.isEntityAlive() && r.ticks < Integer.MAX_VALUE) {
                        r.ticks++;
                    }
                }
            }
        }
    }
}
