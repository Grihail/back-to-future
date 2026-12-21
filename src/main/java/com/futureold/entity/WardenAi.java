package com.futureold.entity;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.brain.Activity;
import com.futureold.entity.ai.brain.Behavior;
import com.futureold.entity.ai.brain.Behaviors;
import com.futureold.entity.ai.brain.Brain;
import com.futureold.entity.ai.brain.GateBehavior;
import com.futureold.entity.ai.brain.Memory;
import com.futureold.entity.ai.brain.OneShot;
import com.futureold.entity.ai.brain.PositionTracker;
import com.futureold.entity.ai.brain.Sensor;

/** The warden's brain: emerging, digging, roar, sniffing, sonic boom and its entity sensor. */
public final class WardenAi {

    private static final Memory.Status PRESENT = Memory.Status.VALUE_PRESENT;
    private static final Memory.Status ABSENT = Memory.Status.VALUE_ABSENT;
    private static final Memory.Status REGISTERED = Memory.Status.REGISTERED;

    private static final int DIGGING_DURATION = 100;
    public static final int EMERGE_DURATION = 134;
    public static final int ROAR_DURATION = 84;
    private static final int SNIFFING_DURATION = 84;
    public static final int DIGGING_COOLDOWN = 1200;
    /** The level event of a sonic boom's ring (client/EffectParticles), its place within its block packed in the data. */
    public static final int SONIC_BOOM_RING = 3101;

    private WardenAi() {}

    private static Brain<EntityWarden> brain(EntityWarden w) {
        return w.getWardenBrain();
    }

    /** getActivities. */
    static void addActivities(EntityWarden body, Brain<EntityWarden> brain) {
        brain.addActivity(
            Activity.CORE,
            0,
            Collections.emptyMap(),
            Brain.none(),
            new Behaviors.Swim<EntityWarden>(0.8F),
            setWardenLookTarget(),
            new Behaviors.LookAtTargetSink<EntityWarden>(45, 90),
            new Behaviors.MoveToTargetSink<EntityWarden>());
        brain.addActivity(
            Activity.EMERGE,
            5,
            Behaviors.mem(Memory.IS_EMERGING, PRESENT),
            Brain.none(),
            new Emerging(EMERGE_DURATION));
        brain.addActivity(
            Activity.DIG,
            Behaviors.mem(Memory.ROAR_TARGET, ABSENT, Memory.DIG_COOLDOWN, ABSENT),
            Brain.none(),
            0,
            new ForceUnmount(),
            1,
            new Digging(DIGGING_DURATION));
        brain.addActivity(
            Activity.IDLE,
            10,
            Collections.emptyMap(),
            Brain.none(),
            setRoarTarget(),
            tryToSniff(),
            GateBehavior.<EntityWarden>runOne(
                Behaviors.mem(Memory.IS_SNIFFING, ABSENT),
                Behaviors.<EntityWarden>stroll(0.5F, true),
                2,
                new Behaviors.DoNothing<EntityWarden>(30, 60),
                1));
        brain.addActivity(
            Activity.ROAR,
            10,
            Behaviors.mem(Memory.ROAR_TARGET, PRESENT),
            Brain.none(),
            new Roar());
        brain.addActivity(
            Activity.FIGHT,
            10,
            Behaviors.mem(Memory.ATTACK_TARGET, PRESENT),
            Brain.none(),
            digCooldownSetter(),
            Behaviors.<EntityWarden>stopAttackingIfTargetInvalid(
                (w, t) -> w.canTargetEntity(t),
                (w, t) -> !w.isAngry() || !w.canTargetEntity(t),
                WardenAi::onTargetInvalid,
                false),
            Behaviors.<EntityWarden>setEntityLookTarget(e -> isTarget(body, e), 24.0F),
            Behaviors.<EntityWarden>setWalkTargetFromAttackTargetIfTargetOutOfReach(1.2F),
            new SonicBoom(),
            Behaviors.<EntityWarden>meleeAttack(18));
        brain.addActivity(
            Activity.INVESTIGATE,
            5,
            Behaviors.mem(Memory.DISTURBANCE_LOCATION, PRESENT),
            Brain.none(),
            setRoarTarget(),
            Behaviors.<EntityWarden>goToTargetLocation(Memory.DISTURBANCE_LOCATION, 2, 0.7F));
        brain.addActivity(
            Activity.SNIFF,
            5,
            Behaviors.mem(Memory.IS_SNIFFING, PRESENT),
            Brain.none(),
            setRoarTarget(),
            new Sniffing(SNIFFING_DURATION));
    }

