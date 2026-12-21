package com.futureold.entity;

import java.util.Random;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntitySmallFireball;
import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.TrialSpawner;
import com.futureold.block.Vibrations;
import com.futureold.item.ItemWindCharge;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Ominous item spawner: hangs an item over a target for a few seconds, then drops or shoots it down. */
public class EntityOminousItemSpawner extends Entity {

    private static final int DATA_ITEM = 10;
    private static final int SPAWN_ITEM_DELAY_MIN = 60;
    private static final int SPAWN_ITEM_DELAY_MAX = 120;
    public static final int TICKS_BEFORE_ABOUT_TO_SPAWN_SOUND = 36;

    private long spawnItemAfterTicks;

    public EntityOminousItemSpawner(World world) {
        super(world);
        this.noClip = true;
        setSize(0.25F, 0.25F);
    }

    /** OminousItemSpawner.create: dropping the item in 60 to 120 ticks. */
    public static EntityOminousItemSpawner create(World world, ItemStack item) {
        EntityOminousItemSpawner s = new EntityOminousItemSpawner(world);
        s.spawnItemAfterTicks = SPAWN_ITEM_DELAY_MIN
            + world.rand.nextInt(SPAWN_ITEM_DELAY_MAX - SPAWN_ITEM_DELAY_MIN + 1);
        s.setItem(item);
        return s;
    }

    /** 26.3's client tracking range 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityOminousItemSpawner.class, "ominous_item_spawner", 73, mod, 128, 3, false);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObjectByDataType(DATA_ITEM, 5);
    }

    public ItemStack getItem() {
        return this.dataWatcher.getWatchableObjectItemStack(DATA_ITEM);
    }

    private void setItem(ItemStack stack) {
        this.dataWatcher.updateObject(DATA_ITEM, stack);
        this.dataWatcher.setObjectWatched(DATA_ITEM);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.worldObj.isRemote) {
            if (this.worldObj.getTotalWorldTime() % 5L == 0L) {
                addParticles();
            }
            return;
        }
        if (this.ticksExisted == this.spawnItemAfterTicks - TICKS_BEFORE_ABOUT_TO_SPAWN_SOUND) {
            this.worldObj.playSoundEffect(
                MathHelper.floor_double(this.posX) + 0.5D,
                MathHelper.floor_double(this.posY) + 0.5D,
                MathHelper.floor_double(this.posZ) + 0.5D,
                FutureOld.MOD_ID + ":block.trial_spawner.about_to_spawn_item",
                1.0F,
                1.0F);
        }
        if (this.ticksExisted >= this.spawnItemAfterTicks) {
            spawnItem();
            setDead();
        }
    }

    private void spawnItem() {
        ItemStack item = getItem();
        if (item == null) {
            return;
        }
        Entity spawned = spawnProjectile(item);
        if (spawned == null) {
            spawned = new EntityItem(this.worldObj, this.posX, this.posY, this.posZ, item);
        }
        this.worldObj.spawnEntityInWorld(spawned);
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.posY);
        int bz = MathHelper.floor_double(this.posZ);
        this.worldObj.playAuxSFX(TrialSpawner.SPAWN_ITEM, bx, by, bz, TrialSpawner.FLAME_OMINOUS);
        Vibrations.emit(this.worldObj, this.posX, this.posY, this.posZ, 14, spawned);
        this.dataWatcher.updateObject(DATA_ITEM, null);
    }

    /** Shoots the item down as a dispenser would, or null if it is no projectile. */
    private Entity spawnProjectile(ItemStack item) {
        Random random = this.worldObj.rand;
        int bx = MathHelper.floor_double(this.posX);
        int by = MathHelper.floor_double(this.posY);
        int bz = MathHelper.floor_double(this.posZ);
        ItemStack one = item.copy();
        one.stackSize = 1;
        if (ModItems.is(item, "lingering_potion")) {
            Entity p = new EntityLingeringPotion(this.worldObj, this.posX, this.posY, this.posZ, one);
            ItemWindCharge.shoot(p, 0.0D, -1.0D, 0.0D, 1.1F * 1.25F, 6.0F * 0.5F);
            return p;
        }
        if (item.getItem() instanceof ItemPotion && ItemPotion.isSplash(item.getItemDamage())) {
            Entity p = new EntityPotion(this.worldObj, this.posX, this.posY, this.posZ, one);
            ItemWindCharge.shoot(p, 0.0D, -1.0D, 0.0D, 1.1F * 1.25F, 6.0F * 0.5F);
            return p;
        }
        if (item.getItem() == Items.arrow || ModItems.is(item, "tipped_arrow") || ModItems.is(item, "spectral_arrow")) {
            // ArrowItem.asProjectile: picked up as the item
            EntityArrow arrow = ModItems.is(item, "spectral_arrow")
                ? new EntitySpectralArrow(this.worldObj, this.posX, this.posY, this.posZ)
                : new EntityArrow(this.worldObj, this.posX, this.posY, this.posZ);
            arrow.canBePickedUp = 1;
            ((Arrows.Tippable) arrow).futureold$setPickup(one);
            ItemWindCharge.shoot(arrow, 0.0D, -1.0D, 0.0D, 1.1F, 6.0F);
            return arrow;
        }
        if (item.getItem() == Items.fire_charge) {
            // small fireball straight down with a little spread, played as the blaze's shot (event 1018)
            double dx = 0.11485D * (random.nextDouble() - random.nextDouble());
            double dy = -1.0D + 0.11485D * (random.nextDouble() - random.nextDouble());
            double dz = 0.11485D * (random.nextDouble() - random.nextDouble());
            EntitySmallFireball f = new EntitySmallFireball(this.worldObj, this.posX, this.posY, this.posZ, dx, dy, dz);
            f.setPosition(this.posX, this.posY, this.posZ);
            ItemWindCharge.shoot(f, 0.0D, -1.0D, 0.0D, 1.0F, 6.6666665F);
            this.worldObj.playAuxSFX(1009, bx, by, bz, 0);
            return f;
        }
        if (ModItems.is(item, "wind_charge")) {
            // WindChargeItem.asProjectile; event 1051, its throw
            double dx = 0.11485D * (random.nextDouble() - random.nextDouble());
            double dy = -1.0D + 0.11485D * (random.nextDouble() - random.nextDouble());
            double dz = 0.11485D * (random.nextDouble() - random.nextDouble());
            EntityWindCharge c = new EntityWindCharge(this.worldObj, this.posX, this.posY, this.posZ, dx, dy, dz);
            ItemWindCharge.shoot(c, 0.0D, -1.0D, 0.0D, 1.0F, 6.6666665F);
            this.worldObj.playSoundEffect(
                bx + 0.5D,
                by + 0.5D,
                bz + 0.5D,
                FutureOld.MOD_ID + ":entity.wind_charge.throw",
                0.5F,
                0.4F / (random.nextFloat() * 0.4F + 0.8F));
            return c;
        }
        return null;
    }

