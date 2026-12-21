package com.futureold.entity.spawn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.SpawnerAnimals;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.futureold.compat.Height;
import com.futureold.entity.EntityTags;
import com.futureold.mixins.early.AccessorEntityLiving;
import com.futureold.mixins.early.AccessorWorld;
import com.futureold.worldgen.platform.ChunkProvider26;
import com.futureold.worldgen.world.entity.MobCategory;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** 26.3 natural spawning: mob caps, packs and chunk-generation spawns, replacing 1.7.10's. */
public final class NaturalSpawner26 {

    private static final int MAGIC_NUMBER = 17 * 17;
    private static final int SPAWN_DISTANCE_CHUNK = 8;
    /** Whether this pass is spawning now (Forge's events it fires are its own, not SpawnerAnimals'). */
    private static boolean inPass;

    /** Where this pass is the world's natural spawning. */
    public static boolean runsIn(World world) {
        if (world == null || world.isRemote || !(world instanceof WorldServer) || Height.isCubic(world)) {
            return false;
        }
        int dim = world.provider.dimensionId;
        return dim == 0 || dim == -1 || dim == 1 || provider26(world) != null;
    }

    static ChunkProvider26 provider26(World world) {
        return ChunkProvider26.of(world);
    }

    /** 1.7.10's creature type of a category, or null (axolotls and the like are 26.3's). */
    static EnumCreatureType creatureType(MobCategory category) {
        switch (category) {
            case MONSTER:
                return EnumCreatureType.monster;
            case CREATURE:
                return EnumCreatureType.creature;
            case AMBIENT:
                return EnumCreatureType.ambient;
            case WATER_CREATURE:
                return EnumCreatureType.waterCreature;
            default:
                return null;
        }
    }

    static MobCategory categoryOf(EnumCreatureType type) {
        // not a switch: Forge's EnumHelper may add types the switch's table has not
        return type == EnumCreatureType.monster ? MobCategory.MONSTER
            : type == EnumCreatureType.creature ? MobCategory.CREATURE
                : type == EnumCreatureType.ambient ? MobCategory.AMBIENT
                    : type == EnumCreatureType.waterCreature ? MobCategory.WATER_CREATURE : MobCategory.MISC;
    }

