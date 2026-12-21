package com.futureold.entity;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.Goals;
import com.futureold.entity.ai.MobAi;
import com.futureold.entity.ai.PathType;
import com.futureold.entity.ai.WalkNodeEvaluator;

/** TamableAnimal over EntityTameable: sit order, tame effects, death message, teleport to owner. */
public abstract class EntityModTamable extends EntityTameable implements AiMob {

    protected final MobAi ai;
    private boolean orderedToSit;

    protected EntityModTamable(World world) {
        super(world);
        this.ai = new MobAi(this);
    }

    @Override
    public MobAi ai() {
        return this.ai;
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** The mob's own AI step (26.3's Mob.serverAiStep through the mob's customServerAiStep). */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
        // Animal.customServerAiStep: no love but at age 0
        if (getGrowingAge() != 0) {
            resetInLove();
        }
        this.ai.serverAiStep(this::customServerAiStep);
        this.isJumping = this.ai.jumping;
    }

    protected void customServerAiStep() {}

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !this.worldObj.isRemote) {
            this.ai.hurtBy(source);
        }
        return hurt;
    }

    // ------------------------------------------------------------------ taming

    /** A change of its tameness (TamableAnimal.setTame's subclasses, with or without side effects). */
    @Override
    public void setTamed(boolean tamed) {
        super.setTamed(tamed);
        onTameChanged();
    }

    protected void onTameChanged() {}

    /** TamableAnimal.tame: tame, its owner the player. */
    public void tame(EntityPlayer player) {
        setTamed(true);
        func_152115_b(
            player.getUniqueID()
                .toString());
        if (!this.worldObj.isRemote) {
            com.futureold.advancement.Triggers.entity(player, "tame_animal", "entity", this);
        }
    }

    public void setOwnerUUID(String uuid) {
        func_152115_b(uuid);
    }

    public String getOwnerUUID() {
        return func_152113_b();
    }

    public boolean isOwnedBy(EntityLivingBase entity) {
        return entity == getOwner();
    }

    public boolean isOrderedToSit() {
        return this.orderedToSit;
    }

    public void setOrderedToSit(boolean orderedToSit) {
        this.orderedToSit = orderedToSit;
    }

    public boolean isInSittingPose() {
        return isSitting();
    }

    public void setInSittingPose(boolean value) {
        setSitting(value);
    }

    /** TamableAnimal.feed: the item used, health back by its food (times the factor, else the default). */
    protected void feed(EntityPlayer player, ItemStack stack, float healingFactor, float defaultHeal) {
        float heal = stack.getItem() instanceof ItemFood
            ? healingFactor * ((ItemFood) stack.getItem()).func_150905_g(stack)
            : defaultHeal;
        usePlayerItem(player, stack);
        heal(heal);
        playEatingSound();
    }

    protected void playEatingSound() {}

    /** Animal.usePlayerItem: one of the held stack used (not in creative). */
    protected static void usePlayerItem(EntityPlayer player, ItemStack held) {
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("Sitting", this.orderedToSit);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (getOwnerUUID().isEmpty()) {
            setTamed(false);
        }
        this.orderedToSit = tag.getBoolean("Sitting");
        setInSittingPose(this.orderedToSit);
    }

    /** TamableAnimal.die: the owner hears of it (whatever its name). */
    @Override
    public void onDeath(DamageSource source) {
        if (!this.worldObj.isRemote && this.worldObj.getGameRules()
            .getGameRuleBooleanValue("showDeathMessages") && getOwner() instanceof EntityPlayerMP) {
            ((EntityPlayerMP) getOwner()).addChatMessage(func_110142_aN().func_151521_b());
        }
        super.onDeath(source);
    }

    // ------------------------------------------------------------------ to the owner

    public final boolean unableToMoveToOwner() {
        return isOrderedToSit() || this.ridingEntity != null || getLeashed();
    }

    public boolean shouldTryTeleportToOwner() {
        EntityLivingBase owner = getOwner();
        return owner != null && getDistanceSqToEntity(owner) >= 144.0D;
    }

    public void tryToTeleportToOwner() {
        EntityLivingBase owner = getOwner();
        if (owner != null) {
            teleportToAroundBlockPos(
                MathHelper.floor_double(owner.posX),
                MathHelper.floor_double(owner.posY),
                MathHelper.floor_double(owner.posZ));
        }
    }

    /** 10 tries at a cell 2 or 3 away about the place (1 up or down). */
    private void teleportToAroundBlockPos(int x, int y, int z) {
        for (int attempt = 0; attempt < 10; attempt++) {
            int xd = this.rand.nextInt(7) - 3;
            int zd = this.rand.nextInt(7) - 3;
            if (Math.abs(xd) >= 2 || Math.abs(zd) >= 2) {
                int yd = this.rand.nextInt(3) - 1;
                if (maybeTeleportTo(x + xd, y + yd, z + zd)) {
                    return;
                }
            }
        }
    }

    private boolean maybeTeleportTo(int x, int y, int z) {
        if (!canTeleportTo(x, y, z)) {
            return false;
        }
        setLocationAndAngles(x + 0.5D, y, z + 0.5D, this.rotationYaw, this.rotationPitch);
        this.ai.navigation.stop();
        return true;
    }

    /** A walkable cell, not over leaves (unless it flies), where its box fits. */
    private boolean canTeleportTo(int x, int y, int z) {
        if (WalkNodeEvaluator.getPathTypeStatic(this.worldObj, x, y, z) != PathType.WALKABLE) {
            return false;
        }
        Block below = this.worldObj.getBlock(x, y - 1, z);
        if (!canFlyToOwner() && below.isLeaves(this.worldObj, x, y - 1, z)) {
            return false;
        }
        return this.worldObj
            .getCollidingBoundingBoxes(
                this,
                this.boundingBox.getOffsetBoundingBox(
                    x - MathHelper.floor_double(this.posX),
                    y - MathHelper.floor_double(this.posY),
                    z - MathHelper.floor_double(this.posZ)))
            .isEmpty();
    }

    protected boolean canFlyToOwner() {
        return false;
    }

    /** 1.7.10's lead, and within its slack it walks to 2 blocks from the holder. */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        Entity holder = getLeashedToEntity();
        if (this.worldObj.isRemote || !getLeashed()
            || holder == null
            || holder.worldObj != this.worldObj
            || isSitting()) {
            return;
        }
        double distanceTo = getDistanceToEntity(holder);
        if (distanceTo > 6.0D - holder.width - this.width || isPanicking()) {
            return;
        }
        Vec3 delta = Vec3.createVectorHelper(holder.posX - this.posX, holder.posY - this.posY, holder.posZ - this.posZ)
            .normalize();
        double scale = Math.max(distanceTo - 2.0D, 0.0D);
        this.ai.navigation.moveTo(
            this.posX + delta.xCoord * scale,
            this.posY + delta.yCoord * scale,
            this.posZ + delta.zCoord * scale,
            1.0D);
    }

    /** PathfinderMob.isPanicking: a panic goal runs. */
    public boolean isPanicking() {
        return false;
    }

    /** While untamed, targets the nearest of a kind now and then. */
    public class NonTameRandomTargetGoal extends Goals.NearestAttackableTarget {

        public NonTameRandomTargetGoal(Class<? extends EntityLivingBase> targetType, boolean mustSee,
            java.util.function.Predicate<EntityLivingBase> selector) {
            super(EntityModTamable.this.ai, targetType, 10, mustSee, selector);
        }

        @Override
        public boolean canUse() {
            return !isTamed() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return this.target != null
                && Goals.test(this.ai, this.target, true, this.ai.followRange(), true, true, null);
        }
    }

    /** TamableAnimal's panic goal: it teleports to its owner when far, if it may go to them. */
    public class TamablePanicGoal extends Goals.Panic {

        public TamablePanicGoal(double speedModifier) {
            super(EntityModTamable.this.ai, speedModifier);
        }

        @Override
        public void tick() {
            if (!unableToMoveToOwner() && shouldTryTeleportToOwner()) {
                tryToTeleportToOwner();
            }
            super.tick();
        }
    }
}
