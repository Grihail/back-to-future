package com.futureold.entity;

import java.util.Random;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityLivingData;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.common.registry.EntityRegistry;

/** Husk: desert zombie that doesn't burn, causes hunger, may ride a camel husk. */
public class EntityHusk extends EntityModZombie {

    private DamageSource deathSource;

    public EntityHusk(World world) {
        super(world);
    }

    /** 26.3's client tracking range: 8 chunks. */
    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityHusk.class, "husk", 34, mod, 128, 3, true);
    }

    @Override
    protected float babyEyeHeight() {
        return 0.825F;
    }

    @Override
    protected EntityModZombie createSameKind() {
        return new EntityHusk(this.worldObj);
    }

    /** convertsToWhenDrowning: a zombie. */
    @Override
    protected EntityLiving createDrowned() {
        return new EntityZombie(this.worldObj);
    }

    /** 26.4's convertsToWhenFreezing: a zombie too. */
    @Override
    protected EntityLiving createFrozen() {
        return new EntityZombie(this.worldObj);
    }

    /** 26.4's getFreezingConversionSound: level event 1041 as well. */
    @Override
    protected void playFreezingConversionSound() {
        playConversionSound();
    }

    /** Level event 1041: the husk's conversion sound (volume 2, pitch 0.8 to 1.2). */
    @Override
    protected void playConversionSound() {
        this.worldObj.playSoundEffect(
            this.posX,
            this.posY,
            this.posZ,
            FutureOld.MOD_ID + ":entity.husk.converted_to_zombie",
            2.0F,
            (this.rand.nextFloat() - this.rand.nextFloat()) * 0.2F + 1.0F);
    }

    /** doHurtTarget: a barehanded hit gives hunger for 140 ticks per point of regional difficulty. */
    @Override
    public boolean attackEntityAsMob(Entity target) {
        boolean result = super.attackEntityAsMob(target);
        if (result && getHeldItem() == null && target instanceof EntityLivingBase) {
            float difficulty = Monsters.effectiveDifficulty(this.worldObj, this.posX, this.posZ);
            ((EntityLivingBase) target).addPotionEffect(new PotionEffect(Potion.hunger.id, 140 * (int) difficulty));
        }
        return result;
    }

    /** Husk.HuskGroupData: whether the pack tried its camel husk (any not natural has). */
    public static class HuskGroupData extends GroupData {

        public boolean triedToSpawnCamelHusk;

        public HuskGroupData(GroupData groupData) {
            super(groupData.isBaby, groupData.canSpawnJockey);
        }
    }

    /** Spawn setup: loot pickup chance and sometimes a camel husk mount with a spear. */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData groupData) {
        groupData = super.onSpawnWithEgg(groupData);
        float difficultyModifier = Monsters.specialMultiplier(this.worldObj, this.posX, this.posZ);
        if (this.spawnReason != SpawnReason.CONVERSION) {
            setCanPickUpLoot(this.rand.nextFloat() < 0.55F * difficultyModifier);
        }
        if (groupData instanceof GroupData) {
            boolean tried = groupData instanceof HuskGroupData && ((HuskGroupData) groupData).triedToSpawnCamelHusk;
            HuskGroupData husk = new HuskGroupData((GroupData) groupData);
            husk.triedToSpawnCamelHusk = tried || !this.spawnedNaturally || this.spawnReason != SpawnReason.NATURAL;
            groupData = husk;
        }
        if (groupData instanceof HuskGroupData && !((HuskGroupData) groupData).triedToSpawnCamelHusk) {
            HuskGroupData huskGroupData = (HuskGroupData) groupData;
            double w = 1.7D / 2.0D;
            double x = Math.floor(this.posX) + 0.5D;
            double y = Math.floor(this.posY);
            double z = Math.floor(this.posZ) + 0.5D;
            net.minecraft.util.AxisAlignedBB box = net.minecraft.util.AxisAlignedBB
                .getBoundingBox(x - w, y, z - w, x + w, y + 2.375D, z + w);
            if (this.worldObj.func_147461_a(box)
                .isEmpty() && this.worldObj.checkNoEntityCollision(box)) {
                huskGroupData.triedToSpawnCamelHusk = true;
                if (this.rand.nextFloat() < 0.1F) {
                    setCurrentItemOrArmor(0, com.futureold.item.ModItems.stack("iron_spear", 1));
                    EntityCamelHusk camelHusk = new EntityCamelHusk(this.worldObj);
                    camelHusk.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
                    camelHusk.onSpawnWithEgg(null);
                    if (this.ridingEntity != null) {
                        mountEntity(null);
                    }
                    this.worldObj.spawnEntityInWorld(camelHusk);
                    camelHusk.addPassenger(this);
                    EntityParched parched = new EntityParched(this.worldObj);
                    parched.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, 0.0F);
                    parched.onSpawnWithEgg(null);
                    this.worldObj.spawnEntityInWorld(parched);
                    camelHusk.addPassenger(parched);
                }
            }
        }
        return groupData;
    }

    // ------------------------------------------------------------------ loot

    @Override
    public void onDeath(DamageSource source) {
        this.deathSource = source;
        super.onDeath(source);
    }

    /** loot_table/entities/husk: riding a camel husk, also 0 to 1 rabbit's foot (looting adding). */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        Random r = this.rand;
        int flesh = r.nextInt(3) + Math.round(looting * r.nextFloat());
        if (flesh > 0) {
            dropItem(Items.rotten_flesh, flesh);
        }
        if (this.ridingEntity instanceof EntityCamelHusk) {
            int feet = r.nextInt(2) + Math.round(looting * r.nextFloat());
            if (feet > 0) {
                entityDropItem(com.futureold.item.ModItems.stack("rabbit_foot", feet), 0.0F);
            }
        }
        float chance = looting > 0 ? 0.035F + 0.01F * (looting - 1) : 0.025F;
        if (recentlyHit && r.nextFloat() < chance) {
            int which = r.nextInt(3);
            Item item = which == 0 ? Items.iron_ingot : which == 1 ? Items.carrot : smeltsLoot() ? Items.baked_potato
                : Items.potato;
            entityDropItem(new ItemStack(item), 0.0F);
        }
    }

    /** furnace_smelt's condition: it is on fire, or the direct attacker's weapon has fire aspect (smelts_loot). */
    private boolean smeltsLoot() {
        if (isBurning()) {
            return true;
        }
        Entity direct = this.deathSource == null ? null : this.deathSource.getSourceOfDamage();
        return direct instanceof EntityLivingBase && EnchantmentHelper
            .getEnchantmentLevel(Enchantment.fireAspect.effectId, ((EntityLivingBase) direct).getHeldItem()) > 0;
    }

    /** The rare drop is the loot table's (dropFewItems). */
    @Override
    protected void dropRareDrop(int superRare) {}

    // ------------------------------------------------------------------ sounds

    @Override
    protected String getLivingSound() {
        return FutureOld.MOD_ID + ":entity.husk.ambient";
    }

    @Override
    protected String getHurtSound() {
        return FutureOld.MOD_ID + ":entity.husk.hurt";
    }

    @Override
    protected String getDeathSound() {
        return FutureOld.MOD_ID + ":entity.husk.death";
    }

    @Override
    protected String getStepSound() {
        return FutureOld.MOD_ID + ":entity.husk.step";
    }
}
