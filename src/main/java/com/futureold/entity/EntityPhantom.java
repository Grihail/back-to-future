package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goal;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/**
 * 26.3's Phantom: an undead flyer (0.9 by 0.5, 15% bigger a size; its bite 2, or 6 and its size once its size is set otherwise) that circles an anchor
 * point, and with a player to attack (the highest of those within 64 it sees, checked every 3 s) circles over them
 * and now and then swoops down to bite, scared off by a cat within 16 (which hisses). It burns in daylight, takes no
 * fall damage, flaps with its sound and trails mycelium spores from its wings; it goes away in peaceful. The mod does not
 * spawn it (26.3's PhantomSpawner is not ported). Its loot is the phantom membrane.
 *
 * <p>
 * It moves as 26.3's (PhantomMoveControl sets its speed, travelFlying moves it without gravity) on the server only;
 * the client follows its position and pitch. Sunburn is 1.7.10's daylight (World.isDaytime, as zombies burn) for
 * 26.3's environment attribute monsters_burn; its sea level is 63.
 */
public class EntityPhantom extends EntityCreature implements IMob, AiMob {

    public static final float FLAP_DEGREES_PER_TICK = 7.448451F;
    public static final int TICKS_PER_FLAP = MathHelper.ceiling_float_int(24.166098F);
    /** LevelEvent.SOUND_PHANTOM_BITE. */
    public static final int BITE = 1039;
    private static final int DATA_SIZE = 16;
    private static final int SEA_LEVEL = 63;
    private static final int CIRCLE = 0, SWOOP = 1;

    private final MobAi ai;
    private double moveX, moveY, moveZ;
    private int attackPhase = CIRCLE;
    /** Where it circles (null: none yet). */
    private int[] anchorPoint;
    /**
     * The size its box and bite were last set for: 0 at first, so a size-0 phantom keeps Monster's attack damage 2
     * (onSyncedDataUpdated runs only on a change; 26.3's wiki: 2, 3 in hard).
     */
    private int appliedSize = 0;

