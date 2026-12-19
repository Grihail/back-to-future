package com.futureold.entity;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S0DPacketCollectItem;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.block.BlockTarget;
import com.futureold.item.ModItems;
import com.futureold.item.Tridents;
import com.grihail.modernposes.api.ModernPoses;
import com.grihail.modernposes.api.PoseSize;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/**
 * 26.3's ThrownTrident over its AbstractArrow (Projectile): 0.5 by 0.5, the trident item it is picked up as (its
 * enchantments count: "item"), an owner (a player by its UUID; a mob only while both are loaded: 1.7.10 has no lookup
 * of entities by UUID).
 * <ul>
 * <li>It flies with a gravity of 0.05 and a drag of 0.99 in the air and in water alike (getWaterInertia 0.99), leaving
 * bubbles in water; it turns to its flight. Along its way a block stops it (Block.COLLIDER: the hit's sound,
 * hit_ground first, then the arrow's), backed off 0.05, in the ground (shaking 7 ticks); a block taken from under it
 * lets it fall. A block hit takes it as a projectile's (a target, a chorus flower, a decorated pot:
 * BlockTarget.projectileHit).</li>
 * <li>Until it has dealt damage (or stayed 4 ticks in the ground) it hits the nearest entity on its way (boxes grown by
 * 0.3; not its owner and what rides with it before leaving them; a breeze turns it back): 8 damage (trident, a
 * projectile; Impaling's more to the aquatic), the target's thorns, Channeling's lightning; then its hit sound and
 * it bounces back (REVERSE at 0.02, 0.2, 0.02) to fall.</li>
 * <li>With Loyalty, once it has dealt damage, or flying back, and its owner is alive: it flies back through everything
 * to the owner's eyes (0.05 a level of pull, 0.015 a level up; its return sound once, 10), a mob's vanishing in reach;
 * an owner gone, it drops as an item if it may be picked up.</li>
 * <li>Picked up (in the ground or flying back, not shaking) by its owner or anyone if it has none, by its pickup rule
 * (allowed, creative only, or never: a drowned's), and by its owner when flying back; the pickup's animation.</li>
 * <li>It vanishes after 1200 ticks in the ground, unless it may be picked up and has Loyalty.</li>
 * </ul>
 * Drawn always (shouldRender), by client/TridentRender.Thrown; its glint is the item's.
 */
public class EntityThrownTrident extends Entity implements IProjectile, IEntityAdditionalSpawnData {

    /** AbstractArrow.Pickup. */
    public enum Pickup {
        DISALLOWED, ALLOWED, CREATIVE_ONLY
    }

    private static final int DATA_FLAGS = 16;
    private static final int DATA_IN_GROUND = 17;
    private static final int DATA_LOYALTY = 18;
    private static final int DATA_FOIL = 19;
    private static final int FLAG_NOPHYSICS = 2;
    private static final String ARROW_HIT = "random.bowhit";

    public Pickup pickup = Pickup.DISALLOWED;
    public int shakeTime;
    private int life;
    private int inGroundTime;
    private Block lastBlock;
    private int lastMeta;
    private String soundEvent = FutureOld.MOD_ID + ":item.trident.hit_ground";
    private ItemStack pickupItemStack = defaultPickup();
    private boolean dealtDamage;
    private int returnSoundTicks;
    private boolean noPhysics;
    private boolean leftOwner;
    private boolean leftOwnerChecked;
    private Entity owner;
    private UUID ownerUUID;
    private int ownerId = -1;

    public EntityThrownTrident(World world) {
        super(world);
        setSize(0.5F, 0.5F);
        this.ignoreFrustumCheck = true;
    }

    /** ThrownTrident(level, owner, item): from the owner's eyes less 0.1. */
    public EntityThrownTrident(World world, EntityLivingBase owner, ItemStack item) {
        this(world);
        setPickupItemStack(item.copy());
        setPosition(owner.posX, eyeY(owner) - 0.1D, owner.posZ);
        setOwner(owner);
        updateFromItem();
    }

