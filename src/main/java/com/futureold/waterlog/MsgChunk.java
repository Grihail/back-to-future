package com.futureold.waterlog;

import java.util.ArrayList;
import java.util.List;

import net.minecraftforge.fluids.Fluid;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import com.futureold.waterlog.data.ChunkMask;
import com.futureold.waterlog.data.MaskCodec;
import com.futureold.waterlog.data.SectionMask;
import io.netty.buffer.ByteBuf;

/** Server to client: all waterlogged cells of a chunk, sent right after the chunk. */
public class MsgChunk implements IMessage {

    public int chunkX;
    public int chunkZ;
    /** Decoded on the client: the mask in client keys. */
    public ChunkMask mask;

    public MsgChunk() {}

    public MsgChunk(int chunkX, int chunkZ, ChunkMask mask) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.mask = mask;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.chunkX);
        buf.writeInt(this.chunkZ);
        List<Integer> ys = new ArrayList<>();
        this.mask.forEachSection(ys::add);
        int maxKey = 0;
        List<byte[]> keys = new ArrayList<>();
        for (int sy : ys) {
            byte[] k = this.mask.section(sy)
                .keys();
            keys.add(k);
            if (k != null) {
                for (byte b : k) {
                    maxKey = Math.max(maxKey, b & 0xFF);
                }
            }
        }
        buf.writeByte(maxKey);
        for (int key = 0; key <= maxKey; key++) {
            Fluid fluid = FluidKeys.fluid(key);
            ByteBufUtils.writeUTF8String(buf, fluid == null ? "" : fluid.getName());
        }
        buf.writeShort(ys.size());
        for (int i = 0; i < ys.size(); i++) {
            int sy = ys.get(i);
            buf.writeInt(sy);
            for (long word : this.mask.section(sy)
                .bits()) {
                buf.writeLong(word);
            }
            byte[] k = keys.get(i);
            buf.writeBoolean(k != null);
            if (k != null) {
                buf.writeBytes(k);
            }
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.chunkX = buf.readInt();
        this.chunkZ = buf.readInt();
        int maxKey = buf.readUnsignedByte();
        int[] map = new int[maxKey + 1];
        for (int i = 0; i <= maxKey; i++) {
            String name = ByteBufUtils.readUTF8String(buf);
            map[i] = name.isEmpty() ? -1 : FluidKeys.keyOf(name);
        }
        this.mask = new ChunkMask();
        int count = buf.readUnsignedShort();
        for (int i = 0; i < count; i++) {
            int sy = buf.readInt();
            long[] bits = new long[SectionMask.WORDS];
            for (int w = 0; w < bits.length; w++) {
                bits[w] = buf.readLong();
            }
            byte[] keys = null;
            if (buf.readBoolean()) {
                keys = new byte[SectionMask.CELLS];
                buf.readBytes(keys);
            }
            keys = MaskCodec.remap(bits, keys, map);
            this.mask.put(sy, new SectionMask(bits, keys));
        }
    }
}
