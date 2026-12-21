package com.futureold.entity;

import java.util.List;
import java.util.UUID;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityEnderCrystal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockTarget;
import com.futureold.block.Vibrations;
import com.futureold.compat.Height;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

/** Wind charge projectile: flies straight, deals 1 damage on hit and bursts. */
public abstract class EntityAbstractWindCharge extends EntityFireball implements IEntityAdditionalSpawnData {

    /** AbstractWindCharge.JUMP_SCALE: what the burst's push does for a jump (unused by the burst itself). */
    public static final double JUMP_SCALE = 0.25D;

    public double accelerationPower;
    private boolean leftOwner;
    private boolean hasBeenShot;
    private UUID ownerId;

    protected EntityAbstractWindCharge(World world) {
        super(world);
        setSize(0.3125F, 0.3125F);
        // makeBoundingBox: from 0.15 under its place
        this.yOffset = 0.15F;
        this.accelerationPower = 0.0D;
    }

    /** AbstractWindCharge(type, level, owner, x, y, z): there, the owner's. */
    protected EntityAbstractWindCharge(World world, Entity owner, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
        setOwner(owner);
    }

    /** Spawns it at a place, moving the given way. */
    protected EntityAbstractWindCharge(World world, double x, double y, double z, double dx, double dy, double dz) {
        this(world);
        setLocationAndAngles(x, y, z, this.rotationYaw, this.rotationPitch);
        setPosition(x, y, z);
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double s = l < 1.0E-4D ? 0.0D : 0.1D / l;
        this.motionX = dx * s;
        this.motionY = dy * s;
        this.motionZ = dz * s;
    }

    // ------------------------------------------------------------------ the owner

    public Entity getOwner() {
        if (this.shootingEntity == null && this.ownerId != null && !this.worldObj.isRemote) {
            for (Object o : this.worldObj.loadedEntityList) {
                if (o instanceof EntityLivingBase && this.ownerId.equals(((Entity) o).getUniqueID())) {
                    this.shootingEntity = (EntityLivingBase) o;
                    break;
                }
            }
            if (this.shootingEntity == null) {
                this.ownerId = null;
            }
        }
        return this.shootingEntity;
    }

    /** Projectile.setOwner (1.7.10's fireballs hold a living owner only). */
    public void setOwner(Entity owner) {
        this.shootingEntity = owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null;
        this.ownerId = this.shootingEntity != null ? this.shootingEntity.getUniqueID() : null;
    }

    private static Entity root(Entity e) {
        while (e.ridingEntity != null) {
            e = e.ridingEntity;
        }
        return e;
    }

    /** Projectile.isOutsideOwnerCollisionRange: no pickable one of its owner's mount and riders is about its way. */
    private boolean isOutsideOwnerCollisionRange() {
        Entity owner = getOwner();
        if (owner == null) {
            return true;
        }
        AxisAlignedBB aabb = this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        for (Entity e = root(owner); e != null; e = e.riddenByEntity) {
            if (e.canBeCollidedWith() && e.boundingBox.intersectsWith(aabb)) {
                return false;
            }
        }
        return true;
    }

    /** canHitEntity: Projectile's (pickable, alive; its owner's vehicle once left), not a wind charge or crystal. */
    protected boolean canHitEntity(Entity e) {
        if (e instanceof EntityAbstractWindCharge || e instanceof EntityEnderCrystal) {
            return false;
        }
        if (!e.canBeCollidedWith() || e.isDead || e.noClip) {
            return false;
        }
        Entity owner = getOwner();
        return owner == null || this.leftOwner || root(owner) != root(e);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        // Projectile.tick
        if (!this.hasBeenShot) {
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 3, getOwner());
            this.hasBeenShot = true;
        }
        if (!this.leftOwner) {
            this.leftOwner = isOutsideOwnerCollisionRange();
        }
        // AbstractHurtingProjectile.tick
        applyInertia();
        Entity owner = getOwner();
        boolean loaded = this.worldObj.getChunkProvider()
            .chunkExists(MathHelper.floor_double(this.posX) >> 4, MathHelper.floor_double(this.posZ) >> 4);
        if (!this.worldObj.isRemote && (owner != null && owner.isDead || !loaded)) {
            setDead();
            return;
        }
        // killIfTooHigh (AbstractWindCharge.killFromHeight): too high, it bursts
        if (!this.worldObj.isRemote
            && MathHelper.floor_double(this.posY) > Height.maxY(this.worldObj) + 30) {
            explode(this.posX, this.posY, this.posZ);
            setDead();
            return;
        }
        MovingObjectPosition hit = hitOnMoveVector();
        if (hit != null) {
            setPosition(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord);
        } else {
            setPosition(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        }
        onEntityUpdate();
        if (hit != null && !this.isDead) {
            hitTargetOrDeflectSelf(hit);
        }
        tickDeflection();
    }

