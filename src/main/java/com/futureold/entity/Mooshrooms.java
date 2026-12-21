package com.futureold.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.item.ItemSuspiciousStew;
import com.futureold.item.ModItems;

/** Mooshroom: red or brown, lightning swaps the color, brown ones fed a flower give suspicious stew. */
public final class Mooshrooms {

    /** MushroomCow.Variant by id. */
    public static final String[] VARIANTS = { "red", "brown" };
    public static final int RED = 0;
    public static final int BROWN = 1;
    /** MushroomCow.DATA_TYPE (the cow's slots are 16 and 17, entity/Cows). */
    public static final int DATA_TYPE = 18;
    /** MushroomCow.MUTATE_CHANCE. */
    private static final int MUTATE_CHANCE = 1024;

    /** What the mixin keeps of the mooshroom: its stew effects, the last bolt that struck it. */
    public interface Mooshroom {

        List<Spec.StewEffect> futureold$stewEffects();

        void futureold$setStewEffects(List<Spec.StewEffect> effects);

        UUID futureold$lastBolt();

        void futureold$setLastBolt(UUID bolt);
    }

    private Mooshrooms() {}

    public static void defineData(EntityMooshroom m) {
        m.getDataWatcher()
            .addObject(DATA_TYPE, (byte) RED);
    }

    public static int variant(EntityMooshroom m) {
        // ByIdMap.continuous, OutOfBoundsStrategy.CLAMP
        int v = m.getDataWatcher()
            .getWatchableObjectByte(DATA_TYPE);
        return v <= RED ? RED : BROWN;
    }

    public static void setVariant(EntityMooshroom m, int variant) {
        m.getDataWatcher()
            .updateObject(DATA_TYPE, (byte) variant);
    }

    /** thunderHit: the other variant, once a bolt (1.7.10's bolt strikes for several ticks), no fire nor harm. */
    public static void thunderHit(EntityMooshroom m, EntityLightningBolt bolt) {
        if (m.worldObj.isRemote) {
            return;
        }
        Mooshroom self = (Mooshroom) m;
        UUID id = bolt.getUniqueID();
        if (!id.equals(self.futureold$lastBolt())) {
            setVariant(m, variant(m) == RED ? BROWN : RED);
            self.futureold$setLastBolt(id);
            m.playSound(FutureOld.MOD_ID + ":entity.mooshroom.convert", 2.0F, 1.0F);
        }
    }

    /** getOffspringVariant: of two alike, the other one time in MUTATE_CHANCE, else either parent's. */
    public static void bred(EntityMooshroom parent, Object partner, EntityMooshroom baby) {
        int variant = variant(parent);
        int mate = partner instanceof EntityMooshroom ? variant((EntityMooshroom) partner) : variant;
        int v;
        if (variant == mate && parent.getRNG()
            .nextInt(MUTATE_CHANCE) == 0) {
            v = variant == BROWN ? RED : BROWN;
        } else {
            v = parent.getRNG()
                .nextBoolean() ? variant : mate;
        }
        setVariant(baby, v);
    }