    /** updateActivity. */
    static void updateActivity(Brain<EntityWarden> brain) {
        brain.setActiveActivityToFirstValid(
            Arrays.asList(
                Activity.EMERGE,
                Activity.DIG,
                Activity.ROAR,
                Activity.FIGHT,
                Activity.INVESTIGATE,
                Activity.SNIFF,
                Activity.IDLE));
    }

    private static boolean isTarget(EntityWarden body, EntityLivingBase living) {
        return brain(body).isMemoryValue(Memory.ATTACK_TARGET, living);
    }

    private static void onTargetInvalid(EntityWarden body, EntityLivingBase target) {
        if (!body.canTargetEntity(target)) {
            body.clearAnger(target);
        }
        setDigCooldown(body);
    }

    public static void setDigCooldown(EntityWarden body) {
        if (brain(body).hasMemoryValue(Memory.DIG_COOLDOWN)) {
            brain(body).setMemoryWithExpiry(Memory.DIG_COOLDOWN, Boolean.TRUE, DIGGING_COOLDOWN);
        }
    }

    /** setDisturbanceLocation: not angry nor fighting, it looks to the place and goes to see (100 ticks). */
    public static void setDisturbanceLocation(EntityWarden body, int[] pos) {
        Brain<EntityWarden> brain = brain(body);
        if (body.getEntityAngryAt() == null && !brain.hasMemoryValue(Memory.ATTACK_TARGET)) {
            setDigCooldown(body);
            brain.setMemoryWithExpiry(Memory.SNIFF_COOLDOWN, Boolean.TRUE, 100L);
            brain.setMemoryWithExpiry(
                Memory.LOOK_TARGET,
                new PositionTracker.BlockPosTracker(pos[0], pos[1], pos[2]),
                100L);
            brain.setMemoryWithExpiry(Memory.DISTURBANCE_LOCATION, pos, 100L);
            brain.eraseMemory(Memory.WALK_TARGET);
        }
    }

    static int[] blockPos(net.minecraft.entity.Entity e) {
        return new int[] { MathHelper.floor_double(e.posX), MathHelper.floor_double(e.posY),
            MathHelper.floor_double(e.posZ) };
    }

    // ------------------------------------------------------------------ one-shots

    /** DIG_COOLDOWN_SETTER: while fighting, the dig cooldown starts again. */
    private static OneShot<EntityWarden> digCooldownSetter() {
        return OneShot.create(Behaviors.mem(Memory.DIG_COOLDOWN, REGISTERED), (level, body, timestamp) -> {
            if (brain(body).hasMemoryValue(Memory.DIG_COOLDOWN)) {
                brain(body).setMemoryWithExpiry(Memory.DIG_COOLDOWN, Boolean.TRUE, DIGGING_COOLDOWN);
            }
            return true;
        });
    }

    /** SetRoarTarget(Warden::getEntityAngryAt). */
    private static OneShot<EntityWarden> setRoarTarget() {
        return OneShot.create(
            Behaviors.mem(
                Memory.ROAR_TARGET,
                ABSENT,
                Memory.ATTACK_TARGET,
                ABSENT,
                Memory.CANT_REACH_WALK_TARGET_SINCE,
                REGISTERED),
            (level, body, timestamp) -> {
                EntityLivingBase target = body.getEntityAngryAt();
                if (target == null || !body.canTargetEntity(target)) {
                    return false;
                }
                brain(body).setMemory(Memory.ROAR_TARGET, target);
                brain(body).eraseMemory(Memory.CANT_REACH_WALK_TARGET_SINCE);
                return true;
            });
    }

    /** TryToSniff: something to attack about, no disturbance: it sniffs (cooldown 100 to 200 ticks). */
    private static OneShot<EntityWarden> tryToSniff() {
        return OneShot.create(
            Behaviors.mem(
                Memory.IS_SNIFFING,
                REGISTERED,
                Memory.WALK_TARGET,
                REGISTERED,
                Memory.SNIFF_COOLDOWN,
                ABSENT,
                Memory.NEAREST_ATTACKABLE,
                PRESENT,
                Memory.DISTURBANCE_LOCATION,
                ABSENT),
            (level, body, timestamp) -> {
                Brain<EntityWarden> brain = brain(body);
                brain.setMemory(Memory.IS_SNIFFING, Boolean.TRUE);
                brain.setMemoryWithExpiry(Memory.SNIFF_COOLDOWN, Boolean.TRUE, Behaviors.sample(level.rand, 100, 200));
                brain.eraseMemory(Memory.WALK_TARGET);
                body.setPose(EntityWarden.SNIFFING);
                return true;
            });
    }

