package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.ai.Goal;
import com.futureold.item.ModItems;

/** 26.3 squid behavior on 1.7.10's squid: swimming strokes, fleeing, ink, babies and spawn rules. */
public final class Squids {

    /** The squid's watcher slots: a baby (AgeableMob.DATA_BABY_ID), its age locked (AGE_LOCKED). */
    public static final int DATA_BABY = 16;
    public static final int DATA_AGE_LOCKED = 17;
    /** The mod's level event of a squid's ink (its entity id the data). */
    public static final int INK = 3104;
    /** Squid's tentacles' event (handleEntityEvent 19): a stroke ends. */
    public static final byte STROKE_END = 19;

    /** EntityTypes.SQUID and Squid.BABY_DIMENSIONS. */
    private static final float SIZE = 0.8F;
    private static final float EYE_HEIGHT = 0.4F;
    private static final float BABY_SIZE = 0.5F;
    private static final float BABY_EYE_HEIGHT = 0.37F;
    /** AgeableMob.BABY_START_AGE. */
    public static final int BABY_START_AGE = -24000;

    private Squids() {}

    /** 1.7.10's squid as MixinEntitySquid makes it. */
    public interface Squid extends AgeLock.Grows {

        /** Squid.movementVector: where a stroke pushes it (x, y, z). */
        double[] futureold$movement();

        /** LivingEntity.getNoActionTime: 1.7.10's entityAge. */
        int futureold$noActionTime();

        /** Entity.wasTouchingWater. */
        boolean futureold$inWater();

        int futureold$age();

        /** AgeableMob.setAge. */
        void futureold$setAge(int age);
    }

    private static Squid of(EntitySquid s) {
        return (Squid) s;
    }

    public static boolean isGlow(EntitySquid s) {
        return s instanceof EntityGlowSquid;
    }

    // ------------------------------------------------------------------ the goals

    /** Squid.registerGoals. */
    public static void registerGoals(EntitySquid s, com.futureold.entity.ai.MobAi ai) {
        ai.goalSelector.addGoal(0, new RandomMovement(s));
        ai.goalSelector.addGoal(1, new Flee(s));
    }

    /** Squid.hasMovementVector. */
    private static boolean hasMovementVector(double[] v) {
        return v[0] * v[0] + v[1] * v[1] + v[2] * v[2] > 1.0E-5F;
    }

    private static void set(double[] v, double x, double y, double z) {
        v[0] = x;
        v[1] = y;
        v[2] = z;
    }

    /** SquidRandomMovementGoal: no flags, every other tick. */
    private static final class RandomMovement extends Goal {

        private final EntitySquid squid;

        RandomMovement(EntitySquid squid) {
            this.squid = squid;
        }

        @Override
        public boolean canUse() {
            return true;
        }

        @Override
        public void tick() {
            Squid s = of(this.squid);
            double[] v = s.futureold$movement();
            if (s.futureold$noActionTime() > 100) {
                set(v, 0.0D, 0.0D, 0.0D);
            } else if (this.squid.getRNG()
                .nextInt(reducedTickDelay(50)) == 0 || !s.futureold$inWater() || !hasMovementVector(v)) {
                    float angle = this.squid.getRNG()
                        .nextFloat() * (float) (Math.PI * 2);
                    set(
                        v,
                        MathHelper.cos(angle) * 0.2F,
                        -0.1F + this.squid.getRNG()
                            .nextFloat() * 0.2F,
                        MathHelper.sin(angle) * 0.2F);
                }
        }
    }

    /** SquidFleeGoal: from its last hurt-by mob within 10 (1.7.10's revenge target), every tick. */
    private static final class Flee extends Goal {

        private final EntitySquid squid;
        private int fleeTicks;

        Flee(EntitySquid squid) {
            this.squid = squid;
        }

        @Override
        public boolean canUse() {
            EntityLivingBase e = this.squid.getAITarget();
            return of(this.squid).futureold$inWater() && e != null && this.squid.getDistanceSqToEntity(e) < 100.0D;
        }

