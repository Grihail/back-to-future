package com.futureold.entity;

import java.util.Arrays;
import java.util.Optional;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.Sensor;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Breeze: slides, jumps around players and shoots wind charges, deflects projectiles. */
public class EntityBreeze extends EntityMob implements AiMob, BrainMob, Preview {

    /** 26.3's Pose of a breeze. */
    public static final byte STANDING = 0, SHOOTING = 1, INHALING = 2, SLIDING = 3, LONG_JUMPING = 4, DYING = 5;
    private static final int DATA_POSE = 16;
    private static final int DATA_ON_GROUND = 17;

    private static final int SLIDE_PARTICLES_AMOUNT = 20;
    private static final int IDLE_PARTICLES_AMOUNT = 1;
    private static final int JUMP_TRAIL_PARTICLES_AMOUNT = 3;
    private static final int JUMP_TRAIL_DURATION_TICKS = 5;
    private static final float FALL_DISTANCE_SOUND_TRIGGER_THRESHOLD = 3.0F;
    private static final int WHIRL_SOUND_FREQUENCY_MIN = 1;
    private static final int WHIRL_SOUND_FREQUENCY_MAX = 80;

    public final AnimationState idle = new AnimationState();
    public final AnimationState slide = new AnimationState();
    public final AnimationState slideBack = new AnimationState();
    public final AnimationState longJump = new AnimationState();
    public final AnimationState shoot = new AnimationState();
    public final AnimationState inhale = new AnimationState();

    private final MobAi ai;
    private final Brain<EntityBreeze> brain;
    private int jumpTrailStartedTick;
    private int soundTick;
    private boolean discardFriction;
    /** Client: the pose last seen (onSyncedDataUpdated). */
    private int seenPose = -1;

