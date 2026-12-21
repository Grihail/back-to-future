package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityNote;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.NoteBlockEvent;

import com.futureold.FutureOld;
import com.futureold.content.Refs;

/** 26.3's note block: instrument from the block below or a mob head above, plus vibrations. */
public final class NoteBlocks {

    /** NoteBlockInstrument.Type. */
    private static final int BASE_BLOCK = 0, MOB_HEAD = 1, CUSTOM = 2;

    /** NoteBlockInstrument in its order (the block event's id): name, sound, type. */
    private static final String[] NAMES = { "harp", "basedrum", "snare", "hat", "bass", "flute", "bell", "guitar",
        "chime", "xylophone", "iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling", "trumpet",
        "trumpet_exposed", "trumpet_oxidized", "trumpet_weathered", "zombie", "skeleton", "creeper", "dragon",
        "wither_skeleton", "piglin", "custom_head" };
    private static final int HARP = 0, BASEDRUM = 1, SNARE = 2, HAT = 3, BASS = 4;
    private static final int ZOMBIE = 20, SKELETON = 21, CREEPER = 22, WITHER_SKELETON = 24, CUSTOM_HEAD = 26;
    /** NOTE_VOLUME. */
    private static final float NOTE_VOLUME = 3.0F;

    private NoteBlocks() {}

    private static int type(int instrument) {
        return instrument >= CUSTOM_HEAD ? CUSTOM : instrument >= ZOMBIE ? MOB_HEAD : BASE_BLOCK;
    }

    /** isTunable. */
    private static boolean isTunable(int instrument) {
        return type(instrument) == BASE_BLOCK;
    }

    /** worksAboveNoteBlock. */
    private static boolean worksAboveNoteBlock(int instrument) {
        return type(instrument) != BASE_BLOCK;
    }

    /** Its sound event: the instrument's, a head's imitate one. */
    private static String sound(int instrument) {
        String name = NAMES[instrument];
        if (type(instrument) == MOB_HEAD) {
            return FutureOld.MOD_ID + ":block.note_block.imitate." + (name.equals("dragon") ? "ender_dragon" : name);
        }
        return FutureOld.MOD_ID + ":block.note_block." + name;
    }

    // ------------------------------------------------------------------ the blocks' instruments (note_blocks.json)

    public static final class Data {

        /** Instrument -> the blocks of it. */
        public Map<String, List<String>> instruments = Collections.emptyMap();
        /** noteblock_top_instruments: the heads' items. */
        public List<String> top_instruments = Collections.emptyList();
    }

    private static Data data;
    /** Block -> its instrument (an Integer), or for a block of variants its variant's (an int[] by index, -1 none). */
    private static Map<Block, Object> byBlock;

    public static Data data() {
        if (data == null) {
            try (InputStream in = NoteBlocks.class.getResourceAsStream("/assets/futureold/note_blocks.json")) {
                data = new com.google.gson.Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("note_blocks.json", e);
                data = new Data();
            }
        }
        return data;
    }

    private static Map<Block, Object> byBlock() {
        if (byBlock != null) {
            return byBlock;
        }
        Map<Block, Object> out = new HashMap<>();
        java.util.List<String> names = java.util.Arrays.asList(NAMES);
        for (Map.Entry<String, List<String>> e : data().instruments.entrySet()) {
            int instrument = names.indexOf(e.getKey());
            if (instrument < 0) {
                continue;
            }
            for (String ref : e.getValue()) {
                Block block = Refs.block(ref);
                if (block == null || block == Blocks.air || block == Blocks.skull) {
                    continue;
                }
                if (block instanceof ModBlocks.HasVariants) {
                    Object o = out.get(block);
                    int[] byIndex = o instanceof int[] ? (int[]) o : filled(new int[16]);
                    int i = Refs.meta(ref);
                    if (i >= 0 && i < byIndex.length) {
                        byIndex[i] = instrument;
                    }
                    out.put(block, byIndex);
                } else {
                    out.putIfAbsent(block, instrument);
                }
            }
        }
        byBlock = out;
        return out;
    }

