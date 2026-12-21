package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.futureold.advancement.Triggers;
import com.futureold.block.BlockBarrier;
import com.futureold.block.BlockSeaPlant;
import com.futureold.network.SignNet;
import com.futureold.waterlog.data.ChunkMask;

import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Forge and FML events of both sides: chunk data, chunk sending, buckets, the flow ticks. */
public final class WaterlogEvents {

    @SubscribeEvent
    public void onChunkSave(ChunkDataEvent.Save event) {
        ChunkNbt.write(WaterlogState.maskOrNull(event.getChunk()), event.getData());
    }

    @SubscribeEvent
    public void onChunkLoad(ChunkDataEvent.Load event) {
        ChunkMask mask = ChunkNbt.read(event.getData());
        if (mask != null) {
            ((WaterlogChunk) event.getChunk()).futureold$wlSetMask(mask);
        }
    }

    /** Posted right after the chunk packet (vanilla S26, or the ExtendedHeight bulk packet) went to the player. */
    @SubscribeEvent
    public void onChunkWatch(ChunkWatchEvent.Watch event) {
        EntityPlayerMP player = event.player;
        World world = player.worldObj;
        int cx = event.chunk.chunkXPos;
        int cz = event.chunk.chunkZPos;
        if (world.getChunkProvider()
            .chunkExists(cx, cz)) {
            Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
            SignNet.sendWaterlogChunk(player, chunk);
        }
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.world.isRemote) {
            Spreader.tick(event.world);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        Spreader.unload(event.world);
    }

    /** Buckets waterlog or drain the clicked block, or the waterloggable block on the clicked side. */
    @SubscribeEvent
    public void onFillBucket(FillBucketEvent event) {
        MovingObjectPosition hit = event.target;
        if (!WaterlogConfig.bucket || hit == null
            || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
            || event.current == null) {
            return;
        }
        World world = event.world;
        EntityPlayer player = event.entityPlayer;
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        ItemStack result;
        if (event.current.getItem() == Items.bucket) {
            result = canUse(world, player, x, y, z, hit.sideHit, event.current) ? takeOut(world, x, y, z) : null;
            if (result != null && !world.isRemote) {
                Triggers.filledBucket(player, result);
            }
        } else {
            FluidStack contents = FluidContainerRegistry.getFluidForFilledItem(event.current);
            if (contents == null || contents.amount < FluidContainerRegistry.BUCKET_VOLUME) {
                return;
            }
            Fluid fluid = contents.getFluid();
            result = null;
            if (!player.isSneaking() && canPutIn(world, player, x, y, z, hit.sideHit, event.current, fluid)) {
                result = putIn(world, x, y, z, event.current, fluid);
            } else {
                ForgeDirection side = ForgeDirection.getOrientation(hit.sideHit);
                int nx = x + side.offsetX;
                int ny = y + side.offsetY;
                int nz = z + side.offsetZ;
                if (canPutIn(world, player, nx, ny, nz, hit.sideHit, event.current, fluid)) {
                    result = putIn(world, nx, ny, nz, event.current, fluid);
                }
            }
        }
        if (result != null) {
            event.result = result;
            event.setResult(Event.Result.ALLOW);
        }
    }

