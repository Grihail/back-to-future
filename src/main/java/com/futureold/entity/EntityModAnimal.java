package com.futureold.entity;

import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.futureold.entity.ai.AiMob;
import com.futureold.entity.ai.MobAi;

/** Base animal for the mod's mobs on {@link MobAi}: AI step, feeding, breeding and forced age. */
public abstract class EntityModAnimal extends EntityAnimal implements AiMob {

    protected final MobAi ai;
    private int forcedAge;
    private int forcedAgeTimer;

    protected EntityModAnimal(World world) {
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

    /** Mob.serverAiStep through the mob's customServerAiStep; Animal's: no love but at age 0. */
    @Override
    protected void updateAITasks() {
        this.entityAge++;
        despawnEntity();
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

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        // AgeableMob: the particles of a baby fed to grow
        if (!this.worldObj.isRemote && this.forcedAgeTimer > 0) {
            if (this.forcedAgeTimer % 4 == 0) {
                ((WorldServer) this.worldObj).func_147487_a(
                    "happyVillager",
                    this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    this.boundingBox.minY + this.rand.nextDouble() * this.height + 0.5D,
                    this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width,
                    1,
                    0.0D,
                    0.0D,
                    0.0D,
                    0.0D);
            }
            this.forcedAgeTimer--;
        }
    }

    /** Animal.mobInteract, then 1.7.10's (spawn eggs, leads, name tags). */
    @Override
    public boolean interact(EntityPlayer player) {
        ItemStack stack = player.inventory.getCurrentItem();
        if (stack != null && isBreedingItem(stack)) {
            int age = getGrowingAge();
            if (!this.worldObj.isRemote && age == 0 && canFallInLove()) {
                useFood(player, stack);
                func_146082_f(player);
                playEatingSound();
                return true;
            }
            if (AgeLock.canAgeUp(this)) {
                useFood(player, stack);
                if (!this.worldObj.isRemote) {
                    ageUp((int) ((-age / 20) * 0.1F));
                }
                playEatingSound();
                return true;
            }
            if (this.worldObj.isRemote) {
                return true;
            }
            // Mob.mobInteract's pass (EntityAnimal's own breeding would let it fall in love anyway)
            return false;
        }
        return super.interact(player);
    }

    /** Animal.canFallInLove: not in love already. */
    protected boolean canFallInLove() {
        return !isInLove();
    }

    protected void playEatingSound() {}

    /** The mob's usePlayerItem of its food (the axolotl's leaves a water bucket); Animal's by default. */
    protected void useFood(EntityPlayer player, ItemStack held) {
        usePlayerItem(player, held);
    }

    /** Animal.usePlayerItem: one of the held stack used (not in creative). */
    protected static void usePlayerItem(EntityPlayer player, ItemStack held) {
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }

    /** AgeableMob.ageUp(seconds, forced). */
    protected void ageUp(int seconds) {
        int age = getGrowingAge();
        int before = age;
        age += seconds * 20;
        if (age > 0) {
            age = 0;
        }
        int delta = age - before;
        setGrowingAge(age);
        this.forcedAge += delta;
        if (this.forcedAgeTimer == 0) {
            this.forcedAgeTimer = 40;
        }
        if (getGrowingAge() == 0) {
            setGrowingAge(this.forcedAge);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("ForcedAge", this.forcedAge);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.forcedAge = tag.getInteger("ForcedAge");
    }
}