    private static int[] filled(int[] a) {
        java.util.Arrays.fill(a, -1);
        return a;
    }

    /** Instrument of the block at this position: skull kind, then the table, then 1.7.10's material. */
    static int instrument(IBlockAccess world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.skull) {
            TileEntity te = world.getTileEntity(x, y, z);
            int kind = te instanceof TileEntitySkull ? ((TileEntitySkull) te).func_145904_a() : 0;
            switch (kind) {
                case 1:
                    return WITHER_SKELETON;
                case 2:
                    return ZOMBIE;
                case 3:
                    return CUSTOM_HEAD;
                case 4:
                    return CREEPER;
                default:
                    return SKELETON;
            }
        }
        Object o = byBlock().get(block);
        if (o instanceof Integer) {
            return (Integer) o;
        }
        if (o instanceof int[]) {
            int i = ((ModBlocks.HasVariants) block).variants()
                .index(world.getBlockMetadata(x, y, z));
            int[] byIndex = (int[]) o;
            return i >= 0 && i < byIndex.length && byIndex[i] >= 0 ? byIndex[i] : HARP;
        }
        Material m = block.getMaterial();
        return m == Material.rock ? BASEDRUM
            : m == Material.sand ? SNARE : m == Material.glass ? HAT : m == Material.wood ? BASS : HARP;
    }

    /** setInstrument: a head over it gives its own, else the block under it (a head there: the harp). */
    static int instrumentOf(World world, int x, int y, int z) {
        int above = instrument(world, x, y + 1, z);
        if (worksAboveNoteBlock(above)) {
            return above;
        }
        int below = instrument(world, x, y - 1, z);
        return worksAboveNoteBlock(below) ? HARP : below;
    }

    /** useItemOn: a head (noteblock_top_instruments) on its top goes there, as the item's use. */
    public static boolean placesOnTop(ItemStack held, int side) {
        return side == 1 && Refs.matchesAny(data().top_instruments, held);
    }

    // ------------------------------------------------------------------ playing

    /** Plays the note if a head is on top or the space above is air, and emits a vibration. */
    public static void playNote(World world, int x, int y, int z, TileEntityNote tile) {
        int instrument = instrumentOf(world, x, y, z);
        if (worksAboveNoteBlock(instrument) || world.getBlock(x, y + 1, z)
            .isAir(world, x, y + 1, z)) {
            world.addBlockEvent(x, y, z, Blocks.noteblock, instrument, tile.note);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 10, null);
            com.futureold.entity.EntityAllay.noteBlockPlayed(world, x, y, z);
        }
    }

    /** Fires Forge's event first, then plays the sound (at the note's pitch for tunable instruments). */
    public static boolean triggerEvent(World world, int x, int y, int z, int instrument, int note) {
        if (instrument < 0 || instrument >= NAMES.length) {
            return false;
        }
        int legacy = instrument <= BASS ? instrument : HARP;
        NoteBlockEvent.Play e = new NoteBlockEvent.Play(
            world,
            x,
            y,
            z,
            world.getBlockMetadata(x, y, z),
            note,
            legacy);
        if (MinecraftForge.EVENT_BUS.post(e)) {
            return false;
        }
        if (e.instrument.ordinal() != legacy) {
            instrument = e.instrument.ordinal();
        }
        note = e.getVanillaNoteId();
        float pitch;
        if (isTunable(instrument)) {
            pitch = (float) Math.pow(2.0D, (note - 12) / 12.0D);
            world.spawnParticle("note", x + 0.5D, y + 1.2D, z + 0.5D, note / 24.0D, 0.0D, 0.0D);
        } else {
            pitch = 1.0F;
        }
        if (type(instrument) == CUSTOM) {
            return false;
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, sound(instrument), NOTE_VOLUME, pitch);
        return true;
    }
}
