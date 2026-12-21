package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Big dripleaf leaf and stem: meta is facing plus tilt; tilts under weight, a signal keeps it level. */
public class BlockBigDripleaf extends Block implements IGrowable, BakedModels.Holder {

    static final int NONE = 0;
    static final int UNSTABLE = 1;
    static final int PARTIAL = 2;
    static final int FULL = 3;
    /** Ticks until the next tilt (none: never). */
    private static final int[] DELAY = { -1, 10, 10, 100 };
    /** The way it faces (south, west, north, east): the stem is 4 pixels behind the middle. */
    private static final int[] DX = { 0, 1, 0, -1 };
    private static final int[] DZ = { -1, 0, 1, 0 };

    private final String name;
    private final boolean stem;

    BlockBigDripleaf(Spec.BlockSpec spec, Material material) {
        super(material);
        this.name = spec.name;
        this.stem = spec.name.equals("big_dripleaf_stem");
        // Dims light like water, so a plant at the surface doesn't let skylight reach the bottom.
        setLightOpacity(1);
    }

    @Override
    public String modelName() {
        return this.name;
    }

    static Block leaf() {
        return ModBlocks.get("big_dripleaf");
    }

    static Block stem() {
        return ModBlocks.get("big_dripleaf_stem");
    }

    static int tilt(int meta) {
        return meta >> 2 & 3;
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

    // ------------------------------------------------------------------ shape

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if (this.stem) {
            // A column 6 pixels wide, behind the middle
            float p = 1.0F / 16;
            float ox = DX[meta & 3] * 4 * p;
            float oz = DZ[meta & 3] * 4 * p;
            setBlockBounds(5 * p + ox, 0, 5 * p + oz, 11 * p + ox, 1, 11 * p + oz);
            return;
        }
        setBlockBounds(0, 0, 0, 1, tilt(meta) >= PARTIAL ? 13.0F / 16 : 15.0F / 16, 1);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 15.0F / 16, 1);
    }

    /** The leaf holds what stands on it, less when it tilts, nothing fully tilted; the stem nothing. */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if (this.stem) {
            return null;
        }
        int tilt = tilt(world.getBlockMetadata(x, y, z));
        if (tilt == FULL) {
            return null;
        }
        return AxisAlignedBB
            .getBoundingBox(x, y + 11.0D / 16, z, x + 1, y + (tilt == PARTIAL ? 13.0D : 15.0D) / 16, z + 1);
    }

    // ------------------------------------------------------------------ where it lives

    /** 26.3's supports_big_dripleaf: clay, moss and the dirt blocks. */
    static boolean supports(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.dirt || b == Blocks.grass || b == Blocks.mycelium || b == Blocks.farmland || b == Blocks.clay) {
            return true;
        }
        String id = ModBlocks.idAt(world, x, y, z);
        return "moss_block".equals(id) || "rooted_dirt".equals(id)
            || "mud".equals(id)
            || "muddy_mangrove_roots".equals(id);
    }

    private static boolean isPlant(Block b) {
        return b == leaf() || b == stem();
    }

    /** 26.3's canGrowInto: air, water, a small dripleaf. */
    static boolean canGrowInto(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return y <= com.futureold.compat.Height.maxY(world)
            && (b.isAir(world, x, y, z) || b.getMaterial() == Material.water || b == ModBlocks.get("small_dripleaf"));
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && canStay(world, x, y, z);
    }

    private boolean canStay(World world, int x, int y, int z) {
        Block below = world.getBlock(x, y - 1, z);
        if (!isPlant(below) && !supports(world, x, y - 1, z)) {
            return false;
        }
        // The stem holds the plant up: a stem or the leaf above it
        return !this.stem || isPlant(world.getBlock(x, y + 1, z));
    }

    /** Facing as the plant below it, or the placer. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing;
        if (isPlant(world.getBlock(x, y - 1, z))) {
            facing = world.getBlockMetadata(x, y - 1, z) & 3;
        } else {
            facing = (MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) + 2) & 3;
        }
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (world.isRemote) {
            return;
        }
        if (this.stem) {
            if (!canStay(world, x, y, z)) {
                world.scheduleBlockUpdate(x, y, z, this, 1);
            }
            return;
        }
        if (!canStay(world, x, y, z)) {
            world.func_147480_a(x, y, z, false);
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        // A leaf put on it: it is stem now
        if (world.getBlock(x, y + 1, z) == this) {
            place(world, x, y, z, stem(), meta & 3);
            return;
        }
        if (world.isBlockIndirectlyGettingPowered(x, y, z)) {
            resetTilt(world, x, y, z, meta);
        }
    }

    /** Puts a part of the plant, keeping the water of the place. */
    static void place(World world, int x, int y, int z, Block part, int facing) {
        boolean water = Water.isSource(world, x, y, z) || Waterlog.isWaterlogged(world, x, y, z);
        world.setBlock(x, y, z, part, facing, 3);
        if (water && !Waterlog.isWaterlogged(world, x, y, z)) {
            Waterlog.setWaterlogged(world, x, y, z);
        }
    }

    /** 26.3's placeWithRandomHeight: 2 to 5 blocks up into what it can grow into, a leaf on top. */
    static void placeWithRandomHeight(World world, Random random, int x, int y, int z, int facing) {
        int height = 2 + random.nextInt(4);
        int n = 0;
        while (n < height && canGrowInto(world, x, y + n, z)) {
            n++;
        }
        if (n == 0) {
            return;
        }
        int top = y + n - 1;
        for (int k = y; k < top; k++) {
            place(world, x, k, z, stem(), facing);
        }
        place(world, x, top, z, leaf(), facing);
    }

    // ------------------------------------------------------------------ tilt

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || this.stem) {
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        // An arrow in the leaf
        if (entity instanceof IProjectile) {
            if (tilt(meta) != FULL) {
                setTilt(world, x, y, z, meta, FULL, "tilt_down");
            }
            return;
        }
        if (tilt(meta) == NONE && entity.onGround
            && entity.boundingBox.minY > y + 0.6875D
            && !world.isBlockIndirectlyGettingPowered(x, y, z)) {
            setTilt(world, x, y, z, meta, UNSTABLE, null);
        }
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.isRemote) {
            return;
        }
        if (this.stem) {
            if (!canStay(world, x, y, z)) {
                world.func_147480_a(x, y, z, true);
            }
            return;
        }
        int meta = world.getBlockMetadata(x, y, z);
        if (world.isBlockIndirectlyGettingPowered(x, y, z)) {
            resetTilt(world, x, y, z, meta);
            return;
        }
        switch (tilt(meta)) {
            case UNSTABLE:
                setTilt(world, x, y, z, meta, PARTIAL, "tilt_down");
                break;
            case PARTIAL:
                setTilt(world, x, y, z, meta, FULL, "tilt_down");
                break;
            case FULL:
                resetTilt(world, x, y, z, meta);
                break;
            default:
                break;
        }
    }

    private void setTilt(World world, int x, int y, int z, int meta, int tilt, String sound) {
        world.setBlockMetadataWithNotify(x, y, z, meta & 3 | tilt << 2, 2);
        if (sound != null) {
            playTilt(world, x, y, z, sound);
        }
        if (DELAY[tilt] != -1) {
            world.scheduleBlockUpdate(x, y, z, this, DELAY[tilt]);
        }
    }

    private void resetTilt(World world, int x, int y, int z, int meta) {
        if (tilt(meta) == NONE) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, meta & 3, 2);
        playTilt(world, x, y, z, "tilt_up");
    }

    private static void playTilt(World world, int x, int y, int z, String sound) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":block.big_dripleaf." + sound,
            1.0F,
            0.8F + world.rand.nextFloat() * 0.4F);
    }

    // ------------------------------------------------------------------ bone meal

    /** The leaf this block belongs to (up the stem), or -1. */
    /** No leaf on the stem: below any world (y -1 is a block in a world of ExtendedHeight). */
    private static final int NO_LEAF = Integer.MIN_VALUE;

    private static int leafY(World world, int x, int y, int z) {
        while (world.getBlock(x, y, z) == stem()) {
            y++;
        }
        return world.getBlock(x, y, z) == leaf() ? y : NO_LEAF;
    }

    @Override
    public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
        int top = leafY(world, x, y, z);
        return top != NO_LEAF && canGrowInto(world, x, top + 1, z);
    }

    @Override
    public boolean func_149852_a(World world, Random random, int x, int y, int z) {
        return true;
    }

    /** A stem where the leaf was, the leaf a block up. */
    @Override
    public void func_149853_b(World world, Random random, int x, int y, int z) {
        int top = leafY(world, x, y, z);
        if (top == NO_LEAF || !canGrowInto(world, x, top + 1, z)) {
            return;
        }
        int facing = world.getBlockMetadata(x, top, z) & 3;
        place(world, x, top + 1, z, leaf(), facing);
        place(world, x, top, z, stem(), facing);
    }

    // ------------------------------------------------------------------ drops

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Item.getItemFromBlock(leaf());
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Item.getItemFromBlock(leaf());
    }

    @Override
    public int getDamageValue(World world, int x, int y, int z) {
        return 0;
    }

}