    public EntityPhantom(World world) {
        super(world);
        setSize(0.9F, 0.5F);
        this.experienceValue = 5;
        this.renderDistanceWeight = 10.0D;
        this.ai = new MobAi(this);
        this.ai.moveControl = new PhantomMoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai) {

            /** PhantomLookControl: it does not turn its head to look. */
            @Override
            public void tick() {}
        };
        this.ai.navigation = new GroundPathNavigation(this.ai);
        // registerGoals
        this.ai.goalSelector.addGoal(1, new AttackStrategyGoal());
        this.ai.goalSelector.addGoal(2, new SweepAttackGoal());
        this.ai.goalSelector.addGoal(3, new CircleAroundAnchorGoal());
        this.ai.targetSelector.addGoal(1, new AttackPlayerTargetGoal());
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityPhantom.class, "phantom", 23, mod, 128, 3, true);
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
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_SIZE, 0);
    }

    /** Monster.createMonsterAttributes: follow range 16, attack damage 2 (6 and its size once its size changes). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getAttributeMap().registerAttribute(SharedMonsterAttributes.attackDamage);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(2.0D);
    }

    public void setPhantomSize(int size) {
        this.dataWatcher.updateObject(DATA_SIZE, MathHelper.clamp_int(size, 0, 64));
        updatePhantomSizeInfo();
    }

    public int getPhantomSize() {
        return this.dataWatcher.getWatchableObjectInt(DATA_SIZE);
    }

    /** onSyncedDataUpdated of the size: its box and its bite. */
    private void updatePhantomSizeInfo() {
        int size = getPhantomSize();
        if (size == this.appliedSize) {
            return;
        }
        this.appliedSize = size;
        float scale = 1.0F + 0.15F * size;
        setSize(0.9F * scale, 0.5F * scale);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(6 + size);
    }

    @Override
    public float getEyeHeight() {
        return 0.175F * (1.0F + 0.15F * getPhantomSize());
    }

    public int getUniqueFlapTickOffset() {
        return getEntityId() * 3;
    }

    public boolean isFlapping() {
        return (getUniqueFlapTickOffset() + this.ticksExisted) % TICKS_PER_FLAP == 0;
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onUpdate() {
        updatePhantomSizeInfo();
        if (!this.worldObj.isRemote && this.worldObj.difficultySetting == EnumDifficulty.PEACEFUL) {
            // notInPeaceful
            setDead();
        }
        super.onUpdate();
        if (this.worldObj.isRemote) {
            float rad = (float) Math.PI / 180.0F;
            float anim = MathHelper.cos(
                (getUniqueFlapTickOffset() + this.ticksExisted) * FLAP_DEGREES_PER_TICK * rad + (float) Math.PI);
            float nextAnim = MathHelper.cos(
                (getUniqueFlapTickOffset() + this.ticksExisted + 1) * FLAP_DEGREES_PER_TICK * rad + (float) Math.PI);
            if (anim > 0.0F && nextAnim <= 0.0F) {
                this.worldObj.playSound(
                    this.posX,
                    this.posY,
                    this.posZ,
                    FutureOld.MOD_ID + ":entity.phantom.flap",
                    0.95F + this.rand.nextFloat() * 0.05F,
                    0.95F + this.rand.nextFloat() * 0.05F,
                    false);
            }
            float width = this.width * 1.48F;
            float c = MathHelper.cos(this.rotationYaw * rad) * width;
            float s = MathHelper.sin(this.rotationYaw * rad) * width;
            float h = (0.3F + anim * 0.45F) * this.height * 2.5F;
            this.worldObj.spawnParticle("townaura", this.posX + c, this.posY + h, this.posZ + s, 0.0D, 0.0D, 0.0D);
            this.worldObj.spawnParticle("townaura", this.posX - c, this.posY + h, this.posZ - s, 0.0D, 0.0D, 0.0D);
        }
    }

    /** Mob.aiStep's burnUndead (burn_in_daylight). */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote && isEntityAlive() && this.worldObj.isDaytime()) {
            int x = MathHelper.floor_double(this.posX);
            int z = MathHelper.floor_double(this.posZ);
            float br = this.worldObj
                .getLightBrightness(x, MathHelper.floor_double(this.posY), z);
            if (br > 0.5F && this.rand.nextFloat() * 30.0F < (br - 0.4F) * 2.0F && !isWet()
                && this.worldObj.canBlockSeeTheSky(x, MathHelper.floor_double(this.posY + getEyeHeight()), z)) {
                setFire(8);
            }
        }
    }

    /** PhantomBodyRotationControl: the head takes the body's last turn, the body its look. */
    @Override
    protected float func_110146_f(float yaw, float walked) {
        this.rotationYawHead = this.renderYawOffset;
        this.renderYawOffset = this.rotationYaw;
        return walked;
    }

    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {});
    }

    /** travelFlying(input, 0.2): no gravity; its speed is set by its move control (server only). */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (isInWater()) {
            moveFlying(strafe, forward, 0.02F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.8F;
            this.motionY *= 0.8F;
            this.motionZ *= 0.8F;
        } else if (handleLavaMovement()) {
            moveFlying(strafe, forward, 0.02F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.5D;
            this.motionY *= 0.5D;
            this.motionZ *= 0.5D;
        } else {
            moveFlying(strafe, forward, 0.2F);
            moveEntity(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.91F;
            this.motionY *= 0.91F;
            this.motionZ *= 0.91F;
        }
        this.prevLimbSwingAmount = this.limbSwingAmount;
    }

    /** checkFallDamage: none. */
    @Override
    protected void updateFallState(double dy, boolean onGround) {}

    @Override
    protected void fall(float distance) {}

    /** can_breathe_under_water (#undead): it does not drown. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isOnLadder() {
        return false;
    }

    @Override
    public boolean attackEntityAsMob(net.minecraft.entity.Entity target) {
        return this.ai.doHurtTarget(target);
    }

    /** finalizeSpawn: its anchor 5 over where it is, size 0. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        this.anchorPoint = new int[] { blockX(), blockY() + 5, blockZ() };
        setPhantomSize(0);
        return super.onSpawnWithEgg(data);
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

    // ------------------------------------------------------------------ sounds, loot, saving

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.phantom.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.phantom.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.phantom.death";
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    /** Its loot table: killed by a player, 0 or 1 phantom membrane and 0 or 1 more a looting level. */
    @Override
    protected void dropFewItems(boolean killedByPlayer, int looting) {
        if (!killedByPlayer) {
            return;
        }
        int count = this.rand.nextInt(2);
        if (looting > 0) {
            count += Math.round(this.rand.nextFloat() * looting);
        }
        if (count > 0) {
            entityDropItem(ModItems.stack("phantom_membrane", count), 0.0F);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (this.anchorPoint != null) {
            tag.setIntArray("anchor_pos", this.anchorPoint);
        }
        tag.setInteger("size", getPhantomSize());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int[] anchor = tag.getIntArray("anchor_pos");
        this.anchorPoint = anchor.length == 3 ? anchor : null;
        setPhantomSize(tag.getInteger("size"));
    }

    // ------------------------------------------------------------------ 26.3's Mth

    private static float approach(float value, float target, float maxDelta) {
        maxDelta = Math.abs(maxDelta);
        return value < target ? MathHelper.clamp_float(value + maxDelta, value, target)
            : MathHelper.clamp_float(value - maxDelta, target, value);
    }

    private static float approachDegrees(float current, float target, float maxDelta) {
        float diff = MathHelper.wrapAngleTo180_float(target - current);
        return approach(current, current + diff, maxDelta);
    }

    /** canAttack(target, TargetingConditions.DEFAULT): a combat target it sees. */
    private boolean canAttack(EntityLivingBase target) {
        return Goals.test(this.ai, target, true, 0.0D, true, true, null);
    }

    // ------------------------------------------------------------------ controls and goals

    /** PhantomMoveControl: turns toward its move target by 4 degrees a tick, faster the straighter it flies. */
    private final class PhantomMoveControl extends MoveControl {

        private float speed = 0.1F;

        PhantomMoveControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            EntityPhantom p = EntityPhantom.this;
            if (p.isCollidedHorizontally) {
                p.rotationYaw += 180.0F;
                this.speed = 0.1F;
            }
            double tdx = p.moveX - p.posX;
            double tdy = p.moveY - p.posY;
            double tdz = p.moveZ - p.posZ;
            double sd = Math.sqrt(tdx * tdx + tdz * tdz);
            if (Math.abs(sd) > 1.0E-5F) {
                double yRelativeScale = 1.0D - Math.abs(tdy * 0.7F) / sd;
                tdx *= yRelativeScale;
                tdz *= yRelativeScale;
                sd = Math.sqrt(tdx * tdx + tdz * tdz);
                double sd2 = Math.sqrt(tdx * tdx + tdz * tdz + tdy * tdy);
                float prev = p.rotationYaw;
                float angle = (float) Math.atan2(tdz, tdx);
                float a = MathHelper.wrapAngleTo180_float(p.rotationYaw + 90.0F);
                float b = MathHelper.wrapAngleTo180_float(angle * (180.0F / (float) Math.PI));
                p.rotationYaw = approachDegrees(a, b, 4.0F) - 90.0F;
                p.renderYawOffset = p.rotationYaw;
                if (Math.abs(MathHelper.wrapAngleTo180_float(p.rotationYaw - prev)) < 3.0F) {
                    this.speed = approach(this.speed, 1.8F, 0.005F * (1.8F / this.speed));
                } else {
                    this.speed = approach(this.speed, 0.2F, 0.025F);
                }
                float xRotD = (float) -(Math.atan2(-tdy, sd) * 180.0F / (float) Math.PI);
                p.rotationPitch = xRotD;
                float moveAngle = p.rotationYaw + 90.0F;
                float rad = (float) Math.PI / 180.0F;
                double txd = this.speed * MathHelper.cos(moveAngle * rad) * Math.abs(tdx / sd2);
                double tzd = this.speed * MathHelper.sin(moveAngle * rad) * Math.abs(tdz / sd2);
                double tyd = this.speed * MathHelper.sin(xRotD * rad) * Math.abs(tdy / sd2);
                p.motionX += (txd - p.motionX) * 0.2D;
                p.motionY += (tyd - p.motionY) * 0.2D;
                p.motionZ += (tzd - p.motionZ) * 0.2D;
            }
        }
    }

    /** PhantomMoveTargetGoal. */
    private abstract class MoveTargetGoal extends Goal {

        MoveTargetGoal() {
            setFlags(MOVE);
        }

        protected boolean touchingTarget() {
            EntityPhantom p = EntityPhantom.this;
            double dx = p.moveX - p.posX, dy = p.moveY - p.posY, dz = p.moveZ - p.posZ;
            return dx * dx + dy * dy + dz * dz < 4.0D;
        }
    }

    /** PhantomCircleAroundAnchorGoal: around its anchor, 5 to 15 away, changing height, way and direction. */
    private final class CircleAroundAnchorGoal extends MoveTargetGoal {

        private float angle;
        private float distance;
        private float height;
        private float clockwise;

        @Override
        public boolean canUse() {
            return EntityPhantom.this.ai.getTarget() == null || EntityPhantom.this.attackPhase == CIRCLE;
        }

        @Override
        public void start() {
            this.distance = 5.0F + EntityPhantom.this.rand.nextFloat() * 10.0F;
            this.height = -4.0F + EntityPhantom.this.rand.nextFloat() * 9.0F;
            this.clockwise = EntityPhantom.this.rand.nextBoolean() ? 1.0F : -1.0F;
            selectNext();
        }

        @Override
        public void tick() {
            EntityPhantom p = EntityPhantom.this;
            if (p.rand.nextInt(adjustedTickDelay(350)) == 0) {
                this.height = -4.0F + p.rand.nextFloat() * 9.0F;
            }
            if (p.rand.nextInt(adjustedTickDelay(250)) == 0) {
                this.distance++;
                if (this.distance > 15.0F) {
                    this.distance = 5.0F;
                    this.clockwise = -this.clockwise;
                }
            }
            if (p.rand.nextInt(adjustedTickDelay(450)) == 0) {
                this.angle = p.rand.nextFloat() * 2.0F * (float) Math.PI;
                selectNext();
            }
            if (touchingTarget()) {
                selectNext();
            }
            if (p.moveY < p.posY && !p.worldObj.isAirBlock(p.blockX(), p.blockY() - 1, p.blockZ())) {
                this.height = Math.max(1.0F, this.height);
                selectNext();
            }
            if (p.moveY > p.posY && !p.worldObj.isAirBlock(p.blockX(), p.blockY() + 1, p.blockZ())) {
                this.height = Math.min(-1.0F, this.height);
                selectNext();
            }
        }

        private void selectNext() {
            EntityPhantom p = EntityPhantom.this;
            if (p.anchorPoint == null) {
                p.anchorPoint = new int[] { p.blockX(), p.blockY(), p.blockZ() };
            }
            this.angle += this.clockwise * 15.0F * (float) (Math.PI / 180.0D);
            p.moveX = p.anchorPoint[0] + this.distance * MathHelper.cos(this.angle);
            p.moveY = p.anchorPoint[1] - 4.0F + this.height;
            p.moveZ = p.anchorPoint[2] + this.distance * MathHelper.sin(this.angle);
        }
    }

    /** PhantomSweepAttackGoal: down at its target to bite it once, unless a cat is near. */
    private final class SweepAttackGoal extends MoveTargetGoal {

        private boolean isScaredOfCat;
        private int catSearchTick;

        @Override
        public boolean canUse() {
            return EntityPhantom.this.ai.getTarget() != null && EntityPhantom.this.attackPhase == SWOOP;
        }

        @Override
        public boolean canContinueToUse() {
            EntityPhantom p = EntityPhantom.this;
            EntityLivingBase target = p.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            if (target instanceof EntityPlayer && ((EntityPlayer) target).capabilities.disableDamage) {
                return false;
            }
            if (!canUse()) {
                return false;
            }
            if (p.ticksExisted > this.catSearchTick) {
                this.catSearchTick = p.ticksExisted + 20;
                List<EntityCat> cats = new ArrayList<>();
                for (Object o : p.worldObj
                    .getEntitiesWithinAABB(EntityCat.class, p.boundingBox.expand(16.0D, 16.0D, 16.0D))) {
                    if (((EntityCat) o).isEntityAlive()) {
                        cats.add((EntityCat) o);
                    }
                }
                for (EntityCat cat : cats) {
                    cat.hiss();
                }
                this.isScaredOfCat = !cats.isEmpty();
            }
            return !this.isScaredOfCat;
        }

        @Override
        public void stop() {
            EntityPhantom.this.ai.setTarget(null);
            EntityPhantom.this.attackPhase = CIRCLE;
        }

        @Override
        public void tick() {
            EntityPhantom p = EntityPhantom.this;
            EntityLivingBase target = p.ai.getTarget();
            if (target == null) {
                return;
            }
            p.moveX = target.posX;
            p.moveY = target.boundingBox.minY + target.height * 0.5D;
            p.moveZ = target.posZ;
            AxisAlignedBB box = p.boundingBox.expand(0.2F, 0.2F, 0.2F);
            if (box.intersectsWith(target.boundingBox)) {
                p.attackEntityAsMob(target);
                p.attackPhase = CIRCLE;
                p.worldObj.playAuxSFX(BITE, p.blockX(), p.blockY(), p.blockZ(), 0);
            } else if (p.isCollidedHorizontally || p.hurtTime > 0) {
                p.attackPhase = CIRCLE;
            }
        }
    }

    /** PhantomAttackStrategyGoal: circles high over its target, then swoops every 8 to 12 s (its sound). */
    private final class AttackStrategyGoal extends Goal {

        private int nextSweepTick;

        @Override
        public boolean canUse() {
            EntityLivingBase target = EntityPhantom.this.ai.getTarget();
            return target != null && canAttack(target);
        }

        @Override
        public void start() {
            this.nextSweepTick = adjustedTickDelay(10);
            EntityPhantom.this.attackPhase = CIRCLE;
            setAnchorAboveTarget();
        }

        @Override
        public void stop() {
            EntityPhantom p = EntityPhantom.this;
            if (p.anchorPoint != null) {
                int top = p.worldObj.getHeightValue(p.anchorPoint[0], p.anchorPoint[2]);
                p.anchorPoint = new int[] { p.anchorPoint[0], top + 10 + p.rand.nextInt(20), p.anchorPoint[2] };
            }
        }

        @Override
        public void tick() {
            EntityPhantom p = EntityPhantom.this;
            if (p.attackPhase == CIRCLE) {
                this.nextSweepTick--;
                if (this.nextSweepTick <= 0) {
                    p.attackPhase = SWOOP;
                    setAnchorAboveTarget();
                    this.nextSweepTick = adjustedTickDelay((8 + p.rand.nextInt(4)) * 20);
                    p.playSound(FutureOld.MOD_ID + ":entity.phantom.swoop", 10.0F, 0.95F + p.rand.nextFloat() * 0.1F);
                }
            }
        }

        private void setAnchorAboveTarget() {
            EntityPhantom p = EntityPhantom.this;
            EntityLivingBase target = p.ai.getTarget();
            if (p.anchorPoint != null && target != null) {
                int y = MathHelper.floor_double(target.boundingBox.minY) + 20 + p.rand.nextInt(20);
                int seaLevel = com.futureold.compat.Height.from26(p.worldObj, SEA_LEVEL);
                p.anchorPoint = new int[] { MathHelper.floor_double(target.posX), y < seaLevel ? seaLevel + 1 : y,
                    MathHelper.floor_double(target.posZ) };
            }
        }
    }

    /** PhantomAttackPlayerTargetGoal: every 3 s the highest player within 64 (16 sideways) it may attack. */
    private final class AttackPlayerTargetGoal extends Goal {

        private int nextScanTick = reducedTickDelay(20);

        @Override
        public boolean canUse() {
            if (this.nextScanTick > 0) {
                this.nextScanTick--;
                return false;
            }
            this.nextScanTick = reducedTickDelay(60);
            EntityPhantom p = EntityPhantom.this;
            List<EntityPlayer> players = new ArrayList<>();
            for (Object o : p.worldObj
                .getEntitiesWithinAABB(EntityPlayer.class, p.boundingBox.expand(16.0D, 64.0D, 16.0D))) {
                EntityPlayer player = (EntityPlayer) o;
                if (Goals.test(p.ai, player, true, 64.0D, true, true, null)) {
                    players.add(player);
                }
            }
            players.sort((x, y) -> Double.compare(y.boundingBox.minY, x.boundingBox.minY));
            for (EntityPlayer player : players) {
                if (canAttack(player)) {
                    p.ai.setTarget(player);
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = EntityPhantom.this.ai.getTarget();
            return target != null && canAttack(target);
        }
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }
}
