package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;
import com.futureold.entity.EntityModBoat;
import com.futureold.worldgen.world.level.levelgen.XoroshiroRandomSource;

/** Potent sulfur: state in meta; bubbles and nausea gas under water, geyser over magma or lava. */
public class BlockPotentSulfur extends BlockCube {

    public static final int DRY = 0, WET = 1, DORMANT = 2, ERUPTING = 3, CONTINUOUS = 4;
    private static final String[] NAMES = { "dry", "wet", "dormant", "erupting", "continuous" };
    /** PotentSulfurBlockEntity.GEYSER_SALT. */
    private static final long GEYSER_SALT = -904011478L;

    /** The meta of each state, and the state of each meta. */
    private final int[] metaOf = new int[5];
    private final int[] stateOf = new int[16];

    BlockPotentSulfur(Spec.BlockSpec spec, Material material) {
        super(spec, material);
        for (Spec.VariantSpec v : spec.variants) {
            String s = v.special;
            int state = DRY;
            for (int i = 1; i < NAMES.length; i++) {
                if (("potent_sulfur:" + NAMES[i]).equals(s)) {
                    state = i;
                }
            }
            this.metaOf[state] = v.meta;
            this.stateOf[v.meta & 15] = state;
        }
    }

    static boolean is(Spec.BlockSpec spec) {
        for (Spec.VariantSpec v : spec.variants) {
            if ("potent_sulfur".equals(v.special)) {
                return true;
            }
        }
        return false;
    }

    public int state(int meta) {
        return this.stateOf[meta & 15];
    }

    public int state(World world, int x, int y, int z) {
        return state(world.getBlockMetadata(x, y, z));
    }

    // ------------------------------------------------------------------ state

    /** validBlockState: dry with no water source above, else by the block below. */
    private int valid(World world, int x, int y, int z, int current) {
        if (!waterSource(world, x, y + 1, z)) {
            return DRY;
        }
        Block below = world.getBlock(x, y - 1, z);
        // causes_continuous_geyser_eruptions: lava, a source
        if (below.getMaterial() == Material.lava && world.getBlockMetadata(x, y - 1, z) == 0) {
            return CONTINUOUS;
        }
        // causes_periodic_geyser_eruptions: the magma block (no fluid)
        if ("magma_block".equals(ModBlocks.idAt(world, x, y - 1, z))) {
            boolean geyser = current == ERUPTING || current == DORMANT;
            if (!geyser && world.getTileEntity(x, y, z) instanceof Tile t) {
                t.countdown = -1;
            }
            return current == ERUPTING ? ERUPTING : DORMANT;
        }
        return WET;
    }

    /** Level.setBlock (flags 3) of another state, with onPlace. */
    void setState(World world, int x, int y, int z, int state) {
        world.setBlockMetadataWithNotify(x, y, z, this.metaOf[state], 3);
        onPlace(world, x, y, z, state);
    }