    /** addParticles: 1 to 3 ominous spawning particles flying into it from about it. */
    private void addParticles() {
        int count = 1 + this.rand.nextInt(3);
        for (int i = 0; i < count; i++) {
            double fx = this.posX + 0.4D * (this.rand.nextGaussian() - this.rand.nextGaussian());
            double fy = this.posY + 0.4D * (this.rand.nextGaussian() - this.rand.nextGaussian());
            double fz = this.posZ + 0.4D * (this.rand.nextGaussian() - this.rand.nextGaussian());
            FutureOld.proxy.trialParticle(
                this.worldObj,
                TrialSpawner.OMINOUS_SPAWNING,
                this.posX,
                this.posY,
                this.posZ,
                fx - this.posX,
                fy - this.posY,
                fz - this.posZ);
        }
    }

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
    public boolean doesEntityNotTriggerPressurePlate() {
        return true;
    }

    @Override
    public void moveEntity(double x, double y, double z) {}

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        ItemStack item = tag.hasKey("item", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null;
        this.dataWatcher.updateObject(DATA_ITEM, item);
        this.spawnItemAfterTicks = tag.getLong("spawn_item_after_ticks");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        ItemStack item = getItem();
        if (item != null) {
            tag.setTag("item", item.writeToNBT(new NBTTagCompound()));
        }
        tag.setLong("spawn_item_after_ticks", this.spawnItemAfterTicks);
    }
}
