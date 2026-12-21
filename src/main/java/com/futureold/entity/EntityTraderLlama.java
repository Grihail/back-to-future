package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.futureold.entity.ai.Goals;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Trader llama: guards its wandering trader, spits at zombies and illagers, despawns unless kept. */
public class EntityTraderLlama extends EntityLlama {

    private static final int DEFAULT_DESPAWN_DELAY = 47999;

    private int despawnDelay = DEFAULT_DESPAWN_DELAY;
    private final Goals.Panic traderPanic;

    public EntityTraderLlama(World world) {
        super(world);
        // registerGoals: Llama's, then these
        this.traderPanic = new Goals.Panic(this.ai, 2.0D);
        this.ai.goalSelector.addGoal(1, this.traderPanic);
        this.ai.targetSelector.addGoal(1, new DefendWanderingTrader());
        this.ai.targetSelector.addGoal(
            2,
            new Goals.NearestAttackableTarget(
                this.ai,
                EntityZombie.class,
                10,
                true,
                (EntityLivingBase e) -> !(e instanceof EntityPigZombie)));
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityModZombie.class, true));
        this.ai.targetSelector.addGoal(2, new Goals.NearestAttackableTarget(this.ai, EntityModIllager.class, true));
    }

    /** TraderLlamaDefendWanderingTraderGoal: the one that hurt its trader last. */
    private final class DefendWanderingTrader extends Goals.TargetGoal {

        private EntityLivingBase ownerLastHurtBy;
        private int timestamp;

        DefendWanderingTrader() {
            super(EntityTraderLlama.this.ai, false);
            setFlags(TARGET);
        }

        @Override
        public boolean canUse() {
            if (!(getLeashedToEntity() instanceof EntityWanderingTrader)) {
                return false;
            }
            EntityWanderingTrader owner = (EntityWanderingTrader) getLeashedToEntity();
            this.ownerLastHurtBy = owner.getAITarget();
            int stamp = owner.func_142015_aE();
            return stamp != this.timestamp && this.ownerLastHurtBy != null
                && Goals.test(this.ai, this.ownerLastHurtBy, true, this.ai.followRange(), true, true, null);
        }

        @Override
        public void start() {
            this.ai.setTarget(this.ownerLastHurtBy);
            if (getLeashedToEntity() instanceof EntityWanderingTrader) {
                this.timestamp = ((EntityWanderingTrader) getLeashedToEntity()).func_142015_aE();
            }
            super.start();
        }
    }

    /** doPlayerRide: not while its trader holds it. */
    @Override
    protected void doPlayerRide(EntityPlayer player) {
        if (!(getLeashedToEntity() instanceof EntityWanderingTrader)) {
            super.doPlayerRide(player);
        }
    }

    /** 26.3's client tracking range: 10 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityTraderLlama.class, "trader_llama", 26, mod, 160, 3, true);
    }

    @Override
    public boolean isTraderLlama() {
        return true;
    }

    /** makeNewLlama: a trader llama that stays. */
    @Override
    protected EntityLlama makeNewLlama() {
        EntityTraderLlama baby = new EntityTraderLlama(this.worldObj);
        baby.func_110163_bv();
        return baby;
    }

    public void setDespawnDelay(int despawnDelay) {
        this.despawnDelay = despawnDelay;
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!this.worldObj.isRemote) {
            maybeDespawn();
        }
    }

    private void maybeDespawn() {
        if (canDespawnNow()) {
            this.despawnDelay = getLeashedToEntity() instanceof EntityWanderingTrader
                ? ((EntityWanderingTrader) getLeashedToEntity()).getDespawnDelay() - 1
                : this.despawnDelay - 1;
            if (this.despawnDelay <= 0) {
                clearLeashed(true, false);
                setDead();
            }
        }
    }

    private boolean canDespawnNow() {
        return !isTamed() && !(getLeashed() && !(getLeashedToEntity() instanceof EntityWanderingTrader))
            && !(this.riddenByEntity instanceof EntityPlayer)
            && !AgeLock.isLocked(this)
            && !isNoDespawnRequired();
    }

    @Override
    protected boolean isPanicking() {
        return super.isPanicking() || this.ai.goalSelector.isRunning(this.traderPanic);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("DespawnDelay", this.despawnDelay);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.despawnDelay = tag.hasKey("DespawnDelay") ? tag.getInteger("DespawnDelay") : DEFAULT_DESPAWN_DELAY;
    }
}
