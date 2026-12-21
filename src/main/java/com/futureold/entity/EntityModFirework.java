package com.futureold.entity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityFireworkRocket;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.block.BlockTarget;
import com.futureold.block.Vibrations;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

/** 26.3 firework rocket: flies or boosts a gliding player, hits entities and blocks, explosions hurt. */
public class EntityModFirework extends EntityFireworkRocket implements IEntityAdditionalSpawnData {

    /** The rocket's item stays in vanilla's watcher slot 8; whether it was shot at an angle. */
    private static final int DATA_SHOT_AT_ANGLE = 9;

    private int life;
    private int lifetime;
    private int attachedId = -1;
    private EntityLivingBase attached;
    private int ownerId = -1;
    private Entity owner;

    public EntityModFirework(World world) {
        super(world);
    }

    /** FireworkRocketEntity(level, x, y, z, item): a rocket going up from a place. */
    public EntityModFirework(World world, double x, double y, double z, ItemStack stack, Entity owner) {
        super(world, x, y, z, stack);
        this.dataWatcher.updateObject(8, stack == null ? new ItemStack(Items.fireworks) : stack.copy());
        // setDeltaMovement(triangle(0, 0.002297), 0.05, triangle(0, 0.002297))
        this.motionX = triangle(0.002297D);
        this.motionY = 0.05D;
        this.motionZ = triangle(0.002297D);
        this.lifetime = 10 * (1 + flight(stack)) + this.rand.nextInt(6) + this.rand.nextInt(7);
        setOwner(owner);
    }

    /** FireworkRocketEntity(level, item, stuckTo): the boost of a gliding entity, its owner. */
    public EntityModFirework(World world, ItemStack stack, EntityLivingBase to) {
        this(world, to.posX, to.boundingBox.minY, to.posZ, stack, to);
        this.attached = to;
        this.attachedId = to.getEntityId();
    }

    /** A rocket shot at an angle (FireworkRocketItem.asProjectile, a dispenser's). */
    public static EntityModFirework shotAtAngle(World world, double x, double y, double z, ItemStack stack) {
        return shotAtAngle(world, x, y, z, stack, null);
    }