    /** A bowl milks an adult, a flower feeds a brown one; returns true if handled. */
    public static boolean interact(EntityMooshroom m, EntityPlayer player) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || m.isChild()) {
            return false;
        }
        Mooshroom self = (Mooshroom) m;
        if (held.getItem() == Items.bowl) {
            List<Spec.StewEffect> effects = self.futureold$stewEffects();
            ItemStack stew = effects != null ? ModItems.stack("suspicious_stew", 1) : null;
            if (stew != null) {
                ItemSuspiciousStew.setEffects(stew, effects);
                if (!m.worldObj.isRemote) {
                    self.futureold$setStewEffects(null);
                }
            } else {
                stew = new ItemStack(Items.mushroom_stew);
            }
            Cows.fill(player, held, stew, false);
            if (!m.worldObj.isRemote) {
                m.playSound(
                    FutureOld.MOD_ID + (effects != null && stew.getItem() != Items.mushroom_stew
                        ? ":entity.mooshroom.suspicious_milk"
                        : ":entity.mooshroom.milk"),
                    1.0F,
                    1.0F);
            }
            return true;
        }
        if (variant(m) != BROWN) {
            return false;
        }
        List<Spec.StewEffect> fed = effectsOf(held);
        if (fed == null) {
            return false;
        }
        if (m.worldObj.isRemote) {
            return true;
        }
        if (self.futureold$stewEffects() != null) {
            particles(m, "smoke", 2);
        } else {
            if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            // SpellParticleOption EFFECT, white: 1.7.10's spell
            particles(m, "spell", 4);
            self.futureold$setStewEffects(fed);
            m.playSound(FutureOld.MOD_ID + ":entity.mooshroom.eat", 2.0F, 1.0F);
        }
        return true;
    }

    /** Spawns particles at the mooshroom's middle, one packet each. */
    private static void particles(EntityMooshroom m, String name, int count) {
        if (!(m.worldObj instanceof WorldServer)) {
            return;
        }
        double y = m.boundingBox.minY + m.height * 0.5D;
        for (int i = 0; i < count; i++) {
            double dx = m.getRNG()
                .nextDouble() * 0.5D;
            double dz = m.getRNG()
                .nextDouble() * 0.5D;
            double vy = 0.2D * m.getRNG()
                .nextDouble();
            ((WorldServer) m.worldObj).func_147487_a(name, m.posX + dx, y, m.posZ + dz, 0, 0.0D, vy, 0.0D, 1.0D);
        }
    }

    /** SuspiciousEffectHolder.tryGet: a flower's effects (its suspicious stew recipe's), else null. */
    private static List<Spec.StewEffect> effectsOf(ItemStack stack) {
        for (Holder h : holders()) {
            if (h.item == stack.getItem() && h.meta == stack.getItemDamage()) {
                return h.effects;
            }
        }
        return null;
    }

    private static final class Holder {

        Item item;
        int meta;
        List<Spec.StewEffect> effects;
    }

    private static List<Holder> holders;

    /** The flowers of recipes.json's suspicious stews: the ingredient that is neither the bowl nor a mushroom. */
    private static List<Holder> holders() {
        if (holders == null) {
            List<Holder> list = new ArrayList<>();
            for (Spec.Shapeless r : Spec.recipes().shapeless) {
                if (r.effects == null || !r.result.startsWith(FutureOld.MOD_ID + ":suspicious_stew:")) {
                    continue;
                }
                for (String ing : r.ingredients) {
                    if (ing.startsWith("ore:") || ing.startsWith("minecraft:bowl:")) {
                        continue;
                    }
                    ItemStack flower = Refs.stack(ing, 1);
                    if (flower != null) {
                        Holder h = new Holder();
                        h.item = flower.getItem();
                        h.meta = flower.getItemDamage();
                        h.effects = r.effects;
                        list.add(h);
                    }
                }
            }
            holders = list;
        }
        return holders;
    }

    /** shearing/mooshroom: a brown one's five brown mushrooms in place of 1.7.10's red ones. */
    public static void sheared(EntityMooshroom m, List<ItemStack> drops) {
        if (variant(m) != BROWN || drops == null) {
            return;
        }
        for (int i = 0; i < drops.size(); i++) {
            ItemStack d = drops.get(i);
            if (d != null && d.getItem() == Item.getItemFromBlock(Blocks.red_mushroom)) {
                drops.set(i, new ItemStack(Blocks.brown_mushroom, d.stackSize));
            }
        }
    }

    public static void write(EntityMooshroom m, NBTTagCompound tag) {
        tag.setString("Type", VARIANTS[variant(m)]);
        List<Spec.StewEffect> effects = ((Mooshroom) m).futureold$stewEffects();
        if (effects != null) {
            NBTTagList list = new NBTTagList();
            for (Spec.StewEffect e : effects) {
                NBTTagCompound t = new NBTTagCompound();
                t.setString("id", "minecraft:" + e.id);
                t.setInteger("duration", e.duration);
                list.appendTag(t);
            }
            tag.setTag("stew_effects", list);
        }
    }

    /** readAdditionalSaveData: Type or the default red; stew_effects or none. */
    public static void read(EntityMooshroom m, NBTTagCompound tag) {
        setVariant(m, "brown".equals(tag.getString("Type")) ? BROWN : RED);
        List<Spec.StewEffect> effects = null;
        if (tag.hasKey("stew_effects", 9)) {
            effects = new ArrayList<>();
            NBTTagList list = tag.getTagList("stew_effects", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                Spec.StewEffect e = new Spec.StewEffect();
                String id = t.getString("id");
                e.id = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
                e.duration = t.hasKey("duration") ? t.getInteger("duration") : 160;
                effects.add(e);
            }
        }
        ((Mooshroom) m).futureold$setStewEffects(effects);
    }
}
