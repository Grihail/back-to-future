package com.futureold.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.BlockBrushable;
import com.grihail.modernposes.api.BrushItem;
import com.grihail.modernposes.api.Hand;
import com.grihail.modernposes.api.ModernHands;

/** Brush: sweeps the block looked at, brushing suspicious blocks over time. */
public class ItemBrush extends Item implements BrushItem {

    /** BrushItem.USE_DURATION, ANIMATION_DURATION. */
    static final int USE_DURATION = 200, ANIMATION = 10;

    public ItemBrush() {
        setMaxStackSize(1);
        setMaxDamage(64);
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    /** Starts brushing here, since 1.7.10 would swing the arm otherwise. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        MovingObjectPosition hit = hitResult(player);
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
        }
        return stack;
    }

    @Override
    public void onUsingTick(ItemStack stack, EntityPlayer player, int remaining) {
        World world = player.worldObj;
        MovingObjectPosition hit = remaining >= 0 ? hitResult(player) : null;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            player.stopUsingItem();
            return;
        }
        int elapsed = USE_DURATION - remaining + 1;
        if (elapsed % ANIMATION != 5) {
            return;
        }
        int x = hit.blockX, y = hit.blockY, z = hit.blockZ;
        Block block = world.getBlock(x, y, z);
        boolean right = ModernHands.usedHand(player) != Hand.OFF;
        if (world.isRemote && block.getRenderType() != -1 && !block.isAir(world, x, y, z)) {
            dust(world, hit, block, world.getBlockMetadata(x, y, z), player.getLook(1.0F), right);
        }
        String sound = block instanceof BlockBrushable ? ((BlockBrushable) block).brushSound()
            : FutureOld.MOD_ID + ":item.brush.brushing.generic";
        playExcept(world, player, sound, x + 0.5D, y + 0.5D, z + 0.5D);
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof BlockBrushable.Tile
                && ((BlockBrushable.Tile) te).brush(world.getTotalWorldTime(), player, hit.sideHit)) {
                wear(stack, player, right);
            }
        }
    }

    /** hurtAndBreak(1): a brush worn out leaves the hand that held it. */
    private static void wear(ItemStack stack, EntityPlayer player, boolean main) {
        stack.damageItem(1, player);
        if (stack.stackSize <= 0) {
            player.stopUsingItem();
            if (main) {
                player.destroyCurrentEquippedItem();
            } else {
                ModernHands.setHeld(player, Hand.OFF, null);
            }
        }
    }

    /** Plays a sound for everyone but the player, who hears it from its own client. */
    private static void playExcept(World world, EntityPlayer player, String sound, double x, double y, double z) {
        if (world.isRemote) {
            world.playSound(x, y, z, sound, 1.0F, 1.0F, false);
            return;
        }
        for (Object o : world.playerEntities) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p != player && p.dimension == player.dimension && p.getDistanceSq(x, y, z) < 16.0D * 16.0D) {
                p.playerNetServerHandler.sendPacket(new S29PacketSoundEffect(sound, x, y, z, 1.0F, 1.0F));
            }
        }
    }

    /** Dust particles flying off the brushed face. */
    private static void dust(World world, MovingObjectPosition hit, Block block, int meta, Vec3 view, boolean right) {
        int flip = right ? 1 : -1;
        int count = 7 + world.rand.nextInt(5);
        double xd, zd;
        switch (hit.sideHit) {
            case 2:
                xd = 1.0D;
                zd = -0.1D;
                break;
            case 3:
                xd = -1.0D;
                zd = 0.1D;
                break;
            case 4:
                xd = -0.1D;
                zd = -1.0D;
                break;
            case 5:
                xd = 0.1D;
                zd = 1.0D;
                break;
            default:
                xd = view.zCoord;
                zd = -view.xCoord;
                break;
        }
        String particle = "blockcrack_" + Block.getIdFromBlock(block) + "_" + meta;
        for (int i = 0; i < count; i++) {
            world.spawnParticle(
                particle,
                hit.hitVec.xCoord - (hit.sideHit == 4 ? 1.0E-6F : 0.0F),
                hit.hitVec.yCoord,
                hit.hitVec.zCoord - (hit.sideHit == 2 ? 1.0E-6F : 0.0F),
                xd * flip * 3.0D * world.rand.nextDouble(),
                0.0D,
                zd * flip * 3.0D * world.rand.nextDouble());
        }
    }

    /** Block the player looks at within reach, unless an entity is nearer. */
    private static MovingObjectPosition hitResult(EntityPlayer player) {
        World world = player.worldObj;
        double range = player.capabilities.isCreativeMode ? 5.0D : 4.5D;
        // Item.getMovingObjectPositionFromPlayer's eye: a client player's posY is its eyes already
        double eyeY = player.posY
            + (world.isRemote ? player.getEyeHeight() - player.getDefaultEyeHeight() : player.getEyeHeight());
        Vec3 eye = Vec3.createVectorHelper(player.posX, eyeY, player.posZ);
        Vec3 look = player.getLook(1.0F);
        Vec3 end = eye.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
        MovingObjectPosition block = world.func_147447_a(
            Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord),
            Vec3.createVectorHelper(end.xCoord, end.yCoord, end.zCoord),
            false,
            false,
            false);
        double reach = block != null ? block.hitVec.distanceTo(eye) : range;
        AxisAlignedBB box = player.boundingBox.addCoord(look.xCoord * range, look.yCoord * range, look.zCoord * range)
            .expand(1.0D, 1.0D, 1.0D);
        @SuppressWarnings("unchecked")
        List<Entity> near = world.getEntitiesWithinAABBExcludingEntity(player, box);
        for (Entity e : near) {
            if (!e.canBeCollidedWith()) {
                continue;
            }
            double border = e.getCollisionBorderSize();
            AxisAlignedBB eb = e.boundingBox.expand(border, border, border);
            MovingObjectPosition at = eb.calculateIntercept(eye, end);
            if (eb.isVecInside(eye) || at != null && at.hitVec.distanceTo(eye) < reach) {
                return new MovingObjectPosition(e);
            }
        }
        return block;
    }
}