    // ------------------------------------------------------------------ the tick

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !runsIn(event.world)) {
            return;
        }
        WorldServer world = (WorldServer) event.world;
        if (world.playerEntities.isEmpty()) {
            return;
        }
        inPass = true;
        try {
            tick(world);
        } finally {
            inPass = false;
        }
    }

    private static void tick(WorldServer world) {
        List<EntityPlayer> players = new ArrayList<>();
        for (Object o : world.playerEntities) {
            // playerIsCloseEnoughForSpawning: no spectators
            if (!com.futureold.spectator.Spectators.is((EntityPlayer) o)) {
                players.add((EntityPlayer) o);
            }
        }
        if (players.isEmpty()) {
            return;
        }
        // DistanceManager's natural spawn chunks: within 8 of a player
        Set<Long> near = new HashSet<>();
        for (EntityPlayer p : players) {
            int px = MathHelper.floor_double(p.posX) >> 4, pz = MathHelper.floor_double(p.posZ) >> 4;
            for (int dx = -SPAWN_DISTANCE_CHUNK; dx <= SPAWN_DISTANCE_CHUNK; dx++) {
                for (int dz = -SPAWN_DISTANCE_CHUNK; dz <= SPAWN_DISTANCE_CHUNK; dz++) {
                    near.add(key(px + dx, pz + dz));
                }
            }
        }
        SpawnState state = new SpawnState(world, near.size(), players);
        List<MobCategory> categories;
        if (world.getGameRules()
            .getGameRuleBooleanValue("doMobSpawning")) {
            boolean spawnEnemies = ((AccessorWorld) world).futureold$spawnHostileMobs();
            boolean spawnPersistent = world.getTotalWorldTime() % 400L == 0L;
            categories = new ArrayList<>();
            for (MobCategory c : MobCategory.values()) {
                if (c != MobCategory.MISC && (spawnEnemies || c.isFriendly()) && (spawnPersistent || !c.isPersistent())
                    && state.canSpawnForCategoryGlobal(c)) {
                    categories.add(c);
                }
            }
        } else {
            return;
        }
        if (categories.isEmpty()) {
            return;
        }
        // ChunkMap.collectSpawningChunks: the ticking chunks with a player within 128 of their middle
        Set<ChunkCoordIntPair> active = ((AccessorWorld) world).futureold$activeChunkSet();
        List<Chunk> chunks = new ArrayList<>();
        for (ChunkCoordIntPair c : active) {
            if (world.theChunkProviderServer.chunkExists(c.chunkXPos, c.chunkZPos) && !state.playersNear(c.chunkXPos, c.chunkZPos)
                .isEmpty()) {
                chunks.add(world.getChunkFromChunkCoords(c.chunkXPos, c.chunkZPos));
            }
        }
        Collections.shuffle(chunks, world.rand);
        for (Chunk chunk : chunks) {
            for (MobCategory c : categories) {
                if (state.canSpawnForCategoryLocal(c, chunk.xPosition, chunk.zPosition)) {
                    spawnCategoryForChunk(c, world, chunk, state);
                }
            }
        }
    }

    static long key(int cx, int cz) {
        return (long) cx & 0xFFFFFFFFL | ((long) cz & 0xFFFFFFFFL) << 32;
    }

    /** The top of a column: one above its highest block not air (Heightmap.Types.WORLD_SURFACE). */
    public static int worldSurface(World world, int x, int z) {
        Chunk chunk = world.getChunkFromBlockCoords(x, z);
        int bottom = Height.minY(world);
        for (int y = Math.max(chunk.getTopFilledSegment() + 15, bottom); y >= bottom; y--) {
            if (world.getBlock(x, y, z)
                .getMaterial() != Material.air) {
                return y + 1;
            }
        }
        return bottom;
    }

    /** MOTION_BLOCKING (NO_LEAVES): one above the highest block that blocks motion or holds a fluid (not leaves). */
    static int motionBlocking(World world, int x, int z, boolean leaves) {
        Chunk chunk = world.getChunkFromBlockCoords(x, z);
        int bottom = Height.minY(world);
        for (int y = Math.max(chunk.getTopFilledSegment() + 15, bottom); y >= bottom; y--) {
            Block b = world.getBlock(x, y, z);
            Material m = b.getMaterial();
            if ((m.blocksMovement() || m.isLiquid() || com.futureold.waterlog.Waterlog.isWaterlogged(world, x, y, z))
                && (leaves || m != Material.leaves)) {
                return y + 1;
            }
        }
        return bottom;
    }

    private static void spawnCategoryForChunk(MobCategory category, WorldServer world, Chunk chunk, SpawnState state) {
        int x = (chunk.xPosition << 4) + world.rand.nextInt(16);
        int z = (chunk.zPosition << 4) + world.rand.nextInt(16);
        int bottom = Height.minY(world);
        int topEmptyY = worldSurface(world, x, z) + 1;
        int y = bottom + world.rand.nextInt(topEmptyY - bottom + 1);
        if (y >= bottom + 1) {
            spawnCategoryForPosition(category, world, chunk, x, y, z, state);
        }
    }

    private static void spawnCategoryForPosition(MobCategory category, WorldServer world, Chunk chunk, int x0, int y, int z0,
        SpawnState state) {
        if (world.getBlock(x0, y, z0)
            .isNormalCube()) {
            return;
        }
        Random random = world.rand;
        int clusterSize = 0;
        for (int groupCount = 0; groupCount < 3; groupCount++) {
            int x = x0, z = z0;
            BiomeSpawns26.Entry current = null;
            IEntityLivingData groupData = null;
            int max = MathHelper.ceiling_float_int(random.nextFloat() * 4.0F);
            int groupSize = 0;
            for (int ll = 0; ll < max; ll++) {
                x += random.nextInt(6) - random.nextInt(6);
                z += random.nextInt(6) - random.nextInt(6);
                double xx = x + 0.5D, zz = z + 0.5D;
                EntityPlayer nearest = world.getClosestPlayer(xx, y, zz, -1.0D);
                if (nearest == null) {
                    continue;
                }
                double distSqr = nearest.getDistanceSq(xx, y, zz);
                if (!isRightDistanceToPlayerAndSpawnPoint(world, chunk, x, y, z, distSqr)) {
                    continue;
                }
                if (current == null) {
                    current = getRandomSpawnMobAt(world, category, random, x, y, z);
                    if (current == null) {
                        break;
                    }
                    max = current.min + random.nextInt(current.max - current.min + 1);
                }
                MobTypes26.Type type = current.id != null ? MobTypes26.get(current.id) : null;
                if (!isValidSpawnPositionForType(world, category, current, type, x, y, z, distSqr)
                    || !state.canSpawn(current, world, x, y, z)) {
                    continue;
                }
                EntityLiving mob = create(current, world);
                if (mob == null) {
                    return;
                }
                mob.setLocationAndAngles(xx, y, zz, random.nextFloat() * 360.0F, 0.0F);
                if (!isValidPositionForMob(world, mob, category, type, distSqr)) {
                    continue;
                }
                groupData = finalizeSpawn(world, mob, current, type, groupData, groupSize);
                clusterSize++;
                groupSize++;
                world.spawnEntityInWorld(mob);
                naturalJockey(world, mob, current);
                state.afterSpawn(current, mob, category);
                if (clusterSize >= maxClusterSize(mob, type)) {
                    return;
                }
            }
        }
    }

    private static boolean isRightDistanceToPlayerAndSpawnPoint(World world, Chunk chunk, int x, int y, int z, double distSqr) {
        if (distSqr <= 576.0D) {
            return false;
        }
        ChunkCoordinates spawn = world.getSpawnPoint();
        double dx = spawn.posX + 0.5D - (x + 0.5D), dy = spawn.posY + 0.5D - y, dz = spawn.posZ + 0.5D - (z + 0.5D);
        if (dx * dx + dy * dy + dz * dz < 576.0D) {
            return false;
        }
        int cx = x >> 4, cz = z >> 4;
        return cx == chunk.xPosition && cz == chunk.zPosition || canSpawnEntitiesInChunk(world, cx, cz);
    }

    /** ServerLevel.canSpawnEntitiesInChunk: a ticking chunk. */
    private static boolean canSpawnEntitiesInChunk(World world, int cx, int cz) {
        return ((AccessorWorld) world).futureold$activeChunkSet()
            .contains(new ChunkCoordIntPair(cx, cz)) && world.getChunkProvider()
                .chunkExists(cx, cz);
    }

    private static boolean isValidSpawnPositionForType(World world, MobCategory category, BiomeSpawns26.Entry entry,
        MobTypes26.Type type, int x, int y, int z, double distSqr) {
        if (type == null && entry.id != null) {
            return false;
        }
        MobCategory own = type != null ? type.category : categoryOf(entry.foreignType);
        if (own == MobCategory.MISC) {
            return false;
        }
        boolean farFromPlayer = type != null && type.canSpawnFarFromPlayer;
        int despawn = own.getDespawnDistance();
        if (!farFromPlayer && distSqr > despawn * despawn) {
            return false;
        }
        if (!mobsAt(world, category, x, y, z).contains(entry)) {
            return false;
        }
        if (type == null) {
            // another mod's mob: 1.7.10's place test of its creature type
            return SpawnerAnimals.canCreatureTypeSpawnAtLocation(entry.foreignType, world, x, y, z);
        }
        if (!MobTypes26.isSpawnPositionOk(type, world, x, y, z)) {
            return false;
        }
        if (!type.checkSpawnRules(world, x, y, z, world.rand)) {
            return false;
        }
        return world.func_147461_a(type.spawnBox(x + 0.5D, y, z + 0.5D))
            .isEmpty();
    }

    private static EntityLiving create(BiomeSpawns26.Entry entry, World world) {
        if (entry.id != null) {
            return MobTypes26.create(entry.id, world);
        }
        try {
            return entry.foreign.getConstructor(World.class)
                .newInstance(world);
        } catch (ReflectiveOperationException e) {
            com.futureold.FutureOld.LOGGER.warn("Failed to create mob {}", entry.foreign, e);
            return null;
        }
    }

    /** Checks distance, Forge CheckSpawn, spawn rules and obstruction. */
    private static boolean isValidPositionForMob(World world, EntityLiving mob, MobCategory category, MobTypes26.Type type,
        double distSqr) {
        int despawn = (type != null ? type.category : category).getDespawnDistance();
        if (distSqr > despawn * despawn && ((AccessorEntityLiving) mob).futureold$canDespawn()) {
            return false;
        }
        Event.Result result = ForgeEventFactory.canEntitySpawn(mob, world, (float) mob.posX, (float) mob.posY, (float) mob.posZ);
        if (result != Event.Result.DEFAULT) {
            return result == Event.Result.ALLOW;
        }
        if (type == null || type.byMob()) {
            return mob.getCanSpawnHere();
        }
        return checkSpawnRules(world, mob, type) && checkSpawnObstruction(world, mob, type);
    }

    /** PathfinderMob.checkSpawnRules: the walk target value at its place is 0 or more. */
    static boolean checkSpawnRules(World world, EntityLiving mob, MobTypes26.Type type) {
        int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.posY), z = MathHelper.floor_double(mob.posZ);
        switch (type.walk()) {
            case MONSTER:
                return -MobTypes26.lightCost(world, x, y, z) >= 0.0F;
            case ANIMAL:
                return world.getBlock(x, y - 1, z) == Blocks.grass || MobTypes26.lightCost(world, x, y, z) >= 0.0F;
            case MOOSHROOM:
                return world.getBlock(x, y - 1, z) == Blocks.mycelium || MobTypes26.lightCost(world, x, y, z) >= 0.0F;
            default:
                return true;
        }
    }

    /** Mob.checkSpawnObstruction. */
    static boolean checkSpawnObstruction(World world, EntityLiving mob, MobTypes26.Type type) {
        AxisAlignedBB box = mob.boundingBox;
        switch (type.obstruction()) {
            case WATER:
                return world.checkNoEntityCollision(box);
            case OCELOT: {
                if (!world.checkNoEntityCollision(box) || world.isAnyLiquid(box)) {
                    return false;
                }
                int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.posY), z = MathHelper.floor_double(mob.posZ);
                if (y < Dimensions.seaLevel(world)) {
                    return false;
                }
                Block below = world.getBlock(x, y - 1, z);
                return below == Blocks.grass || MobTypes26.tag(world, x, y - 1, z, com.futureold.worldgen.tags.BlockTags.LEAVES);
            }
            default:
                return !world.isAnyLiquid(box) && world.checkNoEntityCollision(box);
        }
    }

    /** Mob.finalizeSpawn: Forge's SpecialSpawn, else onSpawnWithEgg, with what of 26.3's type 1.7.10's misses. */
    private static IEntityLivingData finalizeSpawn(World world, EntityLiving mob, BiomeSpawns26.Entry entry, MobTypes26.Type type,
        IEntityLivingData groupData, int groupSize) {
        if (!ForgeEventFactory.doSpecialSpawn(mob, world, (float) mob.posX, (float) mob.posY, (float) mob.posZ)) {
            groupData = mob.onSpawnWithEgg(groupData);
        }
        if (entry.id != null) {
            MobTypes26.finish(entry.id, mob);
            if (type != null) {
                MobTypes26.ageable(type, mob, groupSize, world.rand);
            }
        }
        return groupData;
    }

    /** ZombieHorse.finalizeSpawn of a natural spawn: a zombie with an iron spear rides it. */
    private static void naturalJockey(World world, EntityLiving mob, BiomeSpawns26.Entry entry) {
        if (!"zombie_horse".equals(entry.id)) {
            return;
        }
        EntityLiving zombie = MobTypes26.create("zombie", world);
        if (zombie == null) {
            return;
        }
        zombie.setLocationAndAngles(mob.posX, mob.posY, mob.posZ, mob.rotationYaw, 0.0F);
        zombie.onSpawnWithEgg(null);
        MobTypes26.finish("zombie", zombie);
        net.minecraft.item.ItemStack spear = com.futureold.item.ModItems.stack("iron_spear", 1);
        if (spear != null) {
            zombie.setCurrentItemOrArmor(0, spear);
        }
        world.spawnEntityInWorld(zombie);
        zombie.mountEntity(mob);
    }

    private static int maxClusterSize(EntityLiving mob, MobTypes26.Type type) {
        return type != null ? type.maxClusterSize(mob) : ForgeEventFactory.getMaxSpawnPackSize(mob);
    }

    // ------------------------------------------------------------------ the mobs of a point

    /** getRandomSpawnMobAt: fewer water ambients in reduce_water_ambient_spawns' biomes. */
    private static BiomeSpawns26.Entry getRandomSpawnMobAt(World world, MobCategory category, Random random, int x, int y, int z) {
        if (category == MobCategory.WATER_AMBIENT && BiomeSpawns26.biomeTag(world, x, y, z, "reduce_water_ambient_spawns")
            && random.nextFloat() < 0.98F) {
            return null;
        }
        return pick(mobsAt(world, category, x, y, z), random);
    }

    /** WeightedList.getRandom. */
    static BiomeSpawns26.Entry pick(List<BiomeSpawns26.Entry> list, Random random) {
        int total = 0;
        for (BiomeSpawns26.Entry e : list) {
            total += e.weight;
        }
        if (total <= 0) {
            return null;
        }
        int r = random.nextInt(total);
        for (BiomeSpawns26.Entry e : list) {
            r -= e.weight;
            if (r < 0) {
                return e;
            }
        }
        return null;
    }

    /** Mobs at a point: structure spawns first, else the biome's. */
    public static List<BiomeSpawns26.Entry> mobsAt(World world, MobCategory category, int x, int y, int z) {
        ChunkProvider26 provider = provider26(world);
        if (provider != null) {
            if (category == MobCategory.MONSTER) {
                com.futureold.worldgen.world.level.block.state.BlockState below = MobTypes26.state(world, x, y - 1, z);
                if (below != null && below.is(com.futureold.worldgen.world.level.block.Blocks.NETHER_BRICKS)
                    && provider.inStructure("minecraft:fortress", x, y, z)) {
                    return BiomeSpawns26.structureOverride("fortress", MobCategory.MONSTER);
                }
            }
            com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride override = provider.spawnOverride26(category, x, y, z);
            if (override != null) {
                return BiomeSpawns26.override(override);
            }
            return biomeMobs(world, category, x, y, z);
        }
        EnumCreatureType type = creatureType(category);
        if (type != null) {
            BiomeGenBase biome = Height.biome(world, x, y, z);
            List<?> possible = world.getChunkProvider()
                .getPossibleCreatures(type, x, y, z);
            if (biome != null && possible != null && possible != biome.getSpawnableList(type)) {
                if (world.provider.isHellWorld && category == MobCategory.MONSTER) {
                    // 1.7.10's fortress list is its pieces' (26.3's spawn override of the fortress: by piece)
                    return BiomeSpawns26.structureOverride("fortress", MobCategory.MONSTER);
                }
                return legacy(possible, type);
            }
        }
        return biomeMobs(world, category, x, y, z);
    }

    private static final Map<BiomeGenBase, Map<BiomeGenBase, Map<MobCategory, List<BiomeSpawns26.Entry>>>> BIOME_MOBS = new IdentityHashMap<>();

    /** Biome mobs: 26.3 list plus other mods' additions, or the 1.7.10 list. */
    static List<BiomeSpawns26.Entry> biomeMobs(World world, MobCategory category, int x, int y, int z) {
        BiomeGenBase biome = Height.biome(world, x, y, z);
        if (biome == null) {
            return Collections.emptyList();
        }
        BiomeGenBase column = world.getBiomeGenForCoords(x, z);
        BiomeGenBase other = column == null ? biome : column;
        synchronized (BIOME_MOBS) {
            return BIOME_MOBS.computeIfAbsent(biome, b -> new IdentityHashMap<>())
                .computeIfAbsent(other, c -> new EnumMap<>(MobCategory.class))
                .computeIfAbsent(category, c -> biomeMobs(biome, other, c));
        }
    }

    private static List<BiomeSpawns26.Entry> biomeMobs(BiomeGenBase biome, BiomeGenBase column, MobCategory category) {
        BiomeSpawns26.Settings settings = BiomeSpawns26.of(com.futureold.advancement.Biomes26.name(biome));
        EnumCreatureType type = creatureType(category);
        List<?> legacy = type != null ? biome.getSpawnableList(type) : null;
        if (settings == null) {
            return legacy != null ? legacy(legacy, type) : Collections.emptyList();
        }
        List<BiomeSpawns26.Entry> out = new ArrayList<>(settings.mobs(category));
        if (type != null) {
            java.util.Set<Class<?>> own = new java.util.HashSet<>();
            for (Object o : legacy != null ? legacy : Collections.emptyList()) {
                BiomeGenBase.SpawnListEntry e = (BiomeGenBase.SpawnListEntry) o;
                if (isForeign(e.entityClass)) {
                    out.add(BiomeSpawns26.foreign(e, type));
                    own.add(e.entityClass);
                }
            }
            List<?> vanilla = column != biome ? column.getSpawnableList(type) : null;
            if (vanilla != null) {
                // a mob other mods put in both (by BiomeDictionary type) once
                for (Object o : vanilla) {
                    BiomeGenBase.SpawnListEntry e = (BiomeGenBase.SpawnListEntry) o;
                    if (isForeign(e.entityClass) && !own.contains(e.entityClass)) {
                        out.add(BiomeSpawns26.foreign(e, type));
                    }
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** Another mod's mob (not 1.7.10's, not the mod's). */
    static boolean isForeign(Class<?> c) {
        String n = c.getName();
        return !n.startsWith("net.minecraft.") && !n.startsWith("com.futureold.");
    }

    /** 1.7.10's spawn entries: the game's mobs as their 26.3 types (an EntityHorse a horse), other mods' by class. */
    private static List<BiomeSpawns26.Entry> legacy(List<?> list, EnumCreatureType type) {
        List<BiomeSpawns26.Entry> out = new ArrayList<>();
        for (Object o : list) {
            BiomeGenBase.SpawnListEntry e = (BiomeGenBase.SpawnListEntry) o;
            String id = MobTypes26.idOf(e.entityClass);
            out.add(id != null ? new BiomeSpawns26.Entry(id, null, null, e.itemWeight, e.minGroupCount, e.maxGroupCount)
                : BiomeSpawns26.foreign(e, type));
        }
        return out;
    }

    // ------------------------------------------------------------------ the state of a tick

    /** NaturalSpawner.SpawnState, PotentialCalculator and LocalMobCapCalculator. */
    static final class SpawnState {

        private final int spawnableChunkCount;
        private final EnumMap<MobCategory, Integer> counts = new EnumMap<>(MobCategory.class);
        private final List<double[]> charges = new ArrayList<>();
        private final List<EntityPlayer> players;
        private final Map<Long, List<EntityPlayer>> playersNear = new HashMap<>();
        private final Map<EntityPlayer, EnumMap<MobCategory, Integer>> playerCounts = new IdentityHashMap<>();

        SpawnState(WorldServer world, int spawnableChunkCount, List<EntityPlayer> players) {
            this.spawnableChunkCount = spawnableChunkCount;
            this.players = players;
            Set<String> costed = Costs.ids();
            for (Object o : world.loadedEntityList) {
                Entity e = (Entity) o;
                if (e.isDead || e instanceof EntityLiving && (((EntityLiving) e).isNoDespawnRequired() || e.ridingEntity != null)) {
                    continue;
                }
                MobCategory category = MobTypes26.categoryOf(e);
                if (category == MobCategory.MISC) {
                    continue;
                }
                int x = MathHelper.floor_double(e.posX), y = MathHelper.floor_double(e.posY), z = MathHelper.floor_double(e.posZ);
                if (!world.theChunkProviderServer.chunkExists(x >> 4, z >> 4)) {
                    continue;
                }
                String id = EntityTags.typeId(e);
                if (id != null && costed.contains(id)) {
                    BiomeSpawns26.Settings s = BiomeSpawns26.at(world, x, y, z);
                    BiomeSpawns26.Cost cost = s != null ? s.cost(id) : null;
                    if (cost != null) {
                        addCharge(x, y, z, cost.charge);
                    }
                }
                if (e instanceof EntityLiving) {
                    addMob(x >> 4, z >> 4, category);
                }
                this.counts.merge(category, 1, Integer::sum);
            }
        }

        List<EntityPlayer> playersNear(int cx, int cz) {
            return this.playersNear.computeIfAbsent(key(cx, cz), k -> {
                List<EntityPlayer> out = new ArrayList<>();
                double mx = (cx << 4) + 8, mz = (cz << 4) + 8;
                for (EntityPlayer p : this.players) {
                    double dx = mx - p.posX, dz = mz - p.posZ;
                    if (dx * dx + dz * dz < 16384.0D) {
                        out.add(p);
                    }
                }
                return out;
            });
        }

        private void addMob(int cx, int cz, MobCategory category) {
            for (EntityPlayer p : playersNear(cx, cz)) {
                this.playerCounts.computeIfAbsent(p, k -> new EnumMap<>(MobCategory.class))
                    .merge(category, 1, Integer::sum);
            }
        }

        private void addCharge(int x, int y, int z, double charge) {
            if (charge != 0.0D) {
                this.charges.add(new double[] { x, y, z, charge });
            }
        }

        private double potentialEnergyChange(int x, int y, int z, double charge) {
            if (charge == 0.0D) {
                return 0.0D;
            }
            double change = 0.0D;
            for (double[] c : this.charges) {
                double dx = c[0] - x, dy = c[1] - y, dz = c[2] - z;
                double distSqr = dx * dx + dy * dy + dz * dz;
                change += distSqr == 0.0D ? Double.POSITIVE_INFINITY : c[3] / Math.sqrt(distSqr);
            }
            return change * charge;
        }

        boolean canSpawnForCategoryGlobal(MobCategory category) {
            int max = category.getMaxInstancesPerChunk() * this.spawnableChunkCount / MAGIC_NUMBER;
            return this.counts.getOrDefault(category, 0) < max;
        }

        boolean canSpawnForCategoryLocal(MobCategory category, int cx, int cz) {
            for (EntityPlayer p : playersNear(cx, cz)) {
                EnumMap<MobCategory, Integer> c = this.playerCounts.get(p);
                if (c == null || c.getOrDefault(category, 0) < category.getMaxInstancesPerChunk()) {
                    return true;
                }
            }
            return false;
        }

        /** SpawnState.canSpawn: within the spawn cost's energy budget. */
        boolean canSpawn(BiomeSpawns26.Entry entry, World world, int x, int y, int z) {
            BiomeSpawns26.Settings s = BiomeSpawns26.at(world, x, y, z);
            BiomeSpawns26.Cost cost = s != null ? s.cost(entry.id) : null;
            return cost == null || potentialEnergyChange(x, y, z, cost.charge) <= cost.energyBudget;
        }

        void afterSpawn(BiomeSpawns26.Entry entry, EntityLiving mob, MobCategory category) {
            int x = MathHelper.floor_double(mob.posX), y = MathHelper.floor_double(mob.posY), z = MathHelper.floor_double(mob.posZ);
            BiomeSpawns26.Settings s = BiomeSpawns26.at(mob.worldObj, x, y, z);
            BiomeSpawns26.Cost cost = s != null ? s.cost(entry.id) : null;
            addCharge(x, y, z, cost != null ? cost.charge : 0.0D);
            MobCategory own = entry.id != null && MobTypes26.get(entry.id) != null ? MobTypes26.get(entry.id).category : category;
            this.counts.merge(own, 1, Integer::sum);
            addMob(x >> 4, z >> 4, own);
        }
    }

    /** The mobs any biome has a spawn cost of (only theirs are looked up when counted). */
    static final class Costs {

        private static Set<String> ids;

        static synchronized Set<String> ids() {
            if (ids == null) {
                Set<String> out = new HashSet<>();
                for (String biome : com.futureold.worldgen.platform.DataPack.list("minecraft", "worldgen/biome", ".json")) {
                    BiomeSpawns26.Settings s = BiomeSpawns26.of(biome);
                    if (s != null) {
                        out.addAll(s.costs.keySet());
                    }
                }
                ids = out;
            }
            return ids;
        }
    }

    // ------------------------------------------------------------------ a new chunk's mobs

    /** Spawns a new chunk's creatures during generation; false where this pass doesn't run. */
    public static boolean spawnsForChunkGeneration(World world, int cx, int cz) {
        if (!runsIn(world)) {
            return false;
        }
        if (Dimensions.disablesMobGeneration(world)) {
            return true;
        }
        int xo = cx << 4, zo = cz << 4;
        Random random = new Random(world.getSeed());
        long a = random.nextLong() | 1L, b = random.nextLong() | 1L;
        random.setSeed((long) xo * a + (long) zo * b ^ world.getSeed());
        int top = Height.isCubic(world) ? 0 : Height.maxY(world);
        List<BiomeSpawns26.Entry> mobs = biomeMobs(world, MobCategory.CREATURE, xo, top, zo);
        if (mobs.isEmpty()) {
            return true;
        }
        BiomeSpawns26.Settings settings = BiomeSpawns26.at(world, xo, top, zo);
        float probability = settings != null ? settings.creatureProbability : 0.1F;
        inPass = true;
        try {
            while (random.nextFloat() < probability) {
                BiomeSpawns26.Entry entry = pick(mobs, random);
                if (entry == null) {
                    continue;
                }
                MobTypes26.Type type = entry.id != null ? MobTypes26.get(entry.id) : null;
                if (entry.id != null && type == null) {
                    continue;
                }
                int count = entry.min + random.nextInt(entry.max - entry.min + 1);
                IEntityLivingData groupData = null;
                int[] at = { xo + random.nextInt(16), zo + random.nextInt(16) };
                int startX = at[0], startZ = at[1];
                int groupSize = 0;
                for (int i = 0; i < count; i++) {
                    boolean success = false;
                    for (int attempts = 0; !success && attempts < 4; attempts++) {
                        int x = at[0], z = at[1];
                        int y = topNonCollidingPos(world, type, x, z);
                        if (type == null ? SpawnerAnimals.canCreatureTypeSpawnAtLocation(entry.foreignType, world, x, y, z)
                            : MobTypes26.isSpawnPositionOk(type, world, x, y, z)) {
                            float width = type != null ? type.width : 0.6F;
                            double fx = MathHelper.clamp_double(x, xo + width, xo + 16.0D - width);
                            double fz = MathHelper.clamp_double(z, zo + width, zo + 16.0D - width);
                            if (type != null && (!world.func_147461_a(type.spawnBox(fx, y, fz))
                                .isEmpty()
                                || !type.checkSpawnRules(world, MathHelper.floor_double(fx), y, MathHelper.floor_double(fz), random))) {
                                // 26.3's continue: the point stays
                                continue;
                            }
                            EntityLiving mob = create(entry, world);
                            if (mob == null) {
                                continue;
                            }
                            mob.setLocationAndAngles(fx, y, fz, random.nextFloat() * 360.0F, 0.0F);
                            boolean ok = type == null || type.byMob() ? mob.getCanSpawnHere()
                                : checkSpawnRules(world, mob, type) && checkSpawnObstruction(world, mob, type);
                            if (ok) {
                                groupData = finalizeSpawn(world, mob, entry, type, groupData, groupSize);
                                groupSize++;
                                world.spawnEntityInWorld(mob);
                                success = true;
                            }
                        }
                        // the next point: moved by up to 4 each way, again from the start while outside the chunk
                        at[0] += random.nextInt(5) - random.nextInt(5);
                        at[1] += random.nextInt(5) - random.nextInt(5);
                        while (at[0] < xo || at[0] >= xo + 16 || at[1] < zo || at[1] >= zo + 16) {
                            at[0] = startX + random.nextInt(5) - random.nextInt(5);
                            at[1] = startZ + random.nextInt(5) - random.nextInt(5);
                        }
                    }
                }
            }
        } finally {
            inPass = false;
        }
        return true;
    }

    /** getTopNonCollidingPos: the type's heightmap, under the ceiling in the Nether, then the placement's adjustment. */
    private static int topNonCollidingPos(World world, MobTypes26.Type type, int x, int z) {
        int y = motionBlocking(world, x, z, type != null && type.motionBlocking());
        if (Dimensions.hasCeiling(world)) {
            int bottom = Height.minY(world);
            do {
                y--;
            } while (!world.isAirBlock(x, y, z) && y > bottom);
            do {
                y--;
            } while (world.isAirBlock(x, y, z) && y > bottom);
        }
        if (type == null || type.placement() == MobTypes26.Placement.ON_GROUND) {
            // SpawnPlacementTypes.ON_GROUND.adjustSpawnPosition: down into a block one can walk through (PathComputationType.LAND)
            Material below = world.getBlock(x, y - 1, z)
                .getMaterial();
            if (below == Material.air || !below.isLiquid() && !MobTypes26.fullCollision(world, x, y - 1, z)) {
                return y - 1;
            }
        }
        return y;
    }

    // ------------------------------------------------------------------ 1.7.10's natural spawning: none

    /** SpawnerAnimals' candidates: none where this pass runs (its own lists are read by it, not through the event). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPotentialSpawns(WorldEvent.PotentialSpawns event) {
        if (!inPass && runsIn(event.world)) {
            event.list.clear();
        }
    }

    /** SpawnerAnimals' (the only CheckSpawn of 1.7.10) of the game's and the mod's mobs: denied where this pass runs. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (!inPass && runsIn(event.world) && !isForeign(event.entityLiving.getClass())) {
            event.setResult(Event.Result.DENY);
        }
    }
}
