package com.futureold.entity;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;
import com.futureold.block.Vibrations;
import com.futureold.content.Refs;
import com.google.gson.Gson;

/** 26.3 chicken on vanilla's: variants, sound variants, colored eggs, food, size and loot. */
public final class Chickens {

    /** ChickenVariants in 26.3's order of the mod (the temperate first: the default). */
    public static final String[] VARIANTS = { "temperate", "warm", "cold" };
    /** ChickenSoundVariants.SoundSet. */
    public static final String[] SOUND_VARIANTS = { "classic", "picky" };
    /** The chicken's watcher slots: its variant, its sound variant. */
    public static final int DATA_VARIANT = 16;
    public static final int DATA_SOUND_VARIANT = 17;
    /** The thrown egg's watcher slot: the variant of its chicks (its item's CHICKEN_VARIANT component). */
    public static final int DATA_EGG_VARIANT = 16;

    /** EntityTypes.CHICKEN and Chicken.BABY_DIMENSIONS. */
    private static final float WIDTH = 0.4F;
    private static final float HEIGHT = 0.7F;
    private static final float EYE_HEIGHT = 0.644F;
    private static final float BABY_WIDTH = 0.3F;
    private static final float BABY_HEIGHT = 0.4F;
    private static final float BABY_EYE_HEIGHT = 0.28125F;

    private Chickens() {}

    /** chickens.json: chicken_food, the variants' eggs. */
    public static final class Data {

        public List<String> food = Collections.emptyList();
        public List<String> eggs = Collections.emptyList();
    }

    private static Data data;

