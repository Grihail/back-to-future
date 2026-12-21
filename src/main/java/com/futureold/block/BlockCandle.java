package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Candles: up to 4 of one color in a block, lit by fire items, put out by hand or water. */
public class BlockCandle extends Block implements ModBlocks.HasVariants, BakedModels.Holder {

    static final int LIT = 4;
    /** 26.3's PARTICLE_OFFSETS: the wicks by count, in pixels. */
    private static final int[][][] WICKS = { { { 8, 8, 8 } }, { { 6, 7, 8 }, { 10, 8, 7 } },
        { { 8, 5, 10 }, { 6, 7, 8 }, { 9, 8, 7 } }, { { 7, 5, 9 }, { 10, 7, 9 }, { 6, 7, 6 }, { 9, 8, 6 } } };
    /** 26.3's SHAPES by count: x0, z0, x1, z1 (all 6 high). */
    private static final int[][] SHAPES = { { 7, 7, 9, 9 }, { 5, 6, 11, 9 }, { 5, 6, 10, 11 }, { 5, 5, 11, 10 } };

    private final Variants variants;
    private final String name;

    BlockCandle(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
    }

    static int count(int meta) {
        return (meta & 3) + 1;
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
        return BakedModels.particle(this.name);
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
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & LIT) != 0 ? 3 * count(meta) : 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int[] s = SHAPES[world.getBlockMetadata(x, y, z) & 3];
        float p = 1.0F / 16;
        setBlockBounds(s[0] * p, 0.0F, s[1] * p, s[2] * p, 6 * p, s[3] * p);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ standing; drops as many as there are

    @Override
    public boolean canBlockStay(World world, int x, int y, int z) {
        return BlockLantern.holdsCenter(world, x, y - 1, z, ForgeDirection.UP);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canBlockStay(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canBlockStay(world, x, y, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & LIT) != 0 && Waterlog.isWaterlogged(world, x, y, z)) {
            extinguish(world, x, y, z, meta);
        }
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
    }

    @Override
    public int quantityDropped(int meta, int fortune, Random random) {
        return count(meta);
    }

    // ------------------------------------------------------------------ lighting and putting out

    private boolean canLight(World world, int x, int y, int z, int meta) {
        return (meta & LIT) == 0 && !Waterlog.isWaterlogged(world, x, y, z);
    }

    private void light(World world, int x, int y, int z, int meta) {
        world.setBlockMetadataWithNotify(x, y, z, meta | LIT, 3);
    }

    /** AbstractCandleBlock.isLit and extinguish at a place (a thrown water potion's): whether it was lit. */
    public static boolean extinguishAt(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!(b instanceof BlockCandle) || (meta & LIT) == 0) {
            return BlockCandleCake.extinguishAt(world, x, y, z);
        }
        ((BlockCandle) b).extinguish(world, x, y, z, meta);
        return true;
    }

    /** 26.3's extinguish: dark again, a puff of smoke from each wick (the clients' block event). */
    private void extinguish(World world, int x, int y, int z, int meta) {
        world.setBlockMetadataWithNotify(x, y, z, meta & ~LIT, 3);
        world.addBlockEvent(x, y, z, this, 1, count(meta));
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.candle.extinguish", 1.0F, 1.0F);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null) {
            if ((meta & LIT) == 0) {
                return false;
            }
            if (!world.isRemote) {
                extinguish(world, x, y, z, meta);
            }
            return true;
        }
        boolean flint = held.getItem() == Items.flint_and_steel;
        if (!flint && held.getItem() != Items.fire_charge || !canLight(world, x, y, z, meta)) {
            return false;
        }
        if (!world.isRemote) {
            light(world, x, y, z, meta);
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

    /** A burning arrow lights them (26.3's onProjectileHit). */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        int meta = world.getBlockMetadata(x, y, z);
        if (!world.isRemote && entity instanceof EntityArrow && entity.isBurning() && canLight(world, x, y, z, meta)) {
            light(world, x, y, z, meta);
        }
    }

    @Override
    public boolean onBlockEventReceived(World world, int x, int y, int z, int id, int param) {
        if (world.isRemote && id == 1) {
            for (int[] w : WICKS[Math.max(0, Math.min(3, param - 1))]) {
                world.spawnParticle("smoke", x + w[0] / 16.0D, y + w[1] / 16.0D, z + w[2] / 16.0D, 0.0D, 0.1D, 0.0D);
            }
        }
        return true;
    }

    /** 26.3's animateTick: from each lit wick a small flame, now and then smoke and a crackle. */
    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & LIT) == 0) {
            return;
        }
        for (int[] w : WICKS[meta & 3]) {
            double px = x + w[0] / 16.0D;
            double py = y + w[1] / 16.0D;
            double pz = z + w[2] / 16.0D;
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
    }

    // ------------------------------------------------------------------ the item: one more on candles of its color

    public static class ItemCandle extends ItemFlatVariants {

        public ItemCandle(Block block) {
            super(block);
        }

        private boolean addsTo(World world, int x, int y, int z, ItemStack stack) {
            if (world.getBlock(x, y, z) != this.field_150939_a) {
                return false;
            }
            int meta = world.getBlockMetadata(x, y, z);
            Variants v = ((BlockCandle) this.field_150939_a).variants;
            return (meta & 3) != 3 && v.index(meta) == v.index(stack.getItemDamage());
        }

        /** The candles one more goes to: the ones clicked, else the ones beside the face clicked; or null. */
        private int[] target(World world, int x, int y, int z, int side, ItemStack stack) {
            if (world.getBlock(x, y, z) == this.field_150939_a) {
                return addsTo(world, x, y, z, stack) ? new int[] { x, y, z } : null;
            }
            int ax = x + Facing.offsetsXForSide[side];
            int ay = y + Facing.offsetsYForSide[side];
            int az = z + Facing.offsetsZForSide[side];
            return addsTo(world, ax, ay, az, stack) ? new int[] { ax, ay, az } : null;
        }

        /** The client asks before sending a click: room beside the candles is not needed to add one. */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean func_150936_a(World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
            return target(world, x, y, z, side, stack) != null
                || super.func_150936_a(world, x, y, z, side, player, stack);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            int[] t = player.isSneaking() ? null : target(world, x, y, z, side, stack);
            if (t == null) {
                return super.onItemUse(stack, player, world, x, y, z, side, hx, hy, hz);
            }
            x = t[0];
            y = t[1];
            z = t[2];
            Block candle = this.field_150939_a;
            if (!world.isRemote) {
                world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) + 1, 3);
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                candle.stepSound.func_150496_b(),
                (candle.stepSound.getVolume() + 1.0F) / 2.0F,
                candle.stepSound.getPitch() * 0.8F);
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
            return true;
        }
    }

}