    /** FireworkRocketEntity(level, item, owner, x, y, z, true): shot at an angle by someone (a crossbow's). */
    public static EntityModFirework shotAtAngle(World world, double x, double y, double z, ItemStack stack,
        Entity owner) {
        EntityModFirework rocket = new EntityModFirework(world, x, y, z, stack, owner);
        rocket.dataWatcher.updateObject(DATA_SHOT_AT_ANGLE, (byte) 1);
        return rocket;
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityModFirework.class, "firework_rocket", 15, mod, 64, 10, true);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_SHOT_AT_ANGLE, (byte) 0);
    }

    private double triangle(double spread) {
        return spread * (this.rand.nextDouble() - this.rand.nextDouble());
    }

    private void setOwner(Entity owner) {
        this.owner = owner;
        this.ownerId = owner == null ? -1 : owner.getEntityId();
    }

    /** Projectile.getOwner: who fired it (a player's rights decide what it may break), or null. */
    public Entity owner() {
        if (this.owner == null && this.ownerId >= 0) {
            this.owner = this.worldObj.getEntityByID(this.ownerId);
        }
        return this.owner;
    }

    /** The entity it is stuck to (its id), or -1. */
    public int attachedId() {
        return this.attachedId;
    }

    public boolean isShotAtAngle() {
        return this.dataWatcher.getWatchableObjectByte(DATA_SHOT_AT_ANGLE) != 0;
    }

    /** Shoots the rocket along a direction with spread. */
    public void shoot(double x, double y, double z, float speed, float uncertainty) {
        double len = Math.sqrt(x * x + y * y + z * z);
        this.motionX = (x / len + triangle(0.0172275D * uncertainty)) * speed;
        this.motionY = (y / len + triangle(0.0172275D * uncertainty)) * speed;
        this.motionZ = (z / len + triangle(0.0172275D * uncertainty)) * speed;
    }

    private static int flight(ItemStack stack) {
        NBTTagCompound fireworks = fireworks(stack);
        return fireworks == null ? 0 : fireworks.getByte("Flight");
    }

    private static NBTTagCompound fireworks(ItemStack stack) {
        return stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey("Fireworks") ? stack.getTagCompound()
                    .getCompoundTag("Fireworks") : null;
    }

    private int explosions() {
        NBTTagCompound fireworks = fireworks(this.dataWatcher.getWatchableObjectItemStack(8));
        if (fireworks == null) {
            return 0;
        }
        NBTTagList list = fireworks.getTagList("Explosions", 10);
        return list.tagCount();
    }

    private boolean isAttached() {
        return this.attachedId >= 0;
    }

    @Override
    public void onUpdate() {
        this.lastTickPosX = this.posX;
        this.lastTickPosY = this.posY;
        this.lastTickPosZ = this.posZ;
        onEntityUpdate();
        if (isAttached()) {
            if (this.attached == null) {
                Entity e = this.worldObj.getEntityByID(this.attachedId);
                if (e instanceof EntityLivingBase) {
                    this.attached = (EntityLivingBase) e;
                }
            }
            if (this.attached != null) {
                EntityLivingBase to = this.attached;
                double hx = 0.0D, hz = 0.0D;
                if (Elytra.isFlying(to)) {
                    Vec3 look = to.getLook(1.0F);
                    to.motionX += look.xCoord * 0.1D + (look.xCoord * 1.5D - to.motionX) * 0.5D;
                    to.motionY += look.yCoord * 0.1D + (look.yCoord * 1.5D - to.motionY) * 0.5D;
                    to.motionZ += look.zCoord * 0.1D + (look.zCoord * 1.5D - to.motionZ) * 0.5D;
                    // Entity.getHandHoldingItemAngle: half a block out to the main (right) hand's side
                    float yaw = (to.rotationYaw + 80.0F) * (float) Math.PI / 180.0F;
                    hx = -MathHelper.sin(yaw) * 0.5D;
                    hz = MathHelper.cos(yaw) * 0.5D;
                }
                setPosition(to.posX + hx, to.boundingBox.minY, to.posZ + hz);
                this.motionX = to.motionX;
                this.motionY = to.motionY;
                this.motionZ = to.motionZ;
            }
            if (!this.worldObj.isRemote) {
                hit();
            }
        } else {
            if (!isShotAtAngle()) {
                double across = this.isCollidedHorizontally ? 1.0D : 1.15D;
                this.motionX *= across;
                this.motionZ *= across;
                this.motionY += 0.04D;
            }
            double mx = this.motionX, my = this.motionY, mz = this.motionZ;
            if (!this.worldObj.isRemote) {
                hit();
            }
            if (!this.isDead) {
                moveEntity(mx, my, mz);
                // The movement is kept whatever stopped it
                this.motionX = mx;
                this.motionY = my;
                this.motionZ = mz;
            }
        }
        if (this.isDead) {
            return;
        }
        if (this.life == 0 && !this.worldObj.isRemote) {
            this.worldObj.playSoundAtEntity(this, "fireworks.launch", 3.0F, 1.0F);
        }
        this.life++;
        if (this.worldObj.isRemote) {
            this.worldObj.spawnParticle(
                "fireworksSpark",
                this.posX,
                this.posY,
                this.posZ,
                this.rand.nextGaussian() * 0.05D,
                -this.motionY * 0.5D,
                this.rand.nextGaussian() * 0.05D);
        }
        if (!this.worldObj.isRemote && this.life > this.lifetime) {
            explode();
        }
    }

    /** Hits the first entity on its way (not the owner), else the block. */
    private void hit() {
        Vec3 from = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
        Vec3 to = Vec3.createVectorHelper(this.posX + this.motionX, this.posY + this.motionY, this.posZ + this.motionZ);
        MovingObjectPosition block = this.worldObj.func_147447_a(from, to, false, true, false);
        from = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
        if (block != null) {
            to = Vec3.createVectorHelper(block.hitVec.xCoord, block.hitVec.yCoord, block.hitVec.zCoord);
        }
        List<?> near = this.worldObj.getEntitiesWithinAABBExcludingEntity(
            this,
            this.boundingBox.addCoord(this.motionX, this.motionY, this.motionZ)
                .expand(1.0D, 1.0D, 1.0D));
        for (Object o : near) {
            Entity e = (Entity) o;
            if (e == this.attached || e == owner() || !e.canBeCollidedWith()) {
                continue;
            }
            AxisAlignedBB box = e.boundingBox.expand(0.3D, 0.3D, 0.3D);
            if (box.isVecInside(from) || box.calculateIntercept(from, to) != null) {
                // a breeze turns it back unhit (hitTargetOrDeflectSelf)
                if (!WindCharges.deflected(this, e)) {
                    explode();
                }
                return;
            }
        }
        if (block != null && block.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            hitBlock(block);
        }
    }

    /** onHitBlock: what is in the block meets it, the block takes the hit, it explodes if it has explosions. */
    private void hitBlock(MovingObjectPosition hit) {
        Block b = this.worldObj.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        b.onEntityCollidedWithBlock(this.worldObj, hit.blockX, hit.blockY, hit.blockZ, this);
        if (explosions() > 0) {
            explode();
        }
        BlockTarget.projectileHit(this, hit);
    }

    private void explode() {
        if (this.isDead) {
            return;
        }
        this.worldObj.setEntityState(this, (byte) 17);
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 15, owner());
        int n = explosions();
        if (n > 0) {
            float damage = 5.0F + n * 2;
            DamageSource source = new EntityDamageSourceIndirect("fireworks", this, owner()).setExplosion();
            if (this.attached != null) {
                this.attached.attackEntityFrom(source, damage);
            }
            Vec3 at = Vec3.createVectorHelper(this.posX, this.posY, this.posZ);
            for (Object o : this.worldObj
                .getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(5.0D, 5.0D, 5.0D))) {
                EntityLivingBase target = (EntityLivingBase) o;
                if (target == this.attached || getDistanceSqToEntity(target) > 25.0D) {
                    continue;
                }
                boolean seen = false;
                for (int step = 0; step < 2 && !seen; step++) {
                    Vec3 aim = Vec3.createVectorHelper(
                        target.posX,
                        target.boundingBox.minY + target.height * 0.5D * step,
                        target.posZ);
                    seen = this.worldObj.func_147447_a(
                        Vec3.createVectorHelper(at.xCoord, at.yCoord, at.zCoord),
                        aim,
                        false,
                        true,
                        false) == null;
                }
                if (seen) {
                    target.attackEntityFrom(
                        source,
                        damage * (float) Math.sqrt((5.0D - getDistanceToEntity(target)) / 5.0D));
                }
            }
        }
        setDead();
    }

    /** One stuck to an entity is not kept; a free one is (Life, LifeTime, FireworksItem, ShotAtAngle). */
    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return !isAttached() && super.writeToNBTOptional(tag);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("Life", this.life);
        tag.setInteger("LifeTime", this.lifetime);
        ItemStack item = this.dataWatcher.getWatchableObjectItemStack(8);
        if (item != null) {
            tag.setTag("FireworksItem", item.writeToNBT(new NBTTagCompound()));
        }
        tag.setBoolean("ShotAtAngle", isShotAtAngle());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        this.life = tag.getInteger("Life");
        this.lifetime = tag.getInteger("LifeTime");
        ItemStack item = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("FireworksItem"));
        this.dataWatcher.updateObject(8, item != null ? item : new ItemStack(Items.fireworks));
        this.dataWatcher.updateObject(DATA_SHOT_AT_ANGLE, (byte) (tag.getBoolean("ShotAtAngle") ? 1 : 0));
    }

    /** shouldRenderAtSqrDistance: within 64 blocks, unless stuck to an entity. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean isInRangeToRenderDist(double distance) {
        return distance < 4096.0D && !isAttached();
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(this.attachedId);
        buf.writeInt(this.ownerId);
        buf.writeFloat((float) this.motionX);
        buf.writeFloat((float) this.motionY);
        buf.writeFloat((float) this.motionZ);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.attachedId = buf.readInt();
        this.ownerId = buf.readInt();
        this.motionX = buf.readFloat();
        this.motionY = buf.readFloat();
        this.motionZ = buf.readFloat();
    }
}
