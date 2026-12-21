package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.block.BlockTarget;
import com.futureold.block.Vibrations;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Shulker bullet: flies block by block toward its target, levitates what it hits. */
public class EntityShulkerBullet extends Entity {

    private static final double SPEED = 0.15D;
    /** Direction.Axis of the sides (down and up Y, north and south Z, west and east X): side / 2. */
    private static final int AXIS_Y = 0;
    private static final int AXIS_Z = 1;
    private static final int AXIS_X = 2;

    private Entity owner;
    private UUID ownerId;
    private Entity finalTarget;
    private UUID finalTargetId;
    /** The side it moves to (-1: none). */
    private int currentMoveDirection = -1;
    private int flightSteps;
    private double targetDeltaX;
    private double targetDeltaY;
    private double targetDeltaZ;
    private boolean leftOwner;
    private boolean hasBeenShot;

    public EntityShulkerBullet(World world) {
        super(world);
        setSize(0.3125F, 0.3125F);
        this.noClip = true;
    }

    /** Shot from the middle of its shulker's box toward a target, at first not along the axis of that face. */
    public EntityShulkerBullet(World world, EntityLivingBase owner, Entity target, int ownerFace) {
        this(world);
        this.owner = owner;
        this.ownerId = owner.getUniqueID();
        AxisAlignedBB box = owner.boundingBox;
        setLocationAndAngles(
            (box.minX + box.maxX) * 0.5D,
            (box.minY + box.maxY) * 0.5D,
            (box.minZ + box.maxZ) * 0.5D,
            this.rotationYaw,
            this.rotationPitch);
        this.finalTarget = target;
        this.finalTargetId = target.getUniqueID();
        this.currentMoveDirection = 1;
        selectNextMoveDirection(ownerFace >> 1, target);
    }

    @Override
    protected void entityInit() {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (this.ownerId != null) {
            tag.setTag("Owner", uuid(this.ownerId));
        }
        tag.setBoolean("LeftOwner", this.leftOwner);
        tag.setBoolean("HasBeenShot", this.hasBeenShot);
        if (this.finalTargetId != null) {
            tag.setTag("Target", uuid(this.finalTargetId));
        }
        if (this.currentMoveDirection >= 0) {
            tag.setByte("Dir", (byte) this.currentMoveDirection);
        }
        tag.setInteger("Steps", this.flightSteps);
        tag.setDouble("TXD", this.targetDeltaX);
        tag.setDouble("TYD", this.targetDeltaY);
        tag.setDouble("TZD", this.targetDeltaZ);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.ownerId = uuid(tag, "Owner");
        this.leftOwner = tag.getBoolean("LeftOwner");
        this.hasBeenShot = tag.getBoolean("HasBeenShot");
        this.flightSteps = tag.getInteger("Steps");
        this.targetDeltaX = tag.getDouble("TXD");
        this.targetDeltaY = tag.getDouble("TYD");
        this.targetDeltaZ = tag.getDouble("TZD");
        this.currentMoveDirection = tag.hasKey("Dir") ? tag.getByte("Dir") : -1;
        this.finalTargetId = uuid(tag, "Target");
    }

    /** UUIDUtil.CODEC: four ints, most significant first. */
    private static NBTTagIntArray uuid(UUID id) {
        long most = id.getMostSignificantBits();
        long least = id.getLeastSignificantBits();
        return new NBTTagIntArray(new int[] { (int) (most >> 32), (int) most, (int) (least >> 32), (int) least });
    }

    private static UUID uuid(NBTTagCompound tag, String key) {
        int[] a = tag.getIntArray(key);
        if (a.length != 4) {
            return null;
        }
        return new UUID((long) a[0] << 32 | a[1] & 0xFFFFFFFFL, (long) a[2] << 32 | a[3] & 0xFFFFFFFFL);
    }

    /** EntityReference.getEntity: the held one while it is there, else the loaded one of that UUID (or none). */
    private Entity resolve(Entity held, UUID id) {
        if (held != null && !held.isDead) {
            return held;
        }
        if (id == null) {
            return null;
        }
        for (Object o : this.worldObj.loadedEntityList) {
            Entity e = (Entity) o;
            if (!e.isDead && id.equals(e.getUniqueID())) {
                return e;
            }
        }
        return null;
    }