        @Override
        public void start() {
            this.fleeTicks = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            this.fleeTicks++;
            EntityLivingBase from = this.squid.getAITarget();
            if (from == null) {
                return;
            }
            double fx = this.squid.posX - from.posX;
            double fy = this.squid.posY - from.posY;
            double fz = this.squid.posZ - from.posZ;
            World world = this.squid.worldObj;
            int bx = MathHelper.floor_double(this.squid.posX + fx);
            int by = MathHelper.floor_double(this.squid.posY + fy);
            int bz = MathHelper.floor_double(this.squid.posZ + fz);
            Block b = world.getBlock(bx, by, bz);
            boolean air = b.getMaterial() == Material.air;
            if (b.getMaterial() == Material.water || air) {
                double length = Math.sqrt(fx * fx + fy * fy + fz * fz);
                if (length > 0.0D) {
                    // (26.3 normalizes a copy it drops: the way keeps its length)
                    double avoidSpeed = 3.0D;
                    if (length > 5.0D) {
                        avoidSpeed -= (length - 5.0D) / 5.0D;
                    }
                    if (avoidSpeed > 0.0D) {
                        fx *= avoidSpeed;
                        fy *= avoidSpeed;
                        fz *= avoidSpeed;
                    }
                }
                if (air) {
                    fy = 0.0D;
                }
                set(of(this.squid).futureold$movement(), fx / 20.0D, fy / 20.0D, fz / 20.0D);
            }
            // (every 10 ticks a bubble at it: added on the server, which shows nothing)
        }
    }

    // ------------------------------------------------------------------ its tick

    /** Tentacle strokes, swimming in water, falling and tipping over out of it. */
    public static void aiStep(EntitySquid s) {
        Squid sq = of(s);
        World world = s.worldObj;
        if (!world.isRemote && s.isEntityAlive()) {
            int age = sq.futureold$age();
            if (age < 0 && !sq.futureold$isAgeLocked()) {
                sq.futureold$setAge(age + 1);
            } else if (age > 0) {
                sq.futureold$setAge(age - 1);
            }
        }
        s.prevSquidPitch = s.squidPitch;
        s.prevSquidYaw = s.squidYaw;
        s.prevSquidRotation = s.squidRotation;
        s.lastTentacleAngle = s.tentacleAngle;
        // 1.7.10's names: squidRotation is tentacleMovement, squidPitch xBodyRot, squidYaw zBodyRot
        s.squidRotation += tentacleSpeed(s);
        if (s.squidRotation > (float) (Math.PI * 2)) {
            if (world.isRemote) {
                s.squidRotation = (float) (Math.PI * 2);
            } else {
                s.squidRotation -= (float) (Math.PI * 2);
                if (s.getRNG()
                    .nextInt(10) == 0) {
                    setTentacleSpeed(s, 1.0F / (s.getRNG()
                        .nextFloat() + 1.0F) * 0.2F);
                }
                world.setEntityState(s, STROKE_END);
            }
        }
        if (sq.futureold$inWater()) {
            if (s.squidRotation < (float) Math.PI) {
                float scale = s.squidRotation / (float) Math.PI;
                s.tentacleAngle = MathHelper.sin(scale * scale * (float) Math.PI) * (float) Math.PI * 0.25F;
                if (scale > 0.75D) {
                    if (!world.isRemote) {
                        double[] v = sq.futureold$movement();
                        s.motionX = v[0];
                        s.motionY = v[1];
                        s.motionZ = v[2];
                    }
                    setRotateSpeed(s, 1.0F);
                } else {
                    setRotateSpeed(s, rotateSpeed(s) * 0.8F);
                }
            } else {
                s.tentacleAngle = 0.0F;
                if (!world.isRemote) {
                    s.motionX *= 0.9D;
                    s.motionY *= 0.9D;
                    s.motionZ *= 0.9D;
                }
                setRotateSpeed(s, rotateSpeed(s) * 0.99F);
            }
            double horizontal = Math.sqrt(s.motionX * s.motionX + s.motionZ * s.motionZ);
            s.renderYawOffset += (-((float) Math.atan2(s.motionX, s.motionZ)) * (180.0F / (float) Math.PI)
                - s.renderYawOffset) * 0.1F;
            s.rotationYaw = s.renderYawOffset;
            s.squidYaw += (float) Math.PI * rotateSpeed(s) * 1.5F;
            s.squidPitch += (-((float) Math.atan2(horizontal, s.motionY)) * (180.0F / (float) Math.PI)
                - s.squidPitch) * 0.1F;
        } else {
            s.tentacleAngle = MathHelper.abs(MathHelper.sin(s.squidRotation)) * (float) Math.PI * 0.25F;
            if (!world.isRemote) {
                double yd = s.motionY;
                PotionEffect levitation = Levitation.of(s);
                if (levitation != null) {
                    yd = 0.05D * (levitation.getAmplifier() + 1);
                } else {
                    yd -= 0.08D;
                }
                // LivingEntity.getAirDrag: 0.98
                s.motionX = 0.0D;
                s.motionY = yd * 0.98F;
                s.motionZ = 0.0D;
            }
            s.squidPitch += (-90.0F - s.squidPitch) * 0.02F;
        }
    }

