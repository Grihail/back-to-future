package com.futureold.entity;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/** Llama spit: a small falling projectile that hurts what it hits and vanishes on blocks or water. */
public class EntityLlamaSpit extends Entity implements IEntityAdditionalSpawnData {

    private Entity owner;
    private UUID ownerId;
    private boolean leftOwner;
    private boolean hasBeenShot;

    public EntityLlamaSpit(World world) {
        super(world);
        setSize(0.25F, 0.25F);
    }

    /** LlamaSpit(level, owner): before its llama's eyes, half its width and a half out along its body's turn. */
    public EntityLlamaSpit(World world, EntityLlama owner) {
        this(world);
        setOwner(owner);
        double yaw = owner.renderYawOffset * Math.PI / 180.0D;
        setPosition(
            owner.posX - (owner.width + 1.0F) * 0.5D * MathHelper.sin((float) yaw),
            owner.posY + owner.getEyeHeight() - 0.1F,
            owner.posZ + (owner.width + 1.0F) * 0.5D * MathHelper.cos((float) yaw));
    }

    /** 26.3's client tracking range: 4 chunks; an update every 10 ticks, without its movement. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityLlamaSpit.class, "llama_spit", 27, mod, 64, 10, false);
    }

    @Override
    protected void entityInit() {}

    private void setOwner(Entity owner) {
        this.owner = owner;
        this.ownerId = owner == null ? null : owner.getUniqueID();
    }

    public Entity getOwner() {
        if (this.owner == null && this.ownerId != null && !this.worldObj.isRemote) {
            for (Object o : this.worldObj.loadedEntityList) {
                if (this.ownerId.equals(((Entity) o).getUniqueID())) {
                    this.owner = (Entity) o;
                    break;
                }
            }
            if (this.owner == null) {
                this.ownerId = null;
            }
        }
        return this.owner != null && this.owner.isDead && !this.worldObj.isRemote ? null : this.owner;
    }

    /** Aims along a direction with some random spread and sets the speed. */
    public void shoot(double xd, double yd, double zd, float pow, float uncertainty) {
        double len = Math.sqrt(xd * xd + yd * yd + zd * zd);
        if (len < 1.0E-4D) {
            xd = yd = zd = 0.0D;
        } else {
            xd /= len;
            yd /= len;
            zd /= len;
        }
        double dev = 0.0172275D * uncertainty;
        xd += dev * (this.rand.nextDouble() - this.rand.nextDouble());
        yd += dev * (this.rand.nextDouble() - this.rand.nextDouble());
        zd += dev * (this.rand.nextDouble() - this.rand.nextDouble());
        this.motionX = xd * pow;
        this.motionY = yd * pow;
        this.motionZ = zd * pow;
        double sd = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        this.rotationYaw = (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI);
        this.rotationPitch = (float) (Math.atan2(this.motionY, sd) * 180.0D / Math.PI);
        this.prevRotationYaw = this.rotationYaw;
        this.prevRotationPitch = this.rotationPitch;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        // Projectile.tick: the shot heard (PROJECTILE_SHOOT), whether it is clear of its owner
        if (!this.hasBeenShot) {
            if (!this.worldObj.isRemote) {
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 3, getOwner());
            }
            this.hasBeenShot = true;
        }
        if (!this.leftOwner) {
            this.leftOwner = isOutsideOwnerCollisionRange();
        }
        super.onUpdate();
        // LlamaSpit.tick
        double mx = this.motionX;
        double my = this.motionY;
        double mz = this.motionZ;
        MovingObjectPosition hit = hitOnMoveVector(mx, my, mz);
        if (hit != null) {
            onHit(hit);
        }
        double x = this.posX + mx;
        double y = this.posY + my;
        double z = this.posZ + mz;
        updateRotation();
        if (touchesNoAir()) {
            setDead();
        } else if (this.inWater) {
            setDead();
        } else {
            this.motionX = mx * 0.99D;
            this.motionY = my * 0.99D - 0.06D;
            this.motionZ = mz * 0.99D;
            setPosition(x, y, z);
        }
    }

    /** Projectile.isOutsideOwnerCollisionRange: no part of its owner's mount (and riders) in its moved box, grown 1. */
    private boolean isOutsideOwnerCollisionRange() {
        Entity o = getOwner();
        if (o == null) {
            return true;
        }
        AxisAlignedBB box = expandTowards(this.boundingBox, this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        Entity root = o;
        while (root.ridingEntity != null) {
            root = root.ridingEntity;
        }
        for (Entity e = root; e != null; e = e.riddenByEntity) {
            if (e.canBeCollidedWith() && box.intersectsWith(e.boundingBox)) {
                return false;
            }
        }
        return true;
    }

    /** Projectile.canHitEntity: what can be hit, not its owner's mount or riders until clear of them. */
    private boolean canHitEntity(Entity e) {
        if (!e.isEntityAlive() || !e.canBeCollidedWith()) {
            return false;
        }
        Entity o = getOwner();
        return o == null || this.leftOwner || !samePile(o, e);
    }

    private static boolean samePile(Entity a, Entity b) {
        Entity ra = a;
        while (ra.ridingEntity != null) {
            ra = ra.ridingEntity;
        }
        Entity rb = b;
        while (rb.ridingEntity != null) {
            rb = rb.ridingEntity;
        }
        return ra == rb;
    }

    /** What the move hits first: a block along the way, or the nearest entity crossed before it. */
    private MovingObjectPosition hitOnMoveVector(double mx, double my, double mz) {
        Vec3 from = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
        Vec3 to = Vec3.createVectorHelper(this.posX + mx, this.posY + my, this.posZ + mz);
        MovingObjectPosition blockHit = this.worldObj.func_147447_a(
            Vec3.createVectorHelper(from.xCoord, from.yCoord, from.zCoord),
            Vec3.createVectorHelper(to.xCoord, to.yCoord, to.zCoord),
            false,
            true,
            false);
        if (blockHit != null && blockHit.typeOfHit == MovingObjectPosition.MovingObjectType.MISS) {
            blockHit = null;
        }
        if (blockHit != null) {
            to = Vec3.createVectorHelper(blockHit.hitVec.xCoord, blockHit.hitVec.yCoord, blockHit.hitVec.zCoord);
        }
        float margin = Math.max(0.0F, Math.min(0.3F, (this.ticksExisted - 2) / 20.0F));
        AxisAlignedBB area = expandTowards(this.boundingBox, mx, my, mz).expand(1.0D, 1.0D, 1.0D);
        Entity hitEntity = null;
        Vec3 hitAt = null;
        double nearest = Double.MAX_VALUE;
        List<?> list = this.worldObj.getEntitiesWithinAABBExcludingEntity(this, area);
        for (Object o : list) {
            Entity e = (Entity) o;
            if (!canHitEntity(e)) {
                continue;
            }
            AxisAlignedBB bb = e.boundingBox.expand(margin, margin, margin);
            Vec3 at;
            if (bb.isVecInside(from)) {
                at = from;
            } else {
                MovingObjectPosition clip = bb.calculateIntercept(from, to);
                at = clip == null ? null : clip.hitVec;
            }
            if (at != null) {
                double dd = from.squareDistanceTo(at);
                if (dd < nearest) {
                    nearest = dd;
                    hitEntity = e;
                    hitAt = at;
                }
            }
        }
        if (hitEntity != null) {
            MovingObjectPosition r = new MovingObjectPosition(hitEntity);
            r.hitVec = hitAt;
            return r;
        }
        return blockHit;
    }

    private static AxisAlignedBB expandTowards(AxisAlignedBB b, double x, double y, double z) {
        return b.addCoord(x, y, z);
    }

    /** Hits the entity or block and plays the landing sound; a breeze deflects it. */
    private void onHit(MovingObjectPosition hit) {
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
            && WindCharges.deflected(this, hit.entityHit)) {
            return;
        }
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
            onHitEntity(hit.entityHit);
            if (!this.worldObj.isRemote) {
                Vibrations.emit(this.worldObj, hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord, 2, this);
            }
        } else if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            if (!this.worldObj.isRemote) {
                setDead();
                Vibrations.emit(this.worldObj, hit.blockX + 0.5D, hit.blockY + 0.5D, hit.blockZ + 0.5D, 2, this);
            }
        }
    }

    /** onHitEntity: 1 damage by spit, its owner the attacker (a living owner only). */
    private void onHitEntity(Entity target) {
        Entity o = getOwner();
        if (!(o instanceof EntityLivingBase) || this.worldObj.isRemote) {
            return;
        }
        target.attackEntityFrom(new SpitDamage(this, o), 1.0F);
    }

    /** Projectile.updateRotation: turning a fifth of the way to its motion each tick. */
    private void updateRotation() {
        double hd = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        this.rotationPitch = lerpRotation(
            this.prevRotationPitch,
            (float) (Math.atan2(this.motionY, hd) * 180.0D / Math.PI));
        this.rotationYaw = lerpRotation(
            this.prevRotationYaw,
            (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI));
    }

    private static float lerpRotation(float from, float to) {
        while (to - from < -180.0F) {
            from -= 360.0F;
        }
        while (to - from >= 180.0F) {
            from += 360.0F;
        }
        return from + 0.2F * (to - from);
    }

    /** Some block in its box is not air. */
    private boolean touchesNoAir() {
        int x0 = MathHelper.floor_double(this.boundingBox.minX);
        int x1 = MathHelper.floor_double(this.boundingBox.maxX);
        int y0 = MathHelper.floor_double(this.boundingBox.minY);
        int y1 = MathHelper.floor_double(this.boundingBox.maxY);
        int z0 = MathHelper.floor_double(this.boundingBox.minZ);
        int z1 = MathHelper.floor_double(this.boundingBox.maxZ);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (!this.worldObj.isAirBlock(x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Spit damage: "mob" death message, scaled by difficulty because its owner is a mob. */
    public static final class SpitDamage extends EntityDamageSourceIndirect {

        SpitDamage(Entity spit, Entity owner) {
            super("mob", spit, owner);
            setProjectile();
        }

        @Override
        public boolean isDifficultyScaled() {
            Entity o = getEntity();
            return o instanceof EntityLivingBase && !(o instanceof EntityPlayer);
        }
    }

    // ------------------------------------------------------------------ spawn and saving

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeDouble(this.motionX);
        buf.writeDouble(this.motionY);
        buf.writeDouble(this.motionZ);
        buf.writeFloat(this.rotationYaw);
        buf.writeFloat(this.rotationPitch);
        buf.writeInt(this.owner == null ? -1 : this.owner.getEntityId());
    }

    /** recreateFromPacket: its movement, and seven spit particles in its way (0.4 to 1 of it sideways). */
    @Override
    public void readSpawnData(ByteBuf buf) {
        this.motionX = buf.readDouble();
        this.motionY = buf.readDouble();
        this.motionZ = buf.readDouble();
        this.rotationYaw = this.prevRotationYaw = buf.readFloat();
        this.rotationPitch = this.prevRotationPitch = buf.readFloat();
        int id = buf.readInt();
        this.owner = id < 0 ? null : this.worldObj.getEntityByID(id);
        for (int i = 0; i < 7; i++) {
            double k = 0.4D + 0.1D * i;
            FutureOld.proxy.llamaSpit(
                this.worldObj,
                this.posX,
                this.posY,
                this.posZ,
                this.motionX * k,
                this.motionY,
                this.motionZ * k);
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (this.ownerId != null) {
            tag.setIntArray("Owner", EntityLlama.uuidToInts(this.ownerId));
        }
        tag.setBoolean("LeftOwner", this.leftOwner);
        tag.setBoolean("HasBeenShot", this.hasBeenShot);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.ownerId = EntityLlama.uuidFromInts(tag.getIntArray("Owner"));
        this.leftOwner = tag.getBoolean("LeftOwner");
        this.hasBeenShot = tag.getBoolean("HasBeenShot");
    }

    @Override
    public boolean isInRangeToRenderDist(double distSq) {
        double d = this.boundingBox.getAverageEdgeLength() * 4.0D;
        d *= 64.0D;
        return distSq < d * d;
    }
}
