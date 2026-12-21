package com.futureold.block;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/** Age of a growing plant's head (cave vines, kelp, 0..25), too large for meta. */
public class TileAge extends TileEntity {

    public int age;

    public TileAge() {}

    public TileAge(int age) {
        this.age = age;
    }

    public static TileAge at(World world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof TileAge ? (TileAge) te : null;
    }

    @Override
    public boolean canUpdate() {
        return false;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setByte("Age", (byte) this.age);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.age = tag.getByte("Age");
    }

}
