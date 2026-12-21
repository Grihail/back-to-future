package com.futureold.waterlog;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.Fluid;

import com.futureold.waterlog.data.ChunkMask;
import com.futureold.waterlog.data.MaskCodec;
import com.futureold.waterlog.data.SectionMask;

/** Waterlogging state saved in the chunk NBT next to the Level tag. */
public final class ChunkNbt {

    public static final String TAG = "Waterlogging";
    private static final int VERSION = 1;

    private ChunkNbt() {}

    public static void write(ChunkMask mask, NBTTagCompound root) {
        if (mask == null || mask.isEmpty()) {
            return;
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("V", VERSION);
        // The palette is the runtime keys 0..max used
        int[] maxKey = { 0 };
        NBTTagList sections = new NBTTagList();
        mask.forEachSection(sy -> {
            SectionMask section = mask.section(sy);
            NBTTagCompound s = new NBTTagCompound();
            s.setInteger("Y", sy);
            s.setByteArray("Bits", MaskCodec.toBytes(section.bits()));
            byte[] keys = section.keys();
            if (keys != null) {
                s.setByteArray("Keys", keys);
                for (byte k : keys) {
                    maxKey[0] = Math.max(maxKey[0], k & 0xFF);
                }
            }
            sections.appendTag(s);
        });
        NBTTagList fluids = new NBTTagList();
        for (int key = 0; key <= maxKey[0]; key++) {
            Fluid fluid = FluidKeys.fluid(key);
            fluids.appendTag(new NBTTagString(fluid == null ? "" : fluid.getName()));
        }
        tag.setTag("Fluids", fluids);
        tag.setTag("Sections", sections);
        root.setTag(TAG, tag);
    }

    /** The mask stored in the chunk NBT, or null if there is none. */
    public static ChunkMask read(NBTTagCompound root) {
        if (!root.hasKey(TAG, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        NBTTagCompound tag = root.getCompoundTag(TAG);
        NBTTagList fluids = tag.getTagList("Fluids", Constants.NBT.TAG_STRING);
        int[] map = new int[fluids.tagCount()];
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < map.length; i++) {
            String name = fluids.getStringTagAt(i);
            map[i] = name.isEmpty() ? -1 : FluidKeys.keyOf(name);
            if (map[i] < 0 && !name.isEmpty()) {
                missing.add(name);
            }
        }
        if (!missing.isEmpty()) {
            Waterlog.LOG.warn("Waterlogged cells with unknown fluids {} are dropped", missing);
        }
        ChunkMask mask = new ChunkMask();
        NBTTagList sections = tag.getTagList("Sections", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < sections.tagCount(); i++) {
            NBTTagCompound s = sections.getCompoundTagAt(i);
            byte[] bitBytes = s.getByteArray("Bits");
            if (bitBytes.length != MaskCodec.BIT_BYTES) {
                continue;
            }
            long[] bits = MaskCodec.fromBytes(bitBytes);
            byte[] keys = s.hasKey("Keys", Constants.NBT.TAG_BYTE_ARRAY) ? s.getByteArray("Keys") : null;
            if (keys != null && keys.length != SectionMask.CELLS) {
                keys = null;
            }
            keys = MaskCodec.remap(bits, keys, map);
            mask.put(s.getInteger("Y"), new SectionMask(bits, keys));
        }
        return mask.isEmpty() ? null : mask;
    }
}
