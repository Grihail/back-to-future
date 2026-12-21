package com.futureold.entity;

import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.futureold.FutureOld;

/** Cow variants (warm, temperate, cold), sound variants, 26.3 sizes and adult-only milking on vanilla's cow. */
public final class Cows {

    /** CowVariants in the order of the mod (the temperate first: the default; TemperatureVariants' indices). */
    public static final String[] VARIANTS = { "temperate", "warm", "cold" };
    /** CowSoundVariants.SoundSet: the identifier and the sound events' name. */
    public static final String[] SOUND_VARIANTS = { "classic", "moody" };
    private static final String[] SOUND_SETS = { "cow", "cow_moody" };
    /** The cow's watcher slots (1.7.10's cow has none of its own): its variant, its sound variant. */
    public static final int DATA_VARIANT = 16;
    public static final int DATA_SOUND_VARIANT = 17;

    /** EntityTypes.COW and MOOSHROOM; Cow's and MushroomCow's BABY_DIMENSIONS. */
    private static final float WIDTH = 0.9F;
    private static final float HEIGHT = 1.4F;
    private static final float EYE_HEIGHT = 1.3F;
    private static final float BABY_WIDTH = 0.45F;
    private static final float BABY_HEIGHT = 0.7F;
    private static final float BABY_EYE_HEIGHT = 0.69F;

    private Cows() {}

    /** defineSynchedData: the temperate variant, the classic sounds. */
    public static void defineData(EntityCow c) {
        c.getDataWatcher()
            .addObject(DATA_VARIANT, (byte) 0);
        c.getDataWatcher()
            .addObject(DATA_SOUND_VARIANT, (byte) 0);
    }

    public static int variant(EntityCow c) {
        int v = c.getDataWatcher()
            .getWatchableObjectByte(DATA_VARIANT);
        return v >= 0 && v < VARIANTS.length ? v : 0;
    }

    public static void setVariant(EntityCow c, int variant) {
        c.getDataWatcher()
            .updateObject(DATA_VARIANT, (byte) variant);
    }

    /** A mooshroom's set is AbstractCow.getSoundSet's: the classic one. */
    public static int soundVariant(EntityCow c) {
        if (c instanceof EntityMooshroom) {
            return 0;
        }
        int v = c.getDataWatcher()
            .getWatchableObjectByte(DATA_SOUND_VARIANT);
        return v >= 0 && v < SOUND_VARIANTS.length ? v : 0;
    }

    private static void setSoundVariant(EntityCow c, int variant) {
        c.getDataWatcher()
            .updateObject(DATA_SOUND_VARIANT, (byte) variant);
    }

    /** Picks a spawning cow's variant from its biome and its sounds at random (not for mooshrooms). */
    public static void finalizeSpawn(EntityCow c) {
        if (c instanceof EntityMooshroom) {
            return;
        }
        setVariant(c, TemperatureVariants.farmAnimalAt(c));
        setSoundVariant(
            c,
            c.getRNG()
                .nextInt(SOUND_VARIANTS.length));
    }

    /** getBreedOffspring: the variant of one parent or the other (its sounds the default classic ones). */
    public static void bred(EntityCow parent, Object partner, EntityCow baby) {
        if (partner instanceof EntityCow && !(partner instanceof EntityMooshroom)) {
            setVariant(
                baby,
                parent.getRNG()
                    .nextBoolean() ? variant(parent) : variant((EntityCow) partner));
        }
    }

    public static void write(EntityCow c, NBTTagCompound tag) {
        tag.setString("variant", "minecraft:" + VARIANTS[variant(c)]);
        tag.setString("sound_variant", "minecraft:" + SOUND_VARIANTS[soundVariant(c)]);
    }

    /** readAdditionalSaveData: what is not there stays (an old world's cows are temperate and classic). */
    public static void read(EntityCow c, NBTTagCompound tag) {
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

    /** The sound of its set (CowSoundVariant: ambient, hurt, death, step). */
    public static String sound(EntityCow c, String event) {
        return FutureOld.MOD_ID + ":entity." + SOUND_SETS[soundVariant(c)] + "." + event;
    }

    /** playStepSound: its set's step sound at 0.15. */
    public static void step(EntityCow c) {
        c.playSound(sound(c, "step"), 0.15F, 1.0F);
    }

    /** Milks an adult cow with its sound; a calf gives none. Returns whether it took the bucket. */
    public static boolean milk(EntityCow c, EntityPlayer player, ItemStack held) {
        if (c.isChild()) {
            return false;
        }
        String sound = FutureOld.MOD_ID + ":entity.cow.milk";
        if (c.worldObj.isRemote) {
            player.playSound(sound, 1.0F, 1.0F);
        } else {
            c.worldObj.playSoundToNearExcept(player, sound, 1.0F, 1.0F);
        }
        fill(player, held, new ItemStack(Items.milk_bucket), true);
        return true;
    }

    /** ItemUtils.createFilledResult: one of the held stack becomes the result. */
    static void fill(EntityPlayer player, ItemStack held, ItemStack result, boolean limitCreativeStackSize) {
        boolean creative = player.capabilities.isCreativeMode;
        if (limitCreativeStackSize && creative) {
            if (!player.inventory.hasItemStack(result)) {
                player.inventory.addItemStackToInventory(result);
            }
            return;
        }
        if (!creative && --held.stackSize <= 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, result);
        } else if (!player.inventory.addItemStackToInventory(result)) {
            player.dropPlayerItemWithRandomChoice(result, false);
        }
    }

    /** getDefaultDimensions: EntityTypes.COW's (MOOSHROOM's the same), a calf's BABY_DIMENSIONS. */
    public static void resize(EntityCow c, boolean child) {
        EntityHoglin.resize(c, child ? BABY_WIDTH : WIDTH, child ? BABY_HEIGHT : HEIGHT);
    }

    public static float eyeHeight(EntityCow c) {
        return c.isChild() ? BABY_EYE_HEIGHT : EYE_HEIGHT;
    }
}
