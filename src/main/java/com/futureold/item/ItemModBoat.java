package com.futureold.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.futureold.entity.EntityModBoat;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** A boat, raft or chest boat placed where the player looks, facing the player's way. */
public class ItemModBoat extends Item {

    private final int type;
    private final boolean chest;

    public ItemModBoat(int type, boolean chest) {
        this.type = type;
        this.chest = chest;
        setMaxStackSize(1);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return place(this, stack, world, player, this.type, this.chest);
    }

    /** Item's look ray (getPlayerPOVHitResult with fluids), for the vanilla boat item too. */
    private static final class Ray extends Item {

        MovingObjectPosition hit(World world, EntityPlayer player) {
            return getMovingObjectPositionFromPlayer(world, player, true);
        }
    }

    private static final Ray RAY = new Ray();

    /** BoatItem.use, for the mod's boats and vanilla's (the oak boat, MixinItemBoat). */
    public static ItemStack place(Item item, ItemStack stack, World world, EntityPlayer player, int type,
        boolean chest) {
        MovingObjectPosition hit = RAY.hit(world, player);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        // Not into an entity in the way
        Vec3 look = player.getLook(1.0F);
        AxisAlignedBB reach = player.boundingBox.addCoord(look.xCoord * 5, look.yCoord * 5, look.zCoord * 5)
            .expand(1, 1, 1);
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(player, reach)) {
            Entity e = (Entity) o;
            if (e.canBeCollidedWith()) {
                float r = e.getCollisionBorderSize();
                if (e.boundingBox.expand(r, r, r)
                    .isVecInside(
                        Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ))) {
                    return stack;
                }
            }
        }
        EntityModBoat boat = new EntityModBoat(
            world,
            hit.hitVec.xCoord,
            hit.hitVec.yCoord,
            hit.hitVec.zCoord,
            player.rotationYaw,
            type,
            chest);
        // The boat's box must be clear of block collision and solid entities; players and mobs don't block it
        if (!world.func_147461_a(boat.boundingBox)
            .isEmpty()) {
            return stack;
        }
        if (EntityModBoat.boatIn(world, boat.boundingBox)) {
            return stack;
        }
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(boat, boat.boundingBox.expand(0.25D, 0.25D, 0.25D))) {
            AxisAlignedBB solid = ((Entity) o).getBoundingBox();
            if (solid != null && solid.intersectsWith(boat.boundingBox)) {
                return stack;
            }
        }
        if (!world.isRemote) {
            world.spawnEntityInWorld(boat);
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack;
    }

    /** Turns vanilla's boats, as they come into a world (placed, loaded), into the mod's oak boat. */
    public static final class Replacer {

        private final List<EntityBoat> replaced = new ArrayList<>();

        /** The vanilla boat is taken away; the oak boat comes at the end of the tick. */
        @SubscribeEvent
        public void onJoin(EntityJoinWorldEvent event) {
            if (!event.world.isRemote && event.entity.getClass() == EntityBoat.class) {
                event.setCanceled(true);
                this.replaced.add((EntityBoat) event.entity);
            }
        }

        @SubscribeEvent
        public void onWorldTick(TickEvent.WorldTickEvent event) {
            if (event.phase != TickEvent.Phase.END || this.replaced.isEmpty()) {
                return;
            }
            for (EntityBoat old : new ArrayList<>(this.replaced)) {
                if (old.worldObj == event.world) {
                    this.replaced.remove(old);
                    event.world.spawnEntityInWorld(
                        new EntityModBoat(
                            event.world,
                            old.posX,
                            old.boundingBox.minY,
                            old.posZ,
                            old.rotationYaw,
                            0,
                            false));
                }
            }
        }
    }

}
