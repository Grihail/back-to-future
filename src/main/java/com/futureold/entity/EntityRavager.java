package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockPitcherCrop;
import com.futureold.block.Vibrations;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.PathType;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Ravager: raider beast that bites, breaks leaves and crops, gets stunned by shields and roars. */
public class EntityRavager extends EntityModRaider {

    private static final double BASE_MOVEMENT_SPEED = 0.3D;
    private static final double ATTACK_MOVEMENT_SPEED = 0.35D;
    private static final double ATTACK_KNOCKBACK = 1.5D;
    public static final int ATTACK_DURATION = 10;
    public static final int STUN_DURATION = 40;
    private static final byte EVENT_ATTACK = 4;
    private static final byte EVENT_STUNNED = 39;
    private static final byte EVENT_ROAR = 69;

    private int attackTick;
    private int stunnedTick;
    private int roarTick;

    public EntityRavager(World world) {
        super(world);
        setSize(1.95F, 2.2F);
        this.experienceValue = 20;
        this.stepHeight = 1.0F;
        this.ai.setPathfindingMalus(PathType.LEAVES, 0.0F);
        registerRaiderGoals();
        registerGoals();
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityRavager.class, "ravager", 61, mod, 160, 3, true);
    }

    private void registerGoals() {
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(4, new Goals.MeleeAttack(this.ai, 1.0D, true));
        this.ai.goalSelector.addGoal(5, new Goals.WaterAvoidingRandomStroll(this.ai, 0.4D, 0.001F));
        this.ai.goalSelector.addGoal(6, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 6.0F, 0.02F));
        this.ai.goalSelector.addGoal(10, new Goals.LookAtPlayer(this.ai, EntityLiving.class, 8.0F, 0.02F));
        this.ai.targetSelector.addGoal(
            2,
            new Goals.HurtByTarget(this.ai, EntityModRaider.class, EntityWitch.class).setAlertOthers());
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true));
        this.ai.targetSelector.addGoal(
            4,
            new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, 10, true, t -> !t.isChild()));
        this.ai.targetSelector.addGoal(4, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, true));
    }

    /** createAttributes: Monster's, health 100, speed 0.3, knockback resistance 0.75, attack 12, follow range 32. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(100.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(BASE_MOVEMENT_SPEED);
        getEntityAttribute(SharedMonsterAttributes.knockbackResistance).setBaseValue(0.75D);
        getEntityAttribute(SharedMonsterAttributes.attackDamage).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(32.0D);
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEFINED;
    }

    @Override
    public int getMaxHeadYRot() {
        return 45;
    }

    @Override
    public boolean canBeLeader() {
        return false;
    }

    /** Mob.getControllingPassenger: a mob first on it, but of non_controlling_rider (slimes, sulfur cubes). */
    @Override
    public EntityLivingBase getControllingPassenger() {
        return this.riddenByEntity instanceof EntityLiving
            && !(this.riddenByEntity instanceof net.minecraft.entity.monster.EntitySlime)
            && !(this.riddenByEntity instanceof EntitySulfurCube) ? (EntityLivingBase) this.riddenByEntity : null;
    }

    /** updateControlFlags: its goals are free without a mob on it, or with a raider. */
    @Override
    public boolean noController() {
        return !(getControllingPassenger() instanceof EntityLiving) || EntityTags.is(this.riddenByEntity, "raiders");
    }

    /** getAttackBoundingBox: 0.05 narrower each side. */
    @Override
    public double attackBoxDeflate() {
        return 0.05D;
    }

    public int getAttackTick() {
        return this.attackTick;
    }

    public int getStunnedTick() {
        return this.stunnedTick;
    }

    public int getRoarTick() {
        return this.roarTick;
    }

    // ------------------------------------------------------------------ ticks

    /** Speed easing, breaking leaves or jumping when stuck, and the roar, bite and stun timers. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!isEntityAlive()) {
            return;
        }
        IAttributeInstance speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (isMovementBlocked()) {
            speed.setBaseValue(0.0D);
        } else {
            double maxSpeed = this.ai.getTarget() != null ? ATTACK_MOVEMENT_SPEED : BASE_MOVEMENT_SPEED;
            double baseValue = speed.getBaseValue();
            speed.setBaseValue(baseValue + 0.1D * (maxSpeed - baseValue));
        }
        if (!this.worldObj.isRemote && this.isCollidedHorizontally && mobGriefing()) {
            boolean destroyedBlock = false;
            AxisAlignedBB bb = this.boundingBox.expand(0.2D, 0.2D, 0.2D);
            for (int x = MathHelper.floor_double(bb.minX); x <= MathHelper.floor_double(bb.maxX); x++) {
                for (int y = MathHelper.floor_double(bb.minY); y <= MathHelper.floor_double(bb.maxY); y++) {
                    for (int z = MathHelper.floor_double(bb.minZ); z <= MathHelper.floor_double(bb.maxZ); z++) {
                        Block block = this.worldObj.getBlock(x, y, z);
                        if (block.isLeaves(this.worldObj, x, y, z)) {
                            destroyedBlock = this.worldObj.func_147480_a(x, y, z, true) || destroyedBlock;
                        }
                    }
                }
            }
            if (!destroyedBlock && this.onGround) {
                jump();
            }
        }
        if (this.roarTick > 0) {
            this.roarTick--;
            if (this.roarTick == 10) {
                roar();
            }
        }
        if (this.attackTick > 0) {
            this.attackTick--;
        }
        if (this.stunnedTick > 0) {
            this.stunnedTick--;
            stunEffect();
            if (this.stunnedTick == 0) {
                if (!this.worldObj.isRemote) {
                    playSound(sound("roar"), 1.0F, 1.0F);
                }
                this.roarTick = 20;
            }
        }
    }

    /** CropBlock and PitcherCropBlock.entityInside: with mobGriefing, the crops it is in break. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote || this.isDead || !mobGriefing()) {
            return;
        }
        AxisAlignedBB bb = this.boundingBox;
        for (int x = MathHelper.floor_double(bb.minX + 1.0E-5D); x <= MathHelper.floor_double(bb.maxX - 1.0E-5D); x++) {
            for (int y = MathHelper.floor_double(bb.minY + 1.0E-5D); y <= MathHelper.floor_double(bb.maxY - 1.0E-5D); y++) {
                for (int z = MathHelper.floor_double(bb.minZ + 1.0E-5D); z <= MathHelper.floor_double(bb.maxZ - 1.0E-5D);
                    z++) {
                    Block block = this.worldObj.getBlock(x, y, z);
                    if (block instanceof BlockCrops || block instanceof BlockPitcherCrop) {
                        this.worldObj.func_147480_a(x, y, z, true);
                    }
                }
            }
        }
    }

    private boolean mobGriefing() {
        return this.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing");
    }

    /** stunEffect: one time in 6, a grey particle at its head (ENTITY_EFFECT: 1.7.10's mobSpell). */
    private void stunEffect() {
        if (this.rand.nextInt(6) == 0) {
            double yaw = this.renderYawOffset * (float) (Math.PI / 180.0D);
            double headX = this.posX - this.width * Math.sin(yaw) + (this.rand.nextDouble() * 0.6D - 0.3D);
            double headY = this.boundingBox.minY + this.height - 0.3D;
            double headZ = this.posZ + this.width * Math.cos(yaw) + (this.rand.nextDouble() * 0.6D - 0.3D);
            this.worldObj.spawnParticle("mobSpell", headX, headY, headZ, 0.49803922D, 0.5137255D, 0.57254905D);
        }
    }

    /** isImmobile: biting, stunned or roaring, its AI rests. */
    @Override
    protected boolean isMovementBlocked() {
        return super.isMovementBlocked() || this.attackTick > 0 || this.stunnedTick > 0 || this.roarTick > 0;
    }

    /** hasLineOfSight: none while stunned or roaring. */
    @Override
    public boolean canEntityBeSeen(Entity target) {
        return this.stunnedTick <= 0 && this.roarTick <= 0 && super.canEntityBeSeen(target);
    }

    // ------------------------------------------------------------------ fighting

    /** Blocked by a shield: stunned half the time, else throws the defender off. */
    public void blockedByItem(EntityLivingBase defender) {
        if (this.roarTick != 0) {
            return;
        }
        if (this.rand.nextDouble() < 0.5D) {
            this.stunnedTick = STUN_DURATION;
            playSound(sound("stunned"), 1.0F, 1.0F);
            this.worldObj.setEntityState(this, EVENT_STUNNED);
            defender.applyEntityCollision(this);
        } else {
            strongKnockback(defender);
        }
        defender.velocityChanged = true;
    }

    /** Roar: hurts and pushes back everything living nearby except ravagers. */
    private void roar() {
        if (!isEntityAlive() || this.worldObj.isRemote) {
            return;
        }
        boolean griefing = mobGriefing();
        for (Object o : this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(4.0D, 4.0D, 4.0D))) {
            EntityLivingBase entity = (EntityLivingBase) o;
            if (entity instanceof EntityRavager || !entity.isEntityAlive()
                || !griefing && entity instanceof EntityArmorStand) {
                continue;
            }
            if (!(entity instanceof EntityModIllager)) {
                entity.attackEntityFrom(DamageSource.causeMobDamage(this), 6.0F);
            }
            if (!(entity instanceof EntityPlayer)) {
                strongKnockback(entity);
            }
        }
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 4, this);
        this.worldObj.setEntityState(this, EVENT_ROAR);
    }

    /** strongKnockback: a push of 4 over the distance (squared) away, 0.2 up. */
    private void strongKnockback(Entity entity) {
        double xd = entity.posX - this.posX;
        double zd = entity.posZ - this.posZ;
        double dd = Math.max(xd * xd + zd * zd, 0.001D);
        entity.addVelocity(xd / dd * 4.0D, 0.2D, zd / dd * 4.0D);
    }

    /** Bite with extra knockback along its facing. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        this.attackTick = ATTACK_DURATION;
        this.worldObj.setEntityState(this, EVENT_ATTACK);
        playSound(sound("attack"), 1.0F, 1.0F);
        float dmg = (float) getEntityAttribute(SharedMonsterAttributes.attackDamage).getAttributeValue();
        boolean wasHurt = target.attackEntityFrom(DamageSource.causeMobDamage(this), dmg);
        if (wasHurt) {
            float knockback = (float) (ATTACK_KNOCKBACK
                + EnchantmentHelper.getKnockbackModifier(this, target instanceof EntityLivingBase ? (EntityLivingBase) target : null))
                / 2.0F;
            if (knockback > 0.0F && target instanceof EntityLivingBase) {
                float yaw = this.rotationYaw * (float) (Math.PI / 180.0D);
                Armor.knockback((EntityLivingBase) target, knockback, MathHelper.sin(yaw), -MathHelper.cos(yaw));
                target.velocityChanged = true;
                this.motionX *= 0.6D;
                this.motionZ *= 0.6D;
            }
            if (target instanceof EntityLivingBase) {
                EnchantmentHelper.func_151384_a((EntityLivingBase) target, this);
            }
            EnchantmentHelper.func_151385_b(this, target);
            setLastAttacker(target);
        }
        return wasHurt;
    }

    /** handleEntityEvent: the bite (4), the stun (39), the roar's poof and its push of the own player (69). */
    @Override
    public void handleHealthUpdate(byte id) {
        if (id == EVENT_ATTACK) {
            this.attackTick = ATTACK_DURATION;
        } else if (id == EVENT_STUNNED) {
            this.stunnedTick = STUN_DURATION;
        } else if (id == EVENT_ROAR) {
            addRoarParticleEffects();
            applyRoarKnockbackClient();
        } else {
            super.handleHealthUpdate(id);
        }
    }

    /** applyRoarKnockbackClient: the living things the client moves itself (its player) within 4. */
    private void applyRoarKnockbackClient() {
        for (Object o : this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(4.0D, 4.0D, 4.0D))) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (!(e instanceof EntityRavager) && e.isEntityAlive() && FutureOld.proxy.isOwnPlayer(e)) {
                strongKnockback(e);
            }
        }
    }

    /** addRoarParticleEffects: 40 poofs from its middle (1.7.10's explode). */
    private void addRoarParticleEffects() {
        double cx = (this.boundingBox.minX + this.boundingBox.maxX) / 2.0D;
        double cy = (this.boundingBox.minY + this.boundingBox.maxY) / 2.0D;
        double cz = (this.boundingBox.minZ + this.boundingBox.maxZ) / 2.0D;
        for (int i = 0; i < 40; i++) {
            this.worldObj.spawnParticle(
                "explode",
                cx,
                cy,
                cz,
                this.rand.nextGaussian() * 0.2D,
                this.rand.nextGaussian() * 0.2D,
                this.rand.nextGaussian() * 0.2D);
        }
    }

    // ------------------------------------------------------------------ spawning and loot

    /** checkSpawnObstruction: no liquid in its box. */
    @Override
    public boolean getCanSpawnHere() {
        return super.getCanSpawnHere() && !this.worldObj.isAnyLiquid(this.boundingBox);
    }

    /** Its loot table: a saddle. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropItem(Items.saddle, 1);
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.ravager." + event;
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
    public String getCelebrateSound() {
        return sound("celebrate");
    }

    /** playStepSound: its own step at 0.15. */
    @Override
    protected void func_145780_a(int x, int y, int z, Block block) {
        playSound(sound("step"), 0.15F, 1.0F);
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

    /** EntityType.passengerAttachments: 2.2625 up and 0.0625 back. */
    @Override
    public double getMountedYOffset() {
        return 2.2625D;
    }

    @Override
    public void updateRiderPosition() {
        if (this.riddenByEntity == null) {
            return;
        }
        double yaw = this.renderYawOffset * (float) (Math.PI / 180.0D);
        this.riddenByEntity.setPosition(
            this.posX + 0.0625D * Math.sin(yaw),
            this.posY + getMountedYOffset() + this.riddenByEntity.getYOffset(),
            this.posZ - 0.0625D * Math.cos(yaw));
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("AttackTick", this.attackTick);
        tag.setInteger("StunTick", this.stunnedTick);
        tag.setInteger("RoarTick", this.roarTick);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.attackTick = tag.getInteger("AttackTick");
        this.stunnedTick = tag.getInteger("StunTick");
        this.roarTick = tag.getInteger("RoarTick");
    }
}
