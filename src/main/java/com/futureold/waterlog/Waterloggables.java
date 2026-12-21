package com.futureold.waterlog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockBeacon;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBrewingStand;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCake;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDaylightDetector;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDragonEgg;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockHopper;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockMobSpawner;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.BlockPistonExtension;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockSkull;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import cpw.mods.fml.common.eventhandler.Event;
import com.futureold.block.BlockBanner;
import com.futureold.block.BlockBell;
import com.futureold.block.BlockCandle;
import com.futureold.block.BlockCandleCake;
import com.futureold.block.BlockComposter;
import com.futureold.block.BlockCopperChest;
import com.futureold.block.BlockDragonHead;
import com.futureold.block.BlockEndRod;
import com.futureold.block.BlockGrindstone;
import com.futureold.block.BlockLectern;
import com.futureold.block.BlockLightningRod;
import com.futureold.block.BlockModButton;
import com.futureold.block.BlockShulkerBox;
import com.futureold.block.BlockSnifferEgg;
import com.futureold.block.BlockStonecutter;
import com.futureold.block.ModBlocks;
import com.futureold.content.Spec;
import com.futureold.waterlog.data.BlockPattern;
import com.futureold.waterlog.data.BlockRules;

/** Which blocks can hold which fluids: interface, block class, blocks.json and config; config exclusions win. */
public final class Waterloggables {

    private static volatile BlockRules rules = BlockRules.parse(Collections.emptyList(), Collections.emptyList());
    private static final List<BlockPattern> registeredPatterns = new ArrayList<>();
    private static final Map<Block, Integer> registeredBlocks = new ConcurrentHashMap<>();
    /** Metadata mask per block, computed on first use. */
    private static final Map<Block, Integer> cache = new ConcurrentHashMap<>();
    private static volatile List<String> allowedFluids = Collections.singletonList("water");

    private Waterloggables() {}

    public static void configure(List<String> blocks, List<String> excluded, List<String> fluids) {
        BlockRules parsed = BlockRules.parse(blocks, excluded);
        for (String error : parsed.errors()) {
            Waterlog.LOG.warn("Config entry ignored: {}", error);
        }
        rules = parsed;
        List<String> names = new ArrayList<>();
        for (String name : fluids) {
            String n = name.trim();
            if (n.isEmpty()) {
                continue;
            }
            if (n.equalsIgnoreCase("lava")) {
                Waterlog.LOG.warn("Lava cannot be held by blocks (see README); \"lava\" in fluids is ignored");
                continue;
            }
            names.add(n);
        }
        allowedFluids = names;
        cache.clear();
    }

    /** Logs the configured fluids that do not exist or are not supported; call once all fluids are registered. */
    public static void checkFluids() {
        for (String name : allowedFluids) {
            Fluid fluid = FluidRegistry.getFluid(name);
            if (fluid == null) {
                Waterlog.LOG.warn("Configured fluid \"{}\" does not exist", name);
            } else if (FluidKeys.kind(fluid) == FluidKeys.Kind.UNSUPPORTED) {
                Waterlog.LOG.warn(
                    "Configured fluid \"{}\" is not supported (its block is neither water nor a BlockFluidClassic)",
                    name);
            }
        }
    }

    public static void register(Block block, int meta) {
        int mask = meta < 0 ? BlockPattern.ALL_META : 1 << (meta & 15);
        registeredBlocks.merge(block, mask, (a, b) -> a | b);
        cache.remove(block);
    }

    public static void register(String pattern) {
        synchronized (registeredPatterns) {
            registeredPatterns.add(BlockPattern.parse(pattern));
        }
        cache.clear();
    }

    public static boolean isFluidAllowed(Fluid fluid) {
        return fluid != null && allowedFluids.contains(fluid.getName())
            && FluidKeys.kind(fluid) != FluidKeys.Kind.UNSUPPORTED;
    }

