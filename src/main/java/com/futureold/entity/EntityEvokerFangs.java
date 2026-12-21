package com.futureold.entity;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Evoker fangs: rise after a warmup and bite everything but their owner and its allies. */
public class EntityEvokerFangs extends Entity {

    public static final int ATTACK_DURATION = 20;
    public static final int LIFE_OFFSET = 2;
    public static final int ATTACK_TRIGGER_TICKS = 14;
    private static final byte EVENT_SPIKE = 4;

    private int warmupDelayTicks;
    private boolean sentSpikeEvent;
    private int lifeTicks = 22;
    private boolean clientSideAttackStarted;
    private EntityReference owner;

    public EntityEvokerFangs(World world) {
        super(world);
        setSize(0.5F, 0.8F);
    }

    public EntityEvokerFangs(World world, double x, double y, double z, float rotationRadians, int warmupDelayTicks,
        EntityLivingBase owner) {
        this(world);
        this.warmupDelayTicks = warmupDelayTicks;
        setOwner(owner);
        this.rotationYaw = rotationRadians * (180.0F / (float) Math.PI);
        setPosition(x, y, z);
    }

    /** 26.3's client tracking range of 6 chunks, updates every 2 ticks, no motion. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityEvokerFangs.class, "evoker_fangs", 59, mod, 96, 2, false);
    }

    @Override
    protected void entityInit() {}

    public void setOwner(EntityLivingBase owner) {
        this.owner = EntityReference.of(owner);
    }

    public EntityLivingBase getOwner() {
        return EntityReference.get(this.owner, this.worldObj);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            if (this.clientSideAttackStarted) {
                this.lifeTicks--;
                if (this.lifeTicks == ATTACK_TRIGGER_TICKS) {
                    for (int i = 0; i < 12; i++) {
                        double x = this.posX + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width * 0.5D;
                        double y = this.posY + 0.05D + this.rand.nextDouble();
                        double z = this.posZ + (this.rand.nextDouble() * 2.0D - 1.0D) * this.width * 0.5D;
                        double xd = (this.rand.nextDouble() * 2.0D - 1.0D) * 0.3D;
                        double yd = 0.3D + this.rand.nextDouble() * 0.3D;
                        double zd = (this.rand.nextDouble() * 2.0D - 1.0D) * 0.3D;
                        this.worldObj.spawnParticle("crit", x, y + 1.0D, z, xd, yd, zd);
                    }
                }
            }
        } else if (--this.warmupDelayTicks < 0) {
            if (this.warmupDelayTicks == -8) {
                for (Object o : this.worldObj
                    .getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(0.2D, 0.0D, 0.2D))) {
                    dealDamageTo((EntityLivingBase) o);
                }
            }
            if (!this.sentSpikeEvent) {
                this.worldObj.setEntityState(this, EVENT_SPIKE);
                this.sentSpikeEvent = true;
            }
            if (--this.lifeTicks < 0) {
                setDead();
            }
        }
    }

    private void dealDamageTo(EntityLivingBase entity) {
        EntityLivingBase currentOwner = getOwner();
        if (!entity.isEntityAlive() || entity.isEntityInvulnerable() || entity == currentOwner) {
            return;
        }
        if (currentOwner == null) {
            entity.attackEntityFrom(DamageSource.magic, 6.0F);
            return;
        }
        if (isAlliedTo(currentOwner, entity)) {
            return;
        }
        if (entity.attackEntityFrom(indirectMagic(this, currentOwner), 6.0F)) {
            // EnchantmentHelper.doPostAttackEffects: the victim's thorns, the owner's weapon's
            EnchantmentHelper.func_151384_a(entity, currentOwner);
            EnchantmentHelper.func_151385_b(currentOwner, entity);
        }
    }

    /** Entity.isAlliedTo: on the same team, or either takes the other for an ally. */
    public static boolean isAlliedTo(EntityLivingBase a, Entity b) {
        return b instanceof EntityLivingBase && a.isOnSameTeam((EntityLivingBase) b)
            || com.futureold.entity.ai.AiMob.isAlliedTo(a, b);
    }

    /** DamageSources.indirectMagic: scaled by the difficulty when caused by a living thing but a player. */
    public static DamageSource indirectMagic(Entity direct, Entity causing) {
        return new EntityDamageSourceIndirect("indirectMagic", direct, causing) {

            @Override
            public boolean isDifficultyScaled() {
                Entity e = getEntity();
                return e instanceof EntityLivingBase && !(e instanceof EntityPlayer);
            }
        }.setDamageBypassesArmor()
            .setMagicDamage();
    }

    /** handleEntityEvent 4: the bite starts, with its sound (1.7.10 has no silent entities). */
    @Override
    public void handleHealthUpdate(byte id) {
        super.handleHealthUpdate(id);
        if (id == EVENT_SPIKE) {
            this.clientSideAttackStarted = true;
            this.worldObj.playSound(
                this.posX,
                this.posY,
                this.posZ,
                FutureOld.MOD_ID + ":entity.evoker_fangs.attack",
                1.0F,
                this.rand.nextFloat() * 0.2F + 0.85F,
                false);
        }
    }

    /** getAnimationProgress: 0 until the bite, then up to 1 over its 20 ticks. */
    public float getAnimationProgress(float partial) {
        if (!this.clientSideAttackStarted) {
            return 0.0F;
        }
        int remainingLife = this.lifeTicks - LIFE_OFFSET;
        return remainingLife <= 0 ? 1.0F : 1.0F - (remainingLife - partial) / ATTACK_DURATION;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.warmupDelayTicks = tag.getInteger("Warmup");
        this.owner = EntityReference.read(tag, "Owner");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("Warmup", this.warmupDelayTicks);
        EntityReference.store(this.owner, tag, "Owner");
    }
}
