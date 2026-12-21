package com.futureold.entity.ai;

import java.util.function.Predicate;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** Tempt goal for any item matching a test. */
public class TemptAny extends EntityAIBase {

    private final EntityCreature mob;
    private final double speed;
    private final Predicate<ItemStack> items;
    private EntityPlayer player;
    private int delay;
    private boolean running;
    private boolean avoidedWater;

    public TemptAny(EntityCreature mob, double speed, Predicate<ItemStack> items) {
        this.mob = mob;
        this.speed = speed;
        this.items = items;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (this.delay > 0) {
            this.delay--;
            return false;
        }
        this.player = this.mob.worldObj.getClosestPlayerToEntity(this.mob, 10.0D);
        if (this.player == null) {
            return false;
        }
        ItemStack held = this.player.getCurrentEquippedItem();
        return held != null && this.items.test(held);
    }

    @Override
    public boolean continueExecuting() {
        return shouldExecute();
    }

    @Override
    public void startExecuting() {
        this.running = true;
        this.avoidedWater = this.mob.getNavigator()
            .getAvoidsWater();
        this.mob.getNavigator()
            .setAvoidsWater(false);
    }

    @Override
    public void resetTask() {
        this.player = null;
        this.mob.getNavigator()
            .clearPathEntity();
        this.delay = 100;
        this.running = false;
        this.mob.getNavigator()
            .setAvoidsWater(this.avoidedWater);
    }

    @Override
    public void updateTask() {
        this.mob.getLookHelper()
            .setLookPositionWithEntity(this.player, 30.0F, this.mob.getVerticalFaceSpeed());
        if (this.mob.getDistanceSqToEntity(this.player) < 6.25D) {
            this.mob.getNavigator()
                .clearPathEntity();
        } else {
            this.mob.getNavigator()
                .tryMoveToEntityLiving(this.player, this.speed);
        }
    }

    public boolean isRunning() {
        return this.running;
    }
}
