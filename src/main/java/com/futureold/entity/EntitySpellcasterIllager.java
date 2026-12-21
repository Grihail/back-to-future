package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.entity.ai.Goal;

/** An illager that casts spells: the spell synced to clients, arms up and particles while casting. */
public abstract class EntitySpellcasterIllager extends EntityModIllager {

    private static final int DATA_SPELL_CASTING_ID = 21;

    /** 26.3's IllagerSpell: its id and particle colour. */
    public enum Spell {

        NONE(0, 0.0D, 0.0D, 0.0D),
        SUMMON_VEX(1, 0.7D, 0.7D, 0.8D),
        FANGS(2, 0.4D, 0.3D, 0.35D),
        WOLOLO(3, 0.7D, 0.5D, 0.2D),
        DISAPPEAR(4, 0.3D, 0.3D, 0.8D),
        BLINDNESS(5, 0.1D, 0.1D, 0.2D);

        final int id;
        final double[] spellColor;

        Spell(int id, double red, double green, double blue) {
            this.id = id;
            this.spellColor = new double[] { red, green, blue };
        }

        /** byId: out of bounds, NONE. */
        static Spell byId(int id) {
            Spell[] all = values();
            return id >= 0 && id < all.length ? all[id] : NONE;
        }
    }

    protected int spellCastingTickCount;
    private Spell currentSpell = Spell.NONE;

    protected EntitySpellcasterIllager(World world) {
        super(world);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataWatcher.addObject(DATA_SPELL_CASTING_ID, (byte) 0);
    }

    /** getArmPose: casting, celebrating, or the arms crossed. */
    @Override
    public ArmPose getArmPose() {
        if (isCastingSpell()) {
            return ArmPose.SPELLCASTING;
        }
        return isCelebrating() ? ArmPose.CELEBRATING : ArmPose.CROSSED;
    }

    public boolean isCastingSpell() {
        return this.worldObj.isRemote ? this.dataWatcher.getWatchableObjectByte(DATA_SPELL_CASTING_ID) > 0
            : this.spellCastingTickCount > 0;
    }

    public void setIsCastingSpell(Spell spell) {
        this.currentSpell = spell;
        this.dataWatcher.updateObject(DATA_SPELL_CASTING_ID, (byte) spell.id);
    }

    protected Spell getCurrentSpell() {
        return !this.worldObj.isRemote ? this.currentSpell
            : Spell.byId(this.dataWatcher.getWatchableObjectByte(DATA_SPELL_CASTING_ID));
    }

    protected int getSpellCastingTime() {
        return this.spellCastingTickCount;
    }

    /** getCastingSoundEvent. */
    protected abstract String getCastingSound();

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (this.spellCastingTickCount > 0) {
            this.spellCastingTickCount--;
        }
    }

    /** tick: the clients' spell particles at its hands (its body turn swinging as its arms do). */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote && isCastingSpell()) {
            Spell spell = getCurrentSpell();
            double red = spell.spellColor[0];
            double green = spell.spellColor[1];
            double blue = spell.spellColor[2];
            float bodyAngle = this.renderYawOffset * (float) (Math.PI / 180.0D)
                + MathHelper.cos(this.ticksExisted * 0.6662F) * 0.25F;
            float cos = MathHelper.cos(bodyAngle);
            float sin = MathHelper.sin(bodyAngle);
            double handDistance = 0.6D;
            double handHeight = 1.8D;
            double y = this.boundingBox.minY + handHeight;
            this.worldObj
                .spawnParticle("mobSpell", this.posX + cos * handDistance, y, this.posZ + sin * handDistance, red, green, blue);
            this.worldObj
                .spawnParticle("mobSpell", this.posX - cos * handDistance, y, this.posZ - sin * handDistance, red, green, blue);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("SpellTicks", this.spellCastingTickCount);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        this.spellCastingTickCount = tag.getInteger("SpellTicks");
    }

    // ------------------------------------------------------------------ goals

    /** SpellcasterCastingSpellGoal: while it casts, it stands (its path stopped) and looks at its target. */
    public static class CastingSpell extends Goal {

        protected final EntitySpellcasterIllager mob;

        public CastingSpell(EntitySpellcasterIllager mob) {
            this.mob = mob;
            setFlags(MOVE | LOOK);
        }

        @Override
        public boolean canUse() {
            return this.mob.getSpellCastingTime() > 0;
        }

        @Override
        public void start() {
            this.mob.ai.navigation.stop();
        }

        @Override
        public void stop() {
            this.mob.setIsCastingSpell(Spell.NONE);
        }

        @Override
        public void tick() {
            EntityLivingBase target = this.mob.ai.getTarget();
            if (target != null) {
                this.mob.ai.lookControl.setLookAt(target, this.mob.getMaxHeadYRot(), this.mob.getMaxHeadXRot());
            }
        }
    }

    /** Cast goal: with a target and the interval past, warm up then cast the spell with its sounds. */
    public abstract static class UseSpell extends Goal {

        protected final EntitySpellcasterIllager mob;
        protected int attackWarmupDelay;
        protected int nextAttackTickCount;

        protected UseSpell(EntitySpellcasterIllager mob) {
            this.mob = mob;
        }

        @Override
        public boolean canUse() {
            EntityLivingBase target = this.mob.ai.getTarget();
            if (target == null || !target.isEntityAlive()) {
                return false;
            }
            return !this.mob.isCastingSpell() && this.mob.ticksExisted >= this.nextAttackTickCount;
        }

        @Override
        public boolean canContinueToUse() {
            EntityLivingBase target = this.mob.ai.getTarget();
            return target != null && target.isEntityAlive() && this.attackWarmupDelay > 0;
        }

        @Override
        public void start() {
            this.attackWarmupDelay = adjustedTickDelay(getCastWarmupTime());
            this.mob.spellCastingTickCount = getCastingTime();
            this.nextAttackTickCount = this.mob.ticksExisted + getCastingInterval();
            String prepare = getSpellPrepareSound();
            if (prepare != null) {
                this.mob.playSound(prepare, 1.0F, 1.0F);
            }
            this.mob.setIsCastingSpell(getSpell());
        }

        @Override
        public void tick() {
            this.attackWarmupDelay--;
            if (this.attackWarmupDelay == 0) {
                performSpellCasting();
                this.mob.playSound(this.mob.getCastingSound(), 1.0F, 1.0F);
            }
        }

        protected abstract void performSpellCasting();

        protected int getCastWarmupTime() {
            return 20;
        }

        protected abstract int getCastingTime();

        protected abstract int getCastingInterval();

        protected abstract String getSpellPrepareSound();

        protected abstract Spell getSpell();
    }
}
