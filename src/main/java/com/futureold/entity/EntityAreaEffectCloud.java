package com.futureold.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.init.Items;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionHelper;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;

/** Area effect cloud: applies its effects to the living inside every 5 ticks and shrinks over time. */
public class EntityAreaEffectCloud extends Entity {

    private static final int RADIUS = 16;
    private static final int WAITING = 17;
    /** The particle: a color for the potion's (ENTITY_EFFECT), DRAGON_BREATH for the dragon's. */
    private static final int PARTICLE = 18;
    public static final int DRAGON_BREATH = -1;
    /** DEFAULT_PARTICLE: ENTITY_EFFECT of white. */
    private static final int DEFAULT_COLOR = 0xFFFFFF;

    private int potion;
    private final List<PotionEffect> customEffects = new ArrayList<>();
    private float potionDurationScale = 1.0F;
    private boolean customParticle;
    private final Map<Entity, Integer> victims = new HashMap<>();
    private int duration = -1;
    private int waitTime = 20;
    private int reapplicationDelay = 20;
    private int durationOnUse;
    private float radiusOnUse;
    private float radiusPerTick;
    private UUID ownerId;
    private EntityLivingBase owner;
    private boolean ownerDragon;

    public EntityAreaEffectCloud(World world) {
        super(world);
        this.noClip = true;
        this.isImmuneToFire = true;
        setSize(6.0F, 0.5F);
    }

    public EntityAreaEffectCloud(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(RADIUS, 3.0F);
        this.dataWatcher.addObject(WAITING, (byte) 0);
        this.dataWatcher.addObject(PARTICLE, DEFAULT_COLOR);
    }

    // ------------------------------------------------------------------ what it is

    public void setRadius(float radius) {
        if (!this.worldObj.isRemote) {
            this.dataWatcher.updateObject(RADIUS, MathHelper.clamp_float(radius, 0.0F, 32.0F));
        }
    }

    public float getRadius() {
        return this.dataWatcher.getWatchableObjectFloat(RADIUS);
    }

    /** The potion of a lingering potion's 1.7.10 damage. */
    public void setPotion(int damage) {
        this.potion = damage;
        updateParticle();
    }

    public void addEffect(PotionEffect effect) {
        this.customEffects.add(effect);
        updateParticle();
    }

    /** setCustomParticle: the dragon's breath. */
    public void setDragonBreath() {
        this.customParticle = true;
        updateParticle();
    }

    public void setPotionDurationScale(float scale) {
        this.potionDurationScale = scale;
    }

    public void setDuration(int duration) {
        this.duration = duration;
    }

    public int getDuration() {
        return this.duration;
    }

    public void setWaitTime(int waitTime) {
        this.waitTime = waitTime;
    }

    public void setRadiusOnUse(float radiusOnUse) {
        this.radiusOnUse = radiusOnUse;
    }

    public void setRadiusPerTick(float radiusPerTick) {
        this.radiusPerTick = radiusPerTick;
    }

    public void setDurationOnUse(int durationOnUse) {
        this.durationOnUse = durationOnUse;
    }

    public void setOwner(EntityLivingBase owner) {
        this.owner = owner;
        this.ownerId = owner == null ? null : owner.getUniqueID();
        this.ownerDragon = owner instanceof EntityDragon;
    }

    /** The owner while it is around (looked up by UUID once after loading). */
    public EntityLivingBase getOwner() {
        if (this.owner == null && this.ownerId != null && !this.worldObj.isRemote) {
            for (Object o : this.worldObj.loadedEntityList) {
                if (o instanceof EntityLivingBase && this.ownerId.equals(((Entity) o).getUniqueID())) {
                    this.owner = (EntityLivingBase) o;
                    break;
                }
            }
            if (this.owner == null) {
                // Not to look again each time
                this.ownerId = null;
            }
        }
        return this.owner != null && this.owner.isDead ? null : this.owner;
    }

    /** Whether its owner is the dragon (BottleItem takes its breath). */
    public boolean ownedByDragon() {
        return this.ownerDragon;
    }

    /** updateParticle: the dragon's breath, or ENTITY_EFFECT of the effects' color. */
    private void updateParticle() {
        int color;
        if (this.customParticle) {
            color = DRAGON_BREATH;
        } else {
            List<PotionEffect> all = effects(1.0F);
            color = all.isEmpty() ? Potions.WATER_COLOR : PotionHelper.calcPotionLiquidColor(all) & 0xFFFFFF;
        }
        this.dataWatcher.updateObject(PARTICLE, color);
    }

