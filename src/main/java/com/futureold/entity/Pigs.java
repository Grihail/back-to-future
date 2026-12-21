package com.futureold.entity;

import net.minecraft.entity.passive.EntityPig;
import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;

/** 26.3 pig on vanilla's: biome variant, sound variant and baby size. */
public final class Pigs {

    /** PigVariants in the order of the mod (the temperate first: the default). */
    public static final String[] VARIANTS = { "temperate", "warm", "cold" };
    /** PigSoundVariants.SoundSet: the identifier and the sound events' name. */
    public static final String[] SOUND_VARIANTS = { "classic", "mini", "big" };
    private static final String[] SOUND_SETS = { "pig", "pig_mini", "pig_big" };
    /** The pig's watcher slots (1.7.10's saddle is 16): its variant, its sound variant. */
    public static final int DATA_VARIANT = 17;
    public static final int DATA_SOUND_VARIANT = 18;

    /** EntityTypes.PIG (1.7.10's own: 0.9 by 0.9, eyes at 0.765) and Pig.BABY_DIMENSIONS. */
    private static final float WIDTH = 0.9F;
    private static final float HEIGHT = 0.9F;
    private static final float BABY_SIZE = 0.45F;
    private static final float BABY_EYE_HEIGHT = 0.40625F;

    private Pigs() {}

    /** defineSynchedData: the temperate variant, the classic sounds. */
    public static void defineData(EntityPig p) {
        p.getDataWatcher()
            .addObject(DATA_VARIANT, (byte) 0);
        p.getDataWatcher()
            .addObject(DATA_SOUND_VARIANT, (byte) 0);
    }

    public static int variant(EntityPig p) {
        int v = p.getDataWatcher()
            .getWatchableObjectByte(DATA_VARIANT);
        return v >= 0 && v < VARIANTS.length ? v : 0;
    }

    public static void setVariant(EntityPig p, int variant) {
        p.getDataWatcher()
            .updateObject(DATA_VARIANT, (byte) variant);
    }

    public static int soundVariant(EntityPig p) {
        int v = p.getDataWatcher()
            .getWatchableObjectByte(DATA_SOUND_VARIANT);
        return v >= 0 && v < SOUND_VARIANTS.length ? v : 0;
    }

    private static void setSoundVariant(EntityPig p, int variant) {
        p.getDataWatcher()
            .updateObject(DATA_SOUND_VARIANT, (byte) variant);
    }

    /** Picks the biome variant and a random sound variant at spawn. */
    public static void finalizeSpawn(EntityPig p) {
        setVariant(p, TemperatureVariants.farmAnimalAt(p));
        setSoundVariant(p, p.getRNG()
            .nextInt(SOUND_VARIANTS.length));
    }

    /** getBreedOffspring: the variant of one parent or the other (its sounds the default classic ones). */
    public static void bred(EntityPig parent, Object partner, EntityPig baby) {
        int v = variant(parent);
        if (partner instanceof EntityPig && parent.getRNG()
            .nextBoolean()) {
            v = variant((EntityPig) partner);
        }
        setVariant(baby, v);
    }

    public static void write(EntityPig p, NBTTagCompound tag) {
        tag.setString("variant", "minecraft:" + VARIANTS[variant(p)]);
        tag.setString("sound_variant", "minecraft:" + SOUND_VARIANTS[soundVariant(p)]);
    }

    /** readAdditionalSaveData: what is not there stays (an old world's pigs are temperate and classic). */
    public static void read(EntityPig p, NBTTagCompound tag) {
        int v = indexOf(VARIANTS, tag.getString("variant"));
        if (v >= 0) {
            setVariant(p, v);
        }
        int s = indexOf(SOUND_VARIANTS, tag.getString("sound_variant"));
        if (s >= 0) {
            setSoundVariant(p, s);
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

    /** The sound of its set (PigSoundVariant: a piglet's are the baby pig's whatever its variant). */
    public static String sound(EntityPig p, String event) {
        String set = p.isChild() ? "baby_pig" : SOUND_SETS[soundVariant(p)];
        return FutureOld.MOD_ID + ":entity." + set + "." + event;
    }

    /** playStepSound: PIG_STEP for all adult sets, PIG_STEP_BABY for a piglet, at 0.15. */
    public static void step(EntityPig p) {
        p.playSound(FutureOld.MOD_ID + (p.isChild() ? ":entity.baby_pig.step" : ":entity.pig.step"), 0.15F, 1.0F);
    }

    /** playEatingSound (Animal.mobInteract, when fed into love): its set's eat sound. */
    public static void eat(EntityPig p) {
        p.playSound(
            sound(p, "eat"),
            1.0F,
            (p.getRNG()
                .nextFloat()
                - p.getRNG()
                    .nextFloat())
                * 0.2F + 1.0F);
    }

    /** getDefaultDimensions: EntityTypes.PIG's, a piglet's BABY_DIMENSIONS. */
    public static void resize(EntityPig p, boolean child) {
        EntityHoglin.resize(p, child ? BABY_SIZE : WIDTH, child ? BABY_SIZE : HEIGHT);
    }

    /** A piglet's eyes (BABY_DIMENSIONS); an adult's are 1.7.10's (0.85 of its height). */
    public static float eyeHeight(EntityPig p) {
        return p.isChild() ? BABY_EYE_HEIGHT : p.height * 0.85F;
    }
}
