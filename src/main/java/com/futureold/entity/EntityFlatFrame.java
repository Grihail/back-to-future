package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;

/** Vanilla's item frame lying on a floor or under a ceiling, turned the way the placer looked. */
public class EntityFlatFrame extends EntityItemFrame implements IEntityAdditionalSpawnData {

    /** Under a ceiling (else on a floor). */
    public boolean ceiling;
    public int turn;
    /** A glow item frame. */
    public boolean glow;

    public EntityFlatFrame(World world) {
        super(world);
    }

    public EntityFlatFrame(World world, int x, int y, int z, boolean ceiling, int turn) {
        super(world);
        this.field_146063_b = x;
        this.field_146064_c = y;
        this.field_146062_d = z;
        this.ceiling = ceiling;
        this.turn = turn;
        setDirection(turn);
    }

    public static void register(Object mod) {
        EntityRegistry
            .registerModEntity(EntityFlatFrame.class, "flat_item_frame", 3, mod, 160, Integer.MAX_VALUE, false);
    }

    /** The middle of the place next to the block it lies on. */
    public double cellY() {
        return this.field_146064_c + (this.ceiling ? -0.5D : 1.5D);
    }

    /** Lies flat on its block: a 12 pixels square, 1 pixel thick. */
    @Override
    public void setDirection(int direction) {
        // Vanilla's code that reads it (maps) takes it as a wall's; the look is the renderer's
        this.hangingDirection = 2;
        this.prevRotationYaw = this.rotationYaw = this.turn * 90.0F;
        double face = this.field_146064_c + (this.ceiling ? 0.0D : 1.0D);
        double t = 1.0D / 32;
        setPosition(this.field_146063_b + 0.5D, face + (this.ceiling ? -t : t), this.field_146062_d + 0.5D);
    }

    /** Its box is the frame's, whatever position update came in. */
    @Override
    public void setPosition(double x, double y, double z) {
        super.setPosition(x, y, z);
        double cx = this.field_146063_b + 0.5D;
        double cz = this.field_146062_d + 0.5D;
        double face = this.field_146064_c + (this.ceiling ? 0.0D : 1.0D);
        double t = 1.0D / 16;
        double h = 6.0D / 16;
        this.boundingBox
            .setBounds(cx - h, this.ceiling ? face - t : face, cz - h, cx + h, this.ceiling ? face : face + t, cz + h);
    }

    /** Aimed at by its box itself (vanilla's 0.1 around would make it larger than it looks). */
    @Override
    public float getCollisionBorderSize() {
        return 0.0F;
    }

    @Override
    public boolean onValidSurface() {
        // hasLevelCollision: blocks only (a boat beside it does not pop it)
        if (!this.worldObj.func_147461_a(this.boundingBox)
            .isEmpty()) {
            return false;
        }
        if (!this.worldObj.getBlock(this.field_146063_b, this.field_146064_c, this.field_146062_d)
            .getMaterial()
            .isSolid()) {
            return false;
        }
        List<?> list = this.worldObj.getEntitiesWithinAABBExcludingEntity(this, this.boundingBox);
        for (Object e : list) {
            if (e instanceof EntityHanging) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("Ceiling", this.ceiling);
        tag.setByte("Turn", (byte) this.turn);
        tag.setBoolean("Glow", this.glow);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        // Before vanilla's, which places the frame
        this.ceiling = tag.getBoolean("Ceiling");
        this.turn = tag.getByte("Turn") & 3;
        this.glow = tag.getBoolean("Glow");
        super.readEntityFromNBT(tag);
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeInt(this.field_146063_b);
        buf.writeInt(this.field_146064_c);
        buf.writeInt(this.field_146062_d);
        buf.writeBoolean(this.ceiling);
        buf.writeByte(this.turn);
        buf.writeBoolean(this.glow);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.field_146063_b = buf.readInt();
        this.field_146064_c = buf.readInt();
        this.field_146062_d = buf.readInt();
        this.ceiling = buf.readBoolean();
        this.turn = buf.readByte() & 3;
        this.glow = buf.readBoolean();
        setDirection(this.turn);
    }

    @Override
    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public int getBrightnessForRender(float partial) {
        int b = super.getBrightnessForRender(partial);
        return this.glow ? EntityGlowItemFrame.glowBrightness(b) : b;
    }

    @Override
    public ItemStack getPickedResult(net.minecraft.util.MovingObjectPosition target) {
        return EntityGlowItemFrame.pickedResult(this);
    }

    /** 26.3's entity.item_frame.place (entity.glow_item_frame.place), at the new frame. */
    public static void placeSound(World world, int x, int y, int z, int face, boolean glow) {
        world.playSoundEffect(
            x + 0.5D + net.minecraft.util.Facing.offsetsXForSide[face] * 0.5D,
            y + 0.5D + net.minecraft.util.Facing.offsetsYForSide[face] * 0.5D,
            z + 0.5D + net.minecraft.util.Facing.offsetsZForSide[face] * 0.5D,
            glow ? "futureold:entity.glow_item_frame.place" : "futureold:entity.item_frame.place",
            1.0F,
            1.0F);
    }

    /** Vanilla's item frame used on the top or the bottom of a block (vanilla's item does nothing there). */
    public static final class Placer {

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            EntityPlayer player = event.entityPlayer;
            ItemStack held = player.getCurrentEquippedItem();
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || held == null
                || held.getItem() != Items.item_frame) {
                return;
            }
            World world = event.world;
            if (event.face > 1) {
                // On a wall vanilla's item places it: only its sound (26.3's), when it will
                int dir = net.minecraft.util.Direction.facingToDirection[event.face];
                if (!world.isRemote && player.canPlayerEdit(event.x, event.y, event.z, event.face, held)
                    && new EntityItemFrame(world, event.x, event.y, event.z, dir).onValidSurface()) {
                    placeSound(world, event.x, event.y, event.z, event.face, false);
                }
                return;
            }
            if (placeFlat(held, player, world, event.x, event.y, event.z, event.face, false)) {
                if (world.isRemote) {
                    // The click still goes to the server, which places it
                    player.swingItem();
                } else {
                    event.setCanceled(true);
                }
            }
        }
    }

    /** Places a frame on the top or bottom of a block, turned the way the player looks; whether it could. */
    public static boolean placeFlat(ItemStack held, EntityPlayer player, World world, int x, int y, int z, int face,
        boolean glow) {
        int turn = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        EntityFlatFrame frame = new EntityFlatFrame(world, x, y, z, face == 0, turn);
        frame.glow = glow;
        if (!player.canPlayerEdit(x, y, z, face, held) || !frame.onValidSurface()) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        world.spawnEntityInWorld(frame);
        placeSound(world, x, y, z, face, glow);
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
        }
        return true;
    }

}
