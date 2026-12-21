package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.IEntityLivingData;
import net.minecraft.world.World;

import com.futureold.entity.ai.Goal;

/** Schooling fish: fish without a leader join or become one; followers swim after their leader. */
public abstract class EntityModSchoolingFish extends EntityModFish {

    private EntityModSchoolingFish leader;
    private int schoolSize = 1;

    protected EntityModSchoolingFish(World world) {
        super(world);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.ai.goalSelector.addGoal(5, new FollowFlockLeaderGoal());
    }

    @Override
    protected boolean canRandomSwim() {
        return !isFollower();
    }

    public boolean isFollower() {
        return this.leader != null && this.leader.isEntityAlive();
    }

    private void startFollowing(EntityModSchoolingFish leader) {
        this.leader = leader;
        leader.schoolSize++;
    }

    private void stopFollowing() {
        this.leader.schoolSize--;
        this.leader = null;
    }

    private boolean canBeFollowed() {
        return hasFollowers() && this.schoolSize < maxSchoolSize();
    }

    private boolean hasFollowers() {
        return this.schoolSize > 1;
    }

    @SuppressWarnings("unchecked")
    private List<EntityModSchoolingFish> nearby() {
        return (List<EntityModSchoolingFish>) this.worldObj
            .getEntitiesWithinAABB(getClass(), this.boundingBox.expand(8.0D, 8.0D, 8.0D));
    }

    /** tick: a leader alone (none of its kind within 8) is no longer one. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!this.worldObj.isRemote && hasFollowers() && this.rand.nextInt(200) == 1 && nearby().size() <= 1) {
            this.schoolSize = 1;
        }
    }

    /** finalizeSpawn: the first of a group leads it, the rest follow (SchoolSpawnGroupData). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        if (data instanceof School) {
            startFollowing(((School) data).leader);
            return data;
        }
        return new School(this);
    }

    /** SchoolSpawnGroupData. */
    protected static class School implements IEntityLivingData {

        final EntityModSchoolingFish leader;

        protected School(EntityModSchoolingFish leader) {
            this.leader = leader;
        }
    }

    /** FollowFlockLeaderGoal. */
    private final class FollowFlockLeaderGoal extends Goal {

        private int timeToRecalcPath;
        private int nextStartTick = nextStartTick();

        private int nextStartTick() {
            return reducedTickDelay(200 + EntityModSchoolingFish.this.rand.nextInt(200) % 20);
        }

        @Override
        public boolean canUse() {
            EntityModSchoolingFish self = EntityModSchoolingFish.this;
            if (self.hasFollowers()) {
                return false;
            }
            if (self.isFollower()) {
                return true;
            }
            if (this.nextStartTick > 0) {
                this.nextStartTick--;
                return false;
            }
            this.nextStartTick = nextStartTick();
            List<EntityModSchoolingFish> around = new ArrayList<>();
            for (EntityModSchoolingFish f : self.nearby()) {
                if (f.canBeFollowed() || !f.isFollower()) {
                    around.add(f);
                }
            }
            EntityModSchoolingFish leader = self;
            for (EntityModSchoolingFish f : around) {
                if (f.canBeFollowed()) {
                    leader = f;
                    break;
                }
            }
            // addFollowers: the loners there, as many as it has room for
            int room = leader.maxSchoolSize() - leader.schoolSize;
            for (EntityModSchoolingFish f : around) {
                if (room <= 0) {
                    break;
                }
                if (!f.isFollower()) {
                    room--;
                    if (f != leader) {
                        f.startFollowing(leader);
                    }
                }
            }
            return self.isFollower();
        }

        @Override
        public boolean canContinueToUse() {
            EntityModSchoolingFish self = EntityModSchoolingFish.this;
            return self.isFollower() && self.getDistanceSqToEntity(self.leader) <= 121.0D;
        }

        @Override
        public void start() {
            this.timeToRecalcPath = 0;
        }

        @Override
        public void stop() {
            EntityModSchoolingFish.this.stopFollowing();
        }

        @Override
        public void tick() {
            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = adjustedTickDelay(10);
                EntityModSchoolingFish self = EntityModSchoolingFish.this;
                if (self.isFollower()) {
                    self.ai.navigation.moveTo(self.leader, 1.0D);
                }
            }
        }
    }
}
