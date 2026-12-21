package com.futureold.block;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Stalactites under a fluid drip it into a cauldron below; mud above them dries into clay. */
public final class Drips {

    static final int WATER = 1;
    static final int LAVA = 2;
    /** How far the stalactite and the cauldron may be. */
    private static final int REACH = 11;

    private static final class Fill {

        final World world;
        final int x;
        final int y;
        final int z;
        final int fluid;
        int delay;

        Fill(World world, int x, int y, int z, int fluid, int delay) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.fluid = fluid;
            this.delay = delay;
        }
    }

    private static final List<Fill> PENDING = new ArrayList<>();

    /** The event handler; the rest is static. */
    public Drips() {}

    private static boolean isStalactite(World world, int x, int y, int z, Block spike) {
        return world.getBlock(x, y, z) == spike && (world.getBlockMetadata(x, y, z) & 8) != 0;
    }

    /** Y of the dripstone block the stalactite hangs from, or -1. */
    static int root(World world, int x, int y, int z, Block spike) {
        int top = y;
        for (int i = 0; i < REACH && isStalactite(world, x, top + 1, z, spike); i++) {
            top++;
        }
        // Any solid block (26.3 wants a dripstone block; asked for)
        Block above = world.getBlock(x, top + 1, z);
        return above.getMaterial()
            .isSolid() && above.isOpaqueCube() ? top + 1 : -1;
    }

    /** The fluid on the root of the stalactite at (x, y, z): water (mud gives it too), lava, or 0. */
    static int fluidAbove(World world, int x, int y, int z, Block spike) {
        int root = root(world, x, y, z, spike);
        if (root < 0) {
            return 0;
        }
        int ay = root + 1;
        Block above = world.getBlock(x, ay, z);
        if (above instanceof BlockCube && ((BlockCube) above).isMud(world.getBlockMetadata(x, ay, z))
            && !world.provider.isHellWorld) {
            return WATER;
        }
        boolean source = world.getBlockMetadata(x, ay, z) == 0;
        if (above.getMaterial() == Material.water && source || Waterlog.isWaterlogged(world, x, ay, z)) {
            return WATER;
        }
        return above.getMaterial() == Material.lava && source ? LAVA : 0;
    }

    /** A random tick of the stalactite whose top block is (x, y, z). */
    static void randomTick(World world, int x, int y, int z, Block spike, Random random) {
        float r = random.nextFloat();
        if (r > 0.17578125F && r > 0.05859375F) {
            return;
        }
        if (!isStalactite(world, x, y, z, spike) || isStalactite(world, x, y + 1, z, spike)) {
            return;
        }
        int fluid = fluidAbove(world, x, y, z, spike);
        if (fluid == 0 || r >= (fluid == WATER ? 0.17578125F : 0.05859375F)) {
            return;
        }
        int tip = -1;
        for (int ty = y, i = 0; i < REACH && isStalactite(world, x, ty, z, spike); ty--, i++) {
            if ((world.getBlockMetadata(x, ty, z) & 7) == 0) {
                tip = ty;
                break;
            }
        }
        if (tip < 0) {
            return;
        }
        // Mud on the dripstone block dries into clay
        int ay = root(world, x, y, z, spike) + 1;
        Block above = world.getBlock(x, ay, z);
        if (fluid == WATER && above instanceof BlockCube
            && ((BlockCube) above).isMud(world.getBlockMetadata(x, ay, z))) {
            world.setBlock(x, ay, z, Blocks.clay, 0, 3);
            sound(world, x, tip, z, "block.pointed_dripstone.drip_water");
            return;
        }
        for (int cy = tip - 1; cy > tip - 1 - REACH; cy--) {
            Block b = world.getBlock(x, cy, z);
            boolean lavaCauldron = b == ModBlocks.get("lava_cauldron");
            if (b == Blocks.cauldron || lavaCauldron) {
                int meta = world.getBlockMetadata(x, cy, z);
                boolean room = lavaCauldron ? fluid == LAVA && BlockLavaCauldron.level(meta) < 3
                    : fluid == WATER ? meta < 3 : meta == 0;
                if (room) {
                    sound(world, x, tip, z, "block.pointed_dripstone.drip_" + (fluid == WATER ? "water" : "lava"));
                    PENDING.add(new Fill(world, x, cy, z, fluid, 50 + tip - cy));
                }
                return;
            }
            if (!b.isAir(world, x, cy, z) && (b.getMaterial()
                .isLiquid() || b.getCollisionBoundingBoxFromPool(world, x, cy, z) != null)) {
                return;
            }
        }
    }

    private static void sound(World world, int x, int y, int z, String name) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":" + name,
            2.0F,
            0.6F + world.rand.nextFloat() * 0.4F);
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        for (Iterator<Fill> it = PENDING.iterator(); it.hasNext();) {
            Fill f = it.next();
            if (f.world != event.world || --f.delay > 0) {
                continue;
            }
            it.remove();
            World w = f.world;
            Block cauldron = w.getBlock(f.x, f.y, f.z);
            if (cauldron == ModBlocks.get("lava_cauldron") && f.fluid == LAVA) {
                int level = BlockLavaCauldron.level(w.getBlockMetadata(f.x, f.y, f.z));
                if (level < 3) {
                    w.setBlockMetadataWithNotify(f.x, f.y, f.z, BlockLavaCauldron.metaOf(level + 1), 3);
                    sound(w, f.x, f.y, f.z, "block.pointed_dripstone.drip_lava_into_cauldron");
                }
                continue;
            }
            if (cauldron != Blocks.cauldron) {
                continue;
            }
            int meta = w.getBlockMetadata(f.x, f.y, f.z);
            if (f.fluid == WATER && meta < 3) {
                w.setBlockMetadataWithNotify(f.x, f.y, f.z, meta + 1, 2);
                w.func_147453_f(f.x, f.y, f.z, Blocks.cauldron);
                sound(w, f.x, f.y, f.z, "block.pointed_dripstone.drip_water_into_cauldron");
            } else if (f.fluid == LAVA && meta == 0) {
                w.setBlock(f.x, f.y, f.z, ModBlocks.get("lava_cauldron"), BlockLavaCauldron.metaOf(1), 3);
                sound(w, f.x, f.y, f.z, "block.pointed_dripstone.drip_lava_into_cauldron");
            }
        }
    }

    /** Client drip particles from a stalactite tip, more often with fluid above. */
    static void particles(World world, int x, int y, int z, Block spike, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0 || (meta & 7) != 0) {
            return;
        }
        float r = random.nextFloat();
        if (r > 0.12F) {
            return;
        }
        // only stalactites hanging from dripstone drip; without fluid above, only now and then
        if (root(world, x, y, z, spike) < 0) {
            return;
        }
        int fluid = fluidAbove(world, x, y, z, spike);
        if (r < 0.02F || fluid != 0) {
            boolean lava = fluid == 0 ? world.provider.isHellWorld : fluid == LAVA;
            FutureOld.proxy.drip(world, x + 0.5D, y + 1 - 0.6875D - 0.0625D, z + 0.5D, lava);
        }
    }

}