    /** Its owner; one not found is forgotten (so the loaded entities are not looked through again each tick). */
    private Entity getOwner() {
        this.owner = resolve(this.owner, this.ownerId);
        if (this.owner == null) {
            this.ownerId = null;
        }
        return this.owner;
    }

    // ------------------------------------------------------------------ flight

    /** Picks the next axis toward the target whose next block is free, and the flight time. */
    private void selectNextMoveDirection(int avoidAxis, Entity target) {
        double yOffset = 0.5D;
        int tx;
        int ty;
        int tz;
        if (target == null) {
            tx = blockX();
            ty = blockY() - 1;
            tz = blockZ();
        } else {
            yOffset = target.height * 0.5D;
            tx = MathHelper.floor_double(target.posX);
            ty = MathHelper.floor_double(target.boundingBox.minY + yOffset);
            tz = MathHelper.floor_double(target.posZ);
        }
        double targetX = tx + 0.5D;
        double targetY = ty + yOffset;
        double targetZ = tz + 0.5D;
        int selection = -1;
        double cx = tx + 0.5D - this.posX;
        double cy = ty + 0.5D - this.posY;
        double cz = tz + 0.5D - this.posZ;
        if (!(cx * cx + cy * cy + cz * cz < 4.0D)) {
            int x = blockX();
            int y = blockY();
            int z = blockZ();
            List<Integer> options = new ArrayList<>();
            if (avoidAxis != AXIS_X) {
                if (x < tx && this.worldObj.isAirBlock(x + 1, y, z)) {
                    options.add(5);
                } else if (x > tx && this.worldObj.isAirBlock(x - 1, y, z)) {
                    options.add(4);
                }
            }
            if (avoidAxis != AXIS_Y) {
                if (y < ty && this.worldObj.isAirBlock(x, y + 1, z)) {
                    options.add(1);
                } else if (y > ty && this.worldObj.isAirBlock(x, y - 1, z)) {
                    options.add(0);
                }
            }
            if (avoidAxis != AXIS_Z) {
                if (z < tz && this.worldObj.isAirBlock(x, y, z + 1)) {
                    options.add(3);
                } else if (z > tz && this.worldObj.isAirBlock(x, y, z - 1)) {
                    options.add(2);
                }
            }
            selection = this.rand.nextInt(6);
            if (options.isEmpty()) {
                for (int attempts = 5; !this.worldObj.isAirBlock(
                    x + Facing.offsetsXForSide[selection],
                    y + Facing.offsetsYForSide[selection],
                    z + Facing.offsetsZForSide[selection]) && attempts > 0; attempts--) {
                    selection = this.rand.nextInt(6);
                }
            } else {
                selection = options.get(this.rand.nextInt(options.size()));
            }
            targetX = this.posX + Facing.offsetsXForSide[selection];
            targetY = this.posY + Facing.offsetsYForSide[selection];
            targetZ = this.posZ + Facing.offsetsZForSide[selection];
        }
        this.currentMoveDirection = selection;
        double xa = targetX - this.posX;
        double ya = targetY - this.posY;
        double za = targetZ - this.posZ;
        double distance = Math.sqrt(xa * xa + ya * ya + za * za);
        if (distance == 0.0D) {
            this.targetDeltaX = 0.0D;
            this.targetDeltaY = 0.0D;
            this.targetDeltaZ = 0.0D;
        } else {
            this.targetDeltaX = xa / distance * SPEED;
            this.targetDeltaY = ya / distance * SPEED;
            this.targetDeltaZ = za / distance * SPEED;
        }
        // needsSync
        this.velocityChanged = true;
        this.flightSteps = 10 + this.rand.nextInt(5) * 10;
    }