    /** onPlace: an erupting or continuous geyser starts its plume, with a sound and a vibration. */
    private void onPlace(World world, int x, int y, int z, int state) {
        if (state != ERUPTING && state != CONTINUOUS) {
            return;
        }
        world.addBlockEvent(x, y, z, this, 0, 0);
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + (state == CONTINUOUS ? ":block.potent_sulfur.geyser_continuous_eruption"
                : ":block.potent_sulfur.geyser_eruption"),
            1.0F,
            1.0F);
        // GameEvent.BLOCK_ACTIVATE
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 10, null);
    }

    /** getStateForPlacement and onPlace: put down, it takes the state its place gives. */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world.isRemote) {
            return;
        }
        int current = state(world, x, y, z);
        int state = valid(world, x, y, z, current);
        if (state != current) {
            setState(world, x, y, z, state);
        } else {
            onPlace(world, x, y, z, state);
        }
    }

    /** updateShape. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        super.onNeighborBlockChange(world, x, y, z, neighbor);
        if (world.isRemote) {
            return;
        }
        int current = state(world, x, y, z);
        int state = valid(world, x, y, z, current);
        if (state != current) {
            setState(world, x, y, z, state);
        }
    }

    /** triggerEvent: the plume starts over from now. */
    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (world.getTileEntity(x, y, z) instanceof Tile t) {
            t.eruptionTick = world.getTotalWorldTime();
        }
        return true;
    }

    /** animateTick: bubbles in the water above, and now and then the gas's sound. */
    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        // asking for the tile makes the client create it, so its gas and plume tickers run
        world.getTileEntity(x, y, z);
        if (state(world, x, y, z) == DRY || !waterSource(world, x, y + 1, z)) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            FutureOld.proxy.sulfurBubble(
                world,
                x + random.nextFloat(),
                y + 1 + random.nextFloat(),
                z + random.nextFloat());
        }
        if (random.nextInt(10) == 0) {
            world.playSound(x, y, z, FutureOld.MOD_ID + ":block.potent_sulfur.noxious_gas", 1.0F, 1.0F, false);
        }
    }

    /** A block entity: pistons do not move it. */
    @Override
    public int getMobilityFlag() {
        return 2;
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int meta) {
        return new Tile();
    }

    // ------------------------------------------------------------------ the water and the gas

    /** A water source: a still or flowing water block of level 0, or a waterlogged block. */
    public static boolean waterSource(World world, int x, int y, int z) {
        return Water.isSource(world, x, y, z) || Waterlog.isWaterlogged(world, x, y, z);
    }

    /** isGeyserPassableBlock: air or water, else a block with no collision. */
    private static boolean passable(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b.isAir(world, x, y, z) || b.getMaterial() == Material.water
            || b.getCollisionBoundingBoxFromPool(world, x, y, z) == null;
    }

    /** Height of the first non-water place above (through up to 4 sources) the gas can escape to, or MIN_VALUE. */
    public static int gasSource(World world, int x, int y, int z) {
        int maxY = y + 4 + 1;
        for (int yy = y + 1; yy <= maxY; yy++) {
            Block b = world.getBlock(x, yy, z);
            boolean logged = waterSource(world, x, yy, z);
            if (!logged || b.getMaterial() != Material.water && !passable(world, x, yy, z)) {
                if (b.isAir(world, x, yy, z) || passable(world, x, yy, z)) {
                    return yy;
                }
                break;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Whether the gas from this source reaches the place: passable, within 3, over water, with a clear line. */
    public static boolean reachedByGas(World world, int sx, int sy, int sz, double px, double py, double pz) {
        int bx = MathHelper.floor_double(px), by = MathHelper.floor_double(py), bz = MathHelper.floor_double(pz);
        if (!passable(world, bx, by, bz)) {
            return false;
        }
        double dx = px - (sx + 0.5D), dy = py - (sy + 0.5D), dz = pz - (sz + 0.5D);
        if (dx * dx + dy * dy + dz * dz > 9.0D) {
            return false;
        }
        if (!waterSource(world, bx, MathHelper.floor_double(py - 1.0D), bz)) {
            return false;
        }
        // ClipContext COLLIDER, fluids none (rayTraceBlocks moves its start: new vectors)
        MovingObjectPosition hit = world.func_147447_a(
            Vec3.createVectorHelper(sx + 0.5D, sy - 0.5D, sz + 0.5D),
            Vec3.createVectorHelper(px, py - 1.0D, pz),
            false,
            true,
            false);
        return hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK;
    }

    // ------------------------------------------------------------------ block entity

    /** PotentSulfurBlockEntity: its tickers by the state, on both sides. */
    public static class Tile extends TileEntity {

        /** waitingCountdown, in seconds. */
        int countdown = -1;
        /** The tick the plume started (setLevel: the world's time). */
        long eruptionTick = -1L;

        @Override
        public void updateEntity() {
            World world = this.worldObj;
            if (world == null || !(getBlockType() instanceof BlockPotentSulfur block)) {
                return;
            }
            if (this.eruptionTick == -1L) {
                this.eruptionTick = world.getTotalWorldTime();
            }
            int state = block.state(world.getBlockMetadata(this.xCoord, this.yCoord, this.zCoord));
            boolean client = world.isRemote;
            switch (state) {
                case WET:
                    if (client) {
                        gasTicker();
                    } else {
                        nauseaTicker();
                    }
                    break;
                case DORMANT:
                    if (client) {
                        gasTicker();
                    } else {
                        countdownTicker(block, state);
                        nauseaTicker();
                    }
                    break;
                case ERUPTING:
                    if (client) {
                        plumeTicker(":block.potent_sulfur.geyser_eruption_active");
                        launchTicker(true);
                    } else {
                        launchTicker(false);
                        countdownTicker(block, state);
                    }
                    break;
                case CONTINUOUS:
                    if (client) {
                        plumeTicker(":block.potent_sulfur.geyser_continuous_eruption_active");
                    }
                    launchTicker(client);
                    break;
                default:
                    break;
            }
        }

        /** SERVER_NAUSEA_EFFECT_TICKER: every half second, nausea for 4 s to those the gas reaches (by their eyes). */
        private void nauseaTicker() {
            World world = this.worldObj;
            if (world.getTotalWorldTime() % 10L != 0L) {
                return;
            }
            int x = this.xCoord, z = this.zCoord;
            int sy = gasSource(world, x, this.yCoord, z);
            if (sy == Integer.MIN_VALUE) {
                return;
            }
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 2.5D, sy, z - 2.5D, x + 3.5D, sy + 1.0D, z + 3.5D);
            @SuppressWarnings("unchecked")
            List<EntityLivingBase> list = world.getEntitiesWithinAABB(EntityLivingBase.class, box);
            for (EntityLivingBase e : list) {
                if (e.isEntityAlive() && reachedByGas(world, x, sy, z, e.posX, e.posY + e.getEyeHeight(), e.posZ)) {
                    e.addPotionEffect(new PotionEffect(Potion.confusion.id, 80, 0, true));
                }
            }
        }

        /** CLIENT_NOXIOUS_GAS_TICKER: every second, a cloud of gas at the source. */
        private void gasTicker() {
            World world = this.worldObj;
            if (world.getTotalWorldTime() % 20L != 0L) {
                return;
            }
            int sy = gasSource(world, this.xCoord, this.yCoord, this.zCoord);
            if (sy != Integer.MIN_VALUE) {
                FutureOld.proxy.noxiousGasCloud(world, this.xCoord + 0.5D, sy + 0.5D, this.zCoord + 0.5D);
            }
        }

        /** CLIENT_GEYSER_PLUME_TICKER: a plume every second from the eruption's start, its sound every two. */
        private void plumeTicker(String sound) {
            World world = this.worldObj;
            int x = this.xCoord, y = this.yCoord, z = this.zCoord;
            int sy = gasSource(world, x, y, z);
            if (sy == Integer.MIN_VALUE) {
                return;
            }
            long t = world.getTotalWorldTime() - this.eruptionTick;
            if (t % 20L == 0L) {
                FutureOld.proxy.geyser(world, x + 0.5D, sy, z + 0.5D, sy - y - 1);
            }
            if (t % 40L == 0L) {
                world.playSound(x + 0.5D, sy + 0.5D, z + 0.5D, FutureOld.MOD_ID + sound, 1.0F, 1.0F, false);
            }
        }

        /** Geyser countdown each second: dormant waits, erupting erupts, longer for more water above. */
        private void countdownTicker(BlockPotentSulfur block, int state) {
            World world = this.worldObj;
            if (world.getTotalWorldTime() % 20L != 0L) {
                return;
            }
            int x = this.xCoord, y = this.yCoord, z = this.zCoord;
            int sy = gasSource(world, x, y, z);
            if (sy == Integer.MIN_VALUE) {
                return;
            }
            if (this.countdown <= 0) {
                int waterBlocks = sy - y - 1;
                com.futureold.worldgen.util.RandomSource r = new XoroshiroRandomSource(world.getSeed() ^ GEYSER_SALT)
                    .forkPositional()
                    .at(x, y, z);
                if (state == DORMANT) {
                    this.countdown = 10 * (waterBlocks - 1) + r.nextIntBetweenInclusive(15, 30);
                } else {
                    r.nextInt();
                    this.countdown = waterBlocks - 1 + r.nextIntBetweenInclusive(1, 2);
                }
            }
            if (this.countdown > 0) {
                this.countdown--;
            }
            if (this.countdown == 0) {
                int next = state == DORMANT ? ERUPTING : DORMANT;
                block.setState(world, x, y, z, next);
                if (next == DORMANT) {
                    // GameEvent.BLOCK_DEACTIVATE
                    Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 9, null);
                }
            }
        }

        /** Lifts the entities in the column above; each side moves its own: server mobs, client its player and boat. */
        private void launchTicker(boolean client) {
            World world = this.worldObj;
            int x = this.xCoord, y = this.yCoord, z = this.zCoord;
            int sy = gasSource(world, x, y, z);
            if (sy == Integer.MIN_VALUE) {
                return;
            }
            int waterBlocks = sy - y - 1;
            int height = 6 * waterBlocks;
            for (int i = 0; i < 6 * waterBlocks; i++) {
                if (!passable(world, x, y + 1 + i, z)) {
                    height = i;
                    break;
                }
            }
            // new AABB(pos.above()).expandTowards(0, height - 1, 0)
            double minY = y + 1, maxY = y + 2;
            if (height - 1 < 0) {
                minY += height - 1;
            } else {
                maxY += height - 1;
            }
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, minY, z, x + 1, maxY, z + 1);
            @SuppressWarnings("unchecked")
            List<Entity> list = world.getEntitiesWithinAABB(Entity.class, box);
            for (Entity e : list) {
                if (!e.isEntityAlive()) {
                    continue;
                }
                // checkFallDistanceAccumulation
                if (e.motionY > -0.5D && e.fallDistance > 1.0F) {
                    e.fallDistance = 1.0F;
                }
                if (simulates(e, client) && !(e instanceof EntityPlayer p && p.capabilities.isFlying)
                    && e.ridingEntity == null
                    && !(e instanceof EntityDragon || e instanceof EntityDragonPart)
                    && e.motionY < 0.3F + waterBlocks * 0.1D) {
                    e.motionY += 0.2F;
                }
            }
        }

        /** canSimulateMovement: a player and the boat it steers move on its client, the rest on the server. */
        private static boolean simulates(Entity e, boolean client) {
            boolean own = e instanceof EntityPlayer
                || e instanceof EntityModBoat && e.riddenByEntity instanceof EntityPlayer;
            if (!client) {
                return !own;
            }
            return FutureOld.proxy.isOwnPlayer(e) || own && FutureOld.proxy.isOwnPlayer(e.riddenByEntity);
        }

        /** Its block's state changes in its meta: the same tile stays (Forge's default makes a new one). */
        @Override
        public boolean shouldRefresh(Block oldBlock, Block newBlock, int oldMeta, int newMeta, World world, int x, int y,
            int z) {
            return oldBlock != newBlock;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("countdown", this.countdown);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            if (tag.hasKey("countdown")) {
                this.countdown = tag.getInteger("countdown");
            }
        }
    }
}
