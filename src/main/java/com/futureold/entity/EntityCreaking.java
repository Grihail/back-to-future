package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockCreakingHeart;
import com.futureold.block.ModBlocks;
import com.futureold.block.Vibrations;
import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.GroundPathNavigation;
import com.futureold.entity.ai.JumpControl;
import com.futureold.entity.ai.LookControl;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.MoveControl;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.WalkNodeEvaluator;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.BrainMob;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.Sensor;

import cpw.mods.fml.common.registry.EntityRegistry;

/** The creaking: freezes while a player looks at it, bound to its creaking heart. */
public class EntityCreaking extends EntityMob implements AiMob, BrainMob, Behaviors.MeleeMob {

    private static final int DATA_CAN_MOVE = 16;
    private static final int DATA_IS_ACTIVE = 17;
    private static final int DATA_IS_TEARING_DOWN = 18;
    private static final int DATA_HAS_HOME = 19;
    private static final int DATA_HOME_X = 20;
    private static final int DATA_HOME_Y = 21;
    private static final int DATA_HOME_Z = 22;

    private static final int ATTACK_ANIMATION_DURATION = 15;
    private static final double ACTIVATION_RANGE_SQ = 144.0D;
    public static final int ATTACK_INTERVAL = 40;
    public static final float SPEED_MULTIPLIER_WHEN_IDLING = 0.3F;
    public static final int CREAKING_ORANGE = 0xFC7812;
    public static final int CREAKING_GRAY = 0x5F5F5F;
    public static final int INVULNERABILITY_ANIMATION_DURATION = 8;
    public static final int TWITCH_DEATH_DURATION = 45;
    private static final int MAX_PLAYER_STUCK_COUNTER = 4;
    /** Entity events: hurt while bound (66), the attack (4), 1.7.10's spawner poof (20, 26.3's 60). */
    private static final byte EVENT_INVULNERABLE = 66, EVENT_ATTACK = 4;
    public static final byte EVENT_POOF = 20;

    private final MobAi ai;
    private final Brain<EntityCreaking> brain;
    private int attackAnimationRemainingTicks;
    public final AnimationState attackAnimationState = new AnimationState();
    public final AnimationState invulnerabilityAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();
    private int invulnerabilityAnimationRemainingTicks;
    private boolean eyesGlowing;
    private int nextFlickerTime;
    private int playerStuckCounter;
    /** 26.3's deathTime while it tears down (see the class). */
    private int tearDownTime;