    // The two speeds are 1.7.10's private fields (rotationVelocity: tentacleSpeed, field_70871_bB: rotateSpeed)
    private static float tentacleSpeed(EntitySquid s) {
        return ((Speeds) s).futureold$tentacleSpeed();
    }

    private static void setTentacleSpeed(EntitySquid s, float v) {
        ((Speeds) s).futureold$setTentacleSpeed(v);
    }

    private static float rotateSpeed(EntitySquid s) {
        return ((Speeds) s).futureold$rotateSpeed();
    }

    private static void setRotateSpeed(EntitySquid s, float v) {
        ((Speeds) s).futureold$setRotateSpeed(v);
    }

    /** The squid's private speeds (MixinEntitySquid). */
    public interface Speeds {

        float futureold$tentacleSpeed();

        void futureold$setTentacleSpeed(float v);

        float futureold$rotateSpeed();

        void futureold$setRotateSpeed(float v);
    }

    // ------------------------------------------------------------------ its size, sounds, loot

    /** Its size by its age (the client's when its watcher tells it). */
    public static void resize(EntitySquid s, boolean baby) {
        float size = baby ? BABY_SIZE : SIZE;
        if (s.width != size || s.height != size) {
            ((Sized) s).futureold$setSize(size, size);
        }
    }

    /** Entity.setSize, protected. */
    public interface Sized {

        void futureold$setSize(float width, float height);
    }

    public static float eyeHeight(EntitySquid s) {
        return s.isChild() ? BABY_EYE_HEIGHT : EYE_HEIGHT;
    }

    /** Its sound (SQUID_* or GLOW_SQUID_*): ambient, hurt, death, squirt. */
    public static String sound(EntitySquid s, String event) {
        return FutureOld.MOD_ID + ":entity." + (isGlow(s) ? "glow_squid" : "squid") + "." + event;
    }

    /** Drops 1 to 3 ink sacs, more with looting; babies drop nothing. */
    public static void dropLoot(EntitySquid s, int looting) {
        int n = 1 + s.getRNG()
            .nextInt(3) + Math.round(looting * s.getRNG()
                .nextFloat());
        ItemStack stack = isGlow(s) ? ModItems.stack("glow_ink_sac", n) : new ItemStack(Items.dye, n, 0);
        if (stack != null) {
            s.entityDropItem(stack, 0.0F);
        }
    }

    /** When hurt by a mob, squirts ink with its sound. */
    public static void spawnInk(EntitySquid s) {
        s.playSound(sound(s, "squirt"), 0.4F, voicePitch(s));
        s.worldObj.playAuxSFX(
            INK,
            MathHelper.floor_double(s.posX),
            MathHelper.floor_double(s.posY),
            MathHelper.floor_double(s.posZ),
            s.getEntityId());
    }

    /** LivingEntity.getVoicePitch (1.7.10's getSoundPitch, protected). */
    private static float voicePitch(EntitySquid s) {
        java.util.Random r = s.getRNG();
        return s.isChild() ? (r.nextFloat() - r.nextFloat()) * 0.2F + 1.5F : (r.nextFloat() - r.nextFloat()) * 0.2F + 1.0F;
    }

    /** One ink particle: at (x, y, z) going (vx, vy, vz) (client). */
    public interface InkSink {

        void ink(double x, double y, double z, double vx, double vy, double vz);
    }

