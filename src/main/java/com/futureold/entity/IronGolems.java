package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.ai.EntityAIDefendVillage;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAITarget;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Iron golem targets players villagers dislike, unless a player built it. */
public final class IronGolems {

    /** DefendVillageTargetGoal. */
    static final class DefendVillage extends EntityAITarget {

        private final EntityIronGolem golem;
        private EntityPlayer potentialTarget;

        DefendVillage(EntityIronGolem golem) {
            super(golem, false, true);
            this.golem = golem;
            setMutexBits(1);
        }

        private boolean seen(net.minecraft.entity.EntityLivingBase e) {
            return this.golem.getDistanceSqToEntity(e) <= 64.0D * 64.0D && this.golem.getEntitySenses()
                .canSee(e);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean shouldExecute() {
            AxisAlignedBB grow = this.golem.boundingBox.expand(10.0D, 8.0D, 10.0D);
            List<EntityVillager> villagers = this.golem.worldObj.getEntitiesWithinAABB(EntityVillager.class, grow);
            List<EntityPlayer> players = this.golem.worldObj.getEntitiesWithinAABB(EntityPlayer.class, grow);
            this.potentialTarget = null;
            for (EntityVillager v : villagers) {
                if (Villagers.foreign(v) || !seen(v)) {
                    continue;
                }
                for (EntityPlayer p : players) {
                    if (seen(p) && Villagers.state(v).gossips.getReputation(p.getUniqueID()) <= -100) {
                        this.potentialTarget = p;
                    }
                }
            }
            return this.potentialTarget != null && !this.potentialTarget.capabilities.isCreativeMode
                && isSuitableTarget(this.potentialTarget, false);
        }

        @Override
        public void startExecuting() {
            this.golem.setAttackTarget(this.potentialTarget);
            super.startExecuting();
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (event.world.isRemote || !(event.entity instanceof EntityIronGolem)) {
                return;
            }
            EntityIronGolem g = (EntityIronGolem) event.entity;
            boolean has = false;
            for (Object o : g.targetTasks.taskEntries.toArray()) {
                EntityAIBase task = ((EntityAITasks.EntityAITaskEntry) o).action;
                if (task instanceof EntityAIDefendVillage) {
                    g.targetTasks.removeTask(task);
                } else if (task instanceof DefendVillage) {
                    has = true;
                }
            }
            if (!has) {
                g.targetTasks.addTask(1, new DefendVillage(g));
            }
        }
    }
}