    public EntityBreeze(World world) {
        super(world);
        setSize(0.6F, 1.77F);
        this.experienceValue = 10;
        this.ai = new MobAi(this);
        this.ai.moveControl = new MoveControl(this.ai);
        this.ai.lookControl = new LookControl(this.ai);
        this.ai.navigation = new GroundPathNavigation(this.ai);
        this.ai.setPathfindingMalus(PathType.ON_TOP_OF_TRAPDOOR, -1.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, -1.0F);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityBreeze>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.HurtBy<>(),
                new Sensor.Players<>(),
                new BreezeAi.AttackEntitySensor()));
        BreezeAi.addActivities(this, this.brain);
        this.brain.setDefaultActivity(Activity.FIGHT);
        this.brain.useDefaultActivity();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityBreeze.class, "breeze", 43, mod, 160, 3, true);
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
    public Brain<EntityBreeze> getBrain() {
        return this.brain;
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** Mob.serverAiStep with the brain and updateActivity (customServerAiStep). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            BreezeAi.updateActivity(this.brain);
        });
        this.isJumping = this.ai.jumping;
    }

    @Override
    public int getMaxHeadYRot() {
        return 30;
    }

    @Override
    public int getHeadRotSpeed() {
        return 25;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_POSE, (byte) STANDING);
        this.dataWatcher.addObject(DATA_ON_GROUND, (byte) 0);
    }

    /** createAttributes: speed 0.63, health 30, follow range 24, attack 3. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.63F);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(24.0D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
    }

    @Override
    public float getEyeHeight() {
        return 1.3452F;
    }

    public int getPose() {
        return this.dataWatcher.getWatchableObjectByte(DATA_POSE);
    }

    public void setPose(int pose) {
        this.dataWatcher.updateObject(DATA_POSE, (byte) pose);
    }

    /** onGround, the server's on the clients. */
    public boolean isOnGround() {
        return this.worldObj.isRemote ? this.dataWatcher.getWatchableObjectByte(DATA_ON_GROUND) != 0 : this.onGround;
    }

    /** Mob.setDiscardFriction (LongJump). */
    public void setDiscardFriction(boolean discardFriction) {
        this.discardFriction = discardFriction;
    }

    /** getFiringYPosition: 0.3 over its middle. */
    public double getFiringYPosition() {
        return this.posY + this.height / 2.0F + 0.3F;
    }

    // ------------------------------------------------------------------ ticking

    // Client starts animations by pose; crumbs, slide back and whirl
    @Override
    public void onUpdate() {
        int pose = getPose();
        if (this.worldObj.isRemote && pose != this.seenPose) {
            this.seenPose = pose;
            resetAnimations();
            if (pose == SHOOTING) {
                this.shoot.startIfStopped(this.ticksExisted);
            } else if (pose == INHALING) {
                this.inhale.startIfStopped(this.ticksExisted);
            } else if (pose == SLIDING) {
                this.slide.startIfStopped(this.ticksExisted);
            }
        }
        switch (pose) {
            case SHOOTING:
            case INHALING:
            case STANDING:
                this.jumpTrailStartedTick = 0;
                emitGroundParticles(IDLE_PARTICLES_AMOUNT + this.rand.nextInt(1));
                break;
            case SLIDING:
                emitGroundParticles(SLIDE_PARTICLES_AMOUNT);
                break;
            case LONG_JUMPING:
                this.longJump.startIfStopped(this.ticksExisted);
                emitJumpTrailParticles();
                break;
            default:
                break;
        }
        this.idle.startIfStopped(this.ticksExisted);
        if (pose != SLIDING && this.slide.isStarted()) {
            this.slideBack.start(this.ticksExisted);
            this.slide.stop();
        }
        this.soundTick = this.soundTick == 0
            ? WHIRL_SOUND_FREQUENCY_MIN + this.rand.nextInt(WHIRL_SOUND_FREQUENCY_MAX - WHIRL_SOUND_FREQUENCY_MIN + 1)
            : this.soundTick - 1;
        if (this.soundTick == 0) {
            playWhirlSound();
        }
        super.onUpdate();
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(DATA_ON_GROUND, (byte) (this.onGround ? 1 : 0));
        }
    }

    /** Idling: its idle animation runs (onUpdate starts it every client tick). */
    @Override
    public void previewAt(float ticks) {
        this.idle.startIfStopped(0);
    }

    private void resetAnimations() {
        this.shoot.stop();
        this.idle.stop();
        this.inhale.stop();
        this.longJump.stop();
    }

    /** The block it is in, if not air, else the one it stands on (getInBlockState, getBlockStateOn). */
    private int[] groundBlock() {
        int x = MathHelper.floor_double(this.posX);
        int y = MathHelper.floor_double(this.posY);
        int z = MathHelper.floor_double(this.posZ);
        if (this.worldObj.getBlock(x, y, z)
            .getMaterial() == Material.air) {
            y = MathHelper.floor_double(this.posY - 1.0E-5D);
        }
        return new int[] { x, y, z };
    }

    /** The block particle of a place, or null for one that shows none (air, a liquid: RenderShape.INVISIBLE). */
    private String blockParticle(int[] p) {
        Block b = this.worldObj.getBlock(p[0], p[1], p[2]);
        if (b.getMaterial() == Material.air || b instanceof BlockLiquid || b.getRenderType() == -1) {
            return null;
        }
        return "blockcrack_" + Block.getIdFromBlock(b) + "_" + this.worldObj.getBlockMetadata(p[0], p[1], p[2]);
    }

    /** emitJumpTrailParticles: for 5 ticks, three where it will be (a tenth over). */
    private void emitJumpTrailParticles() {
        if (++this.jumpTrailStartedTick > JUMP_TRAIL_DURATION_TICKS || !this.worldObj.isRemote) {
            return;
        }
        String particle = blockParticle(groundBlock());
        if (particle == null) {
            return;
        }
        double x = this.posX + this.motionX;
        double y = this.posY + this.motionY + 0.1F;
        double z = this.posZ + this.motionZ;
        for (int i = 0; i < JUMP_TRAIL_PARTICLES_AMOUNT; i++) {
            this.worldObj.spawnParticle(particle, x, y, z, 0.0D, 0.0D, 0.0D);
        }
    }

    /** emitGroundParticles: not riding, at its feet's middle. */
    private void emitGroundParticles(int amount) {
        if (!this.worldObj.isRemote || this.ridingEntity != null) {
            return;
        }
        String particle = blockParticle(groundBlock());
        if (particle == null) {
            return;
        }
        double x = (this.boundingBox.minX + this.boundingBox.maxX) / 2.0D;
        double z = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2.0D;
        for (int i = 0; i < amount; i++) {
            this.worldObj.spawnParticle(particle, x, this.posY, z, 0.0D, 0.0D, 0.0D);
        }
    }

    /** playWhirlSound: heard on the client (playLocalSound), 0.8 to 1 loud, pitched 0.7 to 1.1. */
    private void playWhirlSound() {
        if (!this.worldObj.isRemote) {
            return;
        }
        float pitch = 0.7F + 0.4F * this.rand.nextFloat();
        float volume = 0.8F + 0.2F * this.rand.nextFloat();
        this.worldObj.playSound(this.posX, this.posY, this.posZ, sound("whirl"), volume, pitch, false);
    }

    /** withinInnerCircleRange: within 4 across and 10 up or down of its block's middle (Vec3.closerThan). */
    public boolean withinInnerCircleRange(double x, double y, double z) {
        double cx = MathHelper.floor_double(this.posX) + 0.5D;
        double cy = MathHelper.floor_double(this.posY) + 0.5D;
        double cz = MathHelper.floor_double(this.posZ) + 0.5D;
        double dx = x - cx, dy = y - cy, dz = z - cz;
        return dx * dx + dz * dz < 16.0D && Math.abs(dy) < 10.0D;
    }

    /** Entity.lookAt(EYES, target): its turn, pitch and head at once. */
    public void lookAt(double x, double y, double z) {
        double xd = x - this.posX;
        double yd = y - (this.boundingBox.minY + getEyeHeight());
        double zd = z - this.posZ;
        double sd = Math.sqrt(xd * xd + zd * zd);
        this.rotationPitch = MathHelper.wrapAngleTo180_float((float) -(Math.atan2(yd, sd) * 180.0D / Math.PI));
        this.rotationYaw = MathHelper.wrapAngleTo180_float((float) (Math.atan2(zd, xd) * 180.0D / Math.PI) - 90.0F);
        this.rotationYawHead = this.rotationYaw;
        this.prevRotationPitch = this.rotationPitch;
        this.prevRotationYaw = this.rotationYaw;
    }

    // ------------------------------------------------------------------ moving

    /** Moves on the server only, without friction mid long jump. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (!this.discardFriction || isInWater() || handleLavaMovement()) {
            super.moveEntityWithHeading(strafe, forward);
            return;
        }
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
        this.motionY -= Levitation.gravity(this, 0.08D);
    }

    /** causeFallDamage: a fall of over 3 lands with a sound (fall_damage_immune takes the damage away). */
    @Override
    protected void fall(float distance) {
        if (distance > FALL_DISTANCE_SOUND_TRIGGER_THRESHOLD) {
            playSound(sound("land"), 1.0F, 1.0F);
        }
        super.fall(distance);
    }

    /** MovementEmission.EVENTS: no step sounds. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {}

    // ------------------------------------------------------------------ fighting

    /** canAttack: players and iron golems (that it may attack as any mob). */
    public boolean canAttack(EntityLivingBase target) {
        return (target instanceof EntityPlayer || target instanceof EntityIronGolem) && Goals.canAttack(target);
    }

    /** getHurtBy: the living one that hurt it (its HURT_BY memory). */
    public Optional<EntityLivingBase> getHurtBy() {
        return this.brain.getMemory(Memory.HURT_BY)
            .map(DamageSource::getEntity)
            .flatMap(BreezeAi::livingOf);
    }

    /** isInvulnerableTo: nothing of a breeze hurts it. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (source.getEntity() instanceof EntityBreeze) {
            return false;
        }
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    /** It never hits. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        return false;
    }

    /** LivingEntity.die: the dying pose (its animations reset on the clients). */
    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!this.worldObj.isRemote) {
            setPose(DYING);
        }
    }

    // ------------------------------------------------------------------ sounds

    static String sound(String event) {
        return BreezeAi.sound(event);
    }

    /** getAmbientSound: on the ground or in the air; played on the clients only (playLocalSound, at 1 and 1). */
    @Override
    public void playLivingSound() {
        if (this.worldObj.isRemote) {
            this.worldObj.playSound(this.posX, this.posY, this.posZ, getLivingSound(), 1.0F, 1.0F, false);
        }
    }

    @Override
    protected String getLivingSound() {
        return sound(isOnGround() ? "idle_ground" : "idle_air");
    }

    @Override
    protected String getHurtSound() {
        return sound("hurt");
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    // ------------------------------------------------------------------ loot

    /** Drops 1 to 2 breeze rods when killed by a player, more with looting. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (!recentlyHit) {
            return;
        }
        int count = 1 + this.rand.nextInt(2);
        if (looting > 0) {
            count += Math.round(looting * (1.0F + this.rand.nextFloat()));
        }
        ItemStack rods = ModItems.stack("breeze_rod", count);
        if (rods != null) {
            entityDropItem(rods, 0.0F);
        }
    }

    @Override
    protected void dropRareDrop(int chance) {}

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
