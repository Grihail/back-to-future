package com.futureold.block;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.content.Spec;
import com.futureold.entity.EntityTags;
import com.futureold.entity.Glowing;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Bell: stand from block models, swinging body from its tile; meta is facing | attachment << 2. */
public class BlockBell extends BlockContainer implements BakedModels.Holder {

    public static final int FLOOR = 0, CEILING = 1, SINGLE_WALL = 2, DOUBLE_WALL = 3;
    public static final int EVENT_BELL_RING = 1;
    /** The facings (south, west, north, east) as 1.7.10's sides. */
    private static final int[] SIDE_OF = { 3, 4, 2, 5 };
    private static final float P = 1.0F / 16.0F;

    private final String name;
    private final String itemSprite;

    BlockBell(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.itemSprite = spec.variants.get(0).item;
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
        return BakedModels.particle(this.name);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return this.itemSprite == null ? null : FutureOld.MOD_ID + ":" + this.itemSprite;
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

    /** PushReaction.POPPED. */
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    // ------------------------------------------------------------------ the state

    public static int facing(int meta) {
        return meta & 3;
    }

    public static int attachment(int meta) {
        return meta >> 2 & 3;
    }

    private static int meta(int facing, int attachment) {
        return facing & 3 | attachment << 2;
    }

    /** The facing (south, west, north, east) of a horizontal side. */
    private static int facingOfSide(int side) {
        return side == 3 ? 0 : side == 4 ? 1 : side == 2 ? 2 : 3;
    }

    private static int opposite(int facing) {
        return (facing + 2) & 3;
    }

    private static ForgeDirection dir(int facing) {
        return ForgeDirection.getOrientation(SIDE_OF[facing]);
    }

    /** Along x (west, east)? */
    private static boolean alongX(int facing) {
        return (facing & 1) == 1;
    }

    /** The neighbor toward a facing holds on its face toward the bell (FaceAttached.canAttach: isFaceSturdy). */
    private static boolean sturdyToward(World world, int x, int y, int z, int facing) {
        ForgeDirection d = dir(facing);
        return Support.full(world, x + d.offsetX, y, z + d.offsetZ, d.getOpposite());
    }

    /** canSurvive: on its connection's support (a ceiling's middle; a floor's, a wall's whole face). */
    private static boolean canSurvive(World world, int x, int y, int z, int meta) {
        switch (attachment(meta)) {
            case FLOOR:
                return Support.full(world, x, y - 1, z, ForgeDirection.UP);
            case CEILING:
                return Support.center(world, x, y + 1, z, ForgeDirection.DOWN);
            default:
                return sturdyToward(world, x, y, z, facing(meta));
        }
    }

    /** Placement meta for the clicked side, or -1 if the bell cannot go there. */
    private static int placement(World world, int x, int y, int z, int side, int lookFacing) {
        if (side < 2) {
            int m = meta(lookFacing, side == 0 ? CEILING : FLOOR);
            return canSurvive(world, x, y, z, m) ? m : -1;
        }
        // clickedFace.getOpposite(): toward the block clicked
        int facing = opposite(facingOfSide(side));
        boolean doubleAttached = sturdyToward(world, x, y, z, facing) && sturdyToward(world, x, y, z, opposite(facing));
        int m = meta(facing, doubleAttached ? DOUBLE_WALL : SINGLE_WALL);
        if (canSurvive(world, x, y, z, m)) {
            return m;
        }
        boolean canAttachBelow = Support.full(world, x, y - 1, z, ForgeDirection.UP);
        m = meta(facing, canAttachBelow ? FLOOR : CEILING);
        return canSurvive(world, x, y, z, m) ? m : -1;
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        return super.canPlaceBlockOnSide(world, x, y, z, side) && placement(world, x, y, z, side, 2) >= 0;
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
        int m = placement(world, x, y, z, side, 2);
        return m < 0 ? 0 : m;
    }

    /** Floors and ceilings face the placer's way (getHorizontalDirection). */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int meta = world.getBlockMetadata(x, y, z);
        int a = attachment(meta);
        if (a == FLOOR || a == CEILING) {
            int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
            world.setBlockMetadataWithNotify(x, y, z, meta(look, a), 2);
        }
    }

