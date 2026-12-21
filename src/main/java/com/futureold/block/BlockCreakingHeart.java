package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.entity.EntityCreaking;
import com.futureold.mixins.early.AccessorWorld;
import com.futureold.network.SignNet;
import com.google.gson.Gson;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Creaking heart: between pale oak logs it wakes at night and spawns its creaking. */
public class BlockCreakingHeart extends Block implements BakedModels.Holder {

    public static final int UPROOTED = 0, DORMANT = 1, AWAKE = 2;
    private static final int STATE = 3;
    private static final int AXIS = 12;
    private static final int AXIS_Y = 0, AXIS_X = 4, AXIS_Z = 8;

    private final String name;

    BlockCreakingHeart(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
    }

    public static int state(int meta) {
        return meta & STATE;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return BakedModels.particle(this.name, meta);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        return true;
    }

    /** A redstone conductor and a block one suffocates in, as 26.3's full blocks. */
    @Override
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    // ------------------------------------------------------------------ the data (creaking.json)

    /** 26.3's tags: pale_oak_logs and logs (references). */
    static final class Data {

        List<String> pale_oak_logs = Collections.emptyList();
        List<String> logs = Collections.emptyList();
    }

    private static Data data;

    static Data data() {
        if (data == null) {
            try (InputStream in = BlockCreakingHeart.class.getResourceAsStream("/assets/futureold/creaking.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("creaking.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** One of the referenced blocks (a vanilla log of any axis, the mod's of its variant). */
    private static boolean isTagged(List<String> refs, IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockLog) {
            int meta = world.getBlockMetadata(x, y, z) & 3;
            for (String ref : refs) {
                if (Refs.matches(ref, b, meta)) {
                    return true;
                }
            }
            return false;
        }
        return ModBlocks.isAny(refs, world, x, y, z);
    }

    private static boolean isPaleOakLog(IBlockAccess world, int x, int y, int z) {
        return isTagged(data().pale_oak_logs, world, x, y, z);
    }

    // ------------------------------------------------------------------ state

    /** 26.3's creaking_active: by night in worlds with days. */
    public static boolean creakingActive(World world) {
        Boolean active = BlockModPlant.Eyeblossom.shouldBeOpen(world);
        return active != null && active;
    }

    private static int axisOfSide(int side) {
        return side < 2 ? AXIS_Y : side < 4 ? AXIS_Z : AXIS_X;
    }

    /** getStateForPlacement: the axis of the face clicked, then updateState. */
    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        return updateState(axisOfSide(side) | UPROOTED, world, x, y, z);
    }

    /** updateShape: a tick soon. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        world.scheduleBlockUpdate(x, y, z, this, 1);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        int newMeta = updateState(meta, world, x, y, z);
        if (newMeta != meta) {
            world.setBlockMetadataWithNotify(x, y, z, newMeta, 3);
        }
    }

    /** updateState: an uprooted one between its logs is dormant or awake. */
    private static int updateState(int meta, World world, int x, int y, int z) {
        boolean hasLogs = hasRequiredLogs(meta, world, x, y, z);
        boolean disabled = state(meta) == UPROOTED;
        return hasLogs && disabled ? meta & AXIS | (creakingActive(world) ? AWAKE : DORMANT) : meta;
    }

    /** hasRequiredLogs: pale oak logs on both sides along its axis, of that axis. */
    public static boolean hasRequiredLogs(int meta, IBlockAccess world, int x, int y, int z) {
        int axis = meta & AXIS;
        int dx = axis == AXIS_X ? 1 : 0, dy = axis == AXIS_Y ? 1 : 0, dz = axis == AXIS_Z ? 1 : 0;
        for (int s = -1; s <= 1; s += 2) {
            int nx = x + dx * s, ny = y + dy * s, nz = z + dz * s;
            Block b = world.getBlock(nx, ny, nz);
            if (!isPaleOakLog(world, nx, ny, nz) || !(b instanceof BlockRotatedPillar)
                || (world.getBlockMetadata(nx, ny, nz) & AXIS) != axis) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSurroundedByLogs(World world, int x, int y, int z) {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            if (!isPaleOakLog(world, x + d.offsetX, y + d.offsetY, z + d.offsetZ)) {
                return false;
            }
        }
        return true;
    }

    /** animateTick: by night, a heart not uprooted walled in by pale oak logs sounds one time in 16. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if (creakingActive(world) && state(world.getBlockMetadata(x, y, z)) != UPROOTED
            && random.nextInt(16) == 0
            && isSurroundedByLogs(world, x, y, z)) {
            world.playSound(x, y, z, FutureOld.MOD_ID + ":block.creaking_heart.idle", 1.0F, 1.0F, false);
        }
    }

    // ------------------------------------------------------------------ the tile

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new Tile();
    }

    private static Tile tile(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? (Tile) te : null;
    }

    // ------------------------------------------------------------------ breaking

    /** playerWillDestroy: its creaking killed by the player, experience for a natural one. */
    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        Tile t = tile(world, x, y, z);
        if (!world.isRemote && t != null) {
            t.removeProtector(DamageSource.causePlayerDamage(player));
            tryAwardExperience(player, t, world, x, y, z);
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    /** onExplosionHit: its creaking killed by the blast, experience for a natural one if a player set it off. */
    @Override
    public void onBlockExploded(World world, int x, int y, int z, Explosion explosion) {
        Tile t = tile(world, x, y, z);
        if (!world.isRemote && t != null) {
            t.removeProtector(DamageSource.setExplosionSource(explosion));
            if (explosion.getExplosivePlacedBy() instanceof EntityPlayer) {
                tryAwardExperience((EntityPlayer) explosion.getExplosivePlacedBy(), t, world, x, y, z);
            }
        }
        super.onBlockExploded(world, x, y, z, explosion);
    }

    /** tryAwardExperience: 20 to 24 from a natural one, not for a player in creative. */
    private void tryAwardExperience(EntityPlayer player, Tile t, World world, int x, int y, int z) {
        if (!player.capabilities.isCreativeMode && t.natural) {
            dropXpOnBlockBreak(world, x, y, z, 20 + world.rand.nextInt(5));
        }
    }

    /** preRemoveSideEffects: a creaking left tears down; affectNeighborsAfterRemoval: the comparators told. */
    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        Tile t = tile(world, x, y, z);
        if (!world.isRemote && t != null) {
            t.removeProtector(null);
        }
        super.breakBlock(world, x, y, z, block, meta);
        world.func_147453_f(x, y, z, block);
    }

    // ------------------------------------------------------------------ the comparator

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        if (state(world.getBlockMetadata(x, y, z)) == UPROOTED) {
            return 0;
        }
        Tile t = tile(world, x, y, z);
        return t != null ? t.outputSignal : 0;
    }

    // ------------------------------------------------------------------ in a tree (generation)

    /** Turns a random fully enclosed log of a pale oak tree into a dormant natural heart. */
    public static boolean decorateTree(World world, List<int[]> logs, Random random, float probability) {
        if (logs.isEmpty() || random.nextFloat() >= probability) {
            return false;
        }
        List<int[]> placements = new ArrayList<>(logs);
        Collections.shuffle(placements, random);
        Block heart = ModBlocks.get("creaking_heart");
        for (int[] p : placements) {
            boolean walled = true;
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                if (!isTagged(data().logs, world, p[0] + d.offsetX, p[1] + d.offsetY, p[2] + d.offsetZ)) {
                    walled = false;
                    break;
                }
            }
            if (walled) {
                world.setBlock(p[0], p[1], p[2], heart, AXIS_Y | DORMANT, 2);
                Tile t = tile(world, p[0], p[1], p[2]);
                if (t != null) {
                    t.natural = true;
                }
                return true;
            }
        }
        return false;
    }

    /** Heart tile: tracks its creaking, spawns it at night and loses it by day or when it strays. */
    public static class Tile extends TileEntity {

        private static final int PLAYER_DETECTION_RANGE = 32;
        private static final int DISTANCE_CREAKING_TOO_FAR = 34;
        private static final int SPAWN_RANGE_XZ = 16;
        private static final int SPAWN_RANGE_Y = 8;
        private static final int ATTEMPTS_PER_SPAWN = 5;
        private static final int UPDATE_TICKS = 20;
        private static final int UPDATE_TICKS_VARIANCE = 5;
        private static final int HURT_CALL_TOTAL_TICKS = 100;
        private static final int HURT_CALL_INTERVAL = 10;
        private static final int HURT_CALL_PARTICLE_TICKS = 50;
        private static final int MAX_DEPTH = 2;
        private static final int MAX_COUNT = 64;
        private static final int TICKS_GRACE_PERIOD = 30;

        private long ticksExisted;
        private int ticker;
        private int emitter;
        private int outputSignal;
        private double[] emitterTarget;
        private EntityCreaking creaking;
        private UUID creakingUuid;
        /** 26.3's NATURAL of the block: placed by the world (experience when broken). */
        public boolean natural;

        @Override
        public void updateEntity() {
            if (this.worldObj.isRemote || state(getBlockMetadata()) == UPROOTED) {
                return;
            }
            serverTick();
        }

        private void serverTick() {
            World world = this.worldObj;
            int x = this.xCoord, y = this.yCoord, z = this.zCoord;
            this.ticksExisted++;
            int computedOutputSignal = computeAnalogOutputSignal();
            if (this.outputSignal != computedOutputSignal) {
                this.outputSignal = computedOutputSignal;
                world.func_147453_f(x, y, z, getBlockType());
            }
            if (this.emitter > 0) {
                if (this.emitter > HURT_CALL_PARTICLE_TICKS) {
                    emitParticles(1, true);
                    emitParticles(1, false);
                }
                if (this.emitter % HURT_CALL_INTERVAL == 0 && this.emitterTarget != null) {
                    EntityCreaking c = getCreakingProtector();
                    if (c != null) {
                        this.emitterTarget = center(c);
                    }
                    double hx = x + 0.5D, hy = y + 0.5D, hz = z + 0.5D;
                    float progress = 0.2F + 0.8F * (HURT_CALL_TOTAL_TICKS - this.emitter) / 100.0F;
                    double[] t = this.emitterTarget;
                    int sx = MathHelper.floor_double((hx - t[0]) * progress + t[0]);
                    int sy = MathHelper.floor_double((hy - t[1]) * progress + t[1]);
                    int sz = MathHelper.floor_double((hz - t[2]) * progress + t[2]);
                    float volume = this.emitter / 2.0F / 100.0F + 0.5F;
                    world.playSoundEffect(
                        sx + 0.5D,
                        sy + 0.5D,
                        sz + 0.5D,
                        FutureOld.MOD_ID + ":block.creaking_heart.hurt",
                        volume,
                        1.0F);
                }
                this.emitter--;
            }
            if (this.ticker-- < 0) {
                this.ticker = world.rand.nextInt(UPDATE_TICKS_VARIANCE) + UPDATE_TICKS;
                int meta = getBlockMetadata();
                int updated = updateCreakingState(meta);
                if (updated != meta) {
                    world.setBlockMetadataWithNotify(x, y, z, updated, 3);
                    this.blockMetadata = updated;
                    if (state(updated) == UPROOTED) {
                        return;
                    }
                }
                if (!hasCreakingInfo()) {
                    if (state(updated) == AWAKE && ((AccessorWorld) world).futureold$spawnHostileMobs()
                        && world.difficultySetting != EnumDifficulty.PEACEFUL) {
                        EntityPlayer player = world.getClosestPlayer(x, y, z, PLAYER_DETECTION_RANGE);
                        if (player != null) {
                            EntityCreaking c = spawnProtector();
                            if (c != null) {
                                setCreakingInfo(c);
                                c.makeSound(FutureOld.MOD_ID + ":entity.creaking.spawn");
                                world.playSoundEffect(
                                    x + 0.5D,
                                    y + 0.5D,
                                    z + 0.5D,
                                    FutureOld.MOD_ID + ":block.creaking_heart.spawn",
                                    1.0F,
                                    1.0F);
                            }
                        }
                    }
                } else {
                    EntityCreaking c = getCreakingProtector();
                    if (c != null && (!creakingActive(world) && !c.isNoDespawnRequired()
                        || distanceToCreaking() > DISTANCE_CREAKING_TOO_FAR
                        || c.playerIsStuckInYou())) {
                        removeProtector(null);
                    }
                }
            }
        }

        /** updateCreakingState: uprooted without its logs and creaking; else awake by night, dormant by day. */
        private int updateCreakingState(int meta) {
            if (!hasRequiredLogs(meta, this.worldObj, this.xCoord, this.yCoord, this.zCoord) && !hasCreakingInfo()) {
                return meta & AXIS | UPROOTED;
            }
            return meta & AXIS | (creakingActive(this.worldObj) ? AWAKE : DORMANT);
        }

        private boolean hasCreakingInfo() {
            return this.creaking != null || this.creakingUuid != null;
        }

        private double distanceToCreaking() {
            EntityCreaking c = getCreakingProtector();
            if (c == null) {
                return 0.0D;
            }
            double dx = c.posX - (this.xCoord + 0.5D), dy = c.posY - this.yCoord, dz = c.posZ - (this.zCoord + 0.5D);
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        private void clearCreakingInfo() {
            this.creaking = null;
            this.creakingUuid = null;
            markDirty();
        }

        private void setCreakingInfo(EntityCreaking c) {
            this.creaking = c;
            this.creakingUuid = null;
            markDirty();
        }

        private void setCreakingInfo(UUID uuid) {
            this.creaking = null;
            this.creakingUuid = uuid;
            this.ticksExisted = 0L;
            markDirty();
        }

        /** isRemoved: dead, or out of the world (1.7.10 keeps an unloaded entity alive: its id is no more its own). */
        private boolean isRemoved(EntityCreaking c) {
            return c.isDead || c.worldObj != this.worldObj || this.worldObj.getEntityByID(c.getEntityId()) != c;
        }

        /** getCreakingProtector: its creaking, found again by its UUID among those loaded. */
        private EntityCreaking getCreakingProtector() {
            if (!hasCreakingInfo()) {
                return null;
            }
            if (this.creaking != null) {
                if (!isRemoved(this.creaking)) {
                    return this.creaking;
                }
                setCreakingInfo(this.creaking.getUniqueID());
            }
            if (this.worldObj != null && !this.worldObj.isRemote && this.creakingUuid != null) {
                for (Object o : this.worldObj.loadedEntityList) {
                    if (o instanceof EntityCreaking && !((Entity) o).isDead
                        && this.creakingUuid.equals(((Entity) o).getUniqueID())) {
                        setCreakingInfo((EntityCreaking) o);
                        return (EntityCreaking) o;
                    }
                }
                if (this.ticksExisted >= TICKS_GRACE_PERIOD) {
                    clearCreakingInfo();
                }
            }
            return null;
        }

        /** Tries to spawn the creaking nearby and binds it to this heart. */
        private EntityCreaking spawnProtector() {
            World world = this.worldObj;
            Random random = world.rand;
            EntityCreaking c = new EntityCreaking(world);
            for (int i = 0; i < ATTEMPTS_PER_SPAWN; i++) {
                int sx = this.xCoord + random.nextInt(SPAWN_RANGE_XZ * 2 + 1) - SPAWN_RANGE_XZ;
                int sz = this.zCoord + random.nextInt(SPAWN_RANGE_XZ * 2 + 1) - SPAWN_RANGE_XZ;
                int top = this.yCoord + SPAWN_RANGE_Y;
                Integer spawnY = null;
                // moveToPossibleSpawnPosition: down from just under the top, the first block to spawn on
                for (int yy = top - 1; yy >= top - 1 - 2 * SPAWN_RANGE_Y; yy--) {
                    if (canSpawnOn(world, sx, yy, sz, c)) {
                        spawnY = yy + 1;
                        break;
                    }
                }
                if (spawnY == null) {
                    continue;
                }
                c.setLocationAndAngles(
                    sx + 0.5D,
                    spawnY,
                    sz + 0.5D,
                    MathHelper.wrapAngleTo180_float(random.nextFloat() * 360.0F),
                    0.0F);
                if (!world.getCollidingBoundingBoxes(c, c.boundingBox)
                    .isEmpty()) {
                    continue;
                }
                c.onSpawnWithEgg(null);
                // checkSpawnRules (Monster's, as a spawner's: not in peaceful), checkSpawnObstruction
                if (world.difficultySetting != EnumDifficulty.PEACEFUL && !world.isAnyLiquid(c.boundingBox)
                    && world.checkNoEntityCollision(c.boundingBox)) {
                    world.spawnEntityInWorld(c);
                    c.playLivingSound();
                    Vibrations.emit(world, c.posX, c.posY, c.posZ, 14, c);
                    world.setEntityState(c, EntityCreaking.EVENT_POOF);
                    c.setTransient(this.xCoord, this.yCoord, this.zCoord);
                    return c;
                }
                c = new EntityCreaking(world);
            }
            return null;
        }

        /** ON_TOP_OF_COLLIDER_NO_LEAVES: nothing to collide with above, no leaves, a full top. */
        private static boolean canSpawnOn(World world, int x, int y, int z, Entity entity) {
            if (Height.isOutside(world, y) || Height.isOutside(world, y + 1)) {
                return false;
            }
            Block above = world.getBlock(x, y + 1, z);
            List<AxisAlignedBB> boxes = new ArrayList<>();
            above.addCollisionBoxesToList(
                world,
                x,
                y + 1,
                z,
                AxisAlignedBB.getBoundingBox(x, y + 1, z, x + 1, y + 2, z + 1),
                boxes,
                entity);
            if (!boxes.isEmpty()) {
                return false;
            }
            Block block = world.getBlock(x, y, z);
            return !block.isLeaves(world, x, y, z) && com.futureold.entity.EntityShulker.isFaceFull(world, x, y, z, 1, entity);
        }

        /** creakingHurt: once in 5 s, trails to the creaking, resin clumps by night, the growls coming home. */
        public void creakingHurt() {
            EntityCreaking c = getCreakingProtector();
            if (c == null || this.emitter > 0) {
                return;
            }
            emitParticles(20, false);
            if (state(getBlockMetadata()) == AWAKE) {
                int numberOfClumps = 2 + this.worldObj.rand.nextInt(2);
                for (int i = 0; i < numberOfClumps; i++) {
                    int[] p = spreadResin();
                    if (p != null) {
                        this.worldObj.playSoundEffect(
                            p[0] + 0.5D,
                            p[1] + 0.5D,
                            p[2] + 0.5D,
                            FutureOld.MOD_ID + ":block.resin.place",
                            1.0F,
                            1.0F);
                        Vibrations.emit(this.worldObj, p[0] + 0.5D, p[1] + 0.5D, p[2] + 0.5D, 13, null);
                    }
                }
            }
            this.emitter = HURT_CALL_TOTAL_TICKS;
            this.emitterTarget = center(c);
        }

        private static double[] center(Entity e) {
            AxisAlignedBB b = e.boundingBox;
            return new double[] { (b.minX + b.maxX) / 2.0D, (b.minY + b.maxY) / 2.0D, (b.minZ + b.maxZ) / 2.0D };
        }

        /** Puts a resin clump on a free face next to a nearby pale oak log. */
        private int[] spreadResin() {
            World world = this.worldObj;
            Random random = world.rand;
            Queue<int[]> nodes = new ArrayDeque<>();
            Set<Long> visited = new HashSet<>();
            nodes.add(new int[] { this.xCoord, this.yCoord, this.zCoord, 0 });
            int count = 0;
            while (!nodes.isEmpty()) {
                int[] node = nodes.poll();
                long key = ((long) node[0] & 0x3FFFFFFL) << 38 | ((long) node[2] & 0x3FFFFFFL) << 12
                    | (long) node[1] & 0xFFFL;
                if (!visited.add(key)) {
                    continue;
                }
                // nodeProcessor
                if (isPaleOakLog(world, node[0], node[1], node[2])) {
                    for (ForgeDirection dir : shuffled(random)) {
                        int nx = node[0] + dir.offsetX, ny = node[1] + dir.offsetY, nz = node[2] + dir.offsetZ;
                        int opposite = dir.getOpposite()
                            .ordinal();
                        if (tryResin(world, nx, ny, nz, opposite)) {
                            return new int[] { nx, ny, nz };
                        }
                    }
                }
                if (++count >= MAX_COUNT) {
                    return null;
                }
                if (node[3] < MAX_DEPTH) {
                    // neighbourProvider: the pale oak logs beside it, in random order
                    for (ForgeDirection dir : shuffled(random)) {
                        int nx = node[0] + dir.offsetX, ny = node[1] + dir.offsetY, nz = node[2] + dir.offsetZ;
                        if (isPaleOakLog(world, nx, ny, nz)) {
                            nodes.add(new int[] { nx, ny, nz, node[3] + 1 });
                        }
                    }
                }
            }
            return null;
        }

        /** A resin clump's face toward the log at the cell, if it may take it. */
        private static boolean tryResin(World world, int x, int y, int z, int face) {
            if (Height.isOutside(world, y)) {
                return false;
            }
            Block resin = ModBlocks.get("resin_clump");
            if (!(resin instanceof BlockGlowLichen)) {
                return false;
            }
            BlockGlowLichen clump = (BlockGlowLichen) resin;
            Block b = world.getBlock(x, y, z);
            int mask;
            boolean water = false;
            if (b.isAir(world, x, y, z)) {
                mask = 0;
            } else if (b.getMaterial() == Material.water && world.getBlockMetadata(x, y, z) == 0) {
                mask = 0;
                water = true;
            } else if (b instanceof BlockGlowLichen && ((BlockGlowLichen) b).parts == clump.parts) {
                mask = ((BlockGlowLichen) b).mask(world.getBlockMetadata(x, y, z));
            } else {
                return false;
            }
            if ((mask & 1 << face) != 0) {
                return false;
            }
            clump.set(world, x, y, z, mask | 1 << face);
            if (water) {
                Waterlog.setWaterlogged(world, x, y, z, true);
            }
            return true;
        }

        private static ForgeDirection[] shuffled(Random random) {
            ForgeDirection[] dirs = ForgeDirection.VALID_DIRECTIONS.clone();
            for (int i = dirs.length - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                ForgeDirection t = dirs[i];
                dirs[i] = dirs[j];
                dirs[j] = t;
            }
            return dirs;
        }

        /** emitParticles: trails from the creaking to the heart (orange the other way), over 10 to 49 ticks. */
        private void emitParticles(int count, boolean towardsCreaking) {
            EntityCreaking c = getCreakingProtector();
            if (c == null) {
                return;
            }
            int color = towardsCreaking ? EntityCreaking.CREAKING_ORANGE : EntityCreaking.CREAKING_GRAY;
            Random random = this.worldObj.rand;
            double[] trails = new double[count * 6];
            int[] lifetimes = new int[count];
            for (int i = 0; i < count; i++) {
                AxisAlignedBB box = c.boundingBox;
                double[] source = { box.minX + random.nextDouble() * (box.maxX - box.minX),
                    box.minY + random.nextDouble() * (box.maxY - box.minY),
                    box.minZ + random.nextDouble() * (box.maxZ - box.minZ) };
                double[] destination = { this.xCoord + random.nextDouble(), this.yCoord + random.nextDouble(),
                    this.zCoord + random.nextDouble() };
                if (towardsCreaking) {
                    double[] foo = source;
                    source = destination;
                    destination = foo;
                }
                System.arraycopy(source, 0, trails, i * 6, 3);
                System.arraycopy(destination, 0, trails, i * 6 + 3, 3);
                lifetimes[i] = random.nextInt(40) + 10;
            }
            SignNet.sendTrails(this.worldObj, this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, color, trails,
                lifetimes);
        }

        /** removeProtector: its creaking crumbles (no source) or dies of the source and tears down. */
        public void removeProtector(DamageSource damageSource) {
            EntityCreaking c = getCreakingProtector();
            if (c != null) {
                if (damageSource == null) {
                    c.tearDown();
                } else {
                    c.creakingDeathEffects(damageSource);
                    c.setTearingDown();
                    c.setHealth(0.0F);
                }
                clearCreakingInfo();
            }
        }

        public boolean isProtector(EntityCreaking c) {
            return getCreakingProtector() == c;
        }

        /** computeAnalogOutputSignal: 15 by the heart, 0 at 32 and beyond, 0 without a creaking. */
        private int computeAnalogOutputSignal() {
            if (!hasCreakingInfo() || getCreakingProtector() == null) {
                return 0;
            }
            double distance = distanceToCreaking();
            double scaledDistance = Math.min(Math.max(distance, 0.0D), 32.0D) / 32.0D;
            return 15 - (int) Math.floor(scaledDistance * 15.0D);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            int[] uuid = tag.getIntArray("creaking");
            if (uuid.length == 4) {
                setCreakingInfo(
                    new UUID(
                        (long) uuid[0] << 32 | uuid[1] & 0xFFFFFFFFL,
                        (long) uuid[2] << 32 | uuid[3] & 0xFFFFFFFFL));
            } else {
                clearCreakingInfo();
            }
            this.natural = tag.getBoolean("natural");
        }

        /** The creaking's UUID as 26.3's UUIDUtil.CODEC (four ints). */
        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            UUID uuid = this.creaking != null ? this.creaking.getUniqueID() : this.creakingUuid;
            if (uuid != null) {
                long m = uuid.getMostSignificantBits(), l = uuid.getLeastSignificantBits();
                tag.setIntArray("creaking", new int[] { (int) (m >> 32), (int) m, (int) (l >> 32), (int) l });
            }
            if (this.natural) {
                tag.setBoolean("natural", true);
            }
        }
    }
}