    /** Spawns 30 ink particles behind the squid. */
    public static void inkParticles(EntitySquid s, InkSink sink) {
        java.util.Random random = s.getRNG();
        double[] pos = rotate(s, 0.0D, -1.0D, 0.0D);
        double x = pos[0] + s.posX, y = pos[1] + s.posY, z = pos[2] + s.posZ;
        for (int i = 0; i < 30; i++) {
            double[] dir = rotate(s, random.nextFloat() * 0.6D - 0.3D, -1.0D, random.nextFloat() * 0.6D - 0.3D);
            float offset = s.isChild() ? 0.1F : 0.3F;
            double scale = offset + random.nextFloat() * 2.0F;
            sink.ink(x, y + 0.5D, z, dir[0] * scale * 0.1F, dir[1] * scale * 0.1F, dir[2] * scale * 0.1F);
        }
    }

    /** Squid.rotateVector: by its previous pitch about x, then by its previous yaw (negated) about y. */
    private static double[] rotate(EntitySquid s, double x, double y, double z) {
        float xRot = s.prevSquidPitch * (float) (Math.PI / 180.0D);
        float c = MathHelper.cos(xRot), sn = MathHelper.sin(xRot);
        double y1 = y * c + z * sn;
        double z1 = z * c - y * sn;
        float yRot = -s.prevRenderYawOffset * (float) (Math.PI / 180.0D);
        float c2 = MathHelper.cos(yRot), s2 = MathHelper.sin(yRot);
        double x2 = x * c2 + z1 * s2;
        double z2 = z1 * c2 - x * s2;
        return new double[] { x2, y1, z2 };
    }

    // ------------------------------------------------------------------ spawning

    /** AgeableMobGroupData(0.05): after the first of a group, a baby one time in 20. */
    public static final class GroupData implements IEntityLivingData {

        int groupSize;
    }

    /** AgeableMob.finalizeSpawn with Squid's group data. */
    public static IEntityLivingData finalizeSpawn(EntitySquid s, IEntityLivingData data) {
        if (!(data instanceof GroupData)) {
            data = new GroupData();
        }
        GroupData group = (GroupData) data;
        if (group.groupSize > 0 && s.getRNG()
            .nextFloat() <= 0.05F) {
            of(s).futureold$setAge(BABY_START_AGE);
        }
        group.groupSize++;
        return data;
    }

    /** Spawn rules for the squid and the glow squid. */
    public static boolean canSpawnHere(EntitySquid s) {
        World world = s.worldObj;
        int x = MathHelper.floor_double(s.posX);
        int y = MathHelper.floor_double(s.posY);
        int z = MathHelper.floor_double(s.posZ);
        // The sea's level as 1.7.10 has it (63 in the overworld)
        int seaLevel = world.provider.getAverageGroundLevel() - 1;
        boolean place;
        if (isGlow(s)) {
            Block b = world.getBlock(x, y, z);
            place = y <= seaLevel - 33 && world.getFullBlockLightValue(x, y, z) == 0
                && (b == Blocks.water || b == Blocks.flowing_water);
        } else {
            place = y >= seaLevel - 13 && y <= seaLevel
                && world.getBlock(x, y - 1, z)
                    .getMaterial() == Material.water
                && isWaterBlock(world.getBlock(x, y + 1, z));
        }
        return place && world.checkNoEntityCollision(s.boundingBox);
    }

    private static boolean isWaterBlock(Block b) {
        return b == Blocks.water || b == Blocks.flowing_water;
    }

    // ------------------------------------------------------------------ saving

    /** AgeableMob.addAdditionalSaveData. */
    public static void write(EntitySquid s, int forcedAge, NBTTagCompound tag) {
        Squid sq = of(s);
        tag.setInteger("Age", sq.futureold$age());
        tag.setInteger("ForcedAge", forcedAge);
        tag.setBoolean("AgeLocked", sq.futureold$isAgeLocked());
    }

    /** AgeableMob.readAdditionalSaveData (its forced age is the caller's). */
    public static void read(EntitySquid s, NBTTagCompound tag) {
        Squid sq = of(s);
        sq.futureold$setAge(tag.getInteger("Age"));
        sq.futureold$setAgeLocked(tag.getBoolean("AgeLocked"));
    }
}
