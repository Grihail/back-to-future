package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

/** Glow item frame: the item frame with its own sounds and item, drawn at full light. */
public class EntityGlowItemFrame extends EntityItemFrame implements IEntityAdditionalSpawnData {

    /** ItemFrameRenderer.GLOW_FRAME_BRIGHTNESS, as the lightmap's block coordinate. */
    private static final int FRAME_LIGHT = 5 << 4;

    public EntityGlowItemFrame(World world) {
        super(world);
    }

    public EntityGlowItemFrame(World world, int x, int y, int z, int direction) {
        super(world, x, y, z, direction);
    }

    public static void register(Object mod) {
        EntityRegistry
            .registerModEntity(EntityGlowItemFrame.class, "glow_item_frame", 74, mod, 160, Integer.MAX_VALUE, false);
    }

    /** A glow item frame, on a wall or flat. */
    public static boolean isGlow(Entity frame) {
        return frame instanceof EntityGlowItemFrame || frame instanceof EntityFlatFrame && ((EntityFlatFrame) frame).glow;
    }

    /** ItemFrame.getFrameItemStack. */
    public static ItemStack frameItem(Entity frame) {
        return isGlow(frame) ? ModItems.stack("glow_item_frame", 1) : new ItemStack(Items.item_frame);
    }

    /** The frame's sounds: entity.item_frame.* or entity.glow_item_frame.*. */
    public static String sound(Entity frame, String event) {
        return "futureold:entity." + (isGlow(frame) ? "glow_item_frame" : "item_frame") + "." + event;
    }

    /** ItemFrameRenderer.getBlockLightLevel: at least 5 of block light. */
    public static int glowBrightness(int brightness) {
        return brightness & 0xFFFF0000 | Math.max(brightness & 0xFFFF, FRAME_LIGHT);
    }

    /** ItemFrame.getPickResult: its item, else the frame. */
    public static ItemStack pickedResult(EntityItemFrame frame) {
        ItemStack held = frame.getDisplayedItem();
        return held == null ? frameItem(frame) : held.copy();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        return glowBrightness(super.getBrightnessForRender(partial));
    }

    @Override
    public ItemStack getPickedResult(MovingObjectPosition target) {
        return pickedResult(this);
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(this.field_146063_b);
        buf.writeInt(this.field_146064_c);
        buf.writeInt(this.field_146062_d);
        buf.writeByte(this.hangingDirection);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.field_146063_b = buf.readInt();
        this.field_146064_c = buf.readInt();
        this.field_146062_d = buf.readInt();
        setDirection(buf.readByte() & 3);
    }
}
