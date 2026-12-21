package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** A lead tied between two fences (the mod's own, not 26.3); snaps past 12 blocks. */
public class EntityFenceRope extends Entity {

    private static final double SNAP_DISTANCE = 12.0D;
    private static final int DATA_HOLDER = 16, DATA_TIED = 17, DATA_AX = 18, DATA_AY = 19, DATA_AZ = 20, DATA_BX = 21,
        DATA_BY = 22, DATA_BZ = 23;

    private EntityLeashKnot knotA, knotB;

    public EntityFenceRope(World world) {
        super(world);
        setSize(0.375F, 0.5F);
        this.ignoreFrustumCheck = true;
        this.noClip = true;
    }

    private EntityFenceRope(World world, int x, int y, int z, EntityPlayer holder) {
        this(world);
        this.dataWatcher.updateObject(DATA_AX, x);
        this.dataWatcher.updateObject(DATA_AY, y);
        this.dataWatcher.updateObject(DATA_AZ, z);
        this.dataWatcher.updateObject(DATA_HOLDER, holder.getEntityId());
        setPosition(x + 0.5D, y + 0.375D, z + 0.5D);
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityFenceRope.class, "fence_rope", 21, mod, 160, 20, false);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_HOLDER, -1);
        this.dataWatcher.addObject(DATA_TIED, (byte) 0);
        for (int i = DATA_AX; i <= DATA_BZ; i++) {
            this.dataWatcher.addObject(i, 0);
        }
    }

    public int[] posA() {
        return new int[] { this.dataWatcher.getWatchableObjectInt(DATA_AX),
            this.dataWatcher.getWatchableObjectInt(DATA_AY), this.dataWatcher.getWatchableObjectInt(DATA_AZ) };
    }

    public int[] posB() {
        return new int[] { this.dataWatcher.getWatchableObjectInt(DATA_BX),
            this.dataWatcher.getWatchableObjectInt(DATA_BY), this.dataWatcher.getWatchableObjectInt(DATA_BZ) };
    }

    public boolean isTied() {
        return this.dataWatcher.getWatchableObjectByte(DATA_TIED) != 0;
    }

    /** The player holding its loose end (client and server), or null. */
    public EntityPlayer holder() {
        Entity e = this.worldObj.getEntityByID(this.dataWatcher.getWatchableObjectInt(DATA_HOLDER));
        return e instanceof EntityPlayer ? (EntityPlayer) e : null;
    }

    private static boolean same(int[] p, int x, int y, int z) {
        return p[0] == x && p[1] == y && p[2] == z;
    }

    /** Whether a knot holds one of its ends. */
    public boolean holds(EntityLeashKnot knot) {
        int[] k = { knot.field_146063_b, knot.field_146064_c, knot.field_146062_d };
        return same(posA(), k[0], k[1], k[2]) || isTied() && same(posB(), k[0], k[1], k[2]);
    }

    /** The knot at a fence, made if there is none (LeashFenceKnotEntity.getOrCreateKnot). */
    private static EntityLeashKnot knotAt(World world, int[] p) {
        EntityLeashKnot k = EntityLeashKnot.getKnotForBlock(world, p[0], p[1], p[2]);
        return k != null ? k : EntityLeashKnot.func_110129_a(world, p[0], p[1], p[2]);
    }

    private static boolean isFence(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getRenderType() == 11;
    }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;
        if (this.worldObj.isRemote) {
            return;
        }
        int[] a = posA();
        if (!isFence(this.worldObj, a[0], a[1], a[2]) || this.knotA != null && this.knotA.isDead) {
            breakRope(false);
            return;
        }
        if (this.knotA == null) {
            this.knotA = knotAt(this.worldObj, a);
        }
        if (isTied()) {
            int[] b = posB();
            if (!isFence(this.worldObj, b[0], b[1], b[2]) || this.knotB != null && this.knotB.isDead) {
                breakRope(false);
                return;
            }
            if (this.knotB == null) {
                this.knotB = knotAt(this.worldObj, b);
            }
            return;
        }
        EntityPlayer holder = holder();
        if (holder == null || !holder.isEntityAlive()) {
            breakRope(false);
        } else if (holder.getDistanceSq(a[0] + 0.5D, a[1] + 0.5D, a[2] + 0.5D) > SNAP_DISTANCE * SNAP_DISTANCE) {
            breakRope(true);
        }
    }

    /** Drops the fence rope a player holds, silently; true if there was one. */
    public static boolean dropHeld(EntityPlayer player) {
        EntityFenceRope rope = Tying.pending(player);
        if (rope == null) {
            return false;
        }
        rope.setDead();
        rope.entityDropItem(new ItemStack(Items.lead), 0.0F);
        rope.release(rope.knotA);
        return true;
    }

    /** It comes off: the lead dropped (snapped: its break sound), the knots left if nothing else holds them. */
    private void breakRope(boolean snapped) {
        setDead();
        playSound(FutureOld.MOD_ID + (snapped ? ":item.lead.break" : ":item.lead.untied"), 1.0F, 1.0F);
        entityDropItem(new ItemStack(Items.lead), 0.0F);
        release(this.knotA);
        release(this.knotB);
    }

    private void release(EntityLeashKnot knot) {
        if (knot != null && !knot.isDead) {
            knotReleased(knot, this);
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return distance < 1024.0D * 4.0D;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        int[] a = tag.getIntArray("A");
        int[] b = tag.getIntArray("B");
        if (a.length == 3) {
            this.dataWatcher.updateObject(DATA_AX, a[0]);
            this.dataWatcher.updateObject(DATA_AY, a[1]);
            this.dataWatcher.updateObject(DATA_AZ, a[2]);
        }
        if (b.length == 3) {
            this.dataWatcher.updateObject(DATA_BX, b[0]);
            this.dataWatcher.updateObject(DATA_BY, b[1]);
            this.dataWatcher.updateObject(DATA_BZ, b[2]);
            this.dataWatcher.updateObject(DATA_TIED, (byte) 1);
        }
    }

    /** Only a tied rope is kept (one a player held is let go when the world closes, as a lead in hand). */
    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setIntArray("A", posA());
        if (isTied()) {
            tag.setIntArray("B", posB());
        }
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return isTied() && super.writeToNBTOptional(tag);
    }

    // ------------------------------------------------------------------ knots

    /** Removes a fence knot that no longer holds anything. */
    @SuppressWarnings("unchecked")
    public static void knotReleased(EntityLeashKnot knot, Entity going) {
        if (knot.worldObj.isRemote || knot.isDead) {
            return;
        }
        double r = 16.0D;
        AxisAlignedBB box = AxisAlignedBB
            .getBoundingBox(knot.posX - r, knot.posY - r, knot.posZ - r, knot.posX + r, knot.posY + r, knot.posZ + r);
        for (EntityLiving e : (List<EntityLiving>) knot.worldObj.getEntitiesWithinAABB(EntityLiving.class, box)) {
            if (e != going && e.isEntityAlive() && e.getLeashed() && e.getLeashedToEntity() == knot) {
                return;
            }
        }
        for (EntityFenceRope rope : (List<EntityFenceRope>) knot.worldObj
            .getEntitiesWithinAABB(EntityFenceRope.class, box)) {
            if (rope != going && !rope.isDead && rope.holds(knot)) {
                return;
            }
        }
        knot.setDead();
    }

    // ------------------------------------------------------------------ tying

    /** The lead's use on a fence or its knot, for a player leading no mob there. */
    public static final class Tying {

        @SubscribeEvent
        public void onUseBlock(PlayerInteractEvent event) {
            if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                && use(event.entityPlayer, event.world, event.x, event.y, event.z)) {
                event.setCanceled(true);
                if (event.world.isRemote) {
                    // A click the client cancels never reaches the server: sent on by hand
                    FutureOld.proxy.sendClick(event);
                }
            }
        }

        @SubscribeEvent
        public void onUseKnot(EntityInteractEvent event) {
            if (event.target instanceof EntityLeashKnot) {
                EntityLeashKnot k = (EntityLeashKnot) event.target;
                if (use(event.entityPlayer, event.entityPlayer.worldObj, k.field_146063_b, k.field_146064_c,
                    k.field_146062_d)) {
                    event.setCanceled(true);
                }
            }
        }

        /** Whether it was the rope's use (both sides decide alike). */
        @SuppressWarnings("unchecked")
        private static boolean use(EntityPlayer player, World world, int x, int y, int z) {
            ItemStack held = player.getHeldItem();
            EntityFenceRope pending = pending(player);
            boolean lead = held != null && held.getItem() == Items.lead;
            if (!isFence(world, x, y, z) || !lead && pending == null) {
                return false;
            }
            // ItemLead.func_150909_a's mobs come first: the vanilla lead ties them
            double r = 7.0D;
            for (EntityLiving e : (List<EntityLiving>) world.getEntitiesWithinAABB(
                EntityLiving.class,
                AxisAlignedBB.getBoundingBox(x - r, y - r, z - r, x + r, y + r, z + r))) {
                if (e.getLeashed() && e.getLeashedToEntity() == player) {
                    return false;
                }
            }
            player.swingItem();
            if (world.isRemote) {
                return true;
            }
            if (pending != null) {
                if (same(pending.posA(), x, y, z)) {
                    // Taken back
                    pending.setDead();
                    pending.release(pending.knotA);
                    if (!player.capabilities.isCreativeMode && !player.inventory.addItemStackToInventory(
                        new ItemStack(Items.lead))) {
                        player.dropPlayerItemWithRandomChoice(new ItemStack(Items.lead), false);
                    }
                    return true;
                }
                pending.dataWatcher.updateObject(DATA_BX, x);
                pending.dataWatcher.updateObject(DATA_BY, y);
                pending.dataWatcher.updateObject(DATA_BZ, z);
                pending.dataWatcher.updateObject(DATA_TIED, (byte) 1);
                pending.dataWatcher.updateObject(DATA_HOLDER, -1);
                pending.knotB = knotAt(world, new int[] { x, y, z });
            } else {
                if (!player.capabilities.isCreativeMode && --held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
                EntityFenceRope rope = new EntityFenceRope(world, x, y, z, player);
                rope.knotA = knotAt(world, new int[] { x, y, z });
                world.spawnEntityInWorld(rope);
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.lead.tied", 1.0F, 1.0F);
            return true;
        }

        /** The rope a player holds, if any. */
        @SuppressWarnings("unchecked")
        static EntityFenceRope pending(EntityPlayer player) {
            double r = SNAP_DISTANCE + 2.0D;
            for (EntityFenceRope rope : (List<EntityFenceRope>) player.worldObj.getEntitiesWithinAABB(
                EntityFenceRope.class,
                player.boundingBox.expand(r, r, r))) {
                if (!rope.isDead && !rope.isTied() && rope.holder() == player) {
                    return rope;
                }
            }
            return null;
        }
    }
}
