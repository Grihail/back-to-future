package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

/** One step of a sculk catalyst charge: grows veins, turns blocks into sculk, decays. */
final class SculkSpread {

    private static List<String> replaceable;
    /** 26.3's non-corner neighbours: the 18 places round one that share a face or an edge with it. */
    private static final List<int[]> NEIGHBOURS = new ArrayList<>();

    static {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int n = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                    if (n == 1 || n == 2) {
                        NEIGHBOURS.add(new int[] { dx, dy, dz });
                    }
                }
            }
        }
    }

    private SculkSpread() {}

    private static synchronized List<String> replaceableRefs() {
        if (replaceable == null) {
            try (InputStream in = SculkSpread.class.getResourceAsStream("/assets/futureold/sculk.json")) {
                replaceable = new Gson()
                    .fromJson(new InputStreamReader(in, "UTF-8"), new TypeToken<List<String>>() {}.getType());
            } catch (Exception e) {
                FutureOld.LOGGER.error("sculk.json", e);
                replaceable = new ArrayList<>();
            }
        }
        return replaceable;
    }

    static boolean replaceable(World world, int x, int y, int z) {
        return ModBlocks.isAny(replaceableRefs(), world, x, y, z);
    }

    private static BlockGlowLichen vein() {
        return (BlockGlowLichen) ModBlocks.get("sculk_vein");
    }

    private static boolean isVein(Block b) {
        return b instanceof BlockGlowLichen && ((BlockGlowLichen) b).sculk;
    }

    private static boolean isSculk(World world, int x, int y, int z) {
        return "sculk".equals(ModBlocks.idAt(world, x, y, z));
    }

    private static boolean isGrowth(Block b) {
        return b instanceof BlockSculkSensor || b instanceof BlockSculkShrieker;
    }

    static void update(World world, BlockSculkCatalyst.Tile tile, BlockSculkCatalyst.Cursor c, Random r) {
        Block b = world.getBlock(c.x, c.y, c.z);
        if (!isVein(b) && !isSculk(world, c.x, c.y, c.z) && BlockSculkCatalyst.isAir(world, c.x, c.y, c.z)) {
            // Air: veins over the faces round it that sculk can take
            placeVeins(world, c.x, c.y, c.z);
            b = world.getBlock(c.x, c.y, c.z);
        }
        if (isVein(b)) {
            c.charge = useVeinCharge(world, c, r);
        } else if (isSculk(world, c.x, c.y, c.z)) {
            c.charge = useSculkCharge(world, tile, c, r);
        } else {
            c.charge = c.decayDelay > 0 ? c.charge : 0;
            c.decayDelay = Math.max(0, c.decayDelay - 1);
        }
        if (c.charge > 0) {
            move(world, c, r);
        }
        c.updateDelay = 1;
    }

    /** Veins in a place of air on its faces whose block sculk can take. */
    private static void placeVeins(World world, int x, int y, int z) {
        BlockGlowLichen vein = vein();
        int mask = vein.mask(world, x, y, z);
        int add = 0;
        for (int f = 0; f < 6; f++) {
            if (replaceable(
                world,
                x + Facing.offsetsXForSide[f],
                y + Facing.offsetsYForSide[f],
                z + Facing.offsetsZForSide[f])) {
                add |= 1 << f;
            }
        }
        if ((add & ~mask) != 0 && (mask != 0 || BlockSculkCatalyst.isAir(world, x, y, z))) {
            vein.set(world, x, y, z, mask | add);
        }
    }

    /** 26.3's SculkVeinBlock.attemptPlaceSculk: the first block a vein lies on that sculk can take turns into it. */
    private static int useVeinCharge(World world, BlockSculkCatalyst.Cursor c, Random r) {
        BlockGlowLichen vein = vein();
        int mask = vein.mask(world, c.x, c.y, c.z);
        for (int f = 0; f < 6; f++) {
            if ((mask & 1 << f) == 0) {
                continue;
            }
            int nx = c.x + Facing.offsetsXForSide[f];
            int ny = c.y + Facing.offsetsYForSide[f];
            int nz = c.z + Facing.offsetsZForSide[f];
            if (!replaceable(world, nx, ny, nz)) {
                continue;
            }
            world.setBlock(nx, ny, nz, ModBlocks.get("sculk"), ModBlocks.metaOf("sculk"), 3);
            world
                .playSoundEffect(nx + 0.5D, ny + 0.5D, nz + 0.5D, FutureOld.MOD_ID + ":block.sculk.spread", 1.0F, 1.0F);
            // Veins grow round the new sculk; those lying on it go
            for (int d = 0; d < 6; d++) {
                int ax = nx + Facing.offsetsXForSide[d];
                int ay = ny + Facing.offsetsYForSide[d];
                int az = nz + Facing.offsetsZForSide[d];
                if (BlockSculkCatalyst.isAir(world, ax, ay, az) || isVein(world.getBlock(ax, ay, az))) {
                    placeVeins(world, ax, ay, az);
                }
                if (isVein(world.getBlock(ax, ay, az))) {
                    int m = vein.mask(world, ax, ay, az);
                    int back = d ^ 1;
                    if ((m & 1 << back) != 0) {
                        vein.set(world, ax, ay, az, m & ~(1 << back));
                    }
                }
            }
            return c.charge - 1;
        }
        return r.nextInt(BlockSculkCatalyst.CHARGE_DECAY) == 0 ? (int) (c.charge * 0.5F) : c.charge;
    }

    /** 26.3's SculkBlock.attemptUseCharge: a growth now and then, the charge decaying. */
    private static int useSculkCharge(World world, BlockSculkCatalyst.Tile tile, BlockSculkCatalyst.Cursor c,
        Random r) {
        int charge = c.charge;
        if (charge == 0 || r.nextInt(BlockSculkCatalyst.CHARGE_DECAY) != 0) {
            return charge;
        }
        double dx = c.x - tile.xCoord;
        double dy = c.y - tile.yCoord;
        double dz = c.z - tile.zCoord;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean near = dist < BlockSculkCatalyst.NO_GROWTH_RADIUS;
        if (!near && canPlaceGrowth(world, c.x, c.y, c.z)) {
            int cost = BlockSculkCatalyst.GROWTH_COST;
            if (r.nextInt(cost) < charge) {
                Block growth = r.nextInt(11) == 0 ? ModBlocks.get("sculk_shrieker") : ModBlocks.get("sculk_sensor");
                world.setBlock(c.x, c.y + 1, c.z, growth, 0, 3);
                world.playSoundEffect(c.x + 0.5D, c.y + 1.5D, c.z + 0.5D, growth.stepSound.func_150496_b(), 1.0F, 1.0F);
            }
            return Math.max(0, charge - cost);
        }
        if (r.nextInt(BlockSculkCatalyst.ADDITIONAL_DECAY) != 0) {
            return charge;
        }
        if (near) {
            return charge - 1;
        }
        // 26.3's getDecayPenalty: more the farther it got
        int i = BlockSculkCatalyst.NO_GROWTH_RADIUS;
        float f = (float) ((dist - i) * (dist - i));
        int j = (24 - i) * (24 - i);
        float g = Math.min(1.0F, f / j);
        return charge - Math.max(1, (int) (charge * g * 0.5F));
    }

    /** Air or a water source above, and no more than two sensors or shriekers near (26.3's canPlaceGrowth). */
    private static boolean canPlaceGrowth(World world, int x, int y, int z) {
        if (!BlockSculkCatalyst.isAir(world, x, y + 1, z)) {
            return false;
        }
        int n = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    if (isGrowth(world.getBlock(x + dx, y + dy, z + dz)) && ++n > 2) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 26.3's getValidMovementPos: onto sculk or a vein round it, a vein on what sculk can take first. */
    private static void move(World world, BlockSculkCatalyst.Cursor c, Random r) {
        List<int[]> order = new ArrayList<>(NEIGHBOURS);
        Collections.shuffle(order, r);
        int[] to = null;
        for (int[] o : order) {
            int x = c.x + o[0];
            int y = c.y + o[1];
            int z = c.z + o[2];
            Block b = world.getBlock(x, y, z);
            if (!isVein(b) && !isSculk(world, x, y, z)) {
                continue;
            }
            to = new int[] { x, y, z };
            if (isVein(b) && substrate(world, x, y, z)) {
                break;
            }
        }
        if (to != null) {
            c.x = to[0];
            c.y = to[1];
            c.z = to[2];
            c.decayDelay = 1;
        }
    }

    private static boolean substrate(World world, int x, int y, int z) {
        int mask = vein().mask(world, x, y, z);
        for (int f = 0; f < 6; f++) {
            if ((mask & 1 << f) != 0 && replaceable(
                world,
                x + Facing.offsetsXForSide[f],
                y + Facing.offsetsYForSide[f],
                z + Facing.offsetsZForSide[f])) {
                return true;
            }
        }
        return false;
    }

}
