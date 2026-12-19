package com.futureold.entity.spawn;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.waterlog.Waterlog;
import com.futureold.entity.EntityTags;
import com.futureold.item.ItemModSpawnEgg;
import com.futureold.worldgen.platform.LegacyStates;
import com.futureold.worldgen.tags.BlockTags;
import com.futureold.worldgen.world.entity.MobCategory;
import com.futureold.worldgen.world.level.block.state.BlockState;

/**
 * 26.3's entity types of the mobs natural spawning makes, by their ids: what EntityTypes registers of them (category,
 * size, fireImmune, immuneTo, canSpawnFarFromPlayer, notInPeaceful), SpawnPlacements' placement, heightmap and spawn
 * predicate, and what of the mob NaturalSpawner asks after making it (getMaxSpawnClusterSize, isMaxGroupSizeReached,
 * checkSpawnRules - PathfinderMob's walk target value - and checkSpawnObstruction). A mob of the mod whose
 * getCanSpawnHere is its 26.3 rules ported (with its obstruction test) has the predicate {@link #MOB}: asked after it
 * is made. The mob itself: 1.7.10's by its class, the mod's (and 1.7.10's kinds of horse and skeleton) by its spawn
 * egg ({@link #create}); {@link #finish} makes 1.7.10's onSpawnWithEgg 26.3's (no zombie villager, no Nether wither
 * skeleton, no donkey in a horse's herd). tools/mobs/spawns.py checks this table against 26.3's.
 */
public final class MobTypes26 {

    private MobTypes26() {}

    /** SpawnPlacementTypes. */
    public enum Placement {
        NO_RESTRICTIONS, IN_WATER, IN_LAVA, ON_GROUND
    }

    /** PathfinderMob.checkSpawnRules: the mob's getWalkTargetValue at its place is 0 or more. */
    public enum Walk {
        /** Not a PathfinderMob, or a walk target value of 0 (Enderman, PathfinderMob's). */
        NONE,
        /** Monster: -getPathfindingCostFromLightLevels. */
        MONSTER,
        /** Animal: 10 on a grass block, else getPathfindingCostFromLightLevels. */
        ANIMAL,
        /** MushroomCow: 10 on mycelium, else the light's. */
        MOOSHROOM
    }

    /** Mob.checkSpawnObstruction. */
    public enum Obstruction {
        /** No liquid in its box, no entity in the way. */
        DEFAULT,
        /** WaterAnimal, AgeableWaterCreature: no entity in the way. */
        WATER,
        /** Ocelot: and at the sea's level or above, on grass or leaves. */
        OCELOT
    }

    /** A spawn predicate (SpawnPlacements.SpawnPredicate, natural spawning's reason). */
    public interface Rule {

        boolean test(World world, int x, int y, int z, Random random);
    }

    /** The predicate of a mob of the mod whose getCanSpawnHere is it (asked of the mob made at the place). */
    public static final Rule MOB = (w, x, y, z, r) -> true;

    public static final class Type {

        public final String id;
        public final MobCategory category;
        public final float width, height;
        public final boolean fireImmune;
        /** The block tag it is immune to (EntityType.immuneTo), or null. */
        public final String immuneTo;
        public final boolean canSpawnFarFromPlayer;
        public final boolean allowedInPeaceful;
        Placement placement = Placement.NO_RESTRICTIONS;
        /** SpawnPlacements' heightmap: MOTION_BLOCKING (true) or MOTION_BLOCKING_NO_LEAVES. */
        boolean motionBlocking;
        /** Null: no registration (always true). */
        Rule rule;
        Walk walk = Walk.NONE;
        Obstruction obstruction = Obstruction.DEFAULT;
        /** getMaxSpawnClusterSize; 0 for the mob's own (a school's size). */
        int cluster = 4;
        /** AgeableMobGroupData of 1.7.10's ageable mobs (their onSpawnWithEgg has none): a baby's chance, -1 none. */
        float babyChance = -1.0F;

        Type(String id, MobCategory category, float width, float height, String flags, String immuneTo) {
            this.id = id;
            this.category = category;
            this.width = width;
            this.height = height;
            this.fireImmune = flags.contains("fireImmune");
            this.canSpawnFarFromPlayer = flags.contains("canSpawnFarFromPlayer");
            this.allowedInPeaceful = !flags.contains("notInPeaceful");
            this.immuneTo = immuneTo;
        }

        public Placement placement() {
            return this.placement;
        }

        public boolean motionBlocking() {
            return this.motionBlocking;
        }

        /** The mod's mob asked by its getCanSpawnHere. */
        public boolean byMob() {
            return this.rule == MOB;
        }

        public Walk walk() {
            return this.walk;
        }

        public Obstruction obstruction() {
            return this.obstruction;
        }

