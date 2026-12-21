package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.IGrowable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Behaviors of the mod's blocks that need a hook of their own. */
public final class BlockEvents {

    /** 26.3's hot floor: a fire damage, so fire resistance keeps it off. */
    public static final DamageSource HOT_FLOOR = new DamageSource("hotFloor").setFireDamage();
    /** 26.3's stalagmite: falling on the tip of one. */
    public static final DamageSource STALAGMITE = new DamageSource("stalagmite");

    /** What the mod's blocks keep of a world goes with it. */
    @SubscribeEvent
    public void onWorldUnload(net.minecraftforge.event.world.WorldEvent.Unload event) {
        BlockBeehive.forgetBroken(event.world);
    }

    /** 26.3's jumpFactor: off honey half as high. */
    @SubscribeEvent
    public void onJump(LivingEvent.LivingJumpEvent event) {
        float f = BlockSticky.factor(event.entityLiving, true);
        if (f != 1.0F) {
            event.entityLiving.motionY *= f;
        }
    }

    /** Magma blocks burn what stands on them every tick, unless it sneaks or is fire-immune. */
    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase e = event.entityLiving;
        if (e.worldObj.isRemote || !e.onGround || e.isSneaking() || e.isImmuneToFire()) {
            return;
        }
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.boundingBox.minY - 0.05D);
        int z = MathHelper.floor_double(e.posZ);
        Block b = e.worldObj.getBlock(x, y, z);
        if (b instanceof BlockCube && ((BlockCube) b).isMagma(e.worldObj.getBlockMetadata(x, y, z))) {
            e.attackEntityFrom(HOT_FLOOR, 1.0F);
        }
    }

    /** What the wither kills leaves a wither rose, or drops one if it cannot be placed. */
    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        EntityLivingBase e = event.entityLiving;
        World world = e.worldObj;
        Entity killer = event.source.getEntity();
        if (world.isRemote || !(killer instanceof EntityWither || e.func_94060_bK() instanceof EntityWither)) {
            return;
        }
        Block rose = ModBlocks.get("wither_rose");
        int meta = ModBlocks.metaOf("wither_rose");
        int x = MathHelper.floor_double(e.posX);
        int y = MathHelper.floor_double(e.posY);
        int z = MathHelper.floor_double(e.posZ);
        if (world.getGameRules()
            .getGameRuleBooleanValue("mobGriefing") && world.isAirBlock(x, y, z)
            && ((BlockModPlant) rose).canReplace(world, x, y, z, 1, new ItemStack(rose, 1, meta))) {
            world.setBlock(x, y, z, rose, meta, 3);
            return;
        }
        EntityItem item = new EntityItem(
            world,
            e.posX,
            e.posY,
            e.posZ,
            new ItemStack(Item.getItemFromBlock(rose), 1, meta));
        item.delayBeforeCanPickup = 10;
        world.spawnEntityInWorld(item);
    }

    /** Bone meal on a face into a water source grows seagrass around it. */
    @SubscribeEvent
    public void onBoneMeal(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        World world = event.world;
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || held == null
            || held.getItem() != Items.dye
            || held.getItemDamage() != 15) {
            return;
        }
        int x = event.x;
        int y = event.y;
        int z = event.z;
        Block clicked = world.getBlock(x, y, z);
        if (clicked instanceof IGrowable && !(clicked instanceof BlockGrass && !world.isAirBlock(x, y + 1, z))
            && ((IGrowable) clicked).func_149851_a(world, x, y, z, world.isRemote)) {
            return;
        }
        int face = event.face;
        int wx = x + Facing.offsetsXForSide[face];
        int wy = y + Facing.offsetsYForSide[face];
        int wz = z + Facing.offsetsZForSide[face];
        if (!Support.full(world, x, y, z, ForgeDirection.getOrientation(face)) || !Water.isSource(world, wx, wy, wz)) {
            return;
        }
        event.setCanceled(true);
        if (world.isRemote) {
            FutureOld.proxy.sendClick(event);
            return;
        }
        Block seagrass = ModBlocks.get("seagrass");
        Random r = world.rand;
        for (int i = 0; i < 128; i++) {
            int px = wx;
            int py = wy;
            int pz = wz;
            boolean blocked = false;
            for (int j = 0; j < i / 16; j++) {
                px += r.nextInt(3) - 1;
                py += (r.nextInt(3) - 1) * r.nextInt(3) / 2;
                pz += r.nextInt(3) - 1;
                if (world.getBlock(px, py, pz)
                    .isNormalCube(world, px, py, pz)) {
                    blocked = true;
                    break;
                }
            }
            if (blocked || !seagrass.canPlaceBlockAt(world, px, py, pz)) {
                // Seagrass already there: tall seagrass, now and then
                if (!blocked && world.getBlock(px, py, pz) == seagrass
                    && ((IGrowable) seagrass).func_149851_a(world, px, py, pz, false)
                    && r.nextInt(10) == 0) {
                    ((IGrowable) seagrass).func_149853_b(world, r, px, py, pz);
                }
                continue;
            }
            world.setBlock(px, py, pz, seagrass, 0, 3);
            if (!Waterlog.isWaterlogged(world, px, py, pz)) {
                Waterlog.setWaterlogged(world, px, py, pz);
            }
        }
        com.futureold.item.BoneMealSounds.grown(world, 2005, wx, wy, wz, 0);
        if (!player.capabilities.isCreativeMode) {
            held.stackSize--;
        }
    }

    /** An axe strips logs, wood, stems, hyphae and bamboo blocks, keeping their axis. */
    @SubscribeEvent
    public void onStrip(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || held == null
            || !(held.getItem() instanceof net.minecraft.item.ItemAxe || held.getItem()
                .getToolClasses(held)
                .contains("axe"))) {
            return;
        }
        World world = event.world;
        int x = event.x;
        int y = event.y;
        int z = event.z;
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        String id = null;
        int axis = meta & 12;
        if (b == net.minecraft.init.Blocks.log || b == net.minecraft.init.Blocks.log2) {
            String[] woods = b == net.minecraft.init.Blocks.log ? new String[] { "oak", "spruce", "birch", "jungle" }
                : new String[] { "acacia", "dark_oak", null, null };
            String w = woods[meta & 3];
            if (w == null) {
                return;
            }
            if (axis == 12) {
                id = "stripped_" + w + "_wood";
                axis = 0;
            } else {
                id = "stripped_" + w + "_log";
            }
        } else {
            String own = ModBlocks.idAt(world, x, y, z);
            if (own != null && !own.startsWith("stripped_") && ModBlocks.get("stripped_" + own) != null) {
                id = "stripped_" + own;
            }
        }
        Block to = id == null ? null : ModBlocks.get(id);
        if (to == null) {
            return;
        }
        event.setCanceled(true);
        player.swingItem();
        if (world.isRemote) {
            FutureOld.proxy.sendClick(event);
            return;
        }
        world.setBlock(x, y, z, to, ModBlocks.metaOf(id) | axis, 3);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.axe.strip", 1.0F, 1.0F);
        if (!player.capabilities.isCreativeMode) {
            held.damageItem(1, player);
        }
    }

    /** A shovel turns grass and dirt-like blocks with air above into a dirt path. */
    @SubscribeEvent
    public void onFlatten(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.face == 0 || held == null
            || !(held.getItem() instanceof net.minecraft.item.ItemSpade || held.getItem()
                .getToolClasses(held)
                .contains("shovel"))) {
            return;
        }
        World world = event.world;
        int x = event.x;
        int y = event.y;
        int z = event.z;
        if (!turnsIntoDirtPath(world, x, y, z) || !world.isAirBlock(x, y + 1, z)) {
            return;
        }
        Block path = ModBlocks.get("dirt_path");
        if (path == null) {
            return;
        }
        event.setCanceled(true);
        player.swingItem();
        if (world.isRemote) {
            FutureOld.proxy.sendClick(event);
            return;
        }
        world.setBlock(x, y, z, path, ModBlocks.metaOf("dirt_path"), 3);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.shovel.flatten", 1.0F, 1.0F);
        Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, player);
        if (!player.capabilities.isCreativeMode) {
            held.damageItem(1, player);
        }
    }

    /** The tag turns_into_dirt_path: 1.7.10's dirt holds coarse dirt (meta 1) and podzol (2). */
    private static boolean turnsIntoDirtPath(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == net.minecraft.init.Blocks.grass || b == net.minecraft.init.Blocks.mycelium) {
            return true;
        }
        if (b == net.minecraft.init.Blocks.dirt) {
            return world.getBlockMetadata(x, y, z) <= 2;
        }
        return "rooted_dirt".equals(ModBlocks.idAt(world, x, y, z));
    }

}