    public static Data data() {
        if (data == null) {
            try (InputStream in = Chickens.class.getResourceAsStream("/assets/futureold/chickens.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("chickens.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** isFood as a test (TemptAny). */
    public static final java.util.function.Predicate<ItemStack> FOOD = Chickens::isFood;

    /** chicken_food: the seeds (wheat, melon, pumpkin, beetroot, torchflower), the pitcher pod. */
    public static boolean isFood(ItemStack stack) {
        return Refs.matchesAny(data().food, stack);
    }

    // ------------------------------------------------------------------ the variants

    /** defineSynchedData: the temperate variant, the classic sounds. */
    public static void defineData(EntityChicken c) {
        c.getDataWatcher()
            .addObject(DATA_VARIANT, (byte) 0);
        c.getDataWatcher()
            .addObject(DATA_SOUND_VARIANT, (byte) 0);
    }

    public static int variant(EntityChicken c) {
        int v = c.getDataWatcher()
            .getWatchableObjectByte(DATA_VARIANT);
        return v >= 0 && v < VARIANTS.length ? v : 0;
    }

    public static void setVariant(EntityChicken c, int variant) {
        c.getDataWatcher()
            .updateObject(DATA_VARIANT, (byte) variant);
    }

    public static boolean isPicky(EntityChicken c) {
        return c.getDataWatcher()
            .getWatchableObjectByte(DATA_SOUND_VARIANT) == 1;
    }

    private static void setSoundVariant(EntityChicken c, int variant) {
        c.getDataWatcher()
            .updateObject(DATA_SOUND_VARIANT, (byte) variant);
    }

    /** Picks the variant by biome and the sound variant at random on spawn. */
    public static void finalizeSpawn(EntityChicken c) {
        setVariant(c, TemperatureVariants.farmAnimalAt(c));
        setSoundVariant(c, c.getRNG().nextInt(SOUND_VARIANTS.length));
    }

    /** getBreedOffspring: the variant of one parent or the other (its sounds the default classic ones). */
    public static void bred(EntityChicken parent, Object partner, EntityChicken baby) {
        int v = variant(parent);
        if (partner instanceof EntityChicken && parent.getRNG()
            .nextBoolean()) {
            v = variant((EntityChicken) partner);
        }
        setVariant(baby, v);
    }

    public static void write(EntityChicken c, int eggTime, NBTTagCompound tag) {
        tag.setInteger("EggLayTime", eggTime);
        tag.setString("variant", "minecraft:" + VARIANTS[variant(c)]);
        tag.setString("sound_variant", "minecraft:" + SOUND_VARIANTS[isPicky(c) ? 1 : 0]);
    }

    /** readAdditionalSaveData: what is not there stays (an old world's chickens are temperate and classic). */
    public static void read(EntityChicken c, NBTTagCompound tag) {
        int v = indexOf(VARIANTS, tag.getString("variant"));
        if (v >= 0) {
            setVariant(c, v);
        }
        int s = indexOf(SOUND_VARIANTS, tag.getString("sound_variant"));
        if (s >= 0) {
            setSoundVariant(c, s);
        }
    }

    private static int indexOf(String[] names, String id) {
        String name = id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ the eggs

    /** gameplay/chicken_lay: the egg of a variant (an egg, a brown egg, a blue egg). */
    public static ItemStack egg(int variant) {
        List<String> eggs = data().eggs;
        ItemStack s = variant >= 0 && variant < eggs.size() ? Refs.stack(eggs.get(variant), 1) : null;
        return s != null ? s : new ItemStack(Items.egg);
    }

    /** The CHICKEN_VARIANT of an egg item: the variant whose egg it is (any other item: temperate). */
    public static int variantOfEgg(ItemStack stack) {
        List<String> eggs = data().eggs;
        for (int v = 1; v < eggs.size(); v++) {
            if (Refs.matchesAny(Collections.singletonList(eggs.get(v)), stack)) {
                return v;
            }
        }
        return 0;
    }

    /** aiStep's laying: the egg of its variant, entity.chicken.egg, the entity_place vibration. */
    public static void layEgg(EntityChicken c) {
        c.entityDropItem(egg(variant(c)), 0.0F);
        c.playSound(
            FutureOld.MOD_ID + ":entity.chicken.egg",
            1.0F,
            (c.getRNG()
                .nextFloat()
                - c.getRNG()
                    .nextFloat())
                * 0.2F + 1.0F);
        Vibrations.emit(c.worldObj, c.posX, c.posY, c.posZ, 14, c);
    }

    public static int eggVariant(EntityEgg egg) {
        int v = egg.getDataWatcher()
            .getWatchableObjectByte(DATA_EGG_VARIANT);
        return v >= 0 && v < VARIANTS.length ? v : 0;
    }

    public static void setEggVariant(EntityEgg egg, int variant) {
        egg.getDataWatcher()
            .updateObject(DATA_EGG_VARIANT, (byte) variant);
    }

    // ------------------------------------------------------------------ the rest of 26.3's chicken

    /** The sound of its set (ChickenSoundVariant: a baby's are the baby chicken's whatever its variant). */
    public static String sound(EntityChicken c, String event) {
        String set = c.isChild() ? "baby_chicken" : isPicky(c) ? "chicken_picky" : "chicken";
        return FutureOld.MOD_ID + ":entity." + set + "." + event;
    }

    /** playStepSound: its set's step_sound (entity.chicken_picky.step for the picky), at 0.15. */
    public static void step(EntityChicken c) {
        c.playSound(sound(c, "step"), 0.15F, 1.0F);
    }

    /** getDefaultDimensions: EntityTypes.CHICKEN's, a baby's BABY_DIMENSIONS (not half of them). */
    public static void resize(EntityChicken c, boolean child) {
        EntityHoglin.resize(c, child ? BABY_WIDTH : WIDTH, child ? BABY_HEIGHT : HEIGHT);
    }

    public static float eyeHeight(EntityChicken c) {
        return c.isChild() ? BABY_EYE_HEIGHT : EYE_HEIGHT;
    }

    /** Drops 0-2 feathers and a raw or cooked chicken, plus looting. */
    public static void dropLoot(EntityChicken c, int looting) {
        int feathers = c.getRNG()
            .nextInt(3) + Math.round(
                looting * c.getRNG()
                    .nextFloat());
        if (feathers > 0) {
            c.entityDropItem(new ItemStack(Items.feather, feathers), 0.0F);
        }
        int meat = 1 + Math.round(
            looting * c.getRNG()
                .nextFloat());
        c.entityDropItem(new ItemStack(c.isBurning() ? Items.cooked_chicken : Items.chicken, meat), 0.0F);
    }
}