    /** SetWardenLookTarget: not fighting, it looks to its roar target or the disturbance. */
    private static OneShot<EntityWarden> setWardenLookTarget() {
        return OneShot.create(
            Behaviors.mem(
                Memory.LOOK_TARGET,
                REGISTERED,
                Memory.DISTURBANCE_LOCATION,
                REGISTERED,
                Memory.ROAR_TARGET,
                REGISTERED,
                Memory.ATTACK_TARGET,
                ABSENT),
            (level, body, timestamp) -> {
                Brain<EntityWarden> brain = brain(body);
                Optional<EntityLivingBase> roar = brain.getMemory(Memory.ROAR_TARGET);
                int[] target = roar.isPresent() ? blockPos(roar.get())
                    : brain.getMemory(Memory.DISTURBANCE_LOCATION)
                        .orElse(null);
                if (target == null) {
                    return false;
                }
                brain.setMemory(Memory.LOOK_TARGET, new PositionTracker.BlockPosTracker(target[0], target[1], target[2]));
                return true;
            });
    }

    // ------------------------------------------------------------------ behaviors

    /** ForceUnmount: off what it rides. */
    private static final class ForceUnmount extends Behavior<EntityWarden> {

        ForceUnmount() {
            super(Collections.<Memory<?>, Memory.Status>emptyMap());
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityWarden body) {
            return body.ridingEntity != null;
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            body.mountEntity(null);
        }
    }

    /** Emerging: up out of the ground (its pose and sound), for its time. */
    private static final class Emerging extends Behavior<EntityWarden> {

        Emerging(int ticks) {
            super(Behaviors.mem(Memory.IS_EMERGING, PRESENT, Memory.WALK_TARGET, ABSENT, Memory.LOOK_TARGET, REGISTERED),
                ticks);
        }

        @Override
        protected boolean canStillUse(World level, EntityWarden body, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            body.setPose(EntityWarden.EMERGING);
            body.playSound(FutureOld.MOD_ID + ":entity.warden.emerge", 5.0F, 1.0F);
        }

        @Override
        protected void stop(World level, EntityWarden body, long timestamp) {
            if (body.getPose() == EntityWarden.EMERGING) {
                body.setPose(EntityWarden.STANDING);
            }
        }
    }

    /** Digging: on the ground it digs down (pose, sound) and is gone at the end; afloat it is gone at once. */
    private static final class Digging extends Behavior<EntityWarden> {

        Digging(int ticks) {
            super(Behaviors.mem(Memory.ATTACK_TARGET, ABSENT, Memory.WALK_TARGET, ABSENT), ticks);
        }

        @Override
        protected boolean canStillUse(World level, EntityWarden body, long timestamp) {
            return !body.isDead;
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityWarden body) {
            return body.onGround || body.isInWater() || body.handleLavaMovement();
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            if (body.onGround) {
                body.setPose(EntityWarden.DIGGING);
                body.playSound(FutureOld.MOD_ID + ":entity.warden.dig", 5.0F, 1.0F);
            } else {
                body.playSound(FutureOld.MOD_ID + ":entity.warden.agitated", 5.0F, 1.0F);
                stop(level, body, timestamp);
            }
        }

        @Override
        protected void stop(World level, EntityWarden body, long timestamp) {
            if (!body.isDead) {
                body.setDead();
            }
        }
    }

    /** Roar: at its roar target (pose, the sound after 25 ticks, 20 more anger), then fights it. */
    private static final class Roar extends Behavior<EntityWarden> {

        Roar() {
            super(
                Behaviors.mem(
                    Memory.ROAR_TARGET,
                    PRESENT,
                    Memory.ATTACK_TARGET,
                    ABSENT,
                    Memory.ROAR_SOUND_COOLDOWN,
                    REGISTERED,
                    Memory.ROAR_SOUND_DELAY,
                    REGISTERED),
                ROAR_DURATION);
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            Brain<EntityWarden> brain = brain(body);
            brain.setMemoryWithExpiry(Memory.ROAR_SOUND_DELAY, Boolean.TRUE, 25L);
            brain.eraseMemory(Memory.WALK_TARGET);
            EntityLivingBase target = brain.getMemory(Memory.ROAR_TARGET)
                .get();
            Behaviors.lookAtEntity(body, target);
            body.setPose(EntityWarden.ROARING);
            body.increaseAngerAt(target, 20, false);
        }

        @Override
        protected boolean canStillUse(World level, EntityWarden body, long timestamp) {
            return true;
        }

