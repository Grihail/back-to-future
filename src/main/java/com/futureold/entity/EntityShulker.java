package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BannerPatterns;
import com.futureold.block.Vibrations;
import com.futureold.compat.Height;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Shulker: sticks to a block face, peeks and shoots bullets, armored when closed, teleports when hurt. */
public class EntityShulker extends EntityCreature implements IMob, AiMob {

    private static final int DATA_ATTACH_FACE_ID = 16;
    private static final int DATA_PEEK_ID = 17;
    private static final int DATA_COLOR_ID = 18;
    private static final int NO_COLOR = 16;
    private static final int DOWN = 0;
    /** Shulkers of the bullet's copy check (OTHER_SHULKER_SCAN_RADIUS, OTHER_SHULKER_LIMIT). */
    private static final int OTHER_SHULKER_SCAN_RADIUS = 8;
    private static final int OTHER_SHULKER_LIMIT = 5;
    private static final float PEEK_PER_TICK = 0.05F;
    private static final float COVERED_ARMOR = 20.0F;

    private final MobAi ai;
    private float currentPeekAmountO;
    private float currentPeekAmount;
    /** The block it came from (client), drawn from for 6 ticks after it moved to another. */
    private int[] clientOldAttachPosition;
    private int clientSideTeleportInterpolation;
    /** The face its box was made for (client: the face comes later than the position). */
    private int boxFace = -1;
    /** Whether the armor modifier "covered" is on. */
    private boolean covered;

    public EntityShulker(World world) {
        super(world);
        setSize(1.0F, 1.0F);
        this.isImmuneToFire = true;
        this.experienceValue = 5;
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new ShulkerLookControl();
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // registerGoals
        this.ai.goalSelector.addGoal(1, new Goals.LookAtPlayer(this.ai, 8.0F, 0.02F, true));
        this.ai.goalSelector.addGoal(4, new ShulkerAttackGoal());
        this.ai.goalSelector.addGoal(7, new ShulkerPeekGoal());
        this.ai.goalSelector.addGoal(8, new Goals.RandomLookAround(this.ai));
        this.ai.targetSelector.addGoal(1, new Goals.HurtByTarget(this.ai, EntityShulker.class).setAlertOthers());
        this.ai.targetSelector.addGoal(2, new ShulkerNearestAttackGoal());
        this.ai.targetSelector.addGoal(3, new ShulkerDefenseAttackGoal());
    }