        /** SpawnPlacements.checkSpawnRules (not in peaceful for those not allowed there; the predicate). */
        public boolean checkSpawnRules(World world, int x, int y, int z, Random random) {
            if (!this.allowedInPeaceful && world.difficultySetting == EnumDifficulty.PEACEFUL) {
                return false;
            }
            return this.rule == null || this.rule.test(world, x, y, z, random);
        }

        /** EntityType.getSpawnAABB. */
        public AxisAlignedBB spawnBox(double x, double y, double z) {
            double h = this.width / 2.0F;
            return AxisAlignedBB.getBoundingBox(x - h, y, z - h, x + h, y + this.height, z + h);
        }

        public int maxClusterSize(EntityLiving mob) {
            if (this.cluster > 0) {
                return this.cluster;
            }
            return mob instanceof com.futureold.entity.EntityModFish ? ((com.futureold.entity.EntityModFish) mob).maxSchoolSize() : 4;
        }

        /** EntityType.isBlockDangerous. */
        public boolean isBlockDangerous(BlockState state) {
            if (state == null) {
                return false;
            }
            if (this.immuneTo != null && state.is(TagKeys.block(this.immuneTo))) {
                return false;
            }
            if (!this.fireImmune && isBurningBlock(state)) {
                return true;
            }
            return state.is(com.futureold.worldgen.world.level.block.Blocks.WITHER_ROSE)
                || state.is(com.futureold.worldgen.world.level.block.Blocks.SWEET_BERRY_BUSH)
                || state.is(com.futureold.worldgen.world.level.block.Blocks.CACTUS)
                || state.is(com.futureold.worldgen.world.level.block.Blocks.POWDER_SNOW);
        }
    }

    private static final Map<String, Type> TYPES = new HashMap<>();

    /** The type of a 26.3 id (with or without its namespace), or null. */
    public static Type get(String id) {
        return TYPES.get(strip(id));
    }

    public static Iterable<Type> all() {
        return TYPES.values();
    }