        @Override
        protected void tick(World level, EntityWarden body, long timestamp) {
            Brain<EntityWarden> brain = brain(body);
            if (!brain.hasMemoryValue(Memory.ROAR_SOUND_DELAY) && !brain.hasMemoryValue(Memory.ROAR_SOUND_COOLDOWN)) {
                brain.setMemoryWithExpiry(Memory.ROAR_SOUND_COOLDOWN, Boolean.TRUE, ROAR_DURATION - 25);
                body.playSound(FutureOld.MOD_ID + ":entity.warden.roar", 3.0F, 1.0F);
            }
        }

        @Override
        protected void stop(World level, EntityWarden body, long timestamp) {
            if (body.getPose() == EntityWarden.ROARING) {
                body.setPose(EntityWarden.STANDING);
            }
            Brain<EntityWarden> brain = brain(body);
            Optional<EntityLivingBase> target = brain.getMemory(Memory.ROAR_TARGET);
            if (target.isPresent()) {
                body.startFighting(target.get());
            }
            brain.eraseMemory(Memory.ROAR_TARGET);
        }
    }

    /** Sniffs, then gets angry at the nearest target within 6 across and 20 up or down. */
    private static final class Sniffing extends Behavior<EntityWarden> {

        Sniffing(int ticks) {
            super(
                Behaviors.mem(
                    Memory.IS_SNIFFING,
                    PRESENT,
                    Memory.ATTACK_TARGET,
                    ABSENT,
                    Memory.WALK_TARGET,
                    ABSENT,
                    Memory.LOOK_TARGET,
                    REGISTERED,
                    Memory.NEAREST_ATTACKABLE,
                    REGISTERED,
                    Memory.DISTURBANCE_LOCATION,
                    REGISTERED,
                    Memory.SNIFF_COOLDOWN,
                    REGISTERED),
                ticks);
        }

        @Override
        protected boolean canStillUse(World level, EntityWarden body, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            body.playSound(FutureOld.MOD_ID + ":entity.warden.sniff", 5.0F, 1.0F);
        }

        @Override
        protected void stop(World level, EntityWarden body, long timestamp) {
            if (body.getPose() == EntityWarden.SNIFFING) {
                body.setPose(EntityWarden.STANDING);
            }
            Brain<EntityWarden> brain = brain(body);
            brain.eraseMemory(Memory.IS_SNIFFING);
            Optional<EntityLivingBase> nearest = brain.getMemory(Memory.NEAREST_ATTACKABLE);
            if (nearest.isPresent() && body.canTargetEntity(nearest.get())) {
                EntityLivingBase e = nearest.get();
                if (body.closerThan(e, 6.0D, 20.0D)) {
                    body.increaseAngerAt(e);
                }
                if (!brain.hasMemoryValue(Memory.DISTURBANCE_LOCATION)) {
                    setDisturbanceLocation(body, blockPos(e));
                }
            }
        }
    }

    /** Sonic boom: charges, then hits a target within 15 for 10 unblockable damage and knocks it back. */
    static final class SonicBoom extends Behavior<EntityWarden> {

        private static final int TICKS_BEFORE_PLAYING_SOUND = 34;
        private static final int DURATION = 60;

        SonicBoom() {
            super(
                Behaviors.mem(
                    Memory.ATTACK_TARGET,
                    PRESENT,
                    Memory.SONIC_BOOM_COOLDOWN,
                    ABSENT,
                    Memory.SONIC_BOOM_SOUND_COOLDOWN,
                    REGISTERED,
                    Memory.SONIC_BOOM_SOUND_DELAY,
                    REGISTERED),
                DURATION);
        }

        @Override
        protected boolean checkExtraStartConditions(World level, EntityWarden body) {
            return body.closerThan(
                brain(body).getMemory(Memory.ATTACK_TARGET)
                    .get(),
                15.0D,
                20.0D);
        }

        @Override
        protected boolean canStillUse(World level, EntityWarden body, long timestamp) {
            return true;
        }

        @Override
        protected void start(World level, EntityWarden body, long timestamp) {
            Brain<EntityWarden> brain = brain(body);
            brain.setMemoryWithExpiry(Memory.ATTACK_COOLING_DOWN, Boolean.TRUE, DURATION);
            brain.setMemoryWithExpiry(Memory.SONIC_BOOM_SOUND_DELAY, Boolean.TRUE, TICKS_BEFORE_PLAYING_SOUND);
            level.setEntityState(body, (byte) 62);
            body.playSound(FutureOld.MOD_ID + ":entity.warden.sonic_charge", 3.0F, 1.0F);
        }