    public EntityCreaking(World world) {
        super(world);
        setSize(0.9F, 2.7F);
        this.stepHeight = 1.0625F;
        this.experienceValue = 0;
        this.ai = new MobAi(this);
        this.ai.lookControl = new CreakingLookControl(this.ai);
        this.ai.moveControl = new CreakingMoveControl(this.ai);
        this.ai.jumpControl = new CreakingJumpControl(this.ai);
        this.ai.navigation = new CreakingPathNavigation(this.ai);
        this.ai.navigation.setCanFloat(true);
        this.brain = new Brain<>(
            world,
            Arrays.<Sensor<? super EntityCreaking>>asList(
                new Sensor.NearestLivingEntities<>(),
                new Sensor.Players<>()));
        addActivities();
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityCreaking.class, "creaking", 36, mod, 128, 3, true);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** setTransient: bound to the heart there, it keeps off damaging blocks, powder snow and lava, not fire. */
    public void setTransient(int x, int y, int z) {
        setHomePos(x, y, z);
        // fireImmune: bound (1.7.10's is a field; a creaking stays bound)
        this.isImmuneToFire = true;
        this.ai.setPathfindingMalus(PathType.DAMAGING, 8.0F);
        this.ai.setPathfindingMalus(PathType.POWDER_SNOW, 8.0F);
        this.ai.setPathfindingMalus(PathType.LAVA, 8.0F);
        this.ai.setPathfindingMalus(PathType.FIRE, 0.0F);
        this.ai.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0.0F);
    }

    public boolean isHeartBound() {
        return getHomePos() != null;
    }

    // ------------------------------------------------------------------ the brain (CreakingAi)

    /** CreakingAi.getActivities. */
    private void addActivities() {
        this.brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityCreaking>(0.8F) {

                @Override
                protected boolean checkExtraStartConditions(World level, EntityCreaking body) {
                    return body.canMove() && super.checkExtraStartConditions(level, body);
                }
            },
            new Behaviors.LookAtTargetSink<EntityCreaking>(45, 90),
            new Behaviors.MoveToTargetSink<EntityCreaking>());
        this.brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            Behaviors.<EntityCreaking>startAttacking(
                EntityCreaking::isActive,
                mob -> mob.brain.getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYER)
                    .map(p -> (EntityLivingBase) p)),
            Behaviors.<EntityCreaking>setEntityLookTargetSometimes(e -> true, 8.0F, 30, 60),
            GateBehavior.<EntityCreaking>runOne(
                Collections.emptyMap(),
                Behaviors.<EntityCreaking>stroll(SPEED_MULTIPLIER_WHEN_IDLING, true),
                2,
                Behaviors.<EntityCreaking>setWalkTargetFromLookTarget(SPEED_MULTIPLIER_WHEN_IDLING, 3),
                2,
                new Behaviors.DoNothing<EntityCreaking>(30, 60),
                1));
        this.brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT),
            Brain.none(),
            Behaviors.<EntityCreaking>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.0F),
            OneShot.<EntityCreaking>triggerIf(
                EntityCreaking::canMove,
                Behaviors.<EntityCreaking>meleeAttack(ATTACK_INTERVAL)),
            Behaviors.<EntityCreaking>stopAttackingIfTargetInvalid(
                (body, target) -> com.futureold.entity.ai.Goals.canAttack(target),
                (body, target) -> !isAttackTargetStillReachable(body, target),
                (body, target) -> {},
                true));
    }

    /** isAttackTargetStillReachable: the target is a player among those it sees and may attack. */
    private static boolean isAttackTargetStillReachable(EntityCreaking creaking, EntityLivingBase target) {
        return creaking.brain.getMemory(Memory.NEAREST_VISIBLE_ATTACKABLE_PLAYERS)
            .map(players -> target instanceof EntityPlayer && players.contains(target))
            .orElse(false);
    }

    /** CreakingAi.updateActivity: frozen, the default one (idle); else fight, else idle. */
    private void updateActivity() {
        if (!canMove()) {
            this.brain.useDefaultActivity();
        } else {
            this.brain.setActiveActivityToFirstValid(Arrays.asList(Activity.FIGHT, Activity.IDLE));
        }
    }

    @Override
    public Brain<?> getBrain() {
        return this.brain;
    }

    @Override
    public EntityLivingBase getAttackTarget() {
        return this.brain == null ? null
            : this.brain.getMemory(Memory.ATTACK_TARGET)
                .orElse(null);
    }

    /** Mob.serverAiStep (with the despawn check), the brain and updateActivity in customServerAiStep. */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        this.ai.serverAiStep(() -> {
            this.brain.tick(this.worldObj, this);
            updateActivity();
        });
        this.isJumping = this.ai.jumping;
    }

    /** getWalkTargetValue: every place is the same to it. */
    @Override
    public float getWalkTargetValue(int x, int y, int z) {
        return 0.0F;
    }

    // ------------------------------------------------------------------ its controls, frozen

    private static final class CreakingLookControl extends LookControl {

        CreakingLookControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            if (((EntityCreaking) this.mob).canMove()) {
                super.tick();
            }
        }
    }

    private static final class CreakingMoveControl extends MoveControl {

        CreakingMoveControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            if (((EntityCreaking) this.mob).canMove()) {
                super.tick();
            }
        }
    }

    private static final class CreakingJumpControl extends JumpControl {

        CreakingJumpControl(MobAi ai) {
            super(ai);
        }

        @Override
        public void tick() {
            if (((EntityCreaking) this.ai.mob).canMove()) {
                super.tick();
            } else {
                this.ai.jumping = false;
            }
        }
    }

    /** CreakingPathNavigation: still while frozen, its paths found by HomeNodeEvaluator (doors passed). */
    private static final class CreakingPathNavigation extends GroundPathNavigation {

        CreakingPathNavigation(MobAi ai) {
            super(ai, new HomeNodeEvaluator());
        }

        @Override
        public void tick() {
            if (((EntityCreaking) this.mob).canMove()) {
                super.tick();
            }
        }
    }

    /** Keeps a bound creaking's path within 32 blocks of its heart. */
    private static final class HomeNodeEvaluator extends WalkNodeEvaluator {

        @Override
        public com.futureold.entity.ai.PathType getPathType(World world, int x, int y, int z) {
            int[] home = this.mob instanceof EntityCreaking ? ((EntityCreaking) this.mob).getHomePos() : null;
            if (home == null) {
                return super.getPathType(world, x, y, z);
            }
            double homeDistance = distSqr(home, x, y, z);
            int mx = MathHelper.floor_double(this.mob.posX);
            int my = MathHelper.floor_double(this.mob.posY);
            int mz = MathHelper.floor_double(this.mob.posZ);
            return homeDistance > 1024.0D && homeDistance >= distSqr(home, mx, my, mz) ? PathType.BLOCKED
                : super.getPathType(world, x, y, z);
        }

        private static double distSqr(int[] a, int x, int y, int z) {
            double dx = a[0] - x, dy = a[1] - y, dz = a[2] - z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /** CreakingBodyRotationControl: its body does not turn while frozen. */
    @Override
    protected float func_110146_f(float yawOffset, float distance) {
        return canMove() ? super.func_110146_f(yawOffset, distance) : distance;
    }

    /** isPushable: not while frozen. */
    @Override
    public boolean canBePushed() {
        return super.canBePushed() && canMove();
    }

    /** push: not while frozen. */
    @Override
    public void addVelocity(double x, double y, double z) {
        if (canMove()) {
            super.addVelocity(x, y, z);
        }
    }

    /** knockback: not while frozen. */
    @Override
    public void knockBack(Entity attacker, float strength, double x, double z) {
        if (canMove()) {
            super.knockBack(attacker, strength, x, z);
        }
    }

    /** Mob.stopInPlace: no path, no input, no motion. */
    private void stopInPlace() {
        this.ai.navigation.stop();
        this.moveStrafing = 0.0F;
        this.ai.yya = 0.0F;
        this.ai.setSpeed(0.0F);
        this.motionX = 0.0D;
        this.motionY = 0.0D;
        this.motionZ = 0.0D;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_CAN_MOVE, (byte) 1);
        this.dataWatcher.addObject(DATA_IS_ACTIVE, (byte) 0);
        this.dataWatcher.addObject(DATA_IS_TEARING_DOWN, (byte) 0);
        this.dataWatcher.addObject(DATA_HAS_HOME, (byte) 0);
        this.dataWatcher.addObject(DATA_HOME_X, 0);
        this.dataWatcher.addObject(DATA_HOME_Y, 0);
        this.dataWatcher.addObject(DATA_HOME_Z, 0);
    }

    /** createAttributes: Monster's, health 1, speed 0.4, attack 3, follow range 32 (step height: the constructor). */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(1.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.4D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(3.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(32.0D);
    }

    @Override
    public float getEyeHeight() {
        return 2.3F;
    }

    public boolean canMove() {
        return this.dataWatcher.getWatchableObjectByte(DATA_CAN_MOVE) != 0;
    }

    public void setHomePos(int x, int y, int z) {
        this.dataWatcher.updateObject(DATA_HOME_X, x);
        this.dataWatcher.updateObject(DATA_HOME_Y, y);
        this.dataWatcher.updateObject(DATA_HOME_Z, z);
        this.dataWatcher.updateObject(DATA_HAS_HOME, (byte) 1);
    }

    /** Its heart's place, or null when it is not bound. */
    public int[] getHomePos() {
        if (this.dataWatcher.getWatchableObjectByte(DATA_HAS_HOME) == 0) {
            return null;
        }
        return new int[] { this.dataWatcher.getWatchableObjectInt(DATA_HOME_X),
            this.dataWatcher.getWatchableObjectInt(DATA_HOME_Y), this.dataWatcher.getWatchableObjectInt(DATA_HOME_Z) };
    }

    public void setTearingDown() {
        this.dataWatcher.updateObject(DATA_IS_TEARING_DOWN, (byte) 1);
    }

    public boolean isTearingDown() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IS_TEARING_DOWN) != 0;
    }

    public void setIsActive(boolean active) {
        this.dataWatcher.updateObject(DATA_IS_ACTIVE, (byte) (active ? 1 : 0));
    }

    public boolean isActive() {
        return this.dataWatcher.getWatchableObjectByte(DATA_IS_ACTIVE) != 0;
    }

    public boolean hasGlowingEyes() {
        return this.eyesGlowing;
    }

    // ------------------------------------------------------------------ ticking

    /** aiStep: the animations run down; on the server, whether it may move, frozen it stops in place. */
    @Override
    public void onLivingUpdate() {
        if (this.invulnerabilityAnimationRemainingTicks > 0) {
            this.invulnerabilityAnimationRemainingTicks--;
        }
        if (this.attackAnimationRemainingTicks > 0) {
            this.attackAnimationRemainingTicks--;
        }
        if (!this.worldObj.isRemote) {
            boolean canMove = canMove();
            boolean nowCanMove = checkCanMove();
            if (nowCanMove != canMove) {
                Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
                if (nowCanMove) {
                    makeSound(sound("unfreeze"));
                } else {
                    stopInPlace();
                    makeSound(sound("freeze"));
                }
            }
            this.dataWatcher.updateObject(DATA_CAN_MOVE, (byte) (nowCanMove ? 1 : 0));
        }
        super.onLivingUpdate();
    }

    /** tick: a bound one no more its heart's dies; on the client, its animations and blinking eyes. */
    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote) {
            int[] home = getHomePos();
            if (home != null) {
                Boolean ok = protectedByHeart(home);
                if (ok != null && !ok) {
                    setHealth(0.0F);
                }
            }
        }
        super.onUpdate();
        if (this.worldObj.isRemote) {
            this.attackAnimationState.animateWhen(this.attackAnimationRemainingTicks > 0, this.ticksExisted);
            this.invulnerabilityAnimationState
                .animateWhen(this.invulnerabilityAnimationRemainingTicks > 0, this.ticksExisted);
            this.deathAnimationState.animateWhen(isTearingDown(), this.ticksExisted);
            checkEyeBlink();
        }
    }

    /** Whether the heart at home has it as its protector; null when the heart's chunk is not loaded. */
    private Boolean protectedByHeart(int[] home) {
        if (!this.worldObj.blockExists(home[0], home[1], home[2])) {
            return null;
        }
        TileEntity te = this.worldObj.getTileEntity(home[0], home[1], home[2]);
        return te instanceof BlockCreakingHeart.Tile && ((BlockCreakingHeart.Tile) te).isProtector(this);
    }

    /** A bound creaking twitches and crumbles; others die normally. */
    @Override
    protected void onDeathUpdate() {
        if (isHeartBound() && isTearingDown()) {
            this.deathTime = 0;
            this.hurtTime = 0;
            this.tearDownTime++;
            if (!this.worldObj.isRemote && this.tearDownTime > TWITCH_DEATH_DURATION && !this.isDead) {
                tearDown();
            }
        } else {
            super.onDeathUpdate();
        }
    }

    /** updateWalkAnimation: 25 times the distance moved, 3 at most. */
    @Override
    public void moveEntityWithHeading(float strafe, float forward) {
        float amount = this.limbSwingAmount;
        float swing = this.limbSwing;
        super.moveEntityWithHeading(strafe, forward);
        this.limbSwingAmount = amount;
        this.limbSwing = swing;
        double dx = this.posX - this.prevPosX;
        double dz = this.posZ - this.prevPosZ;
        float distance = MathHelper.sqrt_double(dx * dx + dz * dz);
        float targetSpeed = Math.min(distance * 25.0F, 3.0F);
        this.limbSwingAmount += (targetSpeed - this.limbSwingAmount) * 0.4F;
        this.limbSwing += this.limbSwingAmount;
    }

    /** tearDown: crumbles into pale oak wood and the awake heart, its death sound, gone. */
    public void tearDown() {
        if (!this.worldObj.isRemote) {
            AxisAlignedBB box = this.boundingBox;
            double cx = (box.minX + box.maxX) / 2.0D;
            double cy = (box.minY + box.maxY) / 2.0D;
            double cz = (box.minZ + box.maxZ) / 2.0D;
            double xs = (box.maxX - box.minX) * 0.3D;
            double ys = (box.maxY - box.minY) * 0.3D;
            double zs = (box.maxZ - box.minZ) * 0.3D;
            com.futureold.network.SignNet.sendCrumble(this.worldObj, cx, cy, cz, xs, ys, zs, 100, false);
            com.futureold.network.SignNet.sendCrumble(this.worldObj, cx, cy, cz, xs, ys, zs, 10, true);
        }
        makeSound(getDeathSound());
        setDead();
    }

    /** creakingDeathEffects: killed by the source (the twitch's sound), with no loot. */
    public void creakingDeathEffects(DamageSource source) {
        blameSourceForDamage(source);
        onDeath(source);
        makeSound(sound("twitch"));
    }

    /** checkEyeBlink: tearing down, its eyes flicker, ever slower. */
    private void checkEyeBlink() {
        int deathTime = this.tearDownTime;
        if (deathTime > this.nextFlickerTime) {
            int min = this.eyesGlowing ? 2 : deathTime / 4;
            int max = this.eyesGlowing ? 8 : deathTime / 2;
            this.nextFlickerTime = deathTime + min + this.rand.nextInt(Math.max(0, max - min) + 1);
            this.eyesGlowing = !this.eyesGlowing;
        }
    }

    // ------------------------------------------------------------------ seen

    /** checkCanMove: frozen while a player it may attack looks at it; it wakes, or calms with nobody about. */
    public boolean checkCanMove() {
        List<EntityPlayer> players = this.brain.getMemory(Memory.NEAREST_PLAYERS)
            .orElse(Collections.<EntityPlayer>emptyList());
        boolean active = isActive();
        if (players.isEmpty()) {
            if (active) {
                deactivate();
            }
            return true;
        }
        boolean hasPotentialTarget = false;
        for (EntityPlayer player : players) {
            if (com.futureold.entity.ai.Goals.canAttack(player) && !isOnSameTeam(player)) {
                hasPotentialTarget = true;
                if ((!active || notWearingDisguise(player)) && isLookingAtMe(
                    player,
                    0.5D,
                    this.posY + getEyeHeight(),
                    this.posY + 0.5D,
                    (this.posY + getEyeHeight() + this.posY) / 2.0D)) {
                    if (active) {
                        return false;
                    }
                    if (player.getDistanceSqToEntity(this) < ACTIVATION_RANGE_SQ) {
                        activate(player);
                        return false;
                    }
                }
            }
        }
        if (!hasPotentialTarget && active) {
            deactivate();
        }
        return true;
    }

    /** PLAYER_NOT_WEARING_DISGUISE_ITEM: no carved pumpkin (gaze_disguise_equipment) on the head. */
    private static boolean notWearingDisguise(EntityPlayer player) {
        ItemStack helmet = player.getEquipmentInSlot(4);
        return helmet == null || helmet.getItem() != Item.getItemFromBlock(Blocks.pumpkin);
    }

    /** True if the player looks at one of these heights within the cone and can see it. */
    private boolean isLookingAtMe(EntityPlayer target, double coneSize, double... gazeHeights) {
        Vec3 look = target.getLook(1.0F)
            .normalize();
        double eyeY = target.posY + target.getEyeHeight();
        for (double gazeHeight : gazeHeights) {
            Vec3 dir = Vec3.createVectorHelper(this.posX - target.posX, gazeHeight - eyeY, this.posZ - target.posZ);
            dir = dir.normalize();
            double dot = look.dotProduct(dir);
            if (dot > 1.0D - coneSize && hasLineOfSight(target, gazeHeight)) {
                return true;
            }
        }
        return false;
    }

    /** LivingEntity.hasLineOfSight with ClipContext.Block.VISUAL and no fluid, from the player's eyes. */
    private boolean hasLineOfSight(EntityPlayer from, double gazeHeight) {
        if (from.worldObj != this.worldObj) {
            return false;
        }
        double fx = from.posX, fy = from.posY + from.getEyeHeight(), fz = from.posZ;
        double tx = this.posX, ty = gazeHeight, tz = this.posZ;
        double length = Math.sqrt((tx - fx) * (tx - fx) + (ty - fy) * (ty - fy) + (tz - fz) * (tz - fz));
        if (length > 128.0D) {
            return false;
        }
        Vec3 to = Vec3.createVectorHelper(tx, ty, tz);
        Vec3 start = Vec3.createVectorHelper(fx, fy, fz);
        for (int i = 0; i < 64; i++) {
            MovingObjectPosition hit = this.worldObj.func_147447_a(
                Vec3.createVectorHelper(start.xCoord, start.yCoord, start.zCoord),
                Vec3.createVectorHelper(to.xCoord, to.yCoord, to.zCoord),
                false,
                true,
                false);
            if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
                return true;
            }
            if (!seesThrough(this.worldObj, hit.blockX, hit.blockY, hit.blockZ)) {
                return false;
            }
            // Past the see-through block: on from where the ray leaves its cell
            Vec3 exit = leaveCell(start, to, hit.blockX, hit.blockY, hit.blockZ);
            if (exit == null) {
                return true;
            }
            start = exit;
        }
        return true;
    }

    /** 26.3's empty visual shapes: glass and tinted glass (TransparentBlock), panes and bars (IronBarsBlock). */
    private static boolean seesThrough(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block instanceof BlockGlass || block instanceof BlockStainedGlass
            || block instanceof BlockPane
            || "tinted_glass".equals(ModBlocks.idAt(world, x, y, z));
    }

    /** Where the segment from a to b leaves the cell (a little past it), or null if b is in it. */
    private static Vec3 leaveCell(Vec3 a, Vec3 b, int x, int y, int z) {
        double dx = b.xCoord - a.xCoord, dy = b.yCoord - a.yCoord, dz = b.zCoord - a.zCoord;
        double t = 1.0D;
        t = Math.min(t, exitT(a.xCoord, dx, x));
        t = Math.min(t, exitT(a.yCoord, dy, y));
        t = Math.min(t, exitT(a.zCoord, dz, z));
        if (t >= 1.0D) {
            return null;
        }
        t += 1.0E-4D;
        return Vec3.createVectorHelper(a.xCoord + dx * t, a.yCoord + dy * t, a.zCoord + dz * t);
    }

    private static double exitT(double from, double d, int cell) {
        if (d > 0.0D) {
            return (cell + 1 - from) / d;
        }
        if (d < 0.0D) {
            return (cell - from) / d;
        }
        return Double.MAX_VALUE;
    }

    /** activate: the player its target, a sound, awake. */
    public void activate(EntityPlayer player) {
        this.brain.setMemory(Memory.ATTACK_TARGET, (EntityLivingBase) player);
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
        makeSound(sound("activate"));
        setIsActive(true);
    }

    /** deactivate: no target, a sound, calm. */
    public void deactivate() {
        this.brain.eraseMemory(Memory.ATTACK_TARGET);
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
        makeSound(sound("deactivate"));
        setIsActive(false);
    }

    /** playerIsStuckInYou: the eyes of a player near in its box for more than 4 checks running. */
    public boolean playerIsStuckInYou() {
        List<EntityPlayer> players = this.brain.getMemory(Memory.NEAREST_PLAYERS)
            .orElse(Collections.<EntityPlayer>emptyList());
        if (players.isEmpty()) {
            this.playerStuckCounter = 0;
            return false;
        }
        AxisAlignedBB own = this.boundingBox;
        for (EntityPlayer player : players) {
            double ey = player.posY + player.getEyeHeight();
            if (player.posX >= own.minX && player.posX < own.maxX
                && ey >= own.minY
                && ey < own.maxY
                && player.posZ >= own.minZ
                && player.posZ < own.maxZ) {
                this.playerStuckCounter++;
                return this.playerStuckCounter > MAX_PLAYER_STUCK_COUNTER;
            }
        }
        this.playerStuckCounter = 0;
        return false;
    }

    // ------------------------------------------------------------------ fighting and hurt

    /** doHurtTarget: the attack animation (and the client's, with its sound), then the hit. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return false;
        }
        this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
        this.worldObj.setEntityState(this, EVENT_ATTACK);
        return this.ai.doHurtTarget(target);
    }

    /** A bound creaking takes no damage but sways when hit and calls its heart. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        int[] home = getHomePos();
        if (home == null || source.canHarmInCreative()) {
            boolean hurt = super.attackEntityFrom(source, amount);
            if (hurt && !this.worldObj.isRemote) {
                this.ai.hurtBy(source);
            }
            return hurt;
        }
        if (this.worldObj.isRemote) {
            return false;
        }
        if (!isEntityInvulnerable() && this.invulnerabilityAnimationRemainingTicks <= 0 && getHealth() > 0.0F) {
            EntityPlayer responsiblePlayer = blameSourceForDamage(source);
            Entity directEntity = source.getSourceOfDamage();
            if (!(directEntity instanceof EntityLivingBase) && !isProjectile(directEntity)
                && responsiblePlayer == null) {
                return false;
            }
            this.invulnerabilityAnimationRemainingTicks = INVULNERABILITY_ANIMATION_DURATION;
            this.worldObj.setEntityState(this, EVENT_INVULNERABLE);
            Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
            if (this.worldObj.blockExists(home[0], home[1], home[2])) {
                TileEntity te = this.worldObj.getTileEntity(home[0], home[1], home[2]);
                if (te instanceof BlockCreakingHeart.Tile && ((BlockCreakingHeart.Tile) te).isProtector(this)) {
                    if (responsiblePlayer != null) {
                        ((BlockCreakingHeart.Tile) te).creakingHurt();
                    }
                    playHurtSound();
                }
            }
            return true;
        }
        return false;
    }

    /** 26.3's Projectile: 1.7.10's thrown things, arrows, fireballs, the hook and the mod's. */
    private static boolean isProjectile(Entity e) {
        return e instanceof IProjectile || e instanceof EntityFireball
            || e instanceof EntityFishHook
            || e instanceof EntityModFirework
            || e instanceof EntityLlamaSpit
            || e instanceof EntityShulkerBullet;
    }

    /** The player to blame for this damage, remembered for 100 ticks, or null. */
    public EntityPlayer blameSourceForDamage(DamageSource source) {
        Entity sourceEntity = source.getEntity();
        if (sourceEntity instanceof EntityLivingBase) {
            setRevengeTarget((EntityLivingBase) sourceEntity);
        }
        if (sourceEntity instanceof EntityPlayer) {
            this.recentlyHit = 100;
            this.attackingPlayer = (EntityPlayer) sourceEntity;
        } else if (sourceEntity instanceof EntityWolf && ((EntityWolf) sourceEntity).isTamed()) {
            EntityLivingBase owner = ((EntityWolf) sourceEntity).getOwner();
            if (owner instanceof EntityPlayer) {
                this.recentlyHit = 100;
                this.attackingPlayer = (EntityPlayer) owner;
            } else {
                this.attackingPlayer = null;
                this.recentlyHit = 0;
            }
        }
        return this.recentlyHit > 0 ? this.attackingPlayer : null;
    }

    /** playHurtSound: the ambient sound waits, the hurt one plays. */
    private void playHurtSound() {
        this.livingSoundTime = -getTalkInterval();
        makeSound(getHurtSound());
    }

    @Override
    public void handleHealthUpdate(byte id) {
        if (id == EVENT_INVULNERABLE) {
            this.invulnerabilityAnimationRemainingTicks = INVULNERABILITY_ANIMATION_DURATION;
            clientSound(getHurtSound());
        } else if (id == EVENT_ATTACK) {
            this.attackAnimationRemainingTicks = ATTACK_ANIMATION_DURATION;
            clientSound(sound("attack"));
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** canUsePortal: not bound. */
    @Override
    public void setInPortal() {
        if (!isHeartBound()) {
            super.setInPortal();
        }
    }

    @Override
    public void travelToDimension(int dimension) {
        if (!isHeartBound()) {
            super.travelToDimension(dimension);
        }
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.creaking." + event;
    }

    public void makeSound(String sound) {
        if (sound != null) {
            playSound(sound, getSoundVolume(), getSoundPitch());
        }
    }

    private void clientSound(String sound) {
        if (sound != null) {
            this.worldObj.playSound(this.posX, this.posY, this.posZ, sound, getSoundVolume(), getSoundPitch(), false);
        }
    }

    /** getAmbientSound: none while awake (the server's). */
    @Override
    protected String getLivingSound() {
        if (this.worldObj.isRemote) {
            return null;
        }
        return isActive() ? null : sound("ambient");
    }

    /** getHurtSound: bound, its sway; else Monster's. */
    @Override
    protected String getHurtSound() {
        return isHeartBound() ? sound("sway") : "game.hostile.hurt";
    }

    @Override
    protected String getDeathSound() {
        return sound("death");
    }

    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
    }

    /** No loot (its table has no pools). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {}

    @Override
    protected void dropRareDrop(int chance) {}

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        int[] home = getHomePos();
        if (home != null) {
            tag.setIntArray("home_pos", home);
        }
        tag.setTag("Brain", this.brain.save());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int[] home = tag.getIntArray("home_pos");
        if (home.length == 3) {
            setTransient(home[0], home[1], home[2]);
        }
        this.brain.load(tag.getCompoundTag("Brain"));
    }
}
