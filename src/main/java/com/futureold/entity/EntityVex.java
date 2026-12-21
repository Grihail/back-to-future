package com.futureold.entity;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MoveControl;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Vex: a small flying monster that passes through blocks, charges its target and starves after its time. */
public class EntityVex extends EntityModMonster {

    public static final float FLAP_DEGREES_PER_TICK = 45.836624F;
    private static final int DATA_FLAGS_ID = 20;
    private static final int FLAG_IS_CHARGING = 1;

    private EntityReference owner;
    private int[] boundOrigin;
    private boolean hasLimitedLife;
    private int limitedLifeTicks;

    public EntityVex(World world) {
        super(world);
        setSize(0.4F, 0.8F);
        this.isImmuneToFire = true;
        this.experienceValue = 3;
        this.ai.moveControl = new VexMoveControl(this);
        registerGoals();
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityVex.class, "vex", 60, mod, 128, 3, true);
    }

    private void registerGoals() {
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(4, new ChargeAttack(this));
        this.ai.goalSelector.addGoal(8, new RandomMove(this));
        this.ai.goalSelector.addGoal(9, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 3.0F, 1.0F));
        this.ai.goalSelector.addGoal(10, new Goals.LookAtPlayer(this.ai, EntityLiving.class, 8.0F, 0.02F));
        this.ai.targetSelector.addGoal(
            1,
            new Goals.HurtByTarget(this.ai, EntityModRaider.class, net.minecraft.entity.monster.EntityWitch.class)
                .setAlertOthers());
        this.ai.targetSelector.addGoal(2, new CopyOwnerTarget(this));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
    }

    /** createAttributes: Monster's, health 14, attack 4. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(14.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(4.0D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_FLAGS_ID, (byte) 0);
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEFINED;
    }

    @Override
    public float getEyeHeight() {
        return 0.51875F;
    }

    // ------------------------------------------------------------------ flags

    public boolean isCharging() {
        return (this.dataWatcher.getWatchableObjectByte(DATA_FLAGS_ID) & FLAG_IS_CHARGING) != 0;
    }

    public void setIsCharging(boolean value) {
        int flags = this.dataWatcher.getWatchableObjectByte(DATA_FLAGS_ID);
        flags = value ? flags | FLAG_IS_CHARGING : flags & ~FLAG_IS_CHARGING;
        this.dataWatcher.updateObject(DATA_FLAGS_ID, (byte) (flags & 0xFF));
    }

    // ------------------------------------------------------------------ owner, bounds, life

    public void setOwner(EntityLivingBase owner) {
        this.owner = EntityReference.of(owner);
    }

    public EntityLivingBase getOwner() {
        return EntityReference.get(this.owner, this.worldObj);
    }

    /** OwnableEntity.getRootOwner: the owner of its owner and on (none on a loop). */
    public EntityLivingBase getRootOwner() {
        Set<Object> seen = new HashSet<>();
        seen.add(this);
        EntityLivingBase o = getOwner();
        while (o instanceof EntityVex) {
            EntityLivingBase next = ((EntityVex) o).getOwner();
            if (seen.contains(next)) {
                return null;
            }
            seen.add(o);
            o = next;
        }
        return o;
    }

    public int[] getBoundOrigin() {
        return this.boundOrigin;
    }

    public void setBoundOrigin(int[] boundOrigin) {
        this.boundOrigin = boundOrigin;
    }

    public void setLimitedLife(int lifeTicks) {
        this.hasLimitedLife = true;
        this.limitedLifeTicks = lifeTicks;
    }

    // ------------------------------------------------------------------ ticks and moving

    /** Passes through blocks without gravity; past its life it starves. */
    @Override
    public void onUpdate() {
        this.noClip = true;
        super.onUpdate();
        this.noClip = false;
        this.ai.noGravity = true;
        if (this.hasLimitedLife && --this.limitedLifeTicks <= 0) {
            this.limitedLifeTicks = 20;
            attackEntityFrom(DamageSource.starve, 1.0F);
        }
    }

    /** Entity.isInWall: never while it goes through blocks. */
    @Override
    public boolean isEntityInsideOpaqueBlock() {
        return !this.noClip && super.isEntityInsideOpaqueBlock();
    }

    /** Entity.push: none while it goes through blocks (its own tick). */
    @Override
    protected void collideWithEntity(Entity e) {
        if (!this.noClip) {
            super.collideWithEntity(e);
        }
    }

    /** Moves without gravity, slowed in water and lava; only the server moves it. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (isInWater()) {
            moveFlying(strafe, forward, 0.02F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.8D;
            this.motionY *= 0.8D;
            this.motionZ *= 0.8D;
        } else if (handleLavaMovement()) {
            moveFlying(strafe, forward, 0.02F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.5D;
            this.motionY *= 0.5D;
            this.motionZ *= 0.5D;
        } else {
            float blockFriction = 1.0F;
            if (this.onGround) {
                blockFriction = this.worldObj.getBlock(
                    MathHelper.floor_double(this.posX),
                    MathHelper.floor_double(this.boundingBox.minY) - 1,
                    MathHelper.floor_double(this.posZ)).slipperiness;
            }
            float speed = this.onGround
                ? getAIMoveSpeed() * (0.21600002F / (blockFriction * blockFriction * blockFriction))
                : this.jumpMovementFactor;
            moveFlying(strafe, forward, speed);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            float friction = blockFriction * 0.91F;
            this.motionX *= friction;
            this.motionY *= 0.98D;
            this.motionZ *= friction;
        }
    }

    @Override
    protected void fall(float distance) {}

    @Override
    protected void updateFallState(double distance, boolean onGround) {}

    @Override
    protected void func_145780_a(int x, int y, int z, net.minecraft.block.Block block) {}

    /** getLightLevelDependentMagicValue: always full light. */
    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    /** VexRenderer.getBlockLightLevel: block light 15, the sky's as it is. */
    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        return super.getBrightnessForRender(partial) & 0xFFFF0000 | 15 << 4;
    }

    // ------------------------------------------------------------------ spawning

    /** finalizeSpawn: its iron sword (never dropped), enchanted as Mob's spawn equipment; Mob's follow range bonus. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        populateDefaultEquipmentSlots();
        Monsters.enchantEquipment(this);
        return super.onSpawnWithEgg(groupData);
    }

    @Override
    protected void populateDefaultEquipmentSlots() {
        setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
        setEquipmentDropChance(0, 0.0F);
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.vex." + event;
    }

    @Override
    protected String getLivingSound() {
        return sound("ambient");
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    @Override
    protected String getSwimSound() {
        return "game.hostile.swim";
    }

    @Override
    protected String getSplashSound() {
        return "game.hostile.swim.splash";
    }

    // ------------------------------------------------------------------ riding

    /** EntityType.passengerAttachments: 0.7375 up. */
    @Override
    public double getMountedYOffset() {
        return 0.7375D;
    }

    /** EntityType.ridingOffset: 0.04 up off its vehicle. */
    @Override
    public double getYOffset() {
        return 0.04D;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.boundOrigin != null) {
            tag.setIntArray("bound_pos", this.boundOrigin.clone());
        }
        if (this.hasLimitedLife) {
            tag.setInteger("life_ticks", this.limitedLifeTicks);
        }
        EntityReference.store(this.owner, tag, "owner");
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int[] bound = tag.getIntArray("bound_pos");
        this.boundOrigin = bound.length == 3 ? bound.clone() : null;
        if (tag.hasKey("life_ticks")) {
            setLimitedLife(tag.getInteger("life_ticks"));
        } else {
            this.hasLimitedLife = false;
        }
        this.owner = EntityReference.read(tag, "owner");
    }

    // ------------------------------------------------------------------ AI

    /** Flies straight toward its target place and faces its motion or target. */
    static final class VexMoveControl extends MoveControl {

        private final EntityVex vex;

        VexMoveControl(EntityVex vex) {
            super(vex.ai);
            this.vex = vex;
        }

        @Override
        public void tick() {
            if (this.operation != Operation.MOVE_TO) {
                return;
            }
            double dx = this.wantedX - this.vex.posX;
            double dy = this.wantedY - this.vex.posY;
            double dz = this.wantedZ - this.vex.posZ;
            double deltaLength = Math.sqrt(dx * dx + dy * dy + dz * dz);
            net.minecraft.util.AxisAlignedBB bb = this.vex.boundingBox;
            double size = (bb.maxX - bb.minX + bb.maxY - bb.minY + bb.maxZ - bb.minZ) / 3.0D;
            if (deltaLength < size) {
                this.operation = Operation.WAIT;
                this.vex.motionX *= 0.5D;
                this.vex.motionY *= 0.5D;
                this.vex.motionZ *= 0.5D;
                return;
            }
            double k = this.speedModifier * 0.05D / deltaLength;
            this.vex.motionX += dx * k;
            this.vex.motionY += dy * k;
            this.vex.motionZ += dz * k;
            EntityLivingBase target = this.vex.ai.getTarget();
            if (target == null) {
                this.vex.rotationYaw = -((float) Math.atan2(this.vex.motionX, this.vex.motionZ))
                    * (180.0F / (float) Math.PI);
            } else {
                double tx = target.posX - this.vex.posX;
                double tz = target.posZ - this.vex.posZ;
                this.vex.rotationYaw = -((float) Math.atan2(tx, tz)) * (180.0F / (float) Math.PI);
            }
            this.vex.renderYawOffset = this.vex.rotationYaw;
        }
    }

    /** Now and then charges at a distant target and hits it on touch. */
    static final class ChargeAttack extends Goal {

        private final EntityVex vex;

        ChargeAttack(EntityVex vex) {
            this.vex = vex;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            EntityLivingBase target = this.vex.ai.getTarget();
            return target != null && target.isEntityAlive()
                && !this.vex.ai.moveControl.hasWanted()
                && this.vex.getRNG()
                    .nextInt(reducedTickDelay(7)) == 0
                && this.vex.getDistanceSqToEntity(target) > 4.0D;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = this.vex.ai.getTarget();
            return this.vex.ai.moveControl.hasWanted() && this.vex.isCharging()
                && target != null
                && target.isEntityAlive();
        }

        @Override
        public void start() {
            EntityLivingBase target = this.vex.ai.getTarget();
            if (target != null) {
                this.vex.ai.moveControl.setWantedPosition(target.posX, LookControl.eyeY(target), target.posZ, 1.0D);
            }
            this.vex.setIsCharging(true);
            this.vex.playSound(sound("charge"), 1.0F, 1.0F);
        }

        @Override
        public void stop() {
            this.vex.setIsCharging(false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.vex.ai.getTarget();
            if (target == null) {
                return;
            }
            if (this.vex.boundingBox.intersectsWith(target.boundingBox)) {
                this.vex.attackEntityAsMob(target);
                this.vex.setIsCharging(false);
            } else if (this.vex.getDistanceSqToEntity(target) < 9.0D) {
                this.vex.ai.moveControl.setWantedPosition(target.posX, LookControl.eyeY(target), target.posZ, 1.0D);
            }
        }
    }

    /** Now and then flies to a random air block near its bound place. */
    static final class RandomMove extends Goal {

        private final EntityVex vex;

        RandomMove(EntityVex vex) {
            this.vex = vex;
            setFlags(MOVE);
        }

        @Override
        public boolean canUse() {
            return !this.vex.ai.moveControl.hasWanted() && this.vex.getRNG()
                .nextInt(reducedTickDelay(7)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void tick() {
            int[] origin = this.vex.getBoundOrigin();
            if (origin == null) {
                origin = new int[] { MathHelper.floor_double(this.vex.posX), MathHelper.floor_double(this.vex.posY),
                    MathHelper.floor_double(this.vex.posZ) };
            }
            for (int attempts = 0; attempts < 3; attempts++) {
                int x = origin[0] + this.vex.getRNG()
                    .nextInt(15) - 7;
                int y = origin[1] + this.vex.getRNG()
                    .nextInt(11) - 5;
                int z = origin[2] + this.vex.getRNG()
                    .nextInt(15) - 7;
                if (this.vex.worldObj.isAirBlock(x, y, z)) {
                    this.vex.ai.moveControl.setWantedPosition(x + 0.5D, y + 0.5D, z + 0.5D, 0.25D);
                    if (this.vex.ai.getTarget() == null) {
                        this.vex.ai.lookControl.setLookAt(x + 0.5D, y + 0.5D, z + 0.5D, 180.0F, 20.0F);
                    }
                    break;
                }
            }
        }
    }

    /** Takes its owner's target. */
    static final class CopyOwnerTarget extends Goals.TargetGoal {

        private final EntityVex vex;

        CopyOwnerTarget(EntityVex vex) {
            super(vex.ai, false);
            this.vex = vex;
        }

        private EntityLivingBase ownerTarget() {
            EntityLivingBase owner = this.vex.getOwner();
            if (owner instanceof AiMob) {
                return ((AiMob) owner).ai()
                    .getTarget();
            }
            return owner instanceof EntityLiving ? ((EntityLiving) owner).getAttackTarget() : null;
        }

        @Override
        public boolean canUse() {
            EntityLivingBase target = ownerTarget();
            return target != null && Goals.test(this.ai, target, false, 0.0D, false, false, null)
                && this.ai.mob.isWithinHomeDistance(
                    MathHelper.floor_double(target.posX),
                    MathHelper.floor_double(target.posY),
                    MathHelper.floor_double(target.posZ));
        }

        @Override
        public void start() {
            this.ai.setTarget(ownerTarget());
            super.start();
        }
    }
}