    private static boolean canUse(World world, EntityPlayer player, int x, int y, int z, int side, ItemStack stack) {
        return world.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, side, stack)
            && forBuckets(world.getBlock(x, y, z), player);
    }

    /** Whether buckets work on the block: barriers only in creative, never kelp or seagrass. */
    private static boolean forBuckets(Block block, EntityPlayer player) {
        return !(block instanceof BlockSeaPlant)
            && (!(block instanceof BlockBarrier) || player != null && player.capabilities.isCreativeMode);
    }

    private static boolean canPutIn(World world, EntityPlayer player, int x, int y, int z, int side, ItemStack stack,
        Fluid fluid) {
        return canUse(world, player, x, y, z, side, stack) && !WaterlogState.isWaterlogged(world, x, y, z)
            && Waterloggables.canHold(world, x, y, z, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z), fluid);
    }

    private static ItemStack takeOut(World world, int x, int y, int z) {
        Fluid fluid = WaterlogState.fluid(world, x, y, z);
        if (fluid == null) {
            return null;
        }
        ItemStack filled = FluidContainerRegistry.fillFluidContainer(
            new FluidStack(fluid, FluidContainerRegistry.BUCKET_VOLUME),
            new ItemStack(Items.bucket));
        if (filled == null) {
            return null;
        }
        BlockHooks.change(world, x, y, z, -1, Waterlog.FLAGS_DEFAULT);
        return filled;
    }

    private static ItemStack putIn(World world, int x, int y, int z, ItemStack bucket, Fluid fluid) {
        ItemStack empty = FluidContainerRegistry.drainFluidContainer(bucket);
        if (empty == null) {
            return null;
        }
        return pour(world, x, y, z, fluid) ? empty : null;
    }

    /** The fluid poured into the block there; in the nether water evaporates instead. */
    private static boolean pour(World world, int x, int y, int z, Fluid fluid) {
        if (world.provider.isHellWorld && fluid == FluidRegistry.WATER) {
            // Water poured in the Nether evaporates, as from a bucket in vanilla (ItemBucket.tryPlaceContainedLiquid)
            world.playSoundEffect(
                x + 0.5,
                y + 0.5,
                z + 0.5,
                "random.fizz",
                0.5F,
                2.6F + (world.rand.nextFloat() - world.rand.nextFloat()) * 0.8F);
            for (int i = 0; i < 8; i++) {
                world.spawnParticle("largesmoke", x + Math.random(), y + Math.random(), z + Math.random(), 0, 0, 0);
            }
            return true;
        }
        int key = FluidKeys.keyOf(fluid);
        return key >= 0 && BlockHooks.change(world, x, y, z, key, Waterlog.FLAGS_DEFAULT);
    }

    /** Empties a bucket into a block that holds the fluid; null for vanilla behavior. */
    public static Boolean emptyInto(World world, int x, int y, int z, Fluid fluid) {
        if (!WaterlogConfig.bucket || fluid == null) {
            return null;
        }
        if (WaterlogState.fluid(world, x, y, z) == fluid) {
            return true;
        }
        Block block = world.getBlock(x, y, z);
        return forBuckets(block, null)
            && Waterloggables.canHold(world, x, y, z, block, world.getBlockMetadata(x, y, z), fluid)
                ? (Boolean) pour(world, x, y, z, fluid)
                : null;
    }

    /** Init: an empty bucket in a dispenser takes the fluid of a waterlogged block (26.3's BucketPickup). */
    public static void registerDispensing() {
        IBehaviorDispenseItem old = (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry
            .getObject(Items.bucket);
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.bucket, new Dispense(old));
    }

    private static final class Dispense implements IBehaviorDispenseItem {

        private final IBehaviorDispenseItem old;

        Dispense(IBehaviorDispenseItem old) {
            this.old = old == null ? new BehaviorDefaultDispenseItem() : old;
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            World world = source.getWorld();
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            ItemStack filled = WaterlogConfig.bucket && forBuckets(world.getBlock(x, y, z), null)
                ? takeOut(world, x, y, z)
                : null;
            if (filled == null) {
                return this.old.dispense(source, stack);
            }
            if (--stack.stackSize > 0) {
                if (((TileEntityDispenser) source.getBlockTileEntity()).func_146019_a(filled) < 0) {
                    new BehaviorDefaultDispenseItem().dispense(source, filled);
                }
                filled = stack;
            }
            world.playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
            world.playAuxSFX(
                2000,
                source.getXInt(),
                source.getYInt(),
                source.getZInt(),
                facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
            return filled;
        }
    }
}