        @Override
        protected void tick(World level, EntityWarden body, long timestamp) {
            Brain<EntityWarden> brain = brain(body);
            Optional<EntityLivingBase> target = brain.getMemory(Memory.ATTACK_TARGET);
            if (target.isPresent()) {
                body.ai()
                    .lookControl.setLookAt(target.get().posX, target.get().posY, target.get().posZ);
            }
            if (brain.hasMemoryValue(Memory.SONIC_BOOM_SOUND_DELAY)
                || brain.hasMemoryValue(Memory.SONIC_BOOM_SOUND_COOLDOWN)) {
                return;
            }
            brain.setMemoryWithExpiry(
                Memory.SONIC_BOOM_SOUND_COOLDOWN,
                Boolean.TRUE,
                DURATION - TICKS_BEFORE_PLAYING_SOUND);
            if (!target.isPresent() || !body.canTargetEntity(target.get())
                || !body.closerThan(target.get(), 15.0D, 20.0D)) {
                return;
            }
            EntityLivingBase t = target.get();
            // EntityAttachment.WARDEN_CHEST: 1.6 up
            Vec3 source = Vec3.createVectorHelper(body.posX, body.posY + 1.6D, body.posZ);
            Vec3 delta = Vec3
                .createVectorHelper(t.posX - source.xCoord, t.posY + t.getEyeHeight() - source.yCoord, t.posZ - source.zCoord);
            Vec3 n = delta.normalize();
            int steps = MathHelper.floor_double(delta.lengthVector()) + 7;
            for (int i = 1; i < steps; i++) {
                ring(level, source.xCoord + n.xCoord * i, source.yCoord + n.yCoord * i, source.zCoord + n.zCoord * i);
            }
            body.playSound(FutureOld.MOD_ID + ":entity.warden.sonic_boom", 3.0F, 1.0F);
            if (t.attackEntityFrom(sonicBoom(body), 10.0F)) {
                double resistance = Armor.knockbackResistance(t);
                t.addVelocity(n.xCoord * 2.5D * (1.0D - resistance), n.yCoord * 0.5D * (1.0D - resistance),
                    n.zCoord * 2.5D * (1.0D - resistance));
                t.velocityChanged = true;
            }
        }

        @Override
        protected void stop(World level, EntityWarden body, long timestamp) {
            setCooldown(body, 40);
        }

        static void setCooldown(EntityWarden body, int cooldown) {
            brain(body).setMemoryWithExpiry(Memory.SONIC_BOOM_COOLDOWN, Boolean.TRUE, cooldown);
        }

        /** The sonic boom damage type: through armor and protection, magic (witches), scaled by difficulty. */
        static net.minecraft.util.DamageSource sonicBoom(EntityWarden body) {
            return new net.minecraft.util.EntityDamageSource("sonic_boom", body).setDamageBypassesArmor()
                .setDamageAllowedInCreativeMode()
                .setMagicDamage()
                .setDifficultyScaled();
        }

        /** A ring's level event: its block, and its place within it in 10 bits a coordinate. */
        private static void ring(World level, double x, double y, double z) {
            int bx = MathHelper.floor_double(x);
            int by = MathHelper.floor_double(y);
            int bz = MathHelper.floor_double(z);
            int fx = (int) ((x - bx) * 1023.0D);
            int fy = (int) ((y - by) * 1023.0D);
            int fz = (int) ((z - bz) * 1023.0D);
            level.playAuxSFX(SONIC_BOOM_RING, bx, by, bz, fx << 20 | fy << 10 | fz);
        }
    }

    // ------------------------------------------------------------------ sensing

    /** Senses the nearest living entities and the nearest one it may attack, players first. */
    static final class EntitySensor extends Sensor.NearestLivingEntities<EntityWarden> {

        @Override
        protected void doTick(World level, EntityWarden body) {
            super.doTick(level, body);
            Brain<EntityWarden> brain = brain(body);
            EntityLivingBase found = closest(body, true);
            if (found == null) {
                found = closest(body, false);
            }
            if (found != null) {
                brain.setMemory(Memory.NEAREST_ATTACKABLE, found);
            } else {
                brain.eraseMemory(Memory.NEAREST_ATTACKABLE);
            }
        }

        private static EntityLivingBase closest(EntityWarden body, boolean player) {
            for (EntityLivingBase e : brain(body).getMemory(Memory.NEAREST_LIVING_ENTITIES)
                .orElse(Collections.<EntityLivingBase>emptyList())) {
                if (body.canTargetEntity(e) && e instanceof EntityPlayer == player) {
                    return e;
                }
            }
            return null;
        }

        @Override
        public Set<Memory<?>> requires() {
            Set<Memory<?>> set = new HashSet<>(super.requires());
            set.add(Memory.NEAREST_ATTACKABLE);
            return set;
        }
    }
}