    public int getParticle() {
        return this.dataWatcher.getWatchableObjectInt(PARTICLE);
    }

    public boolean isWaiting() {
        return this.dataWatcher.getWatchableObjectByte(WAITING) != 0;
    }

    /** The potion's effects and its own, with durations scaled. */
    private List<PotionEffect> effects(float scale) {
        List<PotionEffect> out = new ArrayList<>();
        List<?> potionEffects = this.potion == 0 ? null : Items.potionitem.getEffects(this.potion);
        if (potionEffects != null) {
            for (Object o : potionEffects) {
                out.add(scaled((PotionEffect) o, scale));
            }
        }
        for (PotionEffect e : this.customEffects) {
            out.add(scaled(e, scale));
        }
        return out;
    }

    private static PotionEffect scaled(PotionEffect e, float scale) {
        int d = e.getDuration() == 0 ? 0 : Math.max(MathHelper.floor_float(e.getDuration() * scale), 1);
        return new PotionEffect(e.getPotionID(), d, e.getAmplifier(), e.getIsAmbient());
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            clientTick();
        } else {
            serverTick();
        }
    }

    /** The radius (synced) sets its size, its place kept (refreshDimensions). */
    @Override
    public void onEntityUpdate() {
        super.onEntityUpdate();
        float w = getRadius() * 2.0F;
        if (w != this.width) {
            setSize(w, 0.5F);
            setPosition(this.posX, this.posY, this.posZ);
        }
    }

    private void clientTick() {
        boolean waiting = isWaiting();
        float radius = getRadius();
        if (waiting && this.rand.nextBoolean()) {
            return;
        }
        int particle = getParticle();
        int count = waiting ? 2 : MathHelper.ceiling_float_int((float) Math.PI * radius * radius);
        float r = waiting ? 0.2F : radius;
        for (int i = 0; i < count; i++) {
            float angle = this.rand.nextFloat() * (float) (Math.PI * 2);
            float distance = MathHelper.sqrt_float(this.rand.nextFloat()) * r;
            double x = this.posX + MathHelper.cos(angle) * distance;
            double y = this.posY;
            double z = this.posZ + MathHelper.sin(angle) * distance;
            if (particle != DRAGON_BREATH) {
                int c = waiting && this.rand.nextBoolean() ? DEFAULT_COLOR : particle;
                this.worldObj.spawnParticle(
                    "mobSpell",
                    x,
                    y,
                    z,
                    (c >> 16 & 255) / 255.0F,
                    (c >> 8 & 255) / 255.0F,
                    (c & 255) / 255.0F);
            } else if (waiting) {
                FutureOld.proxy.dragonBreath(this.worldObj, x, y, z, 0.0D, 0.0D, 0.0D, 1.0F);
            } else {
                FutureOld.proxy.dragonBreath(
                    this.worldObj,
                    x,
                    y,
                    z,
                    (0.5D - this.rand.nextDouble()) * 0.15D,
                    0.01D,
                    (0.5D - this.rand.nextDouble()) * 0.15D,
                    1.0F);
            }
        }
    }

    private void serverTick() {
        if (this.duration != -1 && this.ticksExisted - this.waitTime >= this.duration) {
            setDead();
            return;
        }
        boolean shouldWait = this.ticksExisted < this.waitTime;
        if (isWaiting() != shouldWait) {
            this.dataWatcher.updateObject(WAITING, (byte) (shouldWait ? 1 : 0));
        }
        if (shouldWait) {
            return;
        }
        float radius = getRadius();
        if (this.radiusPerTick != 0.0F) {
            radius += this.radiusPerTick;
            if (radius < 0.5F) {
                setDead();
                return;
            }
            setRadius(radius);
        }
        if (this.ticksExisted % 5 != 0) {
            return;
        }
        for (Iterator<Map.Entry<Entity, Integer>> it = this.victims.entrySet()
            .iterator(); it.hasNext();) {
            if (this.ticksExisted >= it.next()
                .getValue()) {
                it.remove();
            }
        }
        List<PotionEffect> all = effects(this.potionDurationScale);
        if (all.isEmpty()) {
            this.victims.clear();
            return;
        }
        List<?> entities = this.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox);
        for (Object o : entities) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (this.victims.containsKey(e) || !Potions.affectedByPotions(e) || !affectedByAny(e, all)) {
                continue;
            }
            double dx = e.posX - this.posX;
            double dz = e.posZ - this.posZ;
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            this.victims.put(e, this.ticksExisted + this.reapplicationDelay);
            for (PotionEffect effect : all) {
                Potion p = Potion.potionTypes[effect.getPotionID()];
                if (p.isInstant()) {
                    p.affectEntity(getOwner(), e, effect.getAmplifier(), 0.5D);
                } else {
                    e.addPotionEffect(new PotionEffect(effect));
                }
            }
            if (this.radiusOnUse != 0.0F) {
                radius += this.radiusOnUse;
                if (radius < 0.5F) {
                    setDead();
                    return;
                }
                setRadius(radius);
            }
            if (this.durationOnUse != 0 && this.duration != -1) {
                this.duration += this.durationOnUse;
                if (this.duration <= 0) {
                    setDead();
                    return;
                }
            }
        }
    }

    private static boolean affectedByAny(EntityLivingBase e, List<PotionEffect> effects) {
        for (PotionEffect effect : effects) {
            if (e.isPotionApplicable(effect)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ as an entity

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public void moveEntity(double x, double y, double z) {}

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        this.ticksExisted = tag.getInteger("Age");
        this.duration = tag.hasKey("Duration") ? tag.getInteger("Duration") : -1;
        this.waitTime = tag.hasKey("WaitTime") ? tag.getInteger("WaitTime") : 20;
        this.reapplicationDelay = tag.hasKey("ReapplicationDelay") ? tag.getInteger("ReapplicationDelay") : 20;
        this.durationOnUse = tag.getInteger("DurationOnUse");
        this.radiusOnUse = tag.getFloat("RadiusOnUse");
        this.radiusPerTick = tag.getFloat("RadiusPerTick");
        setRadius(tag.hasKey("Radius") ? tag.getFloat("Radius") : 3.0F);
        int[] id = tag.getIntArray("Owner");
        this.ownerId = id.length == 4
            ? new UUID((long) id[0] << 32 | id[1] & 0xFFFFFFFFL, (long) id[2] << 32 | id[3] & 0xFFFFFFFFL)
            : null;
        this.ownerDragon = tag.getBoolean(FutureOld.MOD_ID + ":OwnerDragon");
        this.customParticle = tag.hasKey("custom_particle");
        NBTTagCompound contents = tag.getCompoundTag("potion_contents");
        this.potion = contents.getInteger(FutureOld.MOD_ID + ":potion");
        this.customEffects.clear();
        NBTTagList list = contents.getTagList("custom_effects", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            PotionEffect e = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
            if (e != null) {
                this.customEffects.add(e);
            }
        }
        this.potionDurationScale = tag.hasKey("potion_duration_scale") ? tag.getFloat("potion_duration_scale") : 1.0F;
        updateParticle();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("Age", this.ticksExisted);
        tag.setInteger("Duration", this.duration);
        tag.setInteger("WaitTime", this.waitTime);
        tag.setInteger("ReapplicationDelay", this.reapplicationDelay);
        tag.setInteger("DurationOnUse", this.durationOnUse);
        tag.setFloat("RadiusOnUse", this.radiusOnUse);
        tag.setFloat("RadiusPerTick", this.radiusPerTick);
        tag.setFloat("Radius", getRadius());
        if (this.customParticle) {
            NBTTagCompound p = new NBTTagCompound();
            p.setString("type", "minecraft:dragon_breath");
            p.setFloat("power", 1.0F);
            tag.setTag("custom_particle", p);
        }
        if (this.ownerId != null) {
            long m = this.ownerId.getMostSignificantBits();
            long l = this.ownerId.getLeastSignificantBits();
            tag.setIntArray("Owner", new int[] { (int) (m >> 32), (int) m, (int) (l >> 32), (int) l });
        }
        tag.setBoolean(FutureOld.MOD_ID + ":OwnerDragon", this.ownerDragon);
        if (this.potion != 0 || !this.customEffects.isEmpty()) {
            NBTTagCompound contents = new NBTTagCompound();
            contents.setInteger(FutureOld.MOD_ID + ":potion", this.potion);
            NBTTagList list = new NBTTagList();
            for (PotionEffect e : this.customEffects) {
                list.appendTag(e.writeCustomPotionEffectToNBT(new NBTTagCompound()));
            }
            contents.setTag("custom_effects", list);
            tag.setTag("potion_contents", contents);
        }
        if (this.potionDurationScale != 1.0F) {
            tag.setFloat("potion_duration_scale", this.potionDurationScale);
        }
    }

}