    /** 26.3's tracking range 4 chunks, every 20 ticks with its velocity. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityThrownTrident.class, "trident", 46, mod, 64, 20, true);
    }

    private static ItemStack defaultPickup() {
        return ModItems.stack("trident", 1);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_FLAGS, (byte) 0);
        this.dataWatcher.addObject(DATA_IN_GROUND, (byte) 0);
        this.dataWatcher.addObject(DATA_LOYALTY, (byte) 0);
        this.dataWatcher.addObject(DATA_FOIL, (byte) 0);
    }

    /** The loyalty and the glint of its item. */
    private void updateFromItem() {
        this.dataWatcher.updateObject(DATA_LOYALTY, (byte) Tridents.returnAcceleration(this.pickupItemStack));
        this.dataWatcher.updateObject(
            DATA_FOIL,
            (byte) (this.pickupItemStack != null && this.pickupItemStack.isItemEnchanted() ? 1 : 0));
    }

    public boolean isFoil() {
        return this.dataWatcher.getWatchableObjectByte(DATA_FOIL) != 0;
    }

    private int loyalty() {
        return this.dataWatcher.getWatchableObjectByte(DATA_LOYALTY);
    }

    public boolean isInGround() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IN_GROUND) != 0;
    }

    private void setInGround(boolean inGround) {
        this.dataWatcher.updateObject(DATA_IN_GROUND, (byte) (inGround ? 1 : 0));
    }

    /** setNoPhysics: flying back through everything (the flag the client reads). */
    private void setNoPhysics(boolean noPhysics) {
        this.noPhysics = noPhysics;
        this.noClip = noPhysics;
        byte flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS);
        this.dataWatcher
            .updateObject(DATA_FLAGS, (byte) (noPhysics ? flags | FLAG_NOPHYSICS : flags & ~FLAG_NOPHYSICS));
    }

    public boolean isNoPhysics() {
        return this.worldObj.isRemote ? (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS) & FLAG_NOPHYSICS) != 0
            : this.noPhysics;
    }

    private void setPickupItemStack(ItemStack stack) {
        this.pickupItemStack = stack != null && stack.stackSize > 0 ? stack : defaultPickup();
    }

    /** getWeaponItem: the trident it is. */
    public ItemStack getWeaponItem() {
        return this.pickupItemStack;
    }

    // ------------------------------------------------------------------ the owner

    private void setOwner(Entity owner) {
        this.owner = owner;
        this.ownerUUID = owner == null ? null : owner.getUniqueID();
        this.ownerId = owner == null ? -1 : owner.getEntityId();
        if (owner instanceof EntityPlayer && this.pickup == Pickup.DISALLOWED) {
            this.pickup = Pickup.ALLOWED;
        }
    }

    /** Projectile.getOwner: the live one (a player found by its UUID in this world, the client's by its id). */
    public Entity getOwner() {
        if (this.owner != null && !this.owner.isDead && this.owner.worldObj == this.worldObj) {
            return this.owner;
        }
        if (this.worldObj.isRemote) {
            this.owner = this.ownerId >= 0 ? this.worldObj.getEntityByID(this.ownerId) : null;
        } else if (this.ownerUUID != null) {
            this.owner = this.worldObj.func_152378_a(this.ownerUUID);
        } else {
            this.owner = null;
        }
        return this.owner;
    }

    private boolean ownedBy(Entity e) {
        return e != null && this.ownerUUID != null && this.ownerUUID.equals(e.getUniqueID());
    }

    /** Entity.getEyePosition's y: a player's by its Modern Poses pose (1.7.10's own player has its eyes at posY). */
    private static double eyeY(Entity e) {
        if (e instanceof EntityPlayer) {
            PoseSize pose = ModernPoses.pose(e);
            return e.boundingBox.minY + (pose != null ? pose.eye : 1.62F);
        }
        return e.boundingBox.minY + e.getEyeHeight();
    }

    // ------------------------------------------------------------------ shooting

    /** Projectile.shoot: along a direction with a spread (0.0172275 a unit of uncertainty, triangular). */
    @Override
    public void setThrowableHeading(double x, double y, double z, float speed, float uncertainty) {
        double len = Math.sqrt(x * x + y * y + z * z);
        x = x / len + triangle(0.0172275D * uncertainty);
        y = y / len + triangle(0.0172275D * uncertainty);
        z = z / len + triangle(0.0172275D * uncertainty);
        this.motionX = x * speed;
        this.motionY = y * speed;
        this.motionZ = z * speed;
        double horizontal = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        this.rotationYaw = (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI);
        this.rotationPitch = (float) (Math.atan2(this.motionY, horizontal) * 180.0D / Math.PI);
        this.prevRotationYaw = this.rotationYaw;
        this.prevRotationPitch = this.rotationPitch;
        this.life = 0;
    }

    private double triangle(double spread) {
        return spread * (this.rand.nextDouble() - this.rand.nextDouble());
    }

    /**
     * Projectile.shootFromRotation: along the source's look (with a pitch offset), then the source's movement added
     * (its fall left out on the ground).
     */
    public void shootFromRotation(Entity source, float xRot, float yRot, float yOffset, float pow, float uncertainty) {
        float r = (float) Math.PI / 180.0F;
        float xd = -MathHelper.sin(yRot * r) * MathHelper.cos(xRot * r);
        float yd = -MathHelper.sin((xRot + yOffset) * r);
        float zd = MathHelper.cos(yRot * r) * MathHelper.cos(xRot * r);
        setThrowableHeading(xd, yd, zd, pow, uncertainty);
        this.motionX += source.motionX;
        this.motionY += source.onGround ? 0.0D : source.motionY;
        this.motionZ += source.motionZ;
    }

    /** A drowned's throw (Projectile.spawnProjectileUsingShoot). */
    public void shoot(double x, double y, double z, float pow, float uncertainty) {
        setThrowableHeading(x, y, z, pow, uncertainty);
    }

    // ------------------------------------------------------------------ the tick

    @Override
    public void onUpdate() {
        this.lastTickPosX = this.posX;
        this.lastTickPosY = this.posY;
        this.lastTickPosZ = this.posZ;
        onEntityUpdate();
        if (this.isDead) {
            return;
        }
        // ThrownTrident.tick
        if (this.inGroundTime > 4) {
            this.dealtDamage = true;
        }
        Entity currentOwner = getOwner();
        int loyalty = loyalty();
        if (loyalty > 0 && (this.dealtDamage || isNoPhysics()) && currentOwner != null) {
            if (!currentOwner.isEntityAlive()) {
                if (!this.worldObj.isRemote) {
                    if (this.pickup == Pickup.ALLOWED) {
                        entityDropItem(this.pickupItemStack.copy(), 0.1F);
                    }
                    setDead();
                }
                return;
            }
            double ex = currentOwner.posX - this.posX;
            double ey = eyeY(currentOwner) - this.posY;
            double ez = currentOwner.posZ - this.posZ;
            if (!(currentOwner instanceof EntityPlayer)
                && Math.sqrt(ex * ex + ey * ey + ez * ez) < currentOwner.width + 1.0D) {
                setDead();
                return;
            }
            boolean starts = !this.worldObj.isRemote && !this.noPhysics;
            setNoPhysics(true);
            if (starts) {
                syncState();
            }
            this.posY += ey * 0.015D * loyalty;
            double len = Math.sqrt(ex * ex + ey * ey + ez * ez);
            double accel = 0.05D * loyalty;
            this.motionX = this.motionX * 0.95D + (len == 0.0D ? 0.0D : ex / len * accel);
            this.motionY = this.motionY * 0.95D + (len == 0.0D ? 0.0D : ey / len * accel);
            this.motionZ = this.motionZ * 0.95D + (len == 0.0D ? 0.0D : ez / len * accel);
            if (this.returnSoundTicks == 0 && !this.worldObj.isRemote) {
                this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":item.trident.return", 10.0F, 1.0F);
            }
            this.returnSoundTicks++;
        }
        arrowTick();
    }

    /** AbstractArrow.tick. */
    private void arrowTick() {
        boolean physics = !isNoPhysics();
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.posY);
        int bz = MathHelper.floor_double(this.posZ);
        Block block = this.worldObj.getBlock(bx, by, bz);
        int meta = this.worldObj.getBlockMetadata(bx, by, bz);
        if (block.getMaterial() != net.minecraft.block.material.Material.air && physics) {
            AxisAlignedBB shape = block.getCollisionBoundingBoxFromPool(this.worldObj, bx, by, bz);
            if (shape != null && shape.isVecInside(Vec3.createVectorHelper(this.posX, this.posY, this.posZ))) {
                this.motionX = this.motionY = this.motionZ = 0.0D;
                setInGround(true);
            }
        }
        if (this.shakeTime > 0) {
            this.shakeTime--;
        }
        if (isWet()) {
            extinguish();
        }
        if (isInGround() && physics) {
            if (!this.worldObj.isRemote) {
                if ((this.lastBlock != block || this.lastMeta != meta) && shouldFall()) {
                    startFalling();
                } else {
                    tickDespawn();
                }
            }
            this.inGroundTime++;
            return;
        }
        this.inGroundTime = 0;
        double ox = this.posX, oy = this.posY, oz = this.posZ;
        if (this.inWater) {
            this.motionX *= 0.99D;
            this.motionY *= 0.99D;
            this.motionZ *= 0.99D;
            if (this.worldObj.isRemote) {
                for (int i = 0; i < 4; i++) {
                    this.worldObj.spawnParticle(
                        "bubble",
                        ox - this.motionX * 0.25D,
                        oy - this.motionY * 0.25D,
                        oz - this.motionZ * 0.25D,
                        this.motionX,
                        this.motionY,
                        this.motionZ);
                }
            }
        }
        double horizontal = Math.sqrt(this.motionX * this.motionX + this.motionZ * this.motionZ);
        float yRot = physics ? (float) (Math.atan2(this.motionX, this.motionZ) * 180.0D / Math.PI)
            : (float) (Math.atan2(-this.motionX, -this.motionZ) * 180.0D / Math.PI);
        float xRot = (float) (Math.atan2(this.motionY, horizontal) * 180.0D / Math.PI);
        this.rotationPitch = lerpRotation(this.rotationPitch, xRot);
        this.rotationYaw = lerpRotation(this.rotationYaw, yRot);
        checkLeftOwner();
        if (physics) {
            Vec3 from = Vec3.createVectorHelper(ox, oy, oz);
            Vec3 to = Vec3.createVectorHelper(ox + this.motionX, oy + this.motionY, oz + this.motionZ);
            MovingObjectPosition blockHit = this.worldObj.func_147447_a(from, to, false, true, false);
            stepMoveAndHit(blockHit);
        } else {
            setPosition(ox + this.motionX, oy + this.motionY, oz + this.motionZ);
        }
        if (!this.inWater) {
            this.motionX *= 0.99D;
            this.motionY *= 0.99D;
            this.motionZ *= 0.99D;
        }
        if (physics && !isInGround()) {
            this.motionY -= 0.05D;
        }
        this.leftOwnerChecked = false;
    }

    /** Projectile.lerpRotation: a fifth of the way, the short way round. */
    private static float lerpRotation(float rotO, float rot) {
        while (rot - rotO < -180.0F) {
            rotO -= 360.0F;
        }
        while (rot - rotO >= 180.0F) {
            rotO += 360.0F;
        }
        return rotO + 0.2F * (rot - rotO);
    }

    /** stepMoveAndHit: to the nearest entity hit, else the block hit, else its whole way. */
    private void stepMoveAndHit(MovingObjectPosition blockHit) {
        Vec3 initial = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
        Vec3 end = blockHit != null ? blockHit.hitVec
            : Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        MovingObjectPosition entityHit = this.worldObj.isRemote ? null : findHitEntity(initial, end);
        Vec3 next = entityHit != null ? entityHit.hitVec : end;
        setPosition(next.xCoord, next.yCoord, next.zCoord);
        func_145775_I();
        if (entityHit == null) {
            if (!this.isDead && blockHit != null) {
                onHitBlock(blockHit);
            }
        } else if (!this.isDead && !this.noPhysics) {
            if (!WindCharges.deflected(this, entityHit.entityHit)) {
                onHitEntity(entityHit.entityHit);
            }
            this.velocityChanged = true;
        }
    }

    /** ThrownTrident.findHitEntity: none after it dealt damage; else the nearest on the way (boxes grown by 0.3). */
    private MovingObjectPosition findHitEntity(Vec3 from, Vec3 to) {
        if (this.dealtDamage) {
            return null;
        }
        AxisAlignedBB area = this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        Entity best = null;
        Vec3 bestAt = null;
        double bestDist = Double.MAX_VALUE;
        for (Object o : this.worldObj.getEntitiesWithinAABBExcludingEntity(this, area)) {
            Entity e = (Entity) o;
            if (!canHitEntity(e)) {
                continue;
            }
            AxisAlignedBB bb = e.boundingBox.expand(0.3D, 0.3D, 0.3D);
            MovingObjectPosition clip = bb.calculateIntercept(from, to);
            Vec3 at = bb.isVecInside(from) ? from : clip == null ? null : clip.hitVec;
            if (at != null) {
                double d = from.squareDistanceTo(at);
                if (d < bestDist) {
                    bestDist = d;
                    best = e;
                    bestAt = at;
                }
            }
        }
        if (best == null) {
            return null;
        }
        MovingObjectPosition hit = new MovingObjectPosition(best);
        hit.hitVec = bestAt;
        return hit;
    }

    /**
     * AbstractArrow.canHitEntity: alive and pickable, not a player its player owner may not harm, not its owner (and
     * what rides with it) before it left them.
     */
    private boolean canHitEntity(Entity e) {
        if (e.isDead || !e.canBeCollidedWith()) {
            return false;
        }
        Entity o = getOwner();
        if (e instanceof EntityPlayer && o instanceof EntityPlayer && !((EntityPlayer) o).canAttackPlayer((EntityPlayer) e)) {
            return false;
        }
        return o == null || this.leftOwner || !sameVehicle(o, e);
    }

    private static Entity root(Entity e) {
        while (e.ridingEntity != null) {
            e = e.ridingEntity;
        }
        return e;
    }

    private static boolean sameVehicle(Entity a, Entity b) {
        return root(a) == root(b);
    }

    /** Projectile.checkLeftOwner: once out of its owner's (and their vehicle's) boxes. */
    private void checkLeftOwner() {
        if (this.leftOwner || this.leftOwnerChecked) {
            return;
        }
        this.leftOwnerChecked = true;
        Entity o = getOwner();
        if (o == null) {
            this.leftOwner = true;
            return;
        }
        AxisAlignedBB aabb = this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ)
            .expand(1.0D, 1.0D, 1.0D);
        Entity root = root(o);
        this.leftOwner = !intersectsRiders(root, aabb);
    }

    private static boolean intersectsRiders(Entity e, AxisAlignedBB aabb) {
        for (Entity x = e; x != null; x = x.riddenByEntity) {
            if (x.canBeCollidedWith() && aabb.intersectsWith(x.boundingBox)) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldFall() {
        AxisAlignedBB box = AxisAlignedBB
            .getBoundingBox(this.posX, this.posY, this.posZ, this.posX, this.posY, this.posZ)
            .expand(0.06D, 0.06D, 0.06D);
        return isInGround() && this.worldObj.getCollidingBoundingBoxes(this, box)
            .isEmpty();
    }

    private void startFalling() {
        setInGround(false);
        this.motionX *= this.rand.nextFloat() * 0.2F;
        this.motionY *= this.rand.nextFloat() * 0.2F;
        this.motionZ *= this.rand.nextFloat() * 0.2F;
        this.life = 0;
        this.velocityChanged = true;
        syncState();
    }

    /** ThrownTrident.tickDespawn: 1200 ticks in the ground, unless it may be picked up and has Loyalty. */
    private void tickDespawn() {
        if (this.pickup != Pickup.ALLOWED || loyalty() <= 0) {
            this.life++;
            if (this.life >= 1200) {
                setDead();
            }
        }
    }

    /** Not pushed by water while in the ground. */
    @Override
    public boolean isPushedByWater() {
        return !isInGround();
    }

    // ------------------------------------------------------------------ hits

    /** ThrownTrident.onHitEntity. */
    private void onHitEntity(Entity entity) {
        float dmg = 8.0F;
        Entity currentOwner = getOwner();
        DamageSource source = new EntityDamageSourceIndirect("trident", this, currentOwner == null ? this : currentOwner)
            .setProjectile();
        if (entity instanceof EntityLivingBase) {
            dmg += Tridents.damageBonus(this.pickupItemStack, (EntityLivingBase) entity);
        }
        this.dealtDamage = true;
        boolean wasHurt = entity.attackEntityFrom(source, dmg);
        if (wasHurt) {
            Tridents.channelOnHit(this.pickupItemStack, entity, getOwner());
            if (entity instanceof EntityLivingBase && currentOwner instanceof EntityLivingBase) {
                EnchantmentHelper.func_151384_a((EntityLivingBase) entity, currentOwner);
            }
        }
        this.worldObj.playSoundAtEntity(this, FutureOld.MOD_ID + ":item.trident.hit", 1.0F, 1.0F);
        // deflect(REVERSE, power 0.02, 0.2, 0.02)
        float rotation = 170.0F + this.rand.nextFloat() * 20.0F;
        this.motionX *= -0.02D * 0.5D;
        this.motionY *= -0.2D * 0.5D;
        this.motionZ *= -0.02D * 0.5D;
        this.rotationYaw += rotation;
        this.prevRotationYaw += rotation;
        syncState();
    }

    /** AbstractArrow.onHitBlock (with Projectile's and ThrownTrident's parts). */
    private void onHitBlock(MovingObjectPosition hit) {
        this.lastBlock = this.worldObj.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        this.lastMeta = this.worldObj.getBlockMetadata(hit.blockX, hit.blockY, hit.blockZ);
        if (!this.worldObj.isRemote) {
            BlockTarget.projectileHit(this, hit);
            Tridents.channelOnBlock(
                getOwner(),
                this.pickupItemStack,
                this.worldObj,
                hit.blockX,
                hit.blockY,
                hit.blockZ,
                hit.hitVec.xCoord,
                hit.hitVec.yCoord,
                hit.hitVec.zCoord);
        }
        setPosition(
            this.posX - Math.signum(this.motionX) * 0.05D,
            this.posY - Math.signum(this.motionY) * 0.05D,
            this.posZ - Math.signum(this.motionZ) * 0.05D);
        this.motionX = this.motionY = this.motionZ = 0.0D;
        if (!this.worldObj.isRemote) {
            this.worldObj.playSoundAtEntity(this, this.soundEvent, 1.0F, 1.2F / (this.rand.nextFloat() * 0.2F + 0.9F));
        }
        setInGround(true);
        this.shakeTime = 7;
        this.soundEvent = ARROW_HIT;
        this.velocityChanged = true;
        syncState();
    }

    // ------------------------------------------------------------------ the clients' copy

    public boolean hasDealtDamage() {
        return this.dealtDamage;
    }

    /**
     * The server's exact state to the clients that track it (SignNet.TridentState), each time it changed: a client's
     * copy flies on by itself and finds no entity hits, so it would stick where the server's bounced off an entity (a
     * mob, a painting) and then hang in the air by 1.7.10's sparse positions.
     */
    private void syncState() {
        if (this.worldObj instanceof WorldServer) {
            com.futureold.network.SignNet.sendTridentState(this);
        }
    }

    /** The server's state on a client (SignNet.TridentState). */
    public void applyState(double x, double y, double z, double mx, double my, double mz, float yaw, float pitch,
        boolean inGround, boolean dealtDamage, int shake) {
        setPosition(x, y, z);
        this.motionX = mx;
        this.motionY = my;
        this.motionZ = mz;
        setRotation(yaw, pitch);
        setInGround(inGround);
        this.dealtDamage = dealtDamage;
        this.shakeTime = shake;
        if (!inGround) {
            this.inGroundTime = 0;
        }
    }

    // ------------------------------------------------------------------ pickup

    /** ThrownTrident.playerTouch: its owner's, or anyone's if it has none. */
    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (this.worldObj.isRemote || !(ownedBy(player) || this.ownerUUID == null)) {
            return;
        }
        if ((isInGround() || isNoPhysics()) && this.shakeTime <= 0 && tryPickup(player)) {
            if (this.worldObj instanceof WorldServer && player instanceof EntityPlayerMP) {
                ((WorldServer) this.worldObj).getEntityTracker()
                    .func_151247_a(this, new S0DPacketCollectItem(getEntityId(), player.getEntityId()));
            }
            player.onItemPickup(this, 1);
            setDead();
        }
    }

    /** tryPickup: by its rule, or its owner's while it flies back. */
    private boolean tryPickup(EntityPlayer player) {
        boolean picked;
        switch (this.pickup) {
            case ALLOWED:
                picked = player.inventory.addItemStackToInventory(this.pickupItemStack.copy());
                break;
            case CREATIVE_ONLY:
                picked = player.capabilities.isCreativeMode;
                break;
            default:
                picked = false;
                break;
        }
        return picked || isNoPhysics() && ownedBy(player)
            && player.inventory.addItemStackToInventory(this.pickupItemStack.copy());
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canAttackWithItem() {
        return false;
    }

    @Override
    public float getShadowSize() {
        return 0.0F;
    }

    // ------------------------------------------------------------------ saving and syncing

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setShort("life", (short) this.life);
        if (this.lastBlock != null) {
            tag.setString("inBlock", Block.blockRegistry.getNameForObject(this.lastBlock));
            tag.setByte("inData", (byte) this.lastMeta);
        }
        tag.setByte("shake", (byte) this.shakeTime);
        tag.setBoolean("inGround", isInGround());
        tag.setByte("pickup", (byte) this.pickup.ordinal());
        tag.setDouble("damage", 2.0D);
        tag.setBoolean("crit", false);
        tag.setByte("PierceLevel", (byte) 0);
        tag.setString("SoundEvent", this.soundEvent);
        tag.setTag("item", this.pickupItemStack.writeToNBT(new NBTTagCompound()));
        tag.setBoolean("DealtDamage", this.dealtDamage);
        tag.setBoolean("LeftOwner", this.leftOwner);
        if (this.ownerUUID != null) {
            tag.setString("Owner", this.ownerUUID.toString());
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.life = tag.getShort("life");
        this.lastBlock = tag.hasKey("inBlock") ? Block.getBlockFromName(tag.getString("inBlock")) : null;
        if (this.lastBlock == Blocks.air) {
            this.lastBlock = null;
        }
        this.lastMeta = tag.getByte("inData") & 255;
        this.shakeTime = tag.getByte("shake") & 255;
        setInGround(tag.getBoolean("inGround"));
        int p = tag.getByte("pickup");
        this.pickup = p >= 0 && p < Pickup.values().length ? Pickup.values()[p] : Pickup.DISALLOWED;
        if (tag.hasKey("SoundEvent")) {
            this.soundEvent = tag.getString("SoundEvent");
        }
        setPickupItemStack(
            tag.hasKey("item", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null);
        this.dealtDamage = tag.getBoolean("DealtDamage");
        this.leftOwner = tag.getBoolean("LeftOwner");
        if (tag.hasKey("Owner", 8)) {
            try {
                this.ownerUUID = UUID.fromString(tag.getString("Owner"));
            } catch (IllegalArgumentException e) {
                this.ownerUUID = null;
            }
        }
        updateFromItem();
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        Entity o = getOwner();
        buf.writeInt(o == null ? -1 : o.getEntityId());
        buf.writeDouble(this.motionX);
        buf.writeDouble(this.motionY);
        buf.writeDouble(this.motionZ);
        buf.writeFloat(this.rotationYaw);
        buf.writeFloat(this.rotationPitch);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.ownerId = buf.readInt();
        this.motionX = buf.readDouble();
        this.motionY = buf.readDouble();
        this.motionZ = buf.readDouble();
        this.rotationYaw = this.prevRotationYaw = buf.readFloat();
        this.rotationPitch = this.prevRotationPitch = buf.readFloat();
    }

    /**
     * Positions from the server's tracker: set at once (as 1.7.10's arrow), its own flight goes on from there; not while
     * it is in the ground, where the exact state (applyState) put it - the tracker's are 1/32 steps and late.
     */
    @Override
    public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int steps) {
        if (isInGround() && !isNoPhysics()) {
            return;
        }
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }

    @Override
    public void setVelocity(double x, double y, double z) {
        this.motionX = x;
        this.motionY = y;
        this.motionZ = z;
    }
}
