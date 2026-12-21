package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityFireworkRocket;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.UseHoeEvent;

import com.futureold.FutureOld;
import com.futureold.compat.Height;
import com.futureold.content.Refs;
import com.futureold.entity.Arrows;
import com.futureold.entity.EntityLlamaSpit;
import com.futureold.entity.EntityModBoat;
import com.futureold.entity.EntityShulkerBullet;
import com.futureold.entity.EntityThrownTrident;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Water mechanics: bubble columns, concrete powder in water, water bottles making mud, buckets on kelp. */
public final class WaterEvents {

    // ------------------------------------------------------------------ bubble columns

    /** The bubble column through a water source: 1 up (soul sand), -1 down (magma), 0 none. */
    public static int column(World world, int x, int y, int z) {
        for (int yy = y, bottom = Height.minY(world); yy >= bottom && yy > y - 256; yy--) {
            if (Water.isSource(world, x, yy, z)) {
                continue;
            }
            Block b = world.getBlock(x, yy, z);
            if (b == Blocks.soul_sand) {
                return 1;
            }
            if (b instanceof BlockCube && ((BlockCube) b).isMagma(world.getBlockMetadata(x, yy, z))) {
                return -1;
            }
            return 0;
        }
        return 0;
    }

    /** Pushes the entity in every bubble column cell its box is in; {@code move}: whether this side moves it. */
    public static void push(Entity e, boolean move) {
        // Player: not while flying
        if (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying) {
            return;
        }
        boolean projectile = isProjectile(e);
        // AbstractArrow: not while in the ground
        if (projectile && inGround(e)) {
            return;
        }
        World world = e.worldObj;
        AxisAlignedBB bb = e.boundingBox;
        int x0 = MathHelper.floor_double(bb.minX), x1 = MathHelper.floor_double(bb.maxX - 1.0E-7D);
        int y0 = MathHelper.floor_double(bb.minY), y1 = MathHelper.floor_double(bb.maxY - 1.0E-7D);
        int z0 = MathHelper.floor_double(bb.minZ), z1 = MathHelper.floor_double(bb.maxZ - 1.0E-7D);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    if (!Water.isSource(world, x, y, z)) {
                        continue;
                    }
                    int c = column(world, x, y, z);
                    if (c == 0) {
                        continue;
                    }
                    Block above = world.getBlock(x, y + 1, z);
                    boolean nothingAbove = above.getCollisionBoundingBoxFromPool(world, x, y + 1, z) == null
                        && !above.getMaterial()
                            .isLiquid()
                        && !Water.has(world, x, y + 1, z);
                    if (nothingAbove) {
                        onAbove(e, c < 0, projectile, move, x, y, z);
                    } else {
                        onInside(e, c < 0, projectile, move);
                    }
                }
            }
        }
    }

    /** A player's own push on its client. */
    public static void push(Entity e) {
        push(e, true);
    }

    /** Entity.onAboveBubbleColumn, Projectile's (added, no limit) and the boat's (its own, in EntityModBoat). */
    private static void onAbove(Entity e, boolean down, boolean projectile, boolean move, int x, int y, int z) {
        if (e instanceof EntityModBoat || e instanceof EntityBoat) {
            return;
        }
        if (move) {
            if (projectile) {
                e.motionY += down ? -0.03D : 0.1D;
            } else {
                e.motionY = down ? Math.max(-0.9D, e.motionY - 0.03D) : Math.min(1.8D, e.motionY + 0.1D);
            }
        }
        // sendBubbleColumnParticles
        if (e.worldObj instanceof WorldServer) {
            WorldServer ws = (WorldServer) e.worldObj;
            for (int i = 0; i < 2; i++) {
                ws.func_147487_a(
                    "splash",
                    x + ws.rand.nextDouble(),
                    y + 1,
                    z + ws.rand.nextDouble(),
                    1,
                    0.0D,
                    0.0D,
                    0.0D,
                    1.0D);
                ws.func_147487_a(
                    "bubble",
                    x + ws.rand.nextDouble(),
                    y + 1,
                    z + ws.rand.nextDouble(),
                    1,
                    0.0D,
                    0.01D,
                    0.0D,
                    0.2D);
            }
        }
    }

    /** Entity.onInsideBubbleColumn and Projectile's (added, no limit); the fall is forgiven. */
    private static void onInside(Entity e, boolean down, boolean projectile, boolean move) {
        if (move) {
            if (projectile) {
                e.motionY += down ? -0.03D : 0.06D;
            } else {
                e.motionY = down ? Math.max(-0.3D, e.motionY - 0.03D) : Math.min(0.7D, e.motionY + 0.06D);
            }
        }
        e.fallDistance = 0.0F;
    }

    /** 26.3's Projectile, but the ender pearl, which goes by Entity's rules. */
    private static boolean isProjectile(Entity e) {
        return (e instanceof IProjectile || e instanceof EntityFireball
            || e instanceof EntityFishHook
            || e instanceof EntityFireworkRocket
            || e instanceof EntityLlamaSpit
            || e instanceof EntityShulkerBullet) && !(e instanceof EntityEnderPearl);
    }

    private static boolean inGround(Entity e) {
        if (e instanceof Arrows.Tippable) {
            return ((Arrows.Tippable) e).futureold$inGround();
        }
        return e instanceof EntityThrownTrident && ((EntityThrownTrident) e).isInGround();
    }

    /** Whether a living thing's eyes are in a bubble column, where its air comes back. */
    public static boolean breathes(EntityLivingBase e) {
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.posY + e.getEyeHeight());
        int z = MathHelper.floor_double(e.posZ);
        return Water.isSource(e.worldObj, x, y, z) && column(e.worldObj, x, y, z) != 0;
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.world.isRemote) {
            return;
        }
        World world = event.world;
        List<Entity> falling = new ArrayList<>();
        for (Object o : new ArrayList<Object>(world.loadedEntityList)) {
            Entity e = (Entity) o;
            if (e instanceof EntityFallingBlock
                && ((EntityFallingBlock) e).func_145805_f() instanceof BlockFallingCube) {
                falling.add(e);
            }
            if (!e.isInWater()) {
                continue;
            }
            // Players move on their client
            push(e, !(e instanceof EntityPlayer));
        }
        for (Entity e : falling) {
            setConcrete((EntityFallingBlock) e);
        }
    }

    /** 26.3: falling concrete powder that reaches water lands there as concrete. */
    private static void setConcrete(EntityFallingBlock e) {
        World world = e.worldObj;
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.posY);
        int z = MathHelper.floor_double(e.posZ);
        if (!Water.has(world, x, y, z)) {
            return;
        }
        BlockFallingCube powder = (BlockFallingCube) e.func_145805_f();
        String concrete = powder.variants()
            .get(e.field_145814_a).concrete;
        if (concrete != null) {
            world.setBlock(x, y, z, Refs.block(concrete), Refs.meta(concrete), 3);
            e.setDead();
        }
    }

    // ------------------------------------------------------------------ mud, buckets

    /** 26.3's PotionItem.useOn: a water bottle on dirt, coarse dirt or rooted dirt (not from below) makes mud. */
    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {
        ItemStack held = event.entityPlayer.getCurrentEquippedItem();
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.face == 0
            || held == null
            || held.getItem() != Items.potionitem
            || held.getItemDamage() != 0) {
            return;
        }
        World world = event.world;
        Block b = world.getBlock(event.x, event.y, event.z);
        int meta = world.getBlockMetadata(event.x, event.y, event.z);
        boolean dirt = b == Blocks.dirt && meta <= 1
            || b == ModBlocks.get("rooted_dirt") && meta == ModBlocks.metaOf("rooted_dirt");
        if (!dirt) {
            return;
        }
        event.setCanceled(true);
        EntityPlayer player = event.entityPlayer;
        player.swingItem();
        if (world.isRemote) {
            FutureOld.proxy.sendClick(event);
            for (int i = 0; i < 5; i++) {
                world.spawnParticle(
                    "splash",
                    event.x + world.rand.nextDouble(),
                    event.y + 1,
                    event.z + world.rand.nextDouble(),
                    0.0D,
                    0.0D,
                    0.0D);
            }
            return;
        }
        world.setBlock(event.x, event.y, event.z, ModBlocks.get("mud"), ModBlocks.metaOf("mud"), 3);
        world.playSoundEffect(
            event.x + 0.5D,
            event.y + 0.5D,
            event.z + 0.5D,
            FutureOld.MOD_ID + ":item.bottle.empty",
            1.0F,
            1.0F);
        if (!player.capabilities.isCreativeMode) {
            ItemStack bottle = new ItemStack(Items.glass_bottle);
            if (--held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, bottle);
            } else if (!player.inventory.addItemStackToInventory(bottle)) {
                player.dropPlayerItemWithRandomChoice(bottle, false);
            }
        }
    }

    /** 26.3's HoeItem on rooted dirt: it turns into dirt and gives its hanging roots. */
    @SubscribeEvent
    public void onHoe(UseHoeEvent event) {
        World world = event.world;
        int x = event.x;
        int y = event.y;
        int z = event.z;
        if (world.getBlock(x, y, z) != ModBlocks.get("rooted_dirt")
            || world.getBlockMetadata(x, y, z) != ModBlocks.metaOf("rooted_dirt")) {
            return;
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.hoe.till", 1.0F, 1.0F);
        if (!world.isRemote) {
            world.setBlock(x, y, z, Blocks.dirt, 0, 3);
            EntityItem roots = new EntityItem(
                world,
                x + 0.5D,
                y + 1.1D,
                z + 0.5D,
                new ItemStack(Item.getItemFromBlock(ModBlocks.get("hanging_roots"))));
            roots.delayBeforeCanPickup = 10;
            world.spawnEntityInWorld(roots);
        }
        event.setResult(Event.Result.ALLOW);
    }

    /** Kelp and seagrass keep their water: a bucket takes none of it (before waterlogging's handler, waterlog/WaterlogEvents). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onFillBucket(FillBucketEvent event) {
        MovingObjectPosition hit = event.target;
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && event.world.getBlock(hit.blockX, hit.blockY, hit.blockZ) instanceof BlockSeaPlant) {
            event.setCanceled(true);
        }
    }

}
