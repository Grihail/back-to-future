package com.futureold.entity;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.ISpecialArmor;

import com.futureold.item.FireResistant;
import com.futureold.item.ItemElytra;
import com.futureold.item.ItemModArmor;
import com.futureold.item.ItemModHorseArmor;

/** Armor by 26.3's formula with toughness, armor wear and scaled knockback resistance. */
public final class Armor {

    private Armor() {}

    /** Damage left after armor, with the weapon's armor effectiveness (Breach) applied. */
    public static float afterAbsorb(float damage, float armor, float toughness, DamageSource source) {
        float t = 2.0F + toughness / 4.0F;
        float real = MathHelper.clamp_float(armor - damage / t, armor * 0.2F, 20.0F);
        float fraction = real / 25.0F;
        ItemStack weapon = weaponItem(source);
        if (weapon != null) {
            fraction = MathHelper.clamp_float(fraction + com.futureold.item.Maces.armorEffectiveness(weapon), 0.0F, 1.0F);
        }
        return damage * (1.0F - fraction);
    }

    /** DamageSource.getWeaponItem: the main hand of a living direct attacker (a projectile's is never a mace's). */
    private static ItemStack weaponItem(DamageSource source) {
        net.minecraft.entity.Entity direct = source.getSourceOfDamage();
        return direct instanceof EntityLivingBase ? ((EntityLivingBase) direct).getHeldItem() : null;
    }

    /** ArmorMaterials' toughness of a piece (1.7.10's diamond armor included). */
    public static float toughness(ItemStack s) {
        if (s == null) {
            return 0.0F;
        }
        if (s.getItem() instanceof ItemModArmor) {
            return ((ItemModArmor) s.getItem()).toughness;
        }
        if (s.getItem() instanceof ItemArmor
            && ((ItemArmor) s.getItem()).getArmorMaterial() == ItemArmor.ArmorMaterial.DIAMOND) {
            return 2.0F;
        }
        return 0.0F;
    }

    public static float knockbackResistance(ItemStack s) {
        return s != null && s.getItem() instanceof ItemModArmor ? ((ItemModArmor) s.getItem()).knockbackResistance
            : 0.0F;
    }

    /** The armor toughness attribute: what is worn (a horse: its armor). */
    public static float toughness(EntityLivingBase e) {
        float t = 0.0F;
        for (int slot = 1; slot <= 4; slot++) {
            t += toughness(e.getEquipmentInSlot(slot));
        }
        if (e instanceof EntityHorse) {
            t += ItemModHorseArmor.toughness(((EntityHorse) e).func_110241_cb());
        }
        if (e instanceof EntityModNautilus) {
            t += ((EntityModNautilus) e).bodyToughness();
        }
        return t;
    }

    /** The knockback resistance attribute with what is worn. */
    public static double knockbackResistance(EntityLivingBase e) {
        double r = e.getEntityAttribute(SharedMonsterAttributes.knockbackResistance)
            .getAttributeValue();
        for (int slot = 1; slot <= 4; slot++) {
            r += knockbackResistance(e.getEquipmentInSlot(slot));
        }
        if (e instanceof EntityHorse) {
            r += ItemModHorseArmor.knockbackResistance(((EntityHorse) e).func_110241_cb());
        }
        if (e instanceof EntityModNautilus) {
            r += ((EntityModNautilus) e).bodyKnockbackResistance();
        }
        return r;
    }

    /** Knockback scaled by knockback resistance, pushing away from (x, z) and up. */
    public static void knockback(EntityLivingBase self, double power, double x, double z) {
        power *= 1.0D - knockbackResistance(self);
        if (power <= 0.0D) {
            return;
        }
        while (x * x + z * z < 1.0E-5D) {
            x = (self.getRNG()
                .nextDouble()
                - self.getRNG()
                    .nextDouble())
                * 0.01D;
            z = (self.getRNG()
                .nextDouble()
                - self.getRNG()
                    .nextDouble())
                * 0.01D;
        }
        self.isAirBorne = true;
        double length = Math.sqrt(x * x + z * z);
        self.motionX = self.motionX / 2.0D - x / length * power;
        self.motionY = Math.min(0.4000000059604645D, self.motionY / 2.0D + power);
        self.motionZ = self.motionZ / 2.0D - z / length * power;
    }

    /** Whether a player wears another mod's ISpecialArmor (then Forge's ApplyArmor is kept). */
    public static boolean foreign(ItemStack[] armor) {
        for (ItemStack s : armor) {
            if (s != null && s.getItem() instanceof ISpecialArmor && !(s.getItem() instanceof ItemElytra)) {
                return true;
            }
        }
        return false;
    }

    /** A player's damage after the armor of its inventory (Forge's ApplyArmor). */
    public static float absorb(EntityLivingBase e, ItemStack[] armor, DamageSource source, float damage) {
        if (source.isUnblockable()) {
            return damage;
        }
        float points = 0.0F, toughness = 0.0F;
        for (int i = 0; i < armor.length; i++) {
            ItemStack s = armor[i];
            if (s == null) {
                continue;
            }
            if (s.getItem() instanceof ISpecialArmor) {
                points += ((ISpecialArmor) s.getItem())
                    .getArmorDisplay(e instanceof EntityPlayer ? (EntityPlayer) e : null, s, i);
            } else if (s.getItem() instanceof ItemArmor) {
                points += ((ItemArmor) s.getItem()).damageReduceAmount;
            }
            toughness += toughness(s);
        }
        hurt(e, armor, source, damage);
        return afterAbsorb(damage, points, toughness, source);
    }

    /** A mob's damage after its armor (applyArmorCalculations: its armor value, a zombie's natural one too). */
    public static float absorbMob(EntityLivingBase e, DamageSource source, float damage) {
        if (source.isUnblockable()) {
            return damage;
        }
        if (e instanceof EntityLiving) {
            ItemStack[] worn = new ItemStack[4];
            for (int i = 0; i < 4; i++) {
                worn[i] = e.getEquipmentInSlot(i + 1);
            }
            hurt(e, worn, source, damage);
            for (int i = 0; i < 4; i++) {
                if (worn[i] != e.getEquipmentInSlot(i + 1)) {
                    e.setCurrentItemOrArmor(i + 1, worn[i]);
                }
            }
        }
        return afterAbsorb(damage, e.getTotalArmorValue(), toughness(e), source);
    }

    /** LivingEntity.doHurtEquipment: a broken piece leaves its slot (null in the array). */
    private static void hurt(EntityLivingBase e, ItemStack[] armor, DamageSource source, float damage) {
        if (damage <= 0.0F) {
            return;
        }
        int wear = (int) Math.max(1.0F, damage / 4.0F);
        for (int i = 0; i < armor.length; i++) {
            ItemStack s = armor[i];
            // Equippable.damageOnHurt: armor, not the elytra (nor another mod's special armor)
            if (s == null || !(s.getItem() instanceof ItemArmor)
                || s.getItem() instanceof ISpecialArmor
                || !FireResistant.hurtBy(s, source)) {
                continue;
            }
            s.damageItem(wear, e);
            if (s.stackSize <= 0) {
                armor[i] = null;
            }
        }
    }
}