    static String strip(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    /** 26.3's category of an entity (its type's; another mod's by 1.7.10's creature types), MISC for none. */
    public static MobCategory categoryOf(Entity e) {
        String id = EntityTags.typeId(e);
        Type t = id == null ? null : TYPES.get(id);
        if (t != null) {
            return t.category;
        }
        if (id != null || !(e instanceof EntityLiving)) {
            // a type of 26.3 that natural spawning does not count (an iron golem, a villager: MISC)
            return MobCategory.MISC;
        }
        for (net.minecraft.entity.EnumCreatureType type : net.minecraft.entity.EnumCreatureType.values()) {
            if (e.isCreatureType(type, true)) {
                return NaturalSpawner26.categoryOf(type);
            }
        }
        return MobCategory.MISC;
    }

    // ------------------------------------------------------------------ the mob

    private static final Map<String, Class<? extends EntityLiving>> VANILLA = new HashMap<>();

    static {
        String[] ids = { "sheep", "EntitySheep", "pig", "EntityPig", "chicken", "EntityChicken", "cow", "EntityCow", "horse",
            "EntityHorse", "wolf", "EntityWolf", "ocelot", "EntityOcelot", "mooshroom", "EntityMooshroom", "bat", "EntityBat",
            "squid", "EntitySquid" };
        for (int i = 0; i < ids.length; i += 2) {
            VANILLA.put(ids[i], cls("net.minecraft.entity.passive." + ids[i + 1]));
        }
        String[] monsters = { "spider", "EntitySpider", "zombie", "EntityZombie", "skeleton", "EntitySkeleton", "creeper",
            "EntityCreeper", "slime", "EntitySlime", "enderman", "EntityEnderman", "witch", "EntityWitch", "ghast", "EntityGhast",
            "zombified_piglin", "EntityPigZombie", "magma_cube", "EntityMagmaCube", "blaze", "EntityBlaze", "cave_spider",
            "EntityCaveSpider", "silverfish", "EntitySilverfish", "giant", "EntityGiantZombie" };
        for (int i = 0; i < monsters.length; i += 2) {
            VANILLA.put(monsters[i], cls("net.minecraft.entity.monster." + monsters[i + 1]));
        }
        VANILLA.put("iron_golem", net.minecraft.entity.monster.EntityIronGolem.class);
        VANILLA.put("snow_golem", net.minecraft.entity.monster.EntitySnowman.class);
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends EntityLiving> cls(String name) {
        try {
            return (Class<? extends EntityLiving>) Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(name, e);
        }
    }

    /** 26.3's id of 1.7.10's mob class (its type of the class's own kind: an EntityHorse a horse), or null. */
    public static String idOf(Class<?> c) {
        for (Map.Entry<String, Class<? extends EntityLiving>> e : VANILLA.entrySet()) {
            if (e.getValue() == c) {
                return e.getKey();
            }
        }
        Object name = net.minecraft.entity.EntityList.classToStringMapping.get(c);
        String prefix = com.futureold.FutureOld.MOD_ID + ".";
        return name instanceof String && ((String) name).startsWith(prefix) && TYPES.containsKey(((String) name).substring(prefix.length()))
            ? ((String) name).substring(prefix.length())
            : null;
    }

    /** Whether the game has the mob of a 26.3 id (1.7.10's, or the mod's by its spawn egg). */
    public static boolean exists(String id) {
        String path = strip(id);
        return VANILLA.containsKey(path) || ItemModSpawnEgg.ofMob(path) != null;
    }

    /** A new mob of a 26.3 id (EntityType.create), not in the world yet; or null. */
    public static EntityLiving create(String id, World world) {
        String path = strip(id);
        ItemModSpawnEgg egg = ItemModSpawnEgg.ofMob(path);
        Entity e = null;
        if (egg != null) {
            e = egg.create(world);
        } else {
            Class<? extends EntityLiving> c = VANILLA.get(path);
            if (c != null) {
                try {
                    e = c.getConstructor(World.class)
                        .newInstance(world);
                } catch (ReflectiveOperationException ex) {
                    com.futureold.FutureOld.LOGGER.warn("Failed to create mob {}", id, ex);
                }
            }
        }
        return e instanceof EntityLiving ? (EntityLiving) e : null;
    }

    /**
     * After 1.7.10's onSpawnWithEgg: the type's own kind again (a horse's, a wither skeleton's: the egg's), and what
     * 1.7.10 makes of the mob that 26.3's type does not: a zombie villager of a zombie (26.3 spawns those as their own
     * type), a wither skeleton of a skeleton in the Nether (with its stone sword: a bow again), a donkey in a horse's
     * herd.
     */
    public static void finish(String id, EntityLiving mob) {
        String path = strip(id);
        ItemModSpawnEgg egg = ItemModSpawnEgg.ofMob(path);
        if (egg != null) {
            egg.finishSpawn(mob);
        }
        if ("horse".equals(path) && mob instanceof EntityHorse) {
            ((EntityHorse) mob).setHorseType(0);
        } else if ("zombie".equals(path) && mob instanceof EntityZombie && ((EntityZombie) mob).isVillager()) {
            ((EntityZombie) mob).setVillager(false);
        } else if ("skeleton".equals(path) && mob instanceof EntitySkeleton && ((EntitySkeleton) mob).getSkeletonType() == 1) {
            EntitySkeleton s = (EntitySkeleton) mob;
            s.setSkeletonType(0);
            s.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.attackDamage)
                .setBaseValue(2.0D);
            s.setCurrentItemOrArmor(0, new ItemStack(Items.bow));
            s.setCombatTask();
        }
    }

    /** A baby by AgeableMobGroupData (1.7.10's ageable mobs: the mod's own do it in their onSpawnWithEgg). */
    static void ageable(Type type, EntityLiving mob, int groupSize, Random random) {
        if (type.babyChance >= 0.0F && mob instanceof EntityAgeable && groupSize > 0 && random.nextFloat() <= type.babyChance) {
            ((EntityAgeable) mob).setGrowingAge(-24000);
        }
    }

    // ------------------------------------------------------------------ blocks and light

    /** The block's 26.3 state (null for another mod's block). */
    static BlockState state(World world, int x, int y, int z) {
        return LegacyStates.state(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
    }

    static boolean tag(World world, int x, int y, int z, com.futureold.worldgen.tags.TagKey<com.futureold.worldgen.world.level.block.Block> tag) {
        BlockState s = state(world, x, y, z);
        return s != null && s.is(tag);
    }

    /** NodeEvaluator.isBurningBlock. */
    static boolean isBurningBlock(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(com.futureold.worldgen.world.level.block.Blocks.LAVA)
            || s.is(com.futureold.worldgen.world.level.block.Blocks.MAGMA_BLOCK)
            || com.futureold.worldgen.world.level.block.CampfireBlock.isLitCampfire(s)
            || s.is(com.futureold.worldgen.world.level.block.Blocks.LAVA_CAULDRON);
    }

    /** BlockState.isCollisionShapeFullBlock: a collision box of the whole block. */
    public static boolean fullCollision(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        AxisAlignedBB box = b.getCollisionBoundingBoxFromPool(world, x, y, z);
        return box != null && box.minX <= x && box.minY <= y && box.minZ <= z && box.maxX >= x + 1 && box.maxY >= y + 1
            && box.maxZ >= z + 1;
    }

    /** A fluid in the block (its own, or the water it holds). */
    static boolean hasFluid(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial()
            .isLiquid() || Waterlog.isWaterlogged(world, x, y, z);
    }

    static boolean isWater(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == Material.water || Waterlog.isWaterlogged(world, x, y, z);
    }

    /** The block is water (Blocks.WATER: the fluid's own block, not a waterlogged one). */
    static boolean isWaterBlock(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b == Blocks.water || b == Blocks.flowing_water;
    }

    /** NaturalSpawner.isValidEmptySpawnBlock. */
    public static boolean isValidEmptySpawnBlock(World world, int x, int y, int z, Type type) {
        Block b = world.getBlock(x, y, z);
        if (fullCollision(world, x, y, z) || b.canProvidePower() || hasFluid(world, x, y, z)) {
            return false;
        }
        BlockState s = state(world, x, y, z);
        if (s != null && s.is(BlockTags.PREVENT_MOB_SPAWNING_INSIDE)) {
            return false;
        }
        return !type.isBlockDangerous(s);
    }

    /** BlockState.isValidSpawn of the block below (Blocks' isValidSpawn of 26.3's blocks). */
    static boolean isValidSpawn(World world, int x, int y, int z, Type type) {
        Block b = world.getBlock(x, y, z);
        if (b == net.minecraft.init.Blocks.piston_extension) {
            return false; // moving_piston (not a block of the ported generation)
        }
        BlockState s = state(world, x, y, z);
        if (s != null) {
            if (s.is(BlockTags.LEAVES) || s.is(com.futureold.worldgen.world.level.block.Blocks.FIREFLY_BUSH)) {
                return "ocelot".equals(type.id) || "parrot".equals(type.id);
            }
            if (s.is(com.futureold.worldgen.world.level.block.Blocks.ICE) || s.is(com.futureold.worldgen.world.level.block.Blocks.FROSTED_ICE)) {
                return "polar_bear".equals(type.id);
            }
            if (s.is(com.futureold.worldgen.world.level.block.Blocks.MAGMA_BLOCK)) {
                return type.fireImmune;
            }
            if (NEVER.contains(s.getBlock()) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.IMPERMEABLE)) {
                return false;
            }
            if (ALWAYS.contains(s.getBlock())) {
                return true;
            }
        } else if (b == Blocks.bedrock || b.getMaterial() == Material.glass) {
            return false;
        }
        return b.isSideSolid(world, x, y, z, ForgeDirection.UP) && b.getLightValue(world, x, y, z) < 14;
    }

    private static final java.util.Set<com.futureold.worldgen.world.level.block.Block> NEVER = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final java.util.Set<com.futureold.worldgen.world.level.block.Block> ALWAYS = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    static {
        com.futureold.worldgen.world.level.block.Block[] never = { com.futureold.worldgen.world.level.block.Blocks.BEDROCK,
            com.futureold.worldgen.world.level.block.Blocks.GLASS,
            com.futureold.worldgen.world.level.block.Blocks.REPEATER, com.futureold.worldgen.world.level.block.Blocks.BARRIER,
            com.futureold.worldgen.world.level.block.Blocks.CHORUS_FLOWER, com.futureold.worldgen.world.level.block.Blocks.SCAFFOLDING,
            com.futureold.worldgen.world.level.block.Blocks.TINTED_GLASS };
        java.util.Collections.addAll(NEVER, never);
        com.futureold.worldgen.world.level.block.Block[] always = { com.futureold.worldgen.world.level.block.Blocks.SOUL_SAND,
            com.futureold.worldgen.world.level.block.Blocks.CARVED_PUMPKIN, com.futureold.worldgen.world.level.block.Blocks.JACK_O_LANTERN,
            com.futureold.worldgen.world.level.block.Blocks.REDSTONE_LAMP, com.futureold.worldgen.world.level.block.Blocks.MUD };
        java.util.Collections.addAll(ALWAYS, always);
    }

    /** SpawnPlacementType.isSpawnPositionOk. */
    public static boolean isSpawnPositionOk(Type type, World world, int x, int y, int z) {
        switch (type.placement) {
            case IN_WATER:
                return isWater(world, x, y, z) && !world.getBlock(x, y + 1, z)
                    .isNormalCube();
            case IN_LAVA:
                return world.getBlock(x, y, z)
                    .getMaterial() == Material.lava;
            case ON_GROUND:
                return isValidSpawn(world, x, y - 1, z, type) && isValidEmptySpawnBlock(world, x, y, z, type)
                    && isValidEmptySpawnBlock(world, x, y + 1, z, type);
            default:
                return true;
        }
    }

    /** Level.getRawBrightness(pos, darkening): the sky's light less the darkening, or the block's. */
    static int raw(World world, int x, int y, int z, int darkening) {
        int sky = world.provider.hasNoSky ? 0 : world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) - darkening;
        return Math.max(sky, world.getSavedLightValue(EnumSkyBlock.Block, x, y, z));
    }