    /** Whether the block may hold the fluid; {@code world} null: without a position (no event). */
    public static boolean canHold(World world, int x, int y, int z, Block block, int meta, Fluid fluid) {
        if (!isFluidAllowed(fluid) || block.getMaterial() == Material.air || FluidKeys.isFluidBlock(block)) {
            return false;
        }
        boolean allowed = block instanceof IWaterloggable
            ? ((IWaterloggable) block).canBeWaterlogged(world, x, y, z, meta, fluid)
            : (metaMask(block) & 1 << (meta & 15)) != 0;
        if (world == null) {
            return allowed;
        }
        WaterloggableEvent event = new WaterloggableEvent(world, x, y, z, block, meta, fluid, allowed);
        MinecraftForge.EVENT_BUS.post(event);
        Event.Result result = event.getResult();
        return result == Event.Result.DEFAULT ? allowed : result == Event.Result.ALLOW;
    }

    private static boolean holdsByKind(Block b) {
        if (b instanceof BlockSlab) {
            // A double slab is a full block, which holds none
            return !b.isOpaqueCube() && !ModBlocks.isDoubleSlab(b);
        }
        Spec.BlockSpec spec = ModBlocks.all()
            .get(b);
        if (spec != null && spec.water) {
            return true;
        }
        // 26.3's and vanilla's kinds, plus fence gates and hoppers from Bedrock and MoreWaterlogging
        if (b instanceof BlockStairs || b instanceof BlockFence
            || b instanceof BlockFenceGate
            || b instanceof BlockWall
            || b instanceof BlockPane
            || b instanceof BlockLadder
            || b instanceof BlockSign
            || b instanceof BlockChest
            || b instanceof BlockEnderChest
            || b instanceof BlockRailBase
            || b instanceof BlockTrapDoor
            || b instanceof BlockLeavesBase
            || b instanceof BlockHopper) {
            return true;
        }
        // The mod's that share a block id with none marked in blocks.json
        if (b instanceof BlockCandle || b instanceof BlockCopperChest || b instanceof BlockLightningRod) {
            return true;
        }
        // MoreWaterlogging's
        return b instanceof BlockAnvil || b instanceof BlockBasePressurePlate
            || b instanceof BlockBeacon
            || b instanceof BlockBed
            || b instanceof BlockBrewingStand
            || b instanceof BlockButton
            || b instanceof BlockCake
            || b instanceof BlockCarpet
            || b instanceof BlockDaylightDetector
            || b instanceof BlockDoor
            || b instanceof BlockDragonEgg
            || b instanceof BlockEnchantmentTable
            || b instanceof BlockEndPortalFrame
            || b instanceof BlockLever
            || b instanceof BlockMobSpawner
            || b instanceof BlockPistonBase
            || b instanceof BlockPistonExtension
            || b instanceof BlockSkull
            || b instanceof BlockBanner
            || b instanceof BlockBell
            || b instanceof BlockCandleCake
            || b instanceof BlockComposter
            || b instanceof BlockDragonHead
            || b instanceof BlockEndRod
            || b instanceof BlockGrindstone
            || b instanceof BlockLectern
            || b instanceof BlockModButton
            || b instanceof BlockShulkerBox
            || b instanceof BlockSnifferEgg
            || b instanceof BlockStonecutter
            || b == ModBlocks.get("moss_carpet");
    }

    private static int metaMask(Block block) {
        Integer cached = cache.get(block);
        if (cached != null) {
            return cached;
        }
        int mask = holdsByKind(block) ? BlockPattern.ALL_META : 0;
        Integer registered = registeredBlocks.get(block);
        if (registered != null) {
            mask |= registered;
        }
        String id = Block.blockRegistry.getNameForObject(block);
        if (id != null) {
            int colon = id.indexOf(':');
            String modid = colon >= 0 ? id.substring(0, colon) : "minecraft";
            String name = id.substring(colon + 1);
            BlockRules r = rules;
            mask |= r.metaMask(modid, name);
            synchronized (registeredPatterns) {
                for (BlockPattern p : registeredPatterns) {
                    mask |= p.metaMask(modid, name);
                }
            }
            mask &= ~r.excludedMask(modid, name);
        }
        cache.put(block, mask);
        return mask;
    }
}
