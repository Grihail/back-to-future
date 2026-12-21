package com.futureold.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.entity.monster.EntityGhast;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.projectile.EntityLargeFireball;
import net.minecraft.init.Items;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

import com.futureold.FutureOld;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Music discs 1.7.10 lacks, played by the vanilla jukebox; also added to some vanilla chests and mob drops. */
public class ItemModRecord extends ItemRecord {

    public static final class Song {

        public int comparator;
        public float length;
        public boolean rare;
    }

    private static Map<String, Song> songs;

    static Map<String, Song> songs() {
        if (songs == null) {
            try (InputStream in = ItemModRecord.class.getResourceAsStream("/assets/futureold/discs.json")) {
                songs = new Gson()
                    .fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<Map<String, Song>>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("discs.json", e);
                songs = Collections.emptyMap();
            }
        }
        return songs;
    }

    /** A song by its name (26.4's JukeboxSongs: 1.7.10's discs too), or null. */
    public static Song song(String name) {
        return songs().get(name);
    }

    /** The songs' lengths of other mods' discs, in seconds, by their names, damage and tag. */
    private static final Map<String, Float> OTHER_LENGTHS = new HashMap<>();
    /** Of another mod's disc whose sound file is not found: about 26.4's discs' mean. */
    private static final float UNKNOWN_LENGTH = 180.0F;

    /** Song length in seconds: from discs.json, or from the sound file for other mods' discs. */
    public static float length(ItemStack stack) {
        ItemRecord disc = (ItemRecord) stack.getItem();
        Song song = song(disc.recordName);
        if (song != null) {
            return song.length;
        }
        String key = disc.recordName + '/' + stack.getItemDamage() + '/' + stack.getTagCompound();
        Float length = OTHER_LENGTHS.get(key);
        if (length == null) {
            ResourceLocation sound = sound(stack, disc);
            length = sound == null ? 0.0F : OggLength.ofSound(sound);
            if (length <= 0.0F) {
                FutureOld.LOGGER.warn("No length of the music disc {} ({}): {} s taken", key, sound, UNKNOWN_LENGTH);
                length = UNKNOWN_LENGTH;
            }
            OTHER_LENGTHS.put(key, length);
        }
        return length;
    }

    /** Sound of another mod's disc, via GTNHLib's provider if present, else Forge's getRecordResource. */
    private static ResourceLocation sound(ItemStack stack, ItemRecord disc) {
        try {
            Object sound = disc.getClass()
                .getMethod("getMusicRecordResource", ItemStack.class)
                .invoke(disc, stack);
            if (sound instanceof ResourceLocation) {
                return (ResourceLocation) sound;
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            // a plain disc
        }
        return disc.getRecordResource("records." + disc.recordName);
    }

    /** JukeboxSong.comparatorOutput. */
    public final int comparatorOutput;
    private final boolean rare;

    /** The disc of a song (its name after music_disc_). */
    public ItemModRecord(String name) {
        super(name);
        Song song = songs().get(name);
        this.comparatorOutput = song == null ? 0 : song.comparator;
        this.rare = song != null && song.rare;
    }

    @Override
    public ResourceLocation getRecordResource(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "music_disc." + this.recordName);
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return this.rare ? EnumRarity.rare : EnumRarity.uncommon;
    }

    /** The mod's disc of a song, or null. */
    public static ItemStack disc(String name) {
        return ModItems.stack("music_disc_" + name, 1);
    }

    /** The mobs' discs (26.4's loot tables entities/ghast and entities/zombie). */
    public static final class Drops {

        @SubscribeEvent
        public void onDrops(LivingDropsEvent event) {
            if (event.entityLiving.worldObj.isRemote || !event.recentlyHit) {
                return;
            }
            String name = null;
            if (event.entityLiving instanceof EntityGhast && event.source.isProjectile()
                && event.source.getSourceOfDamage() instanceof EntityLargeFireball) {
                // Killed by a player with a fireball (its own, sent back)
                name = "tears";
            } else if (event.entityLiving instanceof EntityZombie && event.entityLiving.isChild()
                && event.entityLiving.ridingEntity instanceof EntityChicken) {
                    // A chicken jockey
                    name = "lava_chicken";
                }
            ItemStack disc = name == null ? null : disc(name);
            if (disc != null) {
                event.entityLiving.entityDropItem(disc, 0.0F);
            }
        }
    }

    /** Adds Otherside and Bounce discs to vanilla dungeon, stronghold and mineshaft chests. */
    public static void addLoot() {
        add(ChestGenHooks.DUNGEON_CHEST, "otherside", Items.record_13, 2.0F / 15.0F);
        add(ChestGenHooks.STRONGHOLD_CORRIDOR, "otherside", Items.golden_apple, 1.0F);
        add(ChestGenHooks.MINESHAFT_CORRIDOR, "bounce", Item.getItemFromBlock(net.minecraft.init.Blocks.rail), 0.5F);
    }

    private static void add(String chest, String disc, Item anchor, float ratio) {
        ItemStack stack = disc(disc);
        if (stack == null) {
            return;
        }
        WeightedRandomChestContent[] table = ChestGenHooks.getInfo(chest)
            .getItems(new Random());
        for (WeightedRandomChestContent w : table) {
            if (w.theItemId != null && w.theItemId.getItem() == anchor) {
                ChestGenHooks.addItem(
                    chest,
                    new WeightedRandomChestContent(stack, 1, 1, Math.max(1, Math.round(w.itemWeight * ratio))));
                return;
            }
        }
    }

    /** The discs' names, for the registry. */
    public static List<String> names() {
        return new java.util.ArrayList<>(songs().keySet());
    }
}