    /** WindCharge's own count (no deflecting for its first ticks); nothing for a breeze's. */
    protected void tickDeflection() {}

    /** Whether something may turn it now (WindCharge.deflect: not in its first 5 ticks). */
    protected boolean canDeflect() {
        return true;
    }

    /** applyInertia: bubbles in water; its motion grows by the acceleration power along it, times the inertia (1). */
    private void applyInertia() {
        if (isInWater()) {
            for (int i = 0; i < 4; i++) {
                this.worldObj.spawnParticle(
                    "bubble",
                    this.posX - this.motionX * 0.25D,
                    this.posY - this.motionY * 0.25D,
                    this.posZ - this.motionZ * 0.25D,
                    this.motionX,
                    this.motionY,
                    this.motionZ);
            }
        }
        double l = Math.sqrt(this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ);
        if (l >= 1.0E-4D) {
            double s = this.accelerationPower / l;
            this.motionX += this.motionX * s;
            this.motionY += this.motionY * s;
            this.motionZ += this.motionZ * s;
        }
    }

    /** The block or nearest entity on its path this tick. */
    private MovingObjectPosition hitOnMoveVector() {
        MovingObjectPosition hit = this.worldObj.func_147447_a(
            Vec3.createVectorHelper(this.posX, this.posY, this.posZ),
            Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ),
            false,
            true,
            false);
        if (hit != null && hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            hit = null;
        }
        double tx = hit != null ? hit.hitVec.xCoord : this.posX + this.motionX;
        double ty = hit != null ? hit.hitVec.yCoord : this.posY + this.motionY;
        double tz = hit != null ? hit.hitVec.zCoord : this.posZ + this.motionZ;
        float margin = Math.max(0.0F, Math.min(0.3F, (this.ticksExisted - 2) / 20.0F));
        List<?> near = this.worldObj.getEntitiesWithinAABBExcludingEntity(
            this,
            this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ)
                .expand(1.0D, 1.0D, 1.0D));
        Entity best = null;
        Vec3 bestAt = null;
        double nearest = Double.MAX_VALUE;
        for (Object o : near) {
            Entity e = (Entity) o;
            if (!canHitEntity(e)) {
                continue;
            }
            MovingObjectPosition clip = e.boundingBox.expand(margin, margin, margin)
                .calculateIntercept(
                    Vec3.createVectorHelper(this.posX, this.posY, this.posZ),
                    Vec3.createVectorHelper(tx, ty, tz));
            if (clip != null) {
                double dx = clip.hitVec.xCoord - this.posX;
                double dy = clip.hitVec.yCoord - this.posY;
                double dz = clip.hitVec.zCoord - this.posZ;
                double dd = dx * dx + dy * dy + dz * dz;
                if (dd < nearest) {
                    nearest = dd;
                    best = e;
                    bestAt = clip.hitVec;
                }
            }
        }
        if (best != null) {
            MovingObjectPosition entityHit = new MovingObjectPosition(best);
            entityHit.hitVec = Vec3.createVectorHelper(bestAt.xCoord, bestAt.yCoord, bestAt.zCoord);
            return entityHit;
        }
        return hit;
    }

    /** hitTargetOrDeflectSelf: wind charges are turned by no entity (Breeze.deflection); a hit air block is none. */
    private void hitTargetOrDeflectSelf(MovingObjectPosition hit) {
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && this.worldObj.isAirBlock(hit.blockX, hit.blockY, hit.blockZ)) {
            return;
        }
        onHit(hit);
    }

    /** Projectile.onHit: the entity or block; where it landed heard; then (AbstractWindCharge.onHit) it is gone. */
    private void onHit(MovingObjectPosition hit) {
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY) {
            onHitEntity(hit.entityHit);
            Vibrations.emit(this.worldObj, hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord, 2, this);
        } else {
            BlockTarget.projectileHit(this, hit);
            onHitBlock(hit);
            Vibrations.emit(this.worldObj, hit.blockX + 0.5D, hit.blockY + 0.5D, hit.blockZ + 0.5D, 2, this);
        }
        if (!this.worldObj.isRemote) {
            setDead();
        }
    }

    /** Hitting an entity: 1 damage, then the burst. */
    private void onHitEntity(Entity target) {
        if (this.worldObj.isRemote) {
            return;
        }
        Entity owner = getOwner();
        if (owner instanceof EntityLivingBase) {
            ((EntityLivingBase) owner).setLastAttacker(target);
        }
        if (WindCharges.hurt(target, this, owner, 1.0F) && target instanceof EntityLivingBase && owner != null) {
            EnchantmentHelper.func_151384_a((EntityLivingBase) target, owner);
        }
        explode(this.posX, this.posY, this.posZ);
    }

    /** AbstractWindCharge.onHitBlock (server): the burst a quarter of a block out of the hit face. */
    private void onHitBlock(MovingObjectPosition hit) {
        if (this.worldObj.isRemote) {
            return;
        }
        double nx = hit.sideHit == 4 ? -1 : hit.sideHit == 5 ? 1 : 0;
        double ny = hit.sideHit == 0 ? -1 : hit.sideHit == 1 ? 1 : 0;
        double nz = hit.sideHit == 2 ? -1 : hit.sideHit == 3 ? 1 : 0;
        explode(hit.hitVec.xCoord + nx * 0.25D, hit.hitVec.yCoord + ny * 0.25D, hit.hitVec.zCoord + nz * 0.25D);
        setDead();
    }

    /** The burst there (server). */
    protected abstract void explode(double x, double y, double z);

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        // 1.7.10's fireball tick is not run: the hits are the charge's own
    }

    // ------------------------------------------------------------------ hit by others

    /** Only a player's swing deflects it, along the player's look. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (isEntityInvulnerable() || !(attacker instanceof EntityPlayer)
            || source.getSourceOfDamage() != attacker
            || this.worldObj.isRemote
            || !canDeflect()) {
            return false;
        }
        Vec3 look = attacker.getLookVec();
        if (look == null) {
            return false;
        }
        setBeenAttacked();
        this.motionX = look.xCoord;
        this.motionY = look.yCoord;
        this.motionZ = look.zCoord;
        this.velocityChanged = true;
        setOwner(attacker);
        this.accelerationPower = 0.1D;
        this.worldObj.playSoundEffect(
            attacker.posX,
            attacker.posY,
            attacker.posZ,
            FutureOld.MOD_ID + ":entity.player.attack.nodamage",
            1.0F,
            1.0F);
        return true;
    }

    /** push: a burst does not move it. */
    @Override
    public void addVelocity(double x, double y, double z) {}

    // ------------------------------------------------------------------ looks

    /** shouldBurn: false. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean canRenderOnFire() {
        return false;
    }

    /** The block light where it is (Entity's), not a fireball's full light. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        int x = MathHelper.floor_double(this.posX);
        int z = MathHelper.floor_double(this.posZ);
        double d = (this.boundingBox.maxY - this.boundingBox.minY) * 0.66D;
        int y = MathHelper.floor_double(this.posY - this.yOffset + d);
        if (this.worldObj.blockExists(x, y, z)) {
            return this.worldObj.getLightBrightnessForSkyBlocks(x, y, z, 0);
        }
        return 0;
    }

    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    // ------------------------------------------------------------------ saving and spawning

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        tag.setDouble("acceleration_power", this.accelerationPower);
        if (this.leftOwner) {
            tag.setBoolean("LeftOwner", true);
        }
        tag.setBoolean("HasBeenShot", this.hasBeenShot);
        Entity owner = getOwner();
        UUID id = owner != null ? owner.getUniqueID() : this.ownerId;
        if (id != null) {
            tag.setIntArray("Owner", EntityLlama.uuidToInts(id));
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        this.accelerationPower = tag.hasKey("acceleration_power") ? tag.getDouble("acceleration_power") : 0.1D;
        this.leftOwner = tag.getBoolean("LeftOwner");
        this.hasBeenShot = tag.getBoolean("HasBeenShot");
        int[] owner = tag.getIntArray("Owner");
        this.ownerId = owner.length == 4 ? EntityLlama.uuidFromInts(owner) : null;
    }

    /** Its motion and acceleration power, and its owner (1.7.10 sends a mod's entity's place only). */
    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeDouble(this.motionX);
        buf.writeDouble(this.motionY);
        buf.writeDouble(this.motionZ);
        buf.writeDouble(this.accelerationPower);
        Entity owner = getOwner();
        buf.writeInt(owner != null ? owner.getEntityId() : -1);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.motionX = buf.readDouble();
        this.motionY = buf.readDouble();
        this.motionZ = buf.readDouble();
        this.accelerationPower = buf.readDouble();
        Entity owner = this.worldObj.getEntityByID(buf.readInt());
        this.shootingEntity = owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null;
    }
}