    private static int axis(int side) {
        return side >> 1;
    }

    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            // checkDespawn
            setDead();
            return;
        }
        if (!this.worldObj.isRemote && !this.hasBeenShot) {
            // GameEvent.PROJECTILE_SHOOT
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 3, getOwner());
            this.hasBeenShot = true;
        }
        if (!this.worldObj.isRemote && !this.leftOwner) {
            this.leftOwner = isOutsideOwnerCollisionRange();
        }
        super.onUpdate();
        Entity target = null;
        MovingObjectPosition hitResult = null;
        if (!this.worldObj.isRemote) {
            target = this.finalTarget = resolve(this.finalTarget, this.finalTargetId);
            if (target == null) {
                this.finalTargetId = null;
            }
            if (target == null || !target.isEntityAlive()) {
                // applyGravity
                this.motionY -= 0.04D;
            } else {
                this.targetDeltaX = MathHelper.clamp_double(this.targetDeltaX * 1.025D, -1.0D, 1.0D);
                this.targetDeltaY = MathHelper.clamp_double(this.targetDeltaY * 1.025D, -1.0D, 1.0D);
                this.targetDeltaZ = MathHelper.clamp_double(this.targetDeltaZ * 1.025D, -1.0D, 1.0D);
                this.motionX += (this.targetDeltaX - this.motionX) * 0.2D;
                this.motionY += (this.targetDeltaY - this.motionY) * 0.2D;
                this.motionZ += (this.targetDeltaZ - this.motionZ) * 0.2D;
            }
            hitResult = getHitResultOnMoveVector();
        }
        setPosition(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        // applyEffectsFromBlocks
        func_145775_I();
        if (hitResult != null && !this.isDead) {
            hitTargetOrDeflectSelf(hitResult);
        }
        rotateTowardsMovement(0.5F);
        if (this.worldObj.isRemote) {
            FutureOld.proxy.endRod(
                this.worldObj,
                this.posX - this.motionX,
                this.posY - this.motionY + 0.15D,
                this.posZ - this.motionZ,
                0.0D,
                0.0D,
                0.0D);
        } else if (target != null && !this.isDead) {
            if (this.flightSteps > 0) {
                this.flightSteps--;
                if (this.flightSteps == 0) {
                    selectNextMoveDirection(
                        this.currentMoveDirection < 0 ? -1 : axis(this.currentMoveDirection),
                        target);
                }
            }
            if (this.currentMoveDirection >= 0) {
                int x = blockX();
                int y = blockY();
                int z = blockZ();
                int axis = axis(this.currentMoveDirection);
                if (this.worldObj.blockExists(
                    x + Facing.offsetsXForSide[this.currentMoveDirection],
                    y + Facing.offsetsYForSide[this.currentMoveDirection],
                    z + Facing.offsetsZForSide[this.currentMoveDirection])
                    && EntityShulker.isFaceFull(
                        this.worldObj,
                        x + Facing.offsetsXForSide[this.currentMoveDirection],
                        y + Facing.offsetsYForSide[this.currentMoveDirection],
                        z + Facing.offsetsZForSide[this.currentMoveDirection],
                        1,
                        this)) {
                    selectNextMoveDirection(axis, target);
                } else {
                    int px = MathHelper.floor_double(target.posX);
                    int py = MathHelper.floor_double(target.boundingBox.minY);
                    int pz = MathHelper.floor_double(target.posZ);
                    if (axis == AXIS_X && x == px || axis == AXIS_Z && z == pz || axis == AXIS_Y && y == py) {
                        selectNextMoveDirection(axis, target);
                    }
                }
            }
        }
    }

    private int blockX() {
        return MathHelper.floor_double(this.posX);
    }

    private int blockY() {
        return MathHelper.floor_double(this.posY);
    }

    private int blockZ() {
        return MathHelper.floor_double(this.posZ);
    }

    /** isOutsideOwnerCollisionRange: none of its owner's vehicle and riders, pickable, near its way. */
    private boolean isOutsideOwnerCollisionRange() {
        Entity owner = getOwner();
        if (owner == null) {
            return true;
        }
        AxisAlignedBB area = expandTowards(this.boundingBox, this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        for (Entity e = EntityShulker.rootVehicle(owner); e != null; e = e.riddenByEntity) {
            if (e.canBeCollidedWith() && area.intersectsWith(e.boundingBox)) {
                return false;
            }
        }
        return true;
    }

    /** canHitEntity: what may be hit (living and pickable), but its owner's vehicle and riders until it left them. */
    private boolean canHitEntity(Entity e) {
        if (!e.isEntityAlive() || !e.canBeCollidedWith() || e.noClip) {
            return false;
        }
        Entity owner = getOwner();
        return owner == null || this.leftOwner || EntityShulker.rootVehicle(owner) != EntityShulker.rootVehicle(e);
    }

    private static AxisAlignedBB expandTowards(AxisAlignedBB b, double x, double y, double z) {
        return b.addCoord(x, y, z);
    }

    /** The first block or entity hit along its move. */
    private MovingObjectPosition getHitResultOnMoveVector() {
        Vec3 from = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
        Vec3 to = Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        MovingObjectPosition hit = this.worldObj.func_147447_a(
            Vec3.createVectorHelper(from.xCoord, from.yCoord, from.zCoord),
            Vec3.createVectorHelper(to.xCoord, to.yCoord, to.zCoord),
            false,
            true,
            false);
        if (hit != null) {
            to = Vec3.createVectorHelper(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord);
        }
        float margin = Math.max(0.0F, Math.min(0.3F, (this.ticksExisted - 2) / 20.0F));
        AxisAlignedBB area = expandTowards(this.boundingBox, this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        Entity hitEntity = null;
        Vec3 hitAt = null;
        double nearest = Double.MAX_VALUE;
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, area)) {
            Entity e = (Entity) o;
            if (!canHitEntity(e)) {
                continue;
            }
            AxisAlignedBB bb = e.boundingBox.expand(margin, margin, margin);
            Vec3 at = clip(bb, from, to);
            if (at != null) {
                double dd = from.squareDistanceTo(at);
                if (dd < nearest) {
                    hitEntity = e;
                    hitAt = at;
                    nearest = dd;
                }
            }
        }
        if (hitEntity != null) {
            MovingObjectPosition r = new MovingObjectPosition(hitEntity);
            r.hitVec = hitAt;
            return r;
        }
        return hit;
    }

    /** AABB.clip: where the way from one point to another goes into the box (none if it starts in it). */
    static Vec3 clip(AxisAlignedBB b, Vec3 from, Vec3 to) {
        double[] scale = { 1.0D };
        double dx = to.xCoord - from.xCoord;
        double dy = to.yCoord - from.yCoord;
        double dz = to.zCoord - from.zCoord;
        boolean hit = false;
        if (dx > 1.0E-7D) {
            hit |= clipPoint(
                scale,
                dx,
                dy,
                dz,
                b.minX,
                b.minY,
                b.maxY,
                b.minZ,
                b.maxZ,
                from.xCoord,
                from.yCoord,
                from.zCoord);
        } else if (dx < -1.0E-7D) {
            hit |= clipPoint(
                scale,
                dx,
                dy,
                dz,
                b.maxX,
                b.minY,
                b.maxY,
                b.minZ,
                b.maxZ,
                from.xCoord,
                from.yCoord,
                from.zCoord);
        }
        if (dy > 1.0E-7D) {
            hit |= clipPoint(
                scale,
                dy,
                dz,
                dx,
                b.minY,
                b.minZ,
                b.maxZ,
                b.minX,
                b.maxX,
                from.yCoord,
                from.zCoord,
                from.xCoord);
        } else if (dy < -1.0E-7D) {
            hit |= clipPoint(
                scale,
                dy,
                dz,
                dx,
                b.maxY,
                b.minZ,
                b.maxZ,
                b.minX,
                b.maxX,
                from.yCoord,
                from.zCoord,
                from.xCoord);
        }
        if (dz > 1.0E-7D) {
            hit |= clipPoint(
                scale,
                dz,
                dx,
                dy,
                b.minZ,
                b.minX,
                b.maxX,
                b.minY,
                b.maxY,
                from.zCoord,
                from.xCoord,
                from.yCoord);
        } else if (dz < -1.0E-7D) {
            hit |= clipPoint(
                scale,
                dz,
                dx,
                dy,
                b.maxZ,
                b.minX,
                b.maxX,
                b.minY,
                b.maxY,
                from.zCoord,
                from.xCoord,
                from.yCoord);
        }
        if (!hit) {
            return null;
        }
        double s = scale[0];
        return Vec3.createVectorHelper(from.xCoord + s * dx, from.yCoord + s * dy, from.zCoord + s * dz);
    }

    private static boolean clipPoint(double[] scale, double da, double db, double dc, double point, double minB,
        double maxB, double minC, double maxC, double fromA, double fromB, double fromC) {
        double s = (point - fromA) / da;
        double pb = fromB + s * db;
        double pc = fromC + s * dc;
        if (0.0D < s && s < scale[0]
            && minB - 1.0E-7D < pb
            && pb < maxB + 1.0E-7D
            && minC - 1.0E-7D < pc
            && pc < maxC + 1.0E-7D) {
            scale[0] = s;
            return true;
        }
        return false;
    }

    /** hitTargetOrDeflectSelf: a block that is not air, or an entity, is hit; a breeze turns it back unhit. */
    private void hitTargetOrDeflectSelf(MovingObjectPosition hit) {
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && this.worldObj.isAirBlock(hit.blockX, hit.blockY, hit.blockZ)) {
            return;
        }
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
            && WindCharges.deflected(this, hit.entityHit)) {
            return;
        }
        onHit(hit);
    }

    /** onHit: the entity or block hit, where it landed heard; then it is gone. */
    private void onHit(MovingObjectPosition hit) {
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
            onHitEntity(hit.entityHit);
            Vibrations.emit(this.worldObj, hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord, 2, this);
        } else if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            // Projectile.onHitBlock: the block's onProjectileHit (a target)
            BlockTarget.projectileHit(this, hit);
            ((WorldServer) this.worldObj)
                .func_147487_a("largeexplode", this.posX, this.posY, this.posZ, 2, 0.2D, 0.2D, 0.2D, 0.0D);
            playSound(FutureOld.MOD_ID + ":entity.shulker_bullet.hit", 1.0F, 1.0F);
            Vibrations.emit(this.worldObj, hit.blockX + 0.5D, hit.blockY + 0.5D, hit.blockZ + 0.5D, 2, this);
        }
        destroy();
    }

    /** Hurts the target for 4 and gives it 10 seconds of levitation. */
    private void onHitEntity(Entity target) {
        Entity owner = getOwner();
        EntityLivingBase livingOwner = owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null;
        DamageSource source = new EntityDamageSourceIndirect("mob", this, livingOwner).setProjectile();
        if (target.attackEntityFrom(source, 4.0F) && target instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) target;
            if (livingOwner != null) {
                EnchantmentHelper.func_151384_a(living, livingOwner);
            }
            if (Levitation.LEVITATION != null) {
                living.addPotionEffect(new PotionEffect(Levitation.LEVITATION.id, 200));
            }
        }
    }

    /** destroy: gone, heard as damage. */
    private void destroy() {
        setDead();
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 7, this);
    }

    /** ProjectileUtil.rotateTowardsMovement: half way a tick toward where it moves. */
    private void rotateTowardsMovement(float rotationSpeed) {
        double lengthSqr = this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ;
        if (lengthSqr == 0.0D) {
            return;
        }
        double sd = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        this.rotationYaw = (float) (Math.atan2(this.motionZ, this.motionX) * 180.0F / (float) Math.PI) + 90.0F;
        this.rotationPitch = (float) (Math.atan2(sd, this.motionY) * 180.0F / (float) Math.PI) - 90.0F;
        while (this.rotationPitch - this.prevRotationPitch < -180.0F) {
            this.prevRotationPitch -= 360.0F;
        }
        while (this.rotationPitch - this.prevRotationPitch >= 180.0F) {
            this.prevRotationPitch += 360.0F;
        }
        while (this.rotationYaw - this.prevRotationYaw < -180.0F) {
            this.prevRotationYaw -= 360.0F;
        }
        while (this.rotationYaw - this.prevRotationYaw >= 180.0F) {
            this.prevRotationYaw += 360.0F;
        }
        this.rotationPitch = this.prevRotationPitch + (this.rotationPitch - this.prevRotationPitch) * rotationSpeed;
        this.rotationYaw = this.prevRotationYaw + (this.rotationYaw - this.prevRotationYaw) * rotationSpeed;
    }

    /** hurtServer: anything that hurts it breaks it, with a sound and sparks. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!this.worldObj.isRemote) {
            playSound(FutureOld.MOD_ID + ":entity.shulker_bullet.hurt", 1.0F, 1.0F);
            ((WorldServer) this.worldObj)
                .func_147487_a("crit", this.posX, this.posY, this.posZ, 15, 0.2D, 0.2D, 0.2D, 0.0D);
            destroy();
        }
        return true;
    }

    /** isPickable. */
    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    /** Projectile.getPickRadius. */
    @Override
    public float getCollisionBorderSize() {
        return 1.0F;
    }

    @Override
    public boolean isBurning() {
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distance) {
        return distance < 16384.0D;
    }

    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        return 15 << 20 | 15 << 4;
    }

    /** The client puts it where the server says (not pushed up out of blocks). */
    @Override
    @SideOnly(Side.CLIENT)
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }
}
