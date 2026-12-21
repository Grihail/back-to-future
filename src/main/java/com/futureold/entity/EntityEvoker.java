package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.entity.ai.Goals;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Evoker: casts vex summons, fangs and wololo; drops a totem. */
public class EntityEvoker extends EntitySpellcasterIllager {

    private static final int BLUE = 11;
    private static final int RED = 14;

    private EntitySheep wololoTarget;

    public EntityEvoker(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        this.experienceValue = 10;
        registerRaiderGoals();
        registerGoals();
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityEvoker.class, "evoker", 58, mod, 128, 3, true);
    }

    private void registerGoals() {
        this.ai.goalSelector.addGoal(0, new Goals.Float(this.ai));
        this.ai.goalSelector.addGoal(1, new EvokerCastingSpell(this));
        this.ai.goalSelector.addGoal(2, new Goals.AvoidEntity(this.ai, EntityPlayer.class, 8.0F, 0.6D, 1.0D));
        this.ai.goalSelector.addGoal(3, new Goals.AvoidEntity(this.ai, EntityCreaking.class, 8.0F, 0.6D, 1.0D));
        this.ai.goalSelector.addGoal(4, new SummonSpell(this));
        this.ai.goalSelector.addGoal(5, new AttackSpell(this));
        this.ai.goalSelector.addGoal(6, new WololoSpell(this));
        this.ai.goalSelector.addGoal(8, new Goals.RandomStroll(this.ai, 0.6D));
        this.ai.goalSelector.addGoal(9, new Goals.LookAtPlayer(this.ai, EntityPlayer.class, 3.0F, 1.0F));
        this.ai.goalSelector.addGoal(10, new Goals.LookAtPlayer(this.ai, EntityLiving.class, 8.0F, 0.02F));
        this.ai.targetSelector.addGoal(
            1,
            new Goals.HurtByTarget(this.ai, EntityModRaider.class, EntityWitch.class).setAlertOthers());
        this.ai.targetSelector.addGoal(
            2,
            new Goals.NearestAttackableTarget(this.ai, EntityPlayer.class, true).setUnseenMemoryTicks(300));
        this.ai.targetSelector.addGoal(
            3,
            new Goals.NearestAttackableTarget(this.ai, EntityVillager.class, false).setUnseenMemoryTicks(300));
        this.ai.targetSelector.addGoal(3, new Goals.NearestAttackableTarget(this.ai, EntityIronGolem.class, false));
    }

    /** createAttributes: Monster's, speed 0.5, follow range 12, health 24. */
    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(12.0D);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(24.0D);
    }

    /** considersEntityAsAlly: itself, the illagers' friends, and vexes whose root owner is it or an ally of its. */
    @Override
    public boolean considersEntityAsAlly(Entity other) {
        if (other == this || super.considersEntityAsAlly(other)) {
            return true;
        }
        if (other instanceof EntityVex) {
            EntityLivingBase rootOwner = ((EntityVex) other).getRootOwner();
            return rootOwner != null && (rootOwner == this || super.considersEntityAsAlly(rootOwner));
        }
        return false;
    }

    public EntitySheep getWololoTarget() {
        return this.wololoTarget;
    }

    public void setWololoTarget(EntitySheep sheep) {
        this.wololoTarget = sheep;
    }

    // ------------------------------------------------------------------ loot

    /** Drops a totem, and emeralds when killed by a player. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        net.minecraft.item.ItemStack totem = ModItems.stack("totem_of_undying", 1);
        if (totem != null) {
            entityDropItem(totem, 0.0F);
        }
        if (!recentlyHit) {
            return;
        }
        int n = this.rand.nextInt(2);
        if (looting > 0) {
            n += Math.round(this.rand.nextFloat() * looting);
        }
        if (n > 0) {
            dropItem(Items.emerald, n);
        }
    }

    // ------------------------------------------------------------------ sounds

    private static String sound(String event) {
        return FutureOld.MOD_ID + ":entity.evoker." + event;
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

    @Override
    protected String getCastingSound() {
        return sound("cast_spell");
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

    /** EntityType.passengerAttachments: 2.0 up. */
    @Override
    public double getMountedYOffset() {
        return 2.0D;
    }

    /** EntityType.ridingOffset: 0.6 into its vehicle. */
    @Override
    public double getYOffset() {
        return -0.6D;
    }

    // ------------------------------------------------------------------ goals

    /** EvokerCastingSpellGoal: it looks at its target, or else at the sheep it charms. */
    private static final class EvokerCastingSpell extends CastingSpell {

        EvokerCastingSpell(EntityEvoker mob) {
            super(mob);
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.mob.ai.getTarget();
            EntitySheep sheep = ((EntityEvoker) this.mob).wololoTarget;
            if (target != null) {
                this.mob.ai.lookControl.setLookAt(target, this.mob.getMaxHeadYRot(), this.mob.getMaxHeadXRot());
            } else if (sheep != null) {
                this.mob.ai.lookControl.setLookAt(sheep, this.mob.getMaxHeadYRot(), this.mob.getMaxHeadXRot());
            }
        }
    }

    /** Fangs in a line toward the target, or two rings around itself when the target is close. */
    private static final class AttackSpell extends UseSpell {

        AttackSpell(EntityEvoker mob) {
            super(mob);
        }

        @Override
        protected int getCastingTime() {
            return 40;
        }

        @Override
        protected int getCastingInterval() {
            return 100;
        }

        @Override
        protected void performSpellCasting() {
            EntityLivingBase target = this.mob.ai.getTarget();
            double minY = Math.min(target.boundingBox.minY, this.mob.posY);
            double maxY = Math.max(target.boundingBox.minY, this.mob.posY) + 1.0D;
            float angleTowardsTarget = (float) Math.atan2(target.posZ - this.mob.posZ, target.posX - this.mob.posX);
            if (this.mob.getDistanceSqToEntity(target) < 9.0D) {
                for (int i = 0; i < 5; i++) {
                    float angle = angleTowardsTarget + i * (float) Math.PI * 0.4F;
                    createSpellEntity(
                        this.mob.posX + MathHelper.cos(angle) * 1.5D,
                        this.mob.posZ + MathHelper.sin(angle) * 1.5D,
                        minY,
                        maxY,
                        angle,
                        0);
                }
                for (int i = 0; i < 8; i++) {
                    float angle = angleTowardsTarget + i * (float) Math.PI * 2.0F / 8.0F + (float) (Math.PI * 2.0D / 5.0D);
                    createSpellEntity(
                        this.mob.posX + MathHelper.cos(angle) * 2.5D,
                        this.mob.posZ + MathHelper.sin(angle) * 2.5D,
                        minY,
                        maxY,
                        angle,
                        3);
                }
            } else {
                for (int i = 0; i < 16; i++) {
                    double reach = 1.25D * (i + 1);
                    createSpellEntity(
                        this.mob.posX + MathHelper.cos(angleTowardsTarget) * reach,
                        this.mob.posZ + MathHelper.sin(angleTowardsTarget) * reach,
                        minY,
                        maxY,
                        angleTowardsTarget,
                        i);
                }
            }
        }

        /** Places a fang on the first sturdy top face going down; none if there is none. */
        private void createSpellEntity(double x, double z, double minY, double maxY, float angle, int delayTicks) {
            World world = this.mob.worldObj;
            int bx = MathHelper.floor_double(x);
            int by = MathHelper.floor_double(maxY);
            int bz = MathHelper.floor_double(z);
            boolean success = false;
            double topOffset = 0.0D;
            do {
                if (world.isSideSolid(bx, by - 1, bz, ForgeDirection.UP)) {
                    if (!world.isAirBlock(bx, by, bz)) {
                        Block block = world.getBlock(bx, by, bz);
                        AxisAlignedBB shape = block.getCollisionBoundingBoxFromPool(world, bx, by, bz);
                        if (shape != null) {
                            topOffset = shape.maxY - by;
                        }
                    }
                    success = true;
                    break;
                }
                by--;
            } while (by >= MathHelper.floor_double(minY) - 1);
            if (success) {
                world.spawnEntityInWorld(new EntityEvokerFangs(world, x, by + topOffset, z, angle, delayTicks, this.mob));
                Vibrations.emit(world, x, by + topOffset, z, 14, this.mob);
            }
        }

        @Override
        protected String getSpellPrepareSound() {
            return sound("prepare_attack");
        }

        @Override
        protected Spell getSpell() {
            return Spell.FANGS;
        }
    }

    /** Summons three vexes when there are fewer than a random 1 to 8 nearby. */
    private static final class SummonSpell extends UseSpell {

        SummonSpell(EntityEvoker mob) {
            super(mob);
        }

        @Override
        public boolean canUse() {
            if (!super.canUse()) {
                return false;
            }
            int vexes = 0;
            for (Object o : this.mob.worldObj.getEntitiesWithinAABB(
                EntityVex.class,
                this.mob.boundingBox.expand(16.0D, 16.0D, 16.0D))) {
                if (Goals.test(this.mob.ai, (EntityVex) o, false, 16.0D, false, false, null)) {
                    vexes++;
                }
            }
            return this.mob.getRNG()
                .nextInt(8) + 1 > vexes;
        }

        @Override
        protected int getCastingTime() {
            return 100;
        }

        @Override
        protected int getCastingInterval() {
            return 340;
        }

        @Override
        protected void performSpellCasting() {
            World world = this.mob.worldObj;
            Team evokerTeam = this.mob.getTeam();
            for (int i = 0; i < 3; i++) {
                int x = MathHelper.floor_double(this.mob.posX) - 2 + this.mob.getRNG()
                    .nextInt(5);
                int y = MathHelper.floor_double(this.mob.posY) + 1;
                int z = MathHelper.floor_double(this.mob.posZ) - 2 + this.mob.getRNG()
                    .nextInt(5);
                EntityVex vex = new EntityVex(world);
                vex.setLocationAndAngles(x + 0.5D, y, z + 0.5D, 0.0F, 0.0F);
                vex.onSpawnWithEgg(null);
                vex.setOwner(this.mob);
                vex.setBoundOrigin(new int[] { x, y, z });
                vex.setLimitedLife(20 * (30 + this.mob.getRNG()
                    .nextInt(90)));
                if (evokerTeam != null) {
                    world.getScoreboard()
                        .func_151392_a(vex.getUniqueID().toString(), evokerTeam.getRegisteredName());
                }
                world.spawnEntityInWorld(vex);
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 14, this.mob);
            }
        }

        @Override
        protected String getSpellPrepareSound() {
            return sound("prepare_summon");
        }

        @Override
        protected Spell getSpell() {
            return Spell.SUMMON_VEX;
        }
    }

    /** Turns a random blue sheep within 16 red when idle and mob griefing is on. */
    private static final class WololoSpell extends UseSpell {

        WololoSpell(EntityEvoker mob) {
            super(mob);
        }

        private EntityEvoker evoker() {
            return (EntityEvoker) this.mob;
        }

        @Override
        public boolean canUse() {
            if (this.mob.ai.getTarget() != null || this.mob.isCastingSpell()
                || this.mob.ticksExisted < this.nextAttackTickCount) {
                return false;
            }
            World world = this.mob.worldObj;
            if (!world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing")) {
                return false;
            }
            List<EntitySheep> entities = new ArrayList<>();
            for (Object o : world.getEntitiesWithinAABB(
                EntitySheep.class,
                this.mob.boundingBox.expand(16.0D, 4.0D, 16.0D))) {
                EntitySheep sheep = (EntitySheep) o;
                if (Goals.test(this.mob.ai, sheep, false, 16.0D, true, true, s -> ((EntitySheep) s).getFleeceColor() == BLUE)) {
                    entities.add(sheep);
                }
            }
            if (entities.isEmpty()) {
                return false;
            }
            evoker().setWololoTarget(
                entities.get(
                    this.mob.getRNG()
                        .nextInt(entities.size())));
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return evoker().getWololoTarget() != null && this.attackWarmupDelay > 0;
        }

        @Override
        public void stop() {
            evoker().setWololoTarget(null);
        }

        @Override
        protected void performSpellCasting() {
            EntitySheep sheep = evoker().getWololoTarget();
            if (sheep != null && sheep.isEntityAlive()) {
                sheep.setFleeceColor(RED);
            }
        }

        @Override
        protected int getCastWarmupTime() {
            return 40;
        }

        @Override
        protected int getCastingTime() {
            return 60;
        }

        @Override
        protected int getCastingInterval() {
            return 140;
        }

        @Override
        protected String getSpellPrepareSound() {
            return sound("prepare_wololo");
        }

        @Override
        protected Spell getSpell() {
            return Spell.WOLOLO;
        }
    }
}
