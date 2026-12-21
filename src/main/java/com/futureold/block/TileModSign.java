package com.futureold.block;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/** Sign text: four lines per side, each side with a dye color, glow, and a wax lock. */
public class TileModSign extends TileEntity {

    public static final int BLACK = 15;

    /** 26.3's DyeColor text colors, white to black. */
    public static final int[] TEXT_COLORS = { 0xFFFFFF, 0xFF681F, 0xFF00FF, 0x9AC0CD, 0xFFFF00, 0xBFFF00, 0xFF69B4,
        0x808080, 0xD3D3D3, 0x00FFFF, 0xA020F0, 0x0000FF, 0x8B4513, 0x00FF00, 0xFF0000, 0x000000 };

    /** One side's text. */
    public static final class Side {

        public final String[] lines = { "", "", "", "" };
        public int color = BLACK;
        public boolean glowing;

        void write(NBTTagCompound tag) {
            for (int i = 0; i < 4; i++) {
                tag.setString("Line" + i, this.lines[i]);
            }
            tag.setByte("Color", (byte) this.color);
            tag.setBoolean("Glowing", this.glowing);
        }

        void read(NBTTagCompound tag) {
            for (int i = 0; i < 4; i++) {
                this.lines[i] = tag.getString("Line" + i);
            }
            this.color = tag.hasKey("Color") ? tag.getByte("Color") & 15 : BLACK;
            this.glowing = tag.getBoolean("Glowing");
        }

        /** 26.3's getDarkColor: the color dimmed to 0.4, or for glowing black text a pale outline. */
        public int darkColor() {
            int c = TEXT_COLORS[this.color];
            if (this.color == BLACK && this.glowing) {
                return 0xF0EBCC;
            }
            return (int) ((c >> 16 & 255) * 0.4F) << 16 | (int) ((c >> 8 & 255) * 0.4F) << 8 | (int) ((c & 255) * 0.4F);
        }

        public boolean isEmpty() {
            for (String l : this.lines) {
                if (!l.isEmpty()) {
                    return false;
                }
            }
            return true;
        }
    }

    public final Side front = new Side();
    public final Side back = new Side();
    public boolean waxed;
    /** The player editing it now (server); only they may change its text, as 26.3's playerWhoMayEdit. */
    public transient EntityPlayer editor;

    public Side side(boolean isFront) {
        return isFront ? this.front : this.back;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        NBTTagCompound f = new NBTTagCompound();
        this.front.write(f);
        tag.setTag("Front", f);
        NBTTagCompound b = new NBTTagCompound();
        this.back.write(b);
        tag.setTag("Back", b);
        tag.setBoolean("Waxed", this.waxed);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.front.read(tag.getCompoundTag("Front"));
        this.back.read(tag.getCompoundTag("Back"));
        this.waxed = tag.getBoolean("Waxed");
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        readFromNBT(packet.func_148857_g());
    }

    /** Saved and sent to the clients. */
    public void changed() {
        markDirty();
        if (this.worldObj != null) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

}