    /** getMaxLocalRawBrightness: the sky darkened as now. */
    static int maxLocalRaw(World world, int x, int y, int z) {
        return raw(world, x, y, z, world.skylightSubtracted);
    }

    /** LevelReader.getPathfindingCostFromLightLevels: getLightLevelDependentMagicValue - 0.5 (the dimension's ambient light). */
    static float lightCost(World world, int x, int y, int z) {
        float v = maxLocalRaw(world, x, y, z) / 15.0F;
        float curved = v / (4.0F - 3.0F * v);
        float ambient = Dimensions.ambientLight(world);
        return ambient + (1.0F - ambient) * curved - 0.5F;
    }

    // ------------------------------------------------------------------ the predicates

    /** Mob.checkMobSpawnRules (natural spawning: the block below is a valid spawn). */
    static boolean mobRules(World world, int x, int y, int z, Type type) {
        return isValidSpawn(world, x, y - 1, z, type);
    }

    /** Monster.isDarkEnoughToSpawn. */
    static boolean isDarkEnoughToSpawn(World world, int x, int y, int z, Random random) {
        if (world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) > random.nextInt(32) && !world.provider.hasNoSky) {
            return false;
        }
        int blockLimit = Dimensions.monsterBlockLightLimit(world);
        if (blockLimit < 15 && world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > blockLimit) {
            return false;
        }
        int brightness = raw(world, x, y, z, world.isThundering() ? 10 : world.skylightSubtracted);
        return brightness <= Dimensions.monsterLightTest(world, random);
    }

    /** Animal.isBrightEnoughToSpawn. */
    static boolean isBrightEnoughToSpawn(World world, int x, int y, int z) {
        return raw(world, x, y, z, 0) > 8;
    }

    private static Rule monster(Type t) {
        return (w, x, y, z, r) -> isDarkEnoughToSpawn(w, x, y, z, r) && mobRules(w, x, y, z, t);
    }

    private static Rule animal(Type t, com.futureold.worldgen.tags.TagKey<com.futureold.worldgen.world.level.block.Block> on) {
        return (w, x, y, z, r) -> tag(w, x, y - 1, z, on) && isBrightEnoughToSpawn(w, x, y, z);
    }

    /** WaterAnimal.checkSurfaceWaterAnimalSpawnRules (AgeableWaterCreature's is the same). */
    static boolean surfaceWater(World w, int x, int y, int z) {
        int seaLevel = Dimensions.seaLevel(w);
        return y >= seaLevel - 13 && y <= seaLevel && isWater(w, x, y - 1, z) && isWaterBlock(w, x, y + 1, z);
    }

    // ------------------------------------------------------------------ the table

    private static Type reg(String id, MobCategory category, float width, float height, String flags, String immuneTo) {
        Type t = new Type(id, category, width, height, flags, immuneTo);
        TYPES.put(id, t);
        return t;
    }

    /** SpawnPlacements.register. */
    private static void place(String id, Placement placement, boolean motionBlocking, Rule rule) {
        Type t = TYPES.get(id);
        t.placement = placement;
        t.motionBlocking = motionBlocking;
        t.rule = rule;
    }

    private static Type t(String id) {
        return TYPES.get(id);
    }

    static {
        MobCategory MO = MobCategory.MONSTER, C = MobCategory.CREATURE, AM = MobCategory.AMBIENT, AX = MobCategory.AXOLOTLS,
            UWC = MobCategory.UNDERGROUND_WATER_CREATURE, WC = MobCategory.WATER_CREATURE, WA = MobCategory.WATER_AMBIENT;
        // EntityTypes (the types not MISC)
        reg("allay", C, 0.35F, 0.6F, "", null);
        reg("armadillo", C, 0.7F, 0.65F, "", null);
        reg("axolotl", AX, 0.75F, 0.42F, "", null);
        reg("bat", AM, 0.5F, 0.9F, "", null);
        reg("bee", C, 0.55F, 0.5F, "", null);
        reg("blaze", MO, 0.6F, 1.8F, "fireImmune notInPeaceful", null);
        reg("bogged", MO, 0.6F, 1.99F, "notInPeaceful", null);
        reg("breeze", MO, 0.6F, 1.77F, "notInPeaceful", null);
        reg("camel", C, 1.7F, 2.375F, "", null);
        reg("camel_husk", MO, 1.7F, 2.375F, "", null);
        reg("cat", C, 0.6F, 0.7F, "", null);
        reg("cave_spider", MO, 0.7F, 0.5F, "notInPeaceful", null);
        reg("chicken", C, 0.4F, 0.7F, "", null);
        reg("cod", WA, 0.5F, 0.3F, "", null);
        reg("cow", C, 0.9F, 1.4F, "", null);
        reg("creaking", MO, 0.9F, 2.7F, "notInPeaceful", null);
        reg("creeper", MO, 0.6F, 1.7F, "notInPeaceful", null);
        reg("dolphin", WC, 0.9F, 0.6F, "", null);
        reg("donkey", C, 1.3964844F, 1.5F, "", null);
        reg("drowned", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("elder_guardian", MO, 1.9975F, 1.9975F, "notInPeaceful", null);
        reg("enderman", MO, 0.6F, 2.9F, "notInPeaceful", null);
        reg("endermite", MO, 0.4F, 0.3F, "notInPeaceful", null);
        reg("ender_dragon", MO, 16.0F, 8.0F, "fireImmune", null);
        reg("evoker", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("fox", C, 0.6F, 0.7F, "", "fox_immune_to");
        reg("frostbite", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("frog", C, 0.5F, 0.5F, "", null);
        reg("ghast", MO, 4.0F, 4.0F, "fireImmune notInPeaceful", null);
        reg("happy_ghast", C, 4.0F, 4.0F, "", null);
        reg("giant", MO, 3.6F, 12.0F, "notInPeaceful", null);
        reg("glow_squid", UWC, 0.8F, 0.8F, "", null);
        reg("goat", C, 0.9F, 1.3F, "", null);
        reg("guardian", MO, 0.85F, 0.85F, "notInPeaceful", null);
        reg("hoglin", MO, 1.3964844F, 1.4F, "notInPeaceful", null);
        reg("horse", C, 1.3964844F, 1.6F, "", null);
        reg("husk", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("illusioner", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("llama", C, 0.9F, 1.87F, "", null);
        reg("magma_cube", MO, 0.52F, 0.52F, "fireImmune notInPeaceful", null);
        reg("mooshroom", C, 0.9F, 1.4F, "", null);
        reg("mule", C, 1.3964844F, 1.6F, "", null);
        reg("nautilus", WC, 0.875F, 0.95F, "", null);
        reg("ocelot", C, 0.6F, 0.7F, "", null);
        reg("panda", C, 1.3F, 1.25F, "", null);
        reg("parched", MO, 0.6F, 1.99F, "notInPeaceful", null);
        reg("parrot", C, 0.5F, 0.9F, "", null);
        reg("phantom", MO, 0.9F, 0.5F, "notInPeaceful", null);
        reg("pig", C, 0.9F, 0.9F, "", null);
        reg("piglin", MO, 0.6F, 1.95F, "", null);
        reg("piglin_brute", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("pillager", MO, 0.6F, 1.95F, "canSpawnFarFromPlayer notInPeaceful", null);
        reg("polar_bear", C, 1.4F, 1.4F, "", "polar_bear_immune_to");
        reg("pufferfish", WA, 0.7F, 0.7F, "", null);
        reg("rabbit", C, 0.49F, 0.6F, "", null);
        reg("ravager", MO, 1.95F, 2.2F, "notInPeaceful", null);
        reg("salmon", WA, 0.7F, 0.4F, "", null);
        reg("sheep", C, 0.9F, 1.3F, "", null);
        reg("shulker", MO, 1.0F, 1.0F, "fireImmune canSpawnFarFromPlayer", null);
        reg("silverfish", MO, 0.4F, 0.3F, "notInPeaceful", null);
        reg("skeleton", MO, 0.6F, 1.99F, "notInPeaceful", null);
        reg("skeleton_horse", C, 1.3964844F, 1.6F, "", null);
        reg("slime", MO, 0.52F, 0.52F, "notInPeaceful", null);
        reg("sniffer", C, 1.9F, 1.75F, "", null);
        reg("spider", MO, 1.4F, 0.9F, "notInPeaceful", null);
        reg("squid", WC, 0.8F, 0.8F, "", null);
        reg("stray", MO, 0.6F, 1.99F, "notInPeaceful", "stray_immune_to");
        reg("strider", C, 0.9F, 1.7F, "fireImmune", null);
        reg("sulfur_cube", MO, 0.49F, 0.49F, "", null);
        reg("tadpole", C, 0.4F, 0.3F, "", null);
        reg("trader_llama", C, 0.9F, 1.87F, "", null);
        reg("tropical_fish", WA, 0.5F, 0.4F, "", null);
        reg("turtle", C, 1.2F, 0.4F, "", null);
        reg("vex", MO, 0.4F, 0.8F, "fireImmune notInPeaceful", null);
        reg("vindicator", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("wandering_trader", C, 0.6F, 1.95F, "", null);
        reg("warden", MO, 0.9F, 2.9F, "fireImmune notInPeaceful", null);
        reg("witch", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("wither", MO, 0.9F, 3.5F, "fireImmune notInPeaceful", "wither_immune_to");
        reg("wither_skeleton", MO, 0.7F, 2.4F, "fireImmune notInPeaceful", "wither_skeleton_immune_to");
        reg("wolf", C, 0.6F, 0.85F, "", null);
        reg("zoglin", MO, 1.3964844F, 1.4F, "fireImmune notInPeaceful", null);
        reg("zombie", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("zombie_horse", MO, 1.3964844F, 1.6F, "", null);
        reg("zombie_nautilus", MO, 0.875F, 0.95F, "", null);
        reg("zombie_villager", MO, 0.6F, 1.95F, "notInPeaceful", null);
        reg("zombified_piglin", MO, 0.6F, 1.95F, "fireImmune notInPeaceful", null);

        Placement W = Placement.IN_WATER, G = Placement.ON_GROUND, N = Placement.NO_RESTRICTIONS;
        // SpawnPlacements: 1.7.10's mobs by 26.3's predicates, the mod's by their getCanSpawnHere (MOB) but the fish's
        // (1.7.10's EntityLiving.getCanSpawnHere wants no liquid)
        Rule surfaceWater = (w, x, y, z, r) -> surfaceWater(w, x, y, z);
        place("axolotl", W, false, MOB);
        place("cod", W, false, surfaceWater);
        place("dolphin", W, false, MOB);
        place("drowned", W, false, MOB);
        place("guardian", W, false, MOB);
        place("pufferfish", W, false, surfaceWater);
        place("salmon", W, false, surfaceWater);
        place("squid", W, false, MOB);
        place("tropical_fish", W, false, (w, x, y, z, r) -> isWater(w, x, y - 1, z) && isWaterBlock(w, x, y + 1, z)
            && (BiomeSpawns26.biomeTag(w, x, y, z, "allows_tropical_fish_spawns_at_any_height") || surfaceWater(w, x, y, z)));
        place("armadillo", G, false, MOB);
        place("bat", G, false, (w, x, y, z, r) -> {
            if (y >= NaturalSpawner26.worldSurface(w, x, z)) {
                return false;
            }
            if (r.nextBoolean() || maxLocalRaw(w, x, y, z) > r.nextInt(4)) {
                return false;
            }
            return tag(w, x, y - 1, z, BlockTags.BATS_SPAWNABLE_ON) && mobRules(w, x, y, z, t("bat"));
        });
        place("blaze", G, false, (w, x, y, z, r) -> mobRules(w, x, y, z, t("blaze")));
        place("bogged", G, false, MOB);
        place("breeze", G, false, MOB);
        place("camel", G, false, MOB);
        place("camel_husk", G, false, MOB);
        place("cave_spider", G, false, monster(t("cave_spider")));
        place("chicken", G, false, animal(t("chicken"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("cow", G, false, animal(t("cow"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("creeper", G, false, monster(t("creeper")));
        place("donkey", G, false, animal(t("donkey"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("enderman", G, false, monster(t("enderman")));
        place("endermite", G, false, MOB);
        place("ender_dragon", G, false, (w, x, y, z, r) -> mobRules(w, x, y, z, t("ender_dragon")));
        place("frog", G, false, MOB);
        place("frostbite", G, false, MOB);
        place("ghast", G, false, (w, x, y, z, r) -> r.nextInt(20) == 0 && mobRules(w, x, y, z, t("ghast")));
        place("happy_ghast", G, false, MOB);
        place("giant", G, false, monster(t("giant")));
        place("glow_squid", W, false, MOB);
        place("goat", G, false, MOB);
        place("horse", G, false, animal(t("horse"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("husk", G, false, MOB);
        place("llama", G, false, MOB);
        place("magma_cube", G, false, null);
        place("sulfur_cube", G, false, MOB);
        place("mooshroom", G, false, animal(t("mooshroom"), BlockTags.MOOSHROOMS_SPAWNABLE_ON));
        place("mule", G, false, animal(t("mule"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("nautilus", W, false, MOB);
        place("ocelot", G, true, (w, x, y, z, r) -> r.nextInt(3) != 0);
        place("parrot", G, true, MOB);
        place("pig", G, false, animal(t("pig"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("hoglin", G, false, MOB);
        place("piglin", G, false, MOB);
        place("pillager", G, false, MOB);
        place("polar_bear", G, false, MOB);
        place("rabbit", G, false, MOB);
        place("sheep", G, false, animal(t("sheep"), BlockTags.ANIMALS_SPAWNABLE_ON));
        place("silverfish", G, false, (w, x, y, z, r) -> w.getClosestPlayer(x + 0.5D, y + 0.5D, z + 0.5D, 5.0D) == null
            && monster(t("silverfish")).test(w, x, y, z, r));
        place("skeleton", G, false, monster(t("skeleton")));
        place("skeleton_horse", G, false, MOB);
        place("slime", G, false, (w, x, y, z, r) -> slime(w, x, y, z, r));
        place("spider", G, false, monster(t("spider")));
        place("stray", G, false, MOB);
        place("parched", G, false, MOB);
        place("strider", Placement.IN_LAVA, false, MOB);
        place("turtle", G, false, MOB);
        place("witch", G, false, monster(t("witch")));
        place("wither", G, false, monster(t("wither")));
        place("wither_skeleton", G, false, monster(t("wither_skeleton")));
        place("wolf", G, false, animal(t("wolf"), BlockTags.WOLVES_SPAWNABLE_ON));
        place("zoglin", G, false, MOB);
        place("creaking", G, false, MOB);
        place("zombie", G, false, monster(t("zombie")));
        place("zombie_horse", G, false, monster(t("zombie_horse")));
        place("zombified_piglin", G, false, (w, x, y, z, r) -> {
            BlockState below = state(w, x, y - 1, z);
            return below == null || !below.is(com.futureold.worldgen.world.level.block.Blocks.NETHER_WART_BLOCK);
        });
        place("zombie_villager", G, false, MOB);
        place("cat", G, false, MOB);
        place("elder_guardian", W, false, MOB);
        place("evoker", N, false, MOB);
        place("fox", N, false, MOB);
        place("illusioner", N, false, MOB);
        place("panda", N, false, MOB);
        place("phantom", N, false, MOB);
        place("ravager", G, false, MOB);
        place("shulker", N, false, MOB);
        place("trader_llama", N, false, MOB);
        place("vex", N, false, MOB);
        place("vindicator", N, false, MOB);
        place("wandering_trader", G, false, MOB);
        place("warden", N, false, MOB);

        // checkSpawnRules (the walk target of 1.7.10's PathfinderMobs) and checkSpawnObstruction
        for (String id : new String[] { "blaze", "cave_spider", "creeper", "giant", "silverfish", "skeleton", "spider",
            "witch", "wither_skeleton", "zombie", "zombified_piglin" }) {
            t(id).walk = Walk.MONSTER;
        }
        for (String id : new String[] { "chicken", "cow", "donkey", "horse", "mule", "ocelot", "pig", "sheep", "wolf",
            "zombie_horse" }) {
            t(id).walk = Walk.ANIMAL;
        }
        t("mooshroom").walk = Walk.MOOSHROOM;
        t("ocelot").obstruction = Obstruction.OCELOT;
        for (String id : new String[] { "cod", "pufferfish", "salmon", "tropical_fish" }) {
            t(id).obstruction = Obstruction.WATER;
            t(id).cluster = 0;
        }
        t("pufferfish").cluster = 8;
        // getMaxSpawnClusterSize
        for (String id : new String[] { "horse", "donkey", "mule", "zombie_horse", "skeleton_horse", "llama", "trader_llama",
            "camel", "camel_husk" }) {
            t(id).cluster = 6;
        }
        t("ghast").cluster = 1;
        t("happy_ghast").cluster = 1;
        t("pillager").cluster = 1;
        t("wolf").cluster = 8;
        // AgeableMobGroupData of 1.7.10's ageable mobs (the wolf's pack: none)
        for (String id : new String[] { "chicken", "cow", "mooshroom", "pig", "sheep" }) {
            t(id).babyChance = 0.05F;
        }
        for (String id : new String[] { "horse", "donkey", "mule", "zombie_horse", "skeleton_horse" }) {
            t(id).babyChance = 0.2F;
        }
        t("ocelot").babyChance = 1.0F;
    }

    /** Slime.checkSlimeSpawnRules (natural spawning). */
    static boolean slime(World w, int x, int y, int z, Random r) {
        if (w.difficultySetting == EnumDifficulty.PEACEFUL) {
            return false;
        }
        Type slime = t("slime");
        // 26.3's heights (compat/Height.shift)
        int y26 = com.futureold.compat.Height.to26(w, y);
        if (BiomeSpawns26.biomeTag(w, x, y, z, "allows_surface_slime_spawns") && y26 > 50 && y26 < 70) {
            // the moon's timeline: surface_slime_spawn_chance by its phase (0.5 at full moon, 0 at new)
            float chance = Math.abs(4 - w.provider.getMoonPhase(w.getWorldTime())) * 0.125F;
            if (r.nextFloat() < chance && maxLocalRaw(w, x, y, z) <= r.nextInt(8)) {
                return mobRules(w, x, y, z, slime);
            }
        }
        // WorldgenRandom.seedSlimeChunk (1.7.10's Chunk.getRandomWithSeed: the same seed)
        int cx = x >> 4, cz = z >> 4;
        boolean slimeChunk = new Random(
            w.getSeed() + (long) (cx * cx * 4987142) + (long) (cx * 5947611) + (long) (cz * cz) * 4392871L + (long) (cz * 389711)
                ^ 987234911L).nextInt(10) == 0;
        return r.nextInt(10) == 0 && slimeChunk && y26 < 40 && mobRules(w, x, y, z, slime);
    }

    /** Tag keys by name (the type's immuneTo). */
    static final class TagKeys {

        private static final Map<String, com.futureold.worldgen.tags.TagKey<com.futureold.worldgen.world.level.block.Block>> KEYS = new java.util.concurrent.ConcurrentHashMap<>();

        static com.futureold.worldgen.tags.TagKey<com.futureold.worldgen.world.level.block.Block> block(String name) {
            return KEYS.computeIfAbsent(name, n -> com.futureold.worldgen.tags.TagKey.create(
                com.futureold.worldgen.core.registries.Registries.BLOCK, com.futureold.worldgen.resources.Identifier.withDefaultNamespace(n)));
        }
    }
}
