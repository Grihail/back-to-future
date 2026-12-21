package com.futureold.block;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Cake with a candle, 8 colors per id (meta: variant << 1 | lit): lit, put out, eaten like cake. */
public class BlockCandleCake extends Block implements ModBlocks.HasVariants, BakedModels.Holder {

    static final int LIT = 1;

    private final Variants variants;
    private final String name;

    BlockCandleCake(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
        setBlockBounds(1.0F / 16, 0.0F, 1.0F / 16, 15.0F / 16, 14.0F / 16, 15.0F / 16);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    @Override
    public String modelName() {
        return this.name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        BakedModels.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return Blocks.cake.getIcon(side, 0);
    }

    @Override
    public int getRenderType() {
        return BakedModels.renderType;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return (world.getBlockMetadata(x, y, z) & LIT) != 0 ? 3 : 0;
    }

    /** 26.3's SHAPE: the cake (1..15 across, 8 high) and the candle on it (7..9 across, 8..14 up), in pixels. */
    public static final int[][] BOXES = { { 1, 0, 1, 15, 8, 15 }, { 7, 8, 7, 9, 14, 9 } };

    private void bounds(int[] b) {
        setBlockBounds(b[0] / 16.0F, b[1] / 16.0F, b[2] / 16.0F, b[3] / 16.0F, b[4] / 16.0F, b[5] / 16.0F);
    }

    /** Both boxes collide. */
    @Override
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, java.util.List list,
        Entity entity) {
        for (int[] b : BOXES) {
            AxisAlignedBB box = AxisAlignedBB.getBoundingBox(
                x + b[0] / 16.0D,
                y + b[1] / 16.0D,
                z + b[2] / 16.0D,
                x + b[3] / 16.0D,
                y + b[4] / 16.0D,
                z + b[5] / 16.0D);
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
    }

    /** Aimed at by its two boxes only (the outline of both: client/CandleCakeOutline). */
    @Override
    public net.minecraft.util.MovingObjectPosition collisionRayTrace(World world, int x, int y, int z,
        net.minecraft.util.Vec3 from, net.minecraft.util.Vec3 to) {
        net.minecraft.util.MovingObjectPosition best = null;
        double dist = Double.MAX_VALUE;
        for (int[] b : BOXES) {
            bounds(b);
            net.minecraft.util.MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, from, to);
            if (hit != null && hit.hitVec.squareDistanceTo(from) < dist) {
                dist = hit.hitVec.squareDistanceTo(from);
                best = hit;
            }
        }
        setBlockBounds(1.0F / 16, 0.0F, 1.0F / 16, 15.0F / 16, 14.0F / 16, 15.0F / 16);
        return best;
    }

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return world.getBlock(x, y - 1, z)
            .getMaterial()
            .isSolid();
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & LIT) != 0 && Waterlog.isWaterlogged(world, x, y, z)) {
            extinguish(world, x, y, z, meta);
        }
    }

    /** Its loot table: the candle. */
    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        return this.variants.drops(this, meta, fortune, world.rand);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Items.cake;
    }

    // ------------------------------------------------------------------ lighting, putting out, eating

    private boolean canLight(World world, int x, int y, int z, int meta) {
        return (meta & LIT) == 0 && !Waterlog.isWaterlogged(world, x, y, z);
    }

    private void extinguish(World world, int x, int y, int z, int meta) {
        world.setBlockMetadataWithNotify(x, y, z, meta & ~LIT, 3);
        world.addBlockEvent(x, y, z, this, 1, 0);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.candle.extinguish", 1.0F, 1.0F);
    }

    /** A thrown water potion puts it out (AbstractCandleBlock.extinguish): whether it was lit. */
    static boolean extinguishAt(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!(b instanceof BlockCandleCake) || (meta & LIT) == 0) {
            return false;
        }
        ((BlockCandleCake) b).extinguish(world, x, y, z, meta);
        return true;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        ItemStack held = player.getCurrentEquippedItem();
        if (held != null && (held.getItem() == Items.flint_and_steel || held.getItem() == Items.fire_charge)) {
            // FlintAndSteelItem / FireChargeItem.useOn
            if (!canLight(world, x, y, z, meta)) {
                return false;
            }
            if (!world.isRemote) {
                boolean flint = held.getItem() == Items.flint_and_steel;
                world.setBlockMetadataWithNotify(x, y, z, meta | LIT, 3);
                world.playSoundEffect(
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    flint ? "fire.ignite" : FutureOld.MOD_ID + ":item.firecharge.use",
                    1.0F,
                    flint ? world.rand.nextFloat() * 0.4F + 0.8F
                        : (world.rand.nextFloat() - world.rand.nextFloat()) * 0.2F + 1.0F);
                if (!player.capabilities.isCreativeMode) {
                    if (flint) {
                        held.damageItem(1, player);
                    } else {
                        held.stackSize--;
                    }
                }
            }
            return true;
        }
        if (held == null && hy > 0.5F && (meta & LIT) != 0) {
            if (!world.isRemote) {
                extinguish(world, x, y, z, meta);
            }
            return true;
        }
        // CakeBlock.eat on a whole cake, the candle dropped
        if (!player.canEat(false)) {
            return false;
        }
        if (!world.isRemote) {
            player.getFoodStats()
                .addStats(2, 0.1F);
            dropBlockAsItem(world, x, y, z, meta, 0);
            world.setBlock(x, y, z, Blocks.cake, 1, 3);
        }
        return true;
    }

    /** A burning arrow lights it (AbstractCandleBlock.onProjectileHit). */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.isRemote && entity instanceof EntityArrow && entity.isBurning() && canLight(world, x, y, z, meta)) {
            world.setBlockMetadataWithNotify(x, y, z, meta | LIT, 3);
        }
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (world.isRemote && id == 1) {
            world.spawnParticle("smoke", x + 0.5D, y + 1.0D, z + 0.5D, 0.0D, 0.1D, 0.0D);
        }
        return true;
    }

    /** AbstractCandleBlock.animateTick at the wick (8, 16, 8). */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        if ((world.getBlockMetadata(x, y, z) & LIT) == 0) {
            return;
        }
        double px = x + 0.5D, py = y + 1.0D, pz = z + 0.5D;
        float f = random.nextFloat();
        if (f < 0.3F) {
            world.spawnParticle("smoke", px, py, pz, 0.0D, 0.0D, 0.0D);
            if (f < 0.17F) {
                world.playSound(
                    px,
                    py,
                    pz,
                    FutureOld.MOD_ID + ":block.candle.ambient",
                    1.0F + random.nextFloat(),
                    random.nextFloat() * 0.7F + 0.3F,
                    false);
            }
        }
        FutureOld.proxy.smallFlame(world, px, py, pz);
    }

    /** CakeBlock.useItemOn: a candle on a whole cake makes it a cake with that candle. */
    public static final class Placer {

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                || event.world.getBlock(event.x, event.y, event.z) != Blocks.cake
                || event.world.getBlockMetadata(event.x, event.y, event.z) != 0) {
                return;
            }
            ItemStack held = event.entityPlayer.getHeldItem();
            if (held == null || !(Block.getBlockFromItem(held.getItem()) instanceof BlockCandle)) {
                return;
            }
            String id = ModBlocks.idOf(held) + "_cake";
            Block cake = ModBlocks.get(id);
            if (cake == null) {
                return;
            }
            event.setCanceled(true);
            event.entityPlayer.swingItem();
            if (event.world.isRemote) {
                // A click the client cancels never reaches the server: sent on by hand
                com.futureold.FutureOld.proxy.sendClick(event);
            } else {
                if (!event.entityPlayer.capabilities.isCreativeMode) {
                    held.stackSize--;
                }
                event.world.playSoundEffect(
                    event.x + 0.5D,
                    event.y + 0.5D,
                    event.z + 0.5D,
                    FutureOld.MOD_ID + ":block.cake.add_candle",
                    1.0F,
                    1.0F);
                event.world.setBlock(event.x, event.y, event.z, cake, ModBlocks.metaOf(id), 3);
            }
        }
    }
}