    /** Drops the bell without support, re-attaches it to walls and rings it on a rising signal. */
    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, net.minecraft.block.Block neighbor) {
        if (world.isRemote) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int a = attachment(meta);
        int f = facing(meta);
        if (a == DOUBLE_WALL) {
            boolean here = sturdyToward(world, x, y, z, f);
            boolean there = sturdyToward(world, x, y, z, opposite(f));
            if (!here || !there) {
                if (!here && !there) {
                    dropBlockAsItem(world, x, y, z, meta, 0);
                    world.setBlockToAir(x, y, z);
                    return;
                }
                world.setBlockMetadataWithNotify(x, y, z, meta(here ? f : opposite(f), SINGLE_WALL), 3);
            }
        } else if (!canSurvive(world, x, y, z, meta)) {
            dropBlockAsItem(world, x, y, z, meta, 0);
            world.setBlockToAir(x, y, z);
            return;
        } else if (a == SINGLE_WALL && sturdyToward(world, x, y, z, opposite(f))) {
            world.setBlockMetadataWithNotify(x, y, z, meta(f, DOUBLE_WALL), 3);
        }
        TileEntity te = world.getTileEntity(x, y, z);
        if (te instanceof Tile) {
            Tile t = (Tile) te;
            boolean signal = world.isBlockIndirectlyGettingPowered(x, y, z);
            if (signal != t.powered) {
                if (signal) {
                    attemptToRing(world, x, y, z, -1, null);
                }
                t.powered = signal;
                t.markDirty();
            }
        }
    }

    // ------------------------------------------------------------------ ringing

    /** True if the hit lands on a side the bell swings to. */
    private static boolean isProperHit(int meta, int side, double clickY) {
        if (side < 2 || clickY > 0.8124F) {
            return false;
        }
        boolean sameAxis = side >= 4 == alongX(facing(meta));
        switch (attachment(meta)) {
            case FLOOR:
                return sameAxis;
            case SINGLE_WALL:
            case DOUBLE_WALL:
                return !sameAxis;
            default:
                return true;
        }
    }

    /** useWithoutItem: a proper hit rings it (and the use is done); another does nothing here. */
    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (!isProperHit(world.getBlockMetadata(x, y, z), side, hy)) {
            return false;
        }
        attemptToRing(world, x, y, z, side, player);
        return true;
    }

    /** onProjectileHit: a proper hit rings it (block/BlockTarget.projectileHit). */
    public static void projectileHit(World world, MovingObjectPosition hit, Entity projectile) {
        int meta = world.getBlockMetadata(hit.blockX, hit.blockY, hit.blockZ);
        if (isProperHit(meta, hit.sideHit, hit.hitVec.yCoord - hit.blockY)) {
            attemptToRing(world, hit.blockX, hit.blockY, hit.blockZ, hit.sideHit, projectile);
        }
    }

    /** Arrows that have rung a bell (an arrow tells the block it sticks in once; it keeps still after). */
    private static final Map<Entity, Boolean> ARROWS = new WeakHashMap<>();

    /** An arrow hitting it: where it hit is found again along its way (as the target's). */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !(entity instanceof EntityArrow) || ARROWS.containsKey(entity)) {
            return;
        }
        Vec3 from = Vec3.createVectorHelper(
            entity.posX - entity.motionX,
            entity.posY - entity.motionY,
            entity.posZ - entity.motionZ);
        Vec3 to = Vec3.createVectorHelper(
            entity.posX + entity.motionX,
            entity.posY + entity.motionY,
            entity.posZ + entity.motionZ);
        MovingObjectPosition hit = collisionRayTrace(world, x, y, z, from, to);
        if (hit != null) {
            ARROWS.put(entity, Boolean.TRUE);
            projectileHit(world, hit, entity);
        }
    }

    /** A wind burst's TRIGGER_BLOCK (entity/WindCharges): onExplosionHit rings it. */
    public static void explosionHit(World world, int x, int y, int z) {
        attemptToRing(world, x, y, z, -1, null);
    }

    /** Rings the bell toward the hit side with sound and a vibration. */
    public static boolean attemptToRing(World world, int x, int y, int z, int side, Entity ringer) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (world.isRemote || !(te instanceof Tile)) {
            return false;
        }
        int direction = side >= 0 ? side : SIDE_OF[facing(world.getBlockMetadata(x, y, z))];
        ((Tile) te).onHit(direction);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.bell.use", 2.0F, 1.0F);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, ringer);
        return true;
    }

    // ------------------------------------------------------------------ shapes

    /** Collision boxes of the bell and its holder for a meta. */
    private static float[][] boxes(int meta) {
        float[][] bell = { { 4, 4, 4, 12, 6, 12 }, { 5, 6, 5, 11, 13, 11 } };
        int f = facing(meta);
        boolean x = alongX(f);
        switch (attachment(meta)) {
            case FLOOR:
                return new float[][] { x ? new float[] { 4, 0, 0, 12, 16, 16 } : new float[] { 0, 0, 4, 16, 16, 12 } };
            case CEILING:
                return new float[][] { bell[0], bell[1], { 7, 13, 7, 9, 16, 9 } };
            case DOUBLE_WALL:
                return new float[][] { bell[0], bell[1],
                    x ? new float[] { 0, 13, 7, 16, 15, 9 } : new float[] { 7, 13, 0, 9, 15, 16 } };
            default: {
                // the arm from the wall (the facing's side) 13 out
                float[] arm;
                switch (f) {
                    case 0:
                        arm = new float[] { 7, 13, 3, 9, 15, 16 };
                        break;
                    case 1:
                        arm = new float[] { 0, 13, 7, 13, 15, 9 };
                        break;
                    case 2:
                        arm = new float[] { 7, 13, 0, 9, 15, 13 };
                        break;
                    default:
                        arm = new float[] { 3, 13, 7, 16, 15, 9 };
                        break;
                }
                return new float[][] { bell[0], bell[1], arm };
            }
        }
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float[] u = { 16, 16, 16, 0, 0, 0 };
        for (float[] b : boxes(world.getBlockMetadata(x, y, z))) {
            for (int i = 0; i < 3; i++) {
                u[i] = Math.min(u[i], b[i]);
                u[i + 3] = Math.max(u[i + 3], b[i + 3]);
            }
        }
        setBlockBounds(u[0] * P, u[1] * P, u[2] * P, u[3] * P, u[4] * P, u[5] * P);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** getCollisionShape: the same boxes. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        for (float[] b : boxes(world.getBlockMetadata(x, y, z))) {
            AxisAlignedBB box = AxisAlignedBB
                .getBoundingBox(x + b[0] * P, y + b[1] * P, z + b[2] * P, x + b[3] * P, y + b[4] * P, z + b[5] * P);
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
        setBlockBoundsBasedOnState(world, x, y, z);
    }

    // ------------------------------------------------------------------ the tile

    /** BellBlockEntity, with the bell's powered state. */
    public static class Tile extends TileEntity {

        private static final int DURATION = 50;
        private static final int GLOW_DURATION = 60;
        private static final int MIN_TICKS_BETWEEN_SEARCHES = 60;
        private static final int MAX_RESONATION_TICKS = 40;
        private static final int TICKS_BEFORE_RESONATION = 5;
        private static final double SEARCH_RADIUS = 48.0D;
        private static final double HEAR_BELL_RADIUS = 32.0D;
        private static final double HIGHLIGHT_RAIDERS_RADIUS = 48.0D;

        private long lastRingTimestamp;
        public int ticks;
        public boolean shaking;
        /** The side it was hit from (1.7.10's sides: 26.3's Direction 3D values). */
        public int clickDirection = 2;
        private List<EntityLivingBase> nearbyEntities;
        private boolean resonating;
        private int resonationTicks;
        boolean powered;

        /** triggerEvent 1 (both sides): the entities near, the swing toward the side hit, from its start. */
        @Override
        public boolean receiveClientEvent(int id, int data) {
            if (id == EVENT_BELL_RING) {
                updateEntities();
                this.resonationTicks = 0;
                this.clickDirection = data;
                this.ticks = 0;
                this.shaking = true;
                return true;
            }
            return super.receiveClientEvent(id, data);
        }

        /** onHit: swing again from the start, the event to the clients. */
        void onHit(int direction) {
            this.clickDirection = direction;
            if (this.shaking) {
                this.ticks = 0;
            } else {
                this.shaking = true;
            }
            this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, getBlockType(), EVENT_BELL_RING, direction);
        }

        @Override
        public void updateEntity() {
            if (this.shaking) {
                this.ticks++;
            }
            if (this.ticks >= DURATION) {
                this.shaking = false;
                this.ticks = 0;
            }
            if (this.ticks >= TICKS_BEFORE_RESONATION && this.resonationTicks == 0 && areRaidersNearby()) {
                this.resonating = true;
                if (!this.worldObj.isRemote) {
                    this.worldObj.playSoundEffect(
                        this.xCoord + 0.5D,
                        this.yCoord + 0.5D,
                        this.zCoord + 0.5D,
                        FutureOld.MOD_ID + ":block.bell.resonate",
                        1.0F,
                        1.0F);
                }
            }
            if (this.resonating) {
                if (this.resonationTicks < MAX_RESONATION_TICKS) {
                    this.resonationTicks++;
                } else {
                    if (this.worldObj.isRemote) {
                        showBellParticles();
                    } else {
                        makeRaidersGlow();
                    }
                    this.resonating = false;
                }
            }
        }

        private List<EntityLivingBase> entities() {
            return this.nearbyEntities == null ? Collections.<EntityLivingBase>emptyList() : this.nearbyEntities;
        }

        /** BlockPos.closerToCenterThan. */
        public boolean closer(Entity e, double dist) {
            double dx = this.xCoord + 0.5D - e.posX, dy = this.yCoord + 0.5D - e.posY, dz = this.zCoord + 0.5D - e.posZ;
            return dx * dx + dy * dy + dz * dz < dist * dist;
        }

        /** Finds living things nearby; on the server those within 32 hear the bell. */
        @SuppressWarnings("unchecked")
        private void updateEntities() {
            long now = this.worldObj.getTotalWorldTime();
            if (now > this.lastRingTimestamp + MIN_TICKS_BETWEEN_SEARCHES || this.nearbyEntities == null) {
                this.lastRingTimestamp = now;
                AxisAlignedBB box = AxisAlignedBB
                    .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 1, this.zCoord + 1)
                    .expand(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS);
                this.nearbyEntities = this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box);
            }
            if (!this.worldObj.isRemote) {
                for (EntityLivingBase e : this.nearbyEntities) {
                    if (e.isEntityAlive() && closer(e, HEAR_BELL_RADIUS)
                        && e instanceof com.futureold.entity.ai.brain.BrainMob) {
                        ((com.futureold.entity.ai.brain.BrainMob) e).getBrain()
                            .setMemory(com.futureold.entity.ai.brain.Memory.HEARD_BELL_TIME, now);
                    }
                }
            }
        }

        private boolean areRaidersNearby() {
            for (EntityLivingBase e : entities()) {
                if (e.isEntityAlive() && closer(e, HEAR_BELL_RADIUS) && EntityTags.is(e, "raiders")) {
                    return true;
                }
            }
            return false;
        }

        public boolean isRaiderWithinRange(EntityLivingBase e) {
            return e.isEntityAlive() && closer(e, HIGHLIGHT_RAIDERS_RADIUS) && EntityTags.is(e, "raiders");
        }

        /** Draws colored swirls toward each raider near the ringing bell. */
        private void showBellParticles() {
            int color = 16700985;
            int nearbyRaiderCount = 0;
            for (EntityLivingBase e : entities()) {
                if (closer(e, HIGHLIGHT_RAIDERS_RADIUS)) {
                    nearbyRaiderCount++;
                }
            }
            for (EntityLivingBase e : entities()) {
                if (!isRaiderWithinRange(e)) {
                    continue;
                }
                double dx = e.posX - this.xCoord, dz = e.posZ - this.zCoord;
                double distBtwn = Math.sqrt(dx * dx + dz * dz);
                double x3 = this.xCoord + 0.5F + 1.0D / distBtwn * dx;
                double z3 = this.zCoord + 0.5F + 1.0D / distBtwn * dz;
                int particleCount = MathHelper.clamp_int((nearbyRaiderCount - 21) / -2, 3, 15);
                for (int i = 0; i < particleCount; i++) {
                    color += 5;
                    this.worldObj.spawnParticle(
                        "mobSpell",
                        x3,
                        this.yCoord + 0.5F,
                        z3,
                        (color >> 16 & 255) / 255.0D,
                        (color >> 8 & 255) / 255.0D,
                        (color & 255) / 255.0D);
                }
            }
        }

        /** makeRaidersGlow: 3 s of glowing on the raiders within 48. */
        private void makeRaidersGlow() {
            if (Glowing.GLOWING == null) {
                return;
            }
            for (EntityLivingBase e : entities()) {
                if (isRaiderWithinRange(e)) {
                    e.addPotionEffect(new PotionEffect(Glowing.GLOWING.id, GLOW_DURATION));
                }
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("Powered", this.powered);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.powered = tag.getBoolean("Powered");
        }

        @Override
        @SideOnly(Side.CLIENT)
        public AxisAlignedBB getRenderBoundingBox() {
            return AxisAlignedBB
                .getBoundingBox(this.xCoord, this.yCoord, this.zCoord, this.xCoord + 1, this.yCoord + 1, this.zCoord + 1);
        }
    }
}