    /** Registers the shulker and its bullet (26.3's client tracking ranges: 10 and 8 chunks). */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityShulker.class, "shulker", 13, mod, 160, 3, true);
        EntityRegistry.registerModEntity(EntityShulkerBullet.class, "shulker_bullet", 14, mod, 128, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {});
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_ATTACH_FACE_ID, (byte) DOWN);
        this.dataWatcher.addObject(DATA_PEEK_ID, (byte) 0);
        this.dataWatcher.addObject(DATA_COLOR_ID, (byte) NO_COLOR);
    }

    /** createAttributes: Mob's (follow range 16), health 30. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(30.0D);
    }

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.shulker.ambient";
    }

    /** playAmbientSound: none while shut. */
    @Override
    public void playLivingSound() {
        if (!isClosed()) {
            super.playLivingSound();
        }
    }

    /** AbstractGolem.getAmbientSoundInterval. */
    @Override
    public int getTalkInterval() {
        return 120;
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + (isClosed() ? ":entity.shulker.hurt_closed" : ":entity.shulker.hurt");
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.shulker.death";
    }

    /** MovementEmission.NONE: no steps. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** AbstractGolem.removeWhenFarAway. */
    @Override
    protected boolean canDespawn() {
        return false;
    }

    /** The loot table: a shell, half the time (with looting 56.25% and 6.25% a level more). */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {
        float chance = looting > 0 ? 0.5625F + 0.0625F * (looting - 1) : 0.5F;
        if (this.rand.nextFloat() < chance) {
            entityDropItem(ModItems.stack("shulker_shell", 1), 0.0F);
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setByte("AttachFace", (byte) getAttachFace());
        tag.setByte("Peek", (byte) getRawPeekAmount());
        tag.setByte("Color", this.dataWatcher.getWatchableObjectByte(DATA_COLOR_ID));
        tag.setBoolean("Covered", this.covered);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int face = tag.hasKey("AttachFace") ? tag.getByte("AttachFace") : DOWN;
        setAttachFace(face >= 0 && face < 6 ? face : DOWN);
        this.dataWatcher.updateObject(DATA_PEEK_ID, tag.getByte("Peek"));
        this.dataWatcher.updateObject(DATA_COLOR_ID, tag.hasKey("Color") ? tag.getByte("Color") : (byte) NO_COLOR);
        this.covered = tag.getBoolean("Covered");
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        // getDeltaMovement is always zero
        this.motionX = this.motionY = this.motionZ = 0.0D;
        super.onUpdate();
        if (!this.worldObj.isRemote && this.ridingEntity == null
            && !canStayAt(blockX(), blockY(), blockZ(), getAttachFace())) {
            findNewAttachment();
        }
        if (this.worldObj.isRemote && this.boxFace != getAttachFace()) {
            // onSyncedDataUpdated of the attach face
            this.boundingBox.setBB(makeBoundingBox());
        }
        if (updatePeekAmount()) {
            onPeekAmountChange();
        }
        if (this.worldObj.isRemote) {
            if (this.clientSideTeleportInterpolation > 0) {
                this.clientSideTeleportInterpolation--;
            } else {
                this.clientOldAttachPosition = null;
            }
            this.ignoreFrustumCheck = this.clientOldAttachPosition != null;
        }
    }

    private void findNewAttachment() {
        int face = findAttachableSurface(blockX(), blockY(), blockZ());
        if (face >= 0) {
            setAttachFace(face);
        } else {
            teleportSomewhere();
        }
    }

    /** Its body never turns (ShulkerBodyRotationControl does nothing). */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        return walked;
    }

    /** It does not move by itself (travel moves it by its movement, which is always zero). */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {}

    @Override
    public void addVelocity(double x, double y, double z) {}

    @Override
    @SideOnly(Side.CLIENT)
    public void setVelocity(double x, double y, double z) {}

    @Override
    public void knockBack(Entity source, float strength, double x, double z) {}

    /** push(Entity): others do not push it. */
    @Override
    public void applyEntityCollision(Entity other) {}

    /** canBeCollidedWith: others stand on it and bump into it, as on a block, while it lives. */
    @Override
    public AxisAlignedBB getBoundingBox() {
        return isEntityAlive() ? this.boundingBox : null;
    }

    /** Moved by a piston, then re-centered in its block. */
    @Override
    public void moveEntity(double dx, double dy, double dz) {
        if (this.ridingEntity != null) {
            super.moveEntity(dx, dy, dz);
            return;
        }
        if (dx == 0.0D && dy == 0.0D && dz == 0.0D) {
            return;
        }
        double minX = this.boundingBox.minX;
        double minY = this.boundingBox.minY;
        double minZ = this.boundingBox.minZ;
        double x = this.posX;
        double y = this.posY;
        double z = this.posZ;
        super.moveEntity(dx, dy, dz);
        setPosition(
            x + this.boundingBox.minX - minX,
            y + this.boundingBox.minY - minY,
            z + this.boundingBox.minZ - minZ);
    }

    /** Keeps it centered in its block with its box by face and lid; a new block shuts it. */
    @Override
    public void setPosition(double x, double y, double z) {
        if (this.dataWatcher == null) {
            // From Entity's constructor, before its data
            super.setPosition(x, y, z);
            return;
        }
        int ox = blockX();
        int oy = blockY();
        int oz = blockZ();
        if (this.ridingEntity != null) {
            this.posX = x;
            this.posY = y;
            this.posZ = z;
        } else {
            this.posX = MathHelper.floor_double(x) + 0.5D;
            this.posY = MathHelper.floor_double(y + 0.5D);
            this.posZ = MathHelper.floor_double(z) + 0.5D;
        }
        this.boundingBox.setBB(makeBoundingBox());
        if (this.ticksExisted != 0) {
            int nx = blockX();
            int ny = blockY();
            int nz = blockZ();
            if (nx != ox || ny != oy || nz != oz) {
                this.dataWatcher.updateObject(DATA_PEEK_ID, (byte) 0);
                if (this.worldObj.isRemote && this.ridingEntity == null
                    && !samePos(this.clientOldAttachPosition, nx, ny, nz)) {
                    this.clientOldAttachPosition = new int[] { ox, oy, oz };
                    this.clientSideTeleportInterpolation = 6;
                    this.prevPosX = this.lastTickPosX = this.posX;
                    this.prevPosY = this.lastTickPosY = this.posY;
                    this.prevPosZ = this.lastTickPosZ = this.posZ;
                }
            }
        }
    }

    private static boolean samePos(int[] p, int x, int y, int z) {
        return p != null && p[0] == x && p[1] == y && p[2] == z;
    }

    /** InterpolationHandler.NO_OP: the client puts it where the server says at once. */
    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }

    /** startRiding: on its bottom; stopRiding: the body turned back to 0, the client drawing it from where it was. */
    @Override
    public void mountEntity(Entity vehicle) {
        if (vehicle != null) {
            if (this.worldObj.isRemote) {
                this.clientOldAttachPosition = null;
                this.clientSideTeleportInterpolation = 0;
            }
            setAttachFace(DOWN);
            super.mountEntity(vehicle);
            return;
        }
        boolean wasRiding = this.ridingEntity != null;
        super.mountEntity(null);
        if (wasRiding) {
            if (this.worldObj.isRemote) {
                this.clientOldAttachPosition = new int[] { blockX(), blockY(), blockZ() };
            }
            this.prevRenderYawOffset = 0.0F;
            this.renderYawOffset = 0.0F;
        }
    }

    /** finalizeSpawn: facing south, its head too. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        this.rotationYaw = 0.0F;
        this.rotationYawHead = this.rotationYaw;
        this.prevRotationYaw = this.rotationYaw;
        this.prevRotationYawHead = this.rotationYawHead;
        return super.onSpawnWithEgg(data);
    }

    // ------------------------------------------------------------------ the box

    /** Its box: a block's, out of the attach face by as much as the lid is up (the physical peek). */
    private AxisAlignedBB makeBoundingBox() {
        this.boxFace = getAttachFace();
        return getProgressAabb(
            getAttachFace() ^ 1,
            getPhysicalPeek(this.currentPeekAmount),
            this.posX,
            this.posY,
            this.posZ);
    }

    /** How far its box goes out for how far the lid is up (eased). */
    private static float getPhysicalPeek(float amount) {
        return 0.5F - MathHelper.sin((0.5F + amount) * (float) Math.PI) * 0.5F;
    }

    public static AxisAlignedBB getProgressAabb(int direction, float progressTo, double x, double y, double z) {
        return getProgressDeltaAabb(direction, -1.0F, progressTo, x, y, z);
    }

    /** getProgressDeltaAabb (size 1): the part of the opening box between two progresses, out toward a side. */
    public static AxisAlignedBB getProgressDeltaAabb(int direction, float progressFrom, float progressTo, double x,
        double y, double z) {
        double[] box = { -0.5D, 0.0D, -0.5D, 0.5D, 1.0D, 0.5D };
        double maxMovement = Math.max(progressFrom, progressTo);
        double minMovement = Math.min(progressFrom, progressTo);
        double[] step = { Facing.offsetsXForSide[direction], Facing.offsetsYForSide[direction],
            Facing.offsetsZForSide[direction] };
        for (int a = 0; a < 3; a++) {
            // expandTowards
            double grow = step[a] * maxMovement;
            if (grow < 0.0D) {
                box[a] += grow;
            } else if (grow > 0.0D) {
                box[a + 3] += grow;
            }
            // contract
            double shrink = -step[a] * (1.0D + minMovement);
            if (shrink < 0.0D) {
                box[a] -= shrink;
            } else if (shrink > 0.0D) {
                box[a + 3] -= shrink;
            }
        }
        return AxisAlignedBB.getBoundingBox(box[0] + x, box[1] + y, box[2] + z, box[3] + x, box[4] + y, box[5] + z);
    }

    /** Grows its box with the lid, pushing what is in the way. */
    private void onPeekAmountChange() {
        this.height = getAttachFace() == DOWN && this.currentPeekAmount > 0.0F ? 1.0F + this.currentPeekAmount : 1.0F;
        this.boundingBox.setBB(makeBoundingBox());
        float physicalPeek = getPhysicalPeek(this.currentPeekAmount);
        float physicalPeekOld = getPhysicalPeek(this.currentPeekAmountO);
        int direction = getAttachFace() ^ 1;
        float push = physicalPeek - physicalPeekOld;
        if (push <= 0.0F) {
            return;
        }
        AxisAlignedBB area = getProgressDeltaAabb(
            direction,
            physicalPeekOld,
            physicalPeek,
            this.posX,
            this.posY,
            this.posZ);
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, area)) {
            Entity e = (Entity) o;
            if (!(e instanceof EntityShulker) && !e.noClip && !isPassengerOfSameVehicle(e)) {
                e.moveEntity(
                    push * Facing.offsetsXForSide[direction],
                    push * Facing.offsetsYForSide[direction],
                    push * Facing.offsetsZForSide[direction]);
            }
        }
    }

    private boolean isPassengerOfSameVehicle(Entity e) {
        return rootVehicle(this) == rootVehicle(e);
    }

    static Entity rootVehicle(Entity e) {
        while (e.ridingEntity != null) {
            e = e.ridingEntity;
        }
        return e;
    }

    @Override
    public float getEyeHeight() {
        return 0.5F * (getAttachFace() == DOWN && this.currentPeekAmount > 0.0F ? 1.0F + this.currentPeekAmount : 1.0F);
    }

    private boolean updatePeekAmount() {
        this.currentPeekAmountO = this.currentPeekAmount;
        float targetPeekAmount = getRawPeekAmount() * 0.01F;
        if (this.currentPeekAmount == targetPeekAmount) {
            return false;
        }
        if (this.currentPeekAmount > targetPeekAmount) {
            this.currentPeekAmount = MathHelper
                .clamp_float(this.currentPeekAmount - PEEK_PER_TICK, targetPeekAmount, 1.0F);
        } else {
            this.currentPeekAmount = MathHelper
                .clamp_float(this.currentPeekAmount + PEEK_PER_TICK, 0.0F, targetPeekAmount);
        }
        return true;
    }

    /** How far the lid is up, between ticks (the client's model). */
    public float getClientPeekAmount(float partial) {
        return this.currentPeekAmountO + (this.currentPeekAmount - this.currentPeekAmountO) * partial;
    }

    /** Where the client draws it off its place while it slides in from the old one (x, y, z), or null. */
    public double[] getRenderPosition(float partial) {
        if (this.clientOldAttachPosition == null || this.clientSideTeleportInterpolation <= 0) {
            return null;
        }
        double scale = (this.clientSideTeleportInterpolation - partial) / 6.0D;
        scale *= scale;
        return new double[] { -(blockX() - this.clientOldAttachPosition[0]) * scale,
            -(blockY() - this.clientOldAttachPosition[1]) * scale,
            -(blockZ() - this.clientOldAttachPosition[2]) * scale };
    }

    // ------------------------------------------------------------------ places

    private int blockX() {
        return MathHelper.floor_double(this.posX);
    }

    private int blockY() {
        return MathHelper.floor_double(this.posY);
    }

    private int blockZ() {
        return MathHelper.floor_double(this.posZ);
    }

    /** findAttachableSurface: the first face (down, up, north, south, west, east) it may hold to there, or -1. */
    protected int findAttachableSurface(int x, int y, int z) {
        for (int face = 0; face < 6; face++) {
            if (canStayAt(x, y, z, face)) {
                return face;
            }
        }
        return -1;
    }

    /** Whether it can stay here: empty place, a full face to hold to, room to open. */
    private boolean canStayAt(int x, int y, int z, int face) {
        if (isPositionBlocked(x, y, z)) {
            return false;
        }
        int opposite = face ^ 1;
        int nx = x + Facing.offsetsXForSide[face];
        int ny = y + Facing.offsetsYForSide[face];
        int nz = z + Facing.offsetsZForSide[face];
        if (!this.worldObj.blockExists(nx, ny, nz) || !isFaceFull(this.worldObj, nx, ny, nz, opposite, this)) {
            return false;
        }
        AxisAlignedBB fullyOpened = getProgressAabb(opposite, 1.0F, x + 0.5D, y, z + 0.5D)
            .contract(1.0E-6D, 1.0E-6D, 1.0E-6D);
        return this.worldObj.getCollidingBoundingBoxes(this, fullyOpened)
            .isEmpty();
    }

    /** isPositionBlocked: anything but air, or a moving piston's block in its own place. */
    private boolean isPositionBlocked(int x, int y, int z) {
        Block block = this.worldObj.getBlock(x, y, z);
        if (block.isAir(this.worldObj, x, y, z)) {
            return false;
        }
        return !(block == Blocks.piston_extension && x == blockX() && y == blockY() && z == blockZ());
    }

    /** Whether the block's collision fully covers that face of its cell. */
    public static boolean isFaceFull(World world, int x, int y, int z, int side, Entity entity) {
        Block block = world.getBlock(x, y, z);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        AxisAlignedBB cell = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        block.addCollisionBoxesToList(world, x, y, z, cell, boxes, entity);
        final double e = 1.0E-7D;
        for (AxisAlignedBB b : boxes) {
            boolean coversX = b.minX <= x + e && b.maxX >= x + 1 - e;
            boolean coversY = b.minY <= y + e && b.maxY >= y + 1 - e;
            boolean coversZ = b.minZ <= z + e && b.maxZ >= z + 1 - e;
            switch (side) {
                case 0:
                    if (b.minY <= y + e && coversX && coversZ) {
                        return true;
                    }
                    break;
                case 1:
                    if (b.maxY >= y + 1 - e && coversX && coversZ) {
                        return true;
                    }
                    break;
                case 2:
                    if (b.minZ <= z + e && coversX && coversY) {
                        return true;
                    }
                    break;
                case 3:
                    if (b.maxZ >= z + 1 - e && coversX && coversY) {
                        return true;
                    }
                    break;
                case 4:
                    if (b.minX <= x + e && coversY && coversZ) {
                        return true;
                    }
                    break;
                default:
                    if (b.maxX >= x + 1 - e && coversY && coversZ) {
                        return true;
                    }
                    break;
            }
        }
        return false;
    }

    /** Tries five spots within 8 to teleport to. */
    protected boolean teleportSomewhere() {
        if (!isEntityAlive()) {
            return false;
        }
        int ox = blockX();
        int oy = blockY();
        int oz = blockZ();
        for (int attempt = 0; attempt < 5; attempt++) {
            int tx = ox + this.rand.nextInt(17) - 8;
            int ty = oy + this.rand.nextInt(17) - 8;
            int tz = oz + this.rand.nextInt(17) - 8;
            if (ty > Height.minY(this.worldObj) && this.worldObj.isAirBlock(tx, ty, tz)
                && this.worldObj
                    .getCollidingBoundingBoxes(
                        this,
                        AxisAlignedBB.getBoundingBox(tx, ty, tz, tx + 1, ty + 1, tz + 1)
                            .contract(1.0E-6D, 1.0E-6D, 1.0E-6D))
                    .isEmpty()) {
                int face = findAttachableSurface(tx, ty, tz);
                if (face >= 0 && this.worldObj.getBlock(
                    tx + Facing.offsetsXForSide[face],
                    ty + Facing.offsetsYForSide[face],
                    tz + Facing.offsetsZForSide[face]) != Blocks.bedrock) {
                    // unRide
                    if (this.ridingEntity != null) {
                        mountEntity(null);
                    }
                    if (this.riddenByEntity != null) {
                        this.riddenByEntity.mountEntity(null);
                    }
                    setAttachFace(face);
                    playSound(FutureOld.MOD_ID + ":entity.shulker.teleport", 1.0F, 1.0F);
                    setPosition(tx + 0.5D, ty, tz + 0.5D);
                    Vibrations.emit(this.worldObj, ox + 0.5D, oy + 0.5D, oz + 0.5D, 14, this);
                    this.worldObj.playAuxSFX(
                        Potions.SHULKER_TELEPORT,
                        ox,
                        oy,
                        oz,
                        (blockX() - ox + 8 & 0xFF) << 16 | (blockY() - oy + 8 & 0xFF) << 8 | blockZ() - oz + 8 & 0xFF);
                    this.dataWatcher.updateObject(DATA_PEEK_ID, (byte) 0);
                    this.ai.setTarget(null);
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ hurt

    /** Arrows do nothing while shut; may teleport when below half health or hit by a shulker bullet. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isClosed() && source.getSourceOfDamage() instanceof EntityArrow) {
            return false;
        }
        if (!super.attackEntityFrom(source, amount)) {
            return false;
        }
        if (this.worldObj.isRemote) {
            return true;
        }
        this.ai.hurtBy(source);
        if (getHealth() < getMaxHealth() * 0.5D && this.rand.nextInt(4) == 0) {
            teleportSomewhere();
        } else if (source.isProjectile() && source.getSourceOfDamage() instanceof EntityShulkerBullet) {
            hitByShulkerBullet();
        }
        return true;
    }

    /** Hit by a shulker bullet while open: teleports and may leave a copy of itself. */
    private void hitByShulkerBullet() {
        double x = this.posX;
        double y = this.posY;
        double z = this.posZ;
        AxisAlignedBB oldBox = this.boundingBox.copy();
        if (isClosed() || !teleportSomewhere()) {
            return;
        }
        int shulkerCount = 0;
        for (Object o : this.worldObj.getEntitiesWithinAABB(
            EntityShulker.class,
            oldBox.expand(OTHER_SHULKER_SCAN_RADIUS, OTHER_SHULKER_SCAN_RADIUS, OTHER_SHULKER_SCAN_RADIUS))) {
            if (((Entity) o).isEntityAlive()) {
                shulkerCount++;
            }
        }
        float failureChance = (shulkerCount - 1) / (float) OTHER_SHULKER_LIMIT;
        if (!(this.worldObj.rand.nextFloat() < failureChance)) {
            EntityShulker baby = new EntityShulker(this.worldObj);
            baby.dataWatcher.updateObject(DATA_COLOR_ID, this.dataWatcher.getWatchableObjectByte(DATA_COLOR_ID));
            baby.setLocationAndAngles(x, y, z, 0.0F, 0.0F);
            this.worldObj.spawnEntityInWorld(baby);
        }
    }

    /** The armor of "covered" (20 while it is on). */
    @Override
    public int getTotalArmorValue() {
        return this.covered ? (int) COVERED_ARMOR : 0;
    }

    /** LivingEntity.getDamageAfterArmorAbsorb by 26.3's CombatRules (no toughness). */
    @Override
    protected float applyArmorCalculations(DamageSource source, float damage) {
        if (source.isUnblockable()) {
            return damage;
        }
        float totalArmor = getTotalArmorValue();
        float toughness = 2.0F;
        float realArmor = MathHelper.clamp_float(totalArmor - damage / toughness, totalArmor * 0.2F, 20.0F);
        return damage * (1.0F - realArmor / 25.0F);
    }

    // ------------------------------------------------------------------ data

    public int getAttachFace() {
        return this.dataWatcher.getWatchableObjectByte(DATA_ATTACH_FACE_ID);
    }

    private void setAttachFace(int face) {
        this.dataWatcher.updateObject(DATA_ATTACH_FACE_ID, (byte) face);
        this.boundingBox.setBB(makeBoundingBox());
    }

    private int getRawPeekAmount() {
        return this.dataWatcher.getWatchableObjectByte(DATA_PEEK_ID);
    }

    private boolean isClosed() {
        return getRawPeekAmount() == 0;
    }

    /** setRawPeekAmount: shut, it puts on "covered" with the close sound; open, takes it off with the open sound. */
    private void setRawPeekAmount(int amount) {
        if (!this.worldObj.isRemote) {
            this.covered = amount == 0;
            playSound(FutureOld.MOD_ID + (amount == 0 ? ":entity.shulker.close" : ":entity.shulker.open"), 1.0F, 1.0F);
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, amount == 0 ? 9 : 10, this);
        }
        this.dataWatcher.updateObject(DATA_PEEK_ID, (byte) amount);
    }

    /** Its color (DyeColor's id), or -1 for none. */
    public int getColor() {
        int color = this.dataWatcher.getWatchableObjectByte(DATA_COLOR_ID);
        return color != NO_COLOR && color >= 0 && color <= 15 ? color : -1;
    }

    /** Its color's name (the shulker box's), or null. */
    public String getColorName() {
        int color = getColor();
        return color < 0 ? null : BannerPatterns.COLOR_NAMES[color];
    }

    @Override
    public int getMaxHeadXRot() {
        return 180;
    }

    @Override
    public int getMaxHeadYRot() {
        return 180;
    }

    // ------------------------------------------------------------------ goals and look

    /** Look control that turns the head about the attach face. */
    private final class ShulkerLookControl extends LookControl {

        ShulkerLookControl() {
            super(EntityShulker.this.ai);
        }

        @Override
        public void tick() {
            if (resetXRotOnTick()) {
                this.ai.setXRot(0.0F);
            }
            if (this.lookAtCooldown > 0) {
                this.lookAtCooldown--;
                Float yRotD = getYRotD();
                if (yRotD != null) {
                    this.mob.rotationYawHead = MobAi.rotateTowards(this.mob.rotationYawHead, yRotD, this.yMaxRotSpeed);
                }
                this.ai.setXRot(MobAi.rotateTowards(this.mob.rotationPitch, 0.0F, this.xMaxRotAngle));
            } else {
                this.mob.rotationYawHead = MobAi
                    .rotateTowards(this.mob.rotationYawHead, this.mob.renderYawOffset, 10.0F);
            }
        }

        private Float getYRotD() {
            int up = getAttachFace() ^ 1;
            double[] forward = rotate(up, 0.0D, 0.0D, 1.0D);
            double ux = Facing.offsetsXForSide[up];
            double uy = Facing.offsetsYForSide[up];
            double uz = Facing.offsetsZForSide[up];
            // up x forward
            double rx = uy * forward[2] - uz * forward[1];
            double ry = uz * forward[0] - ux * forward[2];
            double rz = ux * forward[1] - uy * forward[0];
            double xd = this.wantedX - this.mob.posX;
            double yd = this.wantedY - eyeY(this.mob);
            double zd = this.wantedZ - this.mob.posZ;
            float deltaRight = (float) (rx * xd + ry * yd + rz * zd);
            float deltaForward = (float) (forward[0] * xd + forward[1] * yd + forward[2] * zd);
            if (!(Math.abs(deltaRight) > 1.0E-5F) && !(Math.abs(deltaForward) > 1.0E-5F)) {
                return null;
            }
            return (float) (Math.atan2(-deltaRight, deltaForward) * 180.0F / (float) Math.PI);
        }
    }

    /** Rotates a vector by the rotation of a side. */
    static double[] rotate(int side, double x, double y, double z) {
        double ax;
        double az;
        switch (side) {
            case 0:
                ax = Math.PI;
                az = 0.0D;
                break;
            case 2:
                ax = Math.PI / 2;
                az = Math.PI;
                break;
            case 3:
                ax = Math.PI / 2;
                az = 0.0D;
                break;
            case 4:
                ax = Math.PI / 2;
                az = Math.PI / 2;
                break;
            case 5:
                ax = Math.PI / 2;
                az = -Math.PI / 2;
                break;
            default:
                return new double[] { x, y, z };
        }
        double cz = Math.cos(az);
        double sz = Math.sin(az);
        double x1 = x * cz - y * sz;
        double y1 = x * sz + y * cz;
        double cx = Math.cos(ax);
        double sx = Math.sin(ax);
        return new double[] { x1, y1 * cx - z * sx, y1 * sx + z * cx };
    }

    /** Opens and shoots a bullet every 1-5.5 s at a target within 20. */
    private final class ShulkerAttackGoal extends Goal {

        private int attackTime;

        ShulkerAttackGoal() {
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase target = EntityShulker.this.ai.getTarget();
            return target != null && target.isEntityAlive()
                && EntityShulker.this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL;
        }

        @Override
        public void start() {
            this.attackTime = 20;
            setRawPeekAmount(100);
        }

        @Override
        public void stop() {
            setRawPeekAmount(0);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityShulker self = EntityShulker.this;
            if (self.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
                return;
            }
            this.attackTime--;
            EntityLivingBase target = self.ai.getTarget();
            if (target == null) {
                return;
            }
            self.ai.lookControl.setLookAt(target, 180.0F, 180.0F);
            double distance = self.getDistanceSqToEntity(target);
            if (distance < 400.0D) {
                if (this.attackTime <= 0) {
                    this.attackTime = 20 + self.rand.nextInt(10) * 20 / 2;
                    self.worldObj
                        .spawnEntityInWorld(new EntityShulkerBullet(self.worldObj, self, target, self.getAttachFace()));
                    self.playSound(
                        FutureOld.MOD_ID + ":entity.shulker.shoot",
                        2.0F,
                        (self.rand.nextFloat() - self.rand.nextFloat()) * 0.2F + 1.0F);
                }
            } else {
                self.ai.setTarget(null);
            }
        }
    }

    /** ShulkerPeekGoal: without a target, now and then (where it may stay) it peeks out 1 to 3 s. */
    private final class ShulkerPeekGoal extends Goal {

        private int peekTime;

        @Override
        public boolean canUse() {
            EntityShulker self = EntityShulker.this;
            return self.ai.getTarget() == null && self.rand.nextInt(reducedTickDelay(40)) == 0
                && self.canStayAt(self.blockX(), self.blockY(), self.blockZ(), self.getAttachFace());
        }

        @Override
        public boolean canContinueToUse() {
            return EntityShulker.this.ai.getTarget() == null && this.peekTime > 0;
        }

        @Override
        public void start() {
            this.peekTime = adjustedTickDelay(20 * (1 + EntityShulker.this.rand.nextInt(3)));
            setRawPeekAmount(30);
        }

        @Override
        public void stop() {
            if (EntityShulker.this.ai.getTarget() == null) {
                setRawPeekAmount(0);
            }
        }

        @Override
        public void tick() {
            this.peekTime--;
        }
    }

    /** Targets the nearest visible player within follow range. */
    private final class ShulkerNearestAttackGoal extends Goals.NearestAttackablePlayer {

        ShulkerNearestAttackGoal() {
            super(EntityShulker.this.ai, 10, true, null);
        }

        @Override
        public boolean canUse() {
            return EntityShulker.this.worldObj.difficultySetting != EnumDifficulty.PEACEFUL && super.canUse();
        }
    }

    /** In a team, targets the nearest visible monster. */
    private final class ShulkerDefenseAttackGoal extends Goals.NearestAttackableTarget {

        ShulkerDefenseAttackGoal() {
            super(EntityShulker.this.ai, EntityLivingBase.class, 10, true, e -> e instanceof IMob);
        }

        @Override
        public boolean canUse() {
            return EntityShulker.this.getTeam() != null && super.canUse();
        }

        @Override
        protected AxisAlignedBB getTargetSearchArea(double followDistance) {
            int face = getAttachFace();
            AxisAlignedBB box = EntityShulker.this.boundingBox;
            if (face >= 4) {
                return box.expand(4.0D, followDistance, followDistance);
            }
            return face >= 2 ? box.expand(followDistance, followDistance, 4.0D)
                : box.expand(followDistance, 4.0D, followDistance);
        }
    }
}
