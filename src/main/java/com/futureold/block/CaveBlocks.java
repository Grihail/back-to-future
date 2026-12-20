package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.FutureOld;
import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.entity.EntityFallingSpike;
import com.futureold.entity.EntityThrownTrident;
import com.futureold.entity.FallDamage;
import com.futureold.item.ModItems;
import com.google.gson.Gson;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The cave blocks of 26.3 that 1.7.10 cannot draw as they are, simplified (world generation places them):
 * spikes, vines and roots are crossed planes, buds and lichen are drawn by the renderers of the client, a block of
 * lichen lies on one face only. Their metas are their state.
 */
public final class CaveBlocks {

    /** Render type of the client's renderer of buds (set by the client). */
    public static int budRenderType;

    /** The meta of leaves a tree grew (they decay away from logs); placed ones are 0. */
    static final int NATURAL_LEAVES = 1;

    /** BlockLog.breakBlock: the leaves within radius look for a log again (Forge's beginLeavesDecay). */
    static void leavesAround(World world, int x, int y, int z, int radius) {
        if (world.isRemote || !world.checkChunksExist(x - radius - 1, y - radius - 1, z - radius - 1, x + radius + 1, y + radius + 1, z + radius + 1)) {
            return;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    Block b = world.getBlock(x + dx, y + dy, z + dz);
                    if (b.isLeaves(world, x + dx, y + dy, z + dz)) {
                        b.beginLeavesDecay(world, x + dx, y + dy, z + dz);
                    }
                }
            }
        }
    }

    private CaveBlocks() {}

    static Block create(Spec.BlockSpec spec) {
        switch (spec.kind) {
            case "azalea":
                return new Azalea(spec);
            case "leaves":
                return new Leaves(spec);
            case "carpet":
                return new Carpet(spec);
            case "hanging":
                return new Plant(spec, true);
            case "cross":
                return new Plant(spec, false);
            case "vines":
                return new Vines(spec);
            case "spike":
                return new Spike(spec);
            case "icicle":
                return new Icicle(spec);
            case "bud":
                return new Bud(spec);
            case "face":
                return new BlockGlowLichen(spec, 0);
            default:
                throw new IllegalArgumentException("Unknown kind of block: " + spec.kind);
        }
    }

    /** 26.3's isFaceSturdy: the whole face holds (see {@link Support}). */
    static boolean solidSide(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        if (world instanceof World) {
            return Support.full((World) world, x, y, z, side);
        }
        return world.getBlock(x, y, z)
            .isSideSolid(world, x, y, z, side);
    }

    /** A block that holds one of its neighbors: loses itself when {@link #canStay} stops being true. */
    private interface Supported {

        boolean canStay(World world, int x, int y, int z);
    }

    static void checkSupport(Block block, Supported s, World world, int x, int y, int z) {
        if (!s.canStay(world, x, y, z)) {
            block.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    /** An azalea bush: leaves on a stem, drawn from its 26.3 model; things stand on the leaves and the stem. */
    private static final class Azalea extends Block implements BakedModels.Holder {

        private final String name;

        private final List<String> support;

        Azalea(Spec.BlockSpec spec) {
            super(Material.leaves);
            this.name = spec.name;
            this.support = spec.variants.get(0).support;
            setLightOpacity(1);
        }

        @Override
        public String modelName() {
            return this.name;
        }

        @Override
        public int getRenderType() {
            return BakedModels.renderType;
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
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return false;
        }

        @Override
        public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask,
            List<AxisAlignedBB> list, Entity entity) {
            // 26.3: the leaves (upper half) and the stem
            add(list, mask, AxisAlignedBB.getBoundingBox(x, y + 0.5D, z, x + 1, y + 1, z + 1));
            add(list, mask, AxisAlignedBB.getBoundingBox(x + 0.375D, y, z + 0.375D, x + 0.625D, y + 0.5D, z + 0.625D));
        }

        /** 26.3's supports_azalea: the blocks of supports_vegetation, and clay. */
        @Override
        public boolean canBlockStay(World world, int x, int y, int z) {
            Block below = world.getBlock(x, y - 1, z);
            int meta = world.getBlockMetadata(x, y - 1, z);
            for (String ref : this.support) {
                if (Refs.matches(ref, below, meta)) {
                    return true;
                }
            }
            return false;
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
            }
        }

        private static void add(List<AxisAlignedBB> list, AxisAlignedBB mask, AxisAlignedBB box) {
            if (mask.intersectsWith(box)) {
                list.add(box);
            }
        }
    }

    /**
     * Leaves; shears (and silk touch) take them whole. Placed ones never decay; those a tree grew (meta 1) do as 26.3's
     * LeavesBlock, on a random tick, with no log within 6 steps through leaves. Azalea's drop nothing else, the
     * new woods' drop 26.3's sticks and their sapling (when the mod has it). The mangrove's are
     * tinted with the foliage of the biome and, with bone meal, hang a propagule under them; the poplar's rustle beside
     * a log (26.3's AmbientLeavesBlockSoundPlayer).
     */
    /** The mod's leaves tinted by the biome's foliage (the mangrove's): Bedrock's snow frosts them (client/SnowyLeaves). */
    public static boolean isTintedLeaves(Block block) {
        return block instanceof Leaves && ((Leaves) block).tint;
    }

    /** The name of the mod's leaves (cherry_leaves), or null of any other block. */
    public static String leavesName(Block block) {
        return block instanceof Leaves ? ((Leaves) block).name : null;
    }

    private static final class Leaves extends Block implements IShearable, IGrowable, MapTint {

        /** 26.3's LeavesBlock.DECAY_DISTANCE: kept up to 6 steps from a log. */
        private static final int DECAY_DISTANCE = 7;
        /** The mean wait for a block's random tick at 3 a section a tick (26.3's randomTickSpeed). */
        private static final double RANDOM_TICK_MEAN = 4096.0 / 3.0;

        /** 26.3's chance of the sapling by fortune level. */
        private static final float[] SAPLING = { 0.05F, 0.0625F, 0.083333336F, 0.1F };
        /** 26.3's chance of sticks by fortune level (1 or 2 of them). */
        private static final float[] STICKS = { 0.02F, 0.022222223F, 0.025F, 0.033333335F, 0.1F };
        /** 26.3's FoliageColor.FOLIAGE_MANGROVE: the item's tint. */
        private static final int MANGROVE = 0x92C648;

        @SideOnly(Side.CLIENT)
        private IIcon icon;
        private final String texture;
        private final boolean sticks;
        private final boolean tint;
        private final String ambient;
        private final List<String> near;
        private final String propagule;
        private final String sapling;
        /** 26.3's falling leaves of these (client/FallingLeaves), or null. */
        private final String name;

        Leaves(Spec.BlockSpec spec) {
            super(Material.leaves);
            Spec.VariantSpec v = spec.variants.get(0);
            this.texture = Variants.sprites(v)[0];
            this.sticks = "sticks".equals(v.special);
            this.tint = v.tint;
            this.ambient = v.ambient;
            this.near = v.near;
            this.propagule = v.propagule;
            this.sapling = v.sapling;
            this.name = spec.name;
            setLightOpacity(1);
        }

        /**
         * 26.3 keeps a leaf's distance to a log in its state, updated by scheduled ticks when a neighbour changes, and
         * only a leaf at distance 7 ticks at random (and decays). 1.7.10's meta has no room for it: a leaf is looked at
         * when a log or leaf near it is broken (Forge's beginLeavesDecay: logs within 4, vanilla's and the mod's within
         * 6, leaves next to it), by a scheduled tick (kept with the chunk), at the time 26.3's random tick would come
         * (random ticks of 3 a section: on average every 4096 / 3 ticks). Not ticked at random: a search for a log
         * in every leaf's random tick was most of a forest's tick.
         */
        @Override
        public void beginLeavesDecay(World world, int x, int y, int z) {
            if (!world.isRemote && world.getBlockMetadata(x, y, z) == NATURAL_LEAVES) {
                int delay = 1 + (int) Math.min(Integer.MAX_VALUE / 2, -Math.log(1.0 - world.rand.nextDouble()) * RANDOM_TICK_MEAN);
                world.scheduleBlockUpdate(x, y, z, this, delay);
            }
        }

        /** 26.3's randomTick of a leaf at distance 7: dropped and gone. */
        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            int meta = world.getBlockMetadata(x, y, z);
            if (!world.isRemote && meta == NATURAL_LEAVES && !nearLog(world, x, y, z)) {
                dropBlockAsItem(world, x, y, z, meta, 0);
                world.setBlockToAir(x, y, z);
            }
        }

        /** As BlockLeaves.breakBlock: the leaves next to it look for a log again. */
        @Override
        public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
            leavesAround(world, x, y, z, 1);
            super.breakBlock(world, x, y, z, block, meta);
        }

        /** 26.3's distance: a log (#logs) within DECAY_DISTANCE - 1 steps, the steps between through leaves. */
        private static boolean nearLog(World world, int x, int y, int z) {
            java.util.Set<Long> seen = new java.util.HashSet<>();
            List<int[]> ring = new ArrayList<>();
            ring.add(new int[] { x, y, z });
            seen.add(key(x, y, z));
            int[][] dirs = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
            for (int step = 1; step < DECAY_DISTANCE && !ring.isEmpty(); step++) {
                List<int[]> next = new ArrayList<>();
                for (int[] p : ring) {
                    for (int[] d : dirs) {
                        int nx = p[0] + d[0];
                        int ny = p[1] + d[1];
                        int nz = p[2] + d[2];
                        if (!seen.add(key(nx, ny, nz))) {
                            continue;
                        }
                        Block b = world.getBlock(nx, ny, nz);
                        if (b.isWood(world, nx, ny, nz)) {
                            return true;
                        }
                        if (b.getMaterial() == Material.leaves) {
                            next.add(new int[] { nx, ny, nz });
                        }
                    }
                }
                ring = next;
            }
            return false;
        }

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFF) << 38 | ((long) y & 0xFFF) << 26 | (long) z & 0x3FFFFFF;
        }

        /** 26.3's MangroveLeavesBlock: bone meal hangs a propagule under them, where there is air. */
        @Override
        public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
            return this.propagule != null && world.isAirBlock(x, y - 1, z);
        }

        @Override
        public boolean func_149852_a(World world, Random random, int x, int y, int z) {
            return true;
        }

        @Override
        public void func_149853_b(World world, Random random, int x, int y, int z) {
            world.setBlock(x, y - 1, z, Refs.block(this.propagule), 0, 2);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icon;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getBlockColor() {
            return this.tint ? MANGROVE : 0xFFFFFF;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public int getRenderColor(int meta) {
            return getBlockColor();
        }

        /** On a map as in the world: tinted by the place's foliage, not the item's constant. */
        @Override
        @SideOnly(Side.CLIENT)
        public int mapTint(IBlockAccess world, int x, int y, int z, int meta) {
            return colorMultiplier(world, x, y, z);
        }

        /** As vanilla's leaves: the foliage of the 3x3 biomes around, averaged. */
        @Override
        @SideOnly(Side.CLIENT)
        public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
            if (!this.tint) {
                return 0xFFFFFF;
            }
            int r = 0;
            int g = 0;
            int b = 0;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int c = com.futureold.worldgen.platform.Biomes3D.point(world, x + dx, y, z + dz)
                        .getBiomeFoliageColor(x + dx, y, z + dz);
                    r += c >> 16 & 255;
                    g += c >> 8 & 255;
                    b += c & 255;
                }
            }
            return (r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255;
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        /**
         * As vanilla's BlockLeavesBase: faces against the same leaves only with fancy graphics, none against an opaque
         * block (drawn there, it took the opaque block's light: black).
         */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean shouldSideBeRendered(IBlockAccess world, int x, int y, int z, int side) {
            boolean fancy = net.minecraft.client.Minecraft.getMinecraft().gameSettings.fancyGraphics;
            return (fancy || world.getBlock(x, y, z) != this) && super.shouldSideBeRendered(world, x, y, z, side);
        }

        @Override
        public Item getItemDropped(int meta, Random random, int fortune) {
            return null;
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            ArrayList<ItemStack> drops = new ArrayList<>();
            // Not when sheared (Forge drops what onSheared gives, then the block's drops too)
            EntityPlayer player = this.harvesters.get();
            ItemStack held = player == null ? null : player.getCurrentEquippedItem();
            boolean sheared = held != null && held.getItem() instanceof ItemShears;
            int level = Math.max(fortune, 0);
            if (this.sapling != null && !sheared
                && world.rand.nextFloat() < SAPLING[Math.min(level, SAPLING.length - 1)]) {
                ItemStack s = Refs.stack(this.sapling, 1);
                if (s != null) {
                    drops.add(s);
                }
            }
            if (this.sticks && !sheared && world.rand.nextFloat() < STICKS[Math.min(level, STICKS.length - 1)]) {
                drops.add(new ItemStack(Items.stick, 1 + world.rand.nextInt(2)));
            }
            return drops;
        }

        @Override
        public boolean isShearable(ItemStack item, IBlockAccess world, int x, int y, int z) {
            return true;
        }

        @Override
        public ArrayList<ItemStack> onSheared(ItemStack item, IBlockAccess world, int x, int y, int z, int fortune) {
            ArrayList<ItemStack> drops = new ArrayList<>();
            drops.add(new ItemStack(this));
            return drops;
        }

        /**
         * 26.3's LeavesBlock.animateTick: rain drips from under them (as vanilla's leaves), the poplar's rustle, and
         * the falling leaves of FallingParticlesLeavesBlock (client/FallingLeaves).
         */
        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(World world, int x, int y, int z, Random random) {
            // makeDrippingWaterParticles
            if (world.canLightningStrikeAt(x, y + 1, z) && random.nextInt(15) == 1
                && !World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
                world.spawnParticle("dripWater", x + random.nextDouble(), y - 0.05D, z + random.nextDouble(), 0, 0, 0);
            }
            ambientSound(world, x, y, z, random);
            com.futureold.client.FallingLeaves.tick(world, x, y, z, random);
        }

        /**
         * 26.3's playAmbientLeavesSounds: one time in 300, with exactly one log and three of these leaves beside it
         * (counted along north, east, south, west and checked at each step, as 26.3 does).
         */
        @SideOnly(Side.CLIENT)
        private void ambientSound(World world, int x, int y, int z, Random random) {
            if (this.ambient == null || random.nextInt(300) != 0) {
                return;
            }
            int logs = 0;
            int same = 0;
            int[][] sides = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };
            for (int[] d : sides) {
                if (isLog(world, x + d[0], y, z + d[1])) {
                    logs++;
                }
                if (world.getBlock(x + d[0], y, z + d[1]) == this) {
                    same++;
                }
                if (logs == 1 && same == 3) {
                    world.playSound(x, y, z, FutureOld.MOD_ID + ":" + this.ambient, 1.0F, 1.0F, false);
                    return;
                }
            }
        }

        private boolean isLog(World world, int x, int y, int z) {
            Block b = world.getBlock(x, y, z);
            if (b == Blocks.log || b == Blocks.log2) {
                // Vanilla's logs keep their axis above their wood
                int meta = world.getBlockMetadata(x, y, z) & 3;
                for (String ref : this.near) {
                    if (Refs.matches(ref, b, meta)) {
                        return true;
                    }
                }
                return false;
            }
            return ModBlocks.isAny(this.near, world, x, y, z);
        }
    }

    /** A layer of moss on the ground: a flat full-width box. */
    private static final class Carpet extends Block implements Supported {

        @SideOnly(Side.CLIENT)
        private IIcon icon;
        private final String texture;

        Carpet(Spec.BlockSpec spec) {
            super(Material.plants);
            this.texture = Variants.sprites(spec.variants.get(0))[0];
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icon;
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
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return null;
        }

        @Override
        public boolean canPlaceBlockAt(World world, int x, int y, int z) {
            return super.canPlaceBlockAt(world, x, y, z) && canStay(world, x, y, z);
        }

        @Override
        public boolean canStay(World world, int x, int y, int z) {
            return solidSide(world, x, y - 1, z, ForgeDirection.UP);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
            checkSupport(this, this, world, x, y, z);
        }
    }

    /**
     * A plant hanging from the ceiling (roots, spore blossom) or standing on the floor: crossed planes, or its 26.3
     * model (the spore blossom).
     */
    private static final class Plant extends Block implements Supported, BakedModels.Holder {

        @SideOnly(Side.CLIENT)
        private IIcon icon;
        private final String texture;
        private final boolean hanging;
        private final String name;
        private final boolean model;

        Plant(Spec.BlockSpec spec, boolean hanging) {
            super(Material.plants);
            this.texture = Variants.sprites(spec.variants.get(0))[0];
            this.hanging = hanging;
            this.name = spec.name;
            this.model = spec.model;
            if (this.model) {
                // The spore blossom's shape in 26.3
                setBlockBounds(2.0F / 16, 13.0F / 16, 2.0F / 16, 14.0F / 16, 1.0F, 14.0F / 16);
            } else {
                setBlockBounds(0.1F, 0.0F, 0.1F, 0.9F, 1.0F, 0.9F);
            }
        }

        @Override
        public String modelName() {
            return this.name;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(World world, int x, int y, int z, Random random) {
            if (this.model) {
                FutureOld.proxy.sporeBlossom(world, x, y, z, random);
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            if (this.model) {
                BakedModels.registerIcons(register);
            }
            this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icon;
        }

        @Override
        public int getRenderType() {
            return this.model ? BakedModels.renderType : 1;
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
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return null;
        }

        @Override
        public boolean canPlaceBlockAt(World world, int x, int y, int z) {
            return super.canPlaceBlockAt(world, x, y, z) && canStay(world, x, y, z);
        }

        @Override
        public boolean canStay(World world, int x, int y, int z) {
            // The spore blossom hangs from a middle (26.3's canSupportCenter), hanging roots from a whole face
            if (this.hanging && this.getUnlocalizedName()
                .endsWith("spore_blossom")) {
                return Support.center(world, x, y + 1, z, ForgeDirection.DOWN);
            }
            return this.hanging ? solidSide(world, x, y + 1, z, ForgeDirection.DOWN)
                : solidSide(world, x, y - 1, z, ForgeDirection.UP);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
            checkSupport(this, this, world, x, y, z);
        }
    }

    /**
     * Cave vines, as 26.3's CaveVinesBlock (the head, the lowest block) and CaveVinesPlantBlock (the body above it):
     * meta 1 = with glow berries, which shine. A head under which another vine hangs turns into body, a body with no
     * vine under it into a head. The head grows down on random ticks (chance 0.1, into air, until its age, kept by a
     * {@link TileAge}, reaches 25), the new head bearing berries at 0.11; bone meal brings berries; using
     * berries picks them; shears stop the growth. They are climbed like ladders and drop only their berries.
     */
    /** CaveVines.hasGlowBerries: a cave vine there with glow berries. */
    public static boolean hasGlowBerries(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) instanceof Vines && (world.getBlockMetadata(x, y, z) & 1) != 0;
    }

    /**
     * CaveVines.use: with berries, they are picked (harvest/cave_vine: one, dropped there) with their sound (pitch 0.8
     * to 1.2), the vine left without (flags 2, then its light: 1.7.10 lights by the meta) and a vibration; true if
     * there were berries.
     */
    public static boolean use(Entity source, World world, int x, int y, int z) {
        if (!hasGlowBerries(world, x, y, z)) {
            return false;
        }
        if (!world.isRemote) {
            ((Vines) world.getBlock(x, y, z)).dropBerries(world, x, y, z);
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.cave_vines.pick_berries",
                1.0F,
                0.8F + world.rand.nextFloat() * 0.4F);
            world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) & ~1, 3);
            Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 11, source);
        }
        return true;
    }

    private static final class Vines extends Block implements Supported, IGrowable {

        static final int MAX_AGE = 25;

        @SideOnly(Side.CLIENT)
        private IIcon[] icons;
        private final String[] textures;
        private final boolean head;

        Vines(Spec.BlockSpec spec) {
            super(Material.plants);
            this.textures = Variants.sprites(spec.variants.get(0));
            this.head = spec.name.equals("cave_vines");
            setTickRandomly(this.head);
            setBlockBounds(1.0F / 16, 0.0F, 1.0F / 16, 15.0F / 16, 1.0F, 15.0F / 16);
        }

        private static Block headBlock() {
            return ModBlocks.get("cave_vines");
        }

        /** harvest/cave_vine: a glow berry dropped there. */
        void dropBerries(World world, int x, int y, int z) {
            dropBlockAsItem(world, x, y, z, ModItems.stack("glow_berries", 1));
        }

        private static Block bodyBlock() {
            return ModBlocks.get("cave_vines_plant");
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            this.icons = new IIcon[] { register.registerIcon(FutureOld.MOD_ID + ":" + this.textures[0]),
                register.registerIcon(FutureOld.MOD_ID + ":" + this.textures[1]) };
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icons[meta & 1];
        }

        @Override
        public int getLightValue(IBlockAccess world, int x, int y, int z) {
            return (world.getBlockMetadata(x, y, z) & 1) != 0 ? 14 : 0;
        }

        @Override
        public int getRenderType() {
            return 1;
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
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return null;
        }

        @Override
        public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
            return true;
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            ArrayList<ItemStack> out = new ArrayList<>();
            if ((meta & 1) != 0) {
                out.add(ModItems.stack("glow_berries", 1));
            }
            return out;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public Item getItem(World world, int x, int y, int z) {
            return ModItems.stack("glow_berries", 1)
                .getItem();
        }

        @Override
        public boolean canPlaceBlockAt(World world, int x, int y, int z) {
            return super.canPlaceBlockAt(world, x, y, z) && canStay(world, x, y, z);
        }

        @Override
        public boolean canStay(World world, int x, int y, int z) {
            Block above = world.getBlock(x, y + 1, z);
            return above instanceof Vines || solidSide(world, x, y + 1, z, ForgeDirection.DOWN);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
            if (!canStay(world, x, y, z)) {
                checkSupport(this, this, world, x, y, z);
                return;
            }
            boolean vineBelow = world.getBlock(x, y - 1, z) instanceof Vines;
            int berries = world.getBlockMetadata(x, y, z) & 1;
            if (this.head && vineBelow) {
                world.setBlock(x, y, z, bodyBlock(), berries, 3);
            } else if (!this.head && !vineBelow) {
                // A body left at the end becomes a head of age 0, as 26.3's updateHeadAfterConvertedFromBody
                world.setBlock(x, y, z, headBlock(), berries, 3);
                TileAge te = TileAge.at(world, x, y, z);
                if (te != null) {
                    te.age = 0;
                }
            }
        }

        // ------------------------------------------------------------------ growth

        @Override
        public boolean hasTileEntity(int meta) {
            return this.head;
        }

        @Override
        public TileEntity createTileEntity(World world, int meta) {
            return this.head ? new TileAge(world.rand.nextInt(MAX_AGE)) : null;
        }

        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            if (!this.head || world.isRemote) {
                return;
            }
            TileAge te = TileAge.at(world, x, y, z);
            int age = te == null ? 0 : te.age;
            if (age < MAX_AGE && random.nextDouble() < 0.1D && world.isAirBlock(x, y - 1, z)) {
                world.setBlock(x, y - 1, z, this, random.nextFloat() < 0.11F ? 1 : 0, 3);
                TileAge below = TileAge.at(world, x, y - 1, z);
                if (below != null) {
                    below.age = age + 1;
                }
            }
        }

        @Override
        public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx,
            float hy, float hz) {
            ItemStack held = player.getCurrentEquippedItem();
            int meta = world.getBlockMetadata(x, y, z);
            TileAge te = this.head ? TileAge.at(world, x, y, z) : null;
            if (held != null && held.getItem() == Items.shears && te != null && te.age < MAX_AGE) {
                // Shears stop the growth
                if (!world.isRemote) {
                    te.age = MAX_AGE;
                    world.playSoundEffect(
                        x + 0.5D,
                        y + 0.5D,
                        z + 0.5D,
                        FutureOld.MOD_ID + ":block.growing_plant.crop",
                        1.0F,
                        1.0F);
                    held.damageItem(1, player);
                }
                return true;
            }
            return use(player, world, x, y, z);
        }

        /** Bone meal: berries where there are none. */
        @Override
        public boolean func_149851_a(World world, int x, int y, int z, boolean client) {
            return (world.getBlockMetadata(x, y, z) & 1) == 0;
        }

        @Override
        public boolean func_149852_a(World world, Random random, int x, int y, int z) {
            return true;
        }

        @Override
        public void func_149853_b(World world, Random random, int x, int y, int z) {
            world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) | 1, 3);
        }
    }

    /**
     * Pointed dripstone and sulfur spikes: crossed planes whose texture is the profile of the spike. Meta: 8 for a
     * stalactite (hanging), plus the thickness 0 (tip), 1 (tip merged with the spike from the other side), 2 (frustum),
     * 3 (middle), 4 (base), which follows the spikes around it as in 26.3. Spikes stack on spikes; their shape, which
     * entities stand on, narrows towards the tip.
     */
    private static class Spike extends Block implements Supported {

        private final String item;

        static final int TIP = 0;
        static final int TIP_MERGE = 1;
        static final int FRUSTUM = 2;
        static final int MIDDLE = 3;
        static final int DOWN = 8;

        @SideOnly(Side.CLIENT)
        IIcon[] icons;
        private final String[] textures;

        /** Pointed dripstone moves fluids into cauldrons ({@link Drips}); sulfur spikes do not. */
        private final boolean drips;

        Spike(Spec.BlockSpec spec) {
            this(spec, Material.rock);
        }

        Spike(Spec.BlockSpec spec, Material material) {
            super(material);
            this.item = spec.variants.get(0).item;
            this.textures = Variants.sprites(spec.variants.get(0));
            this.drips = spec.name.equals("pointed_dripstone");
            setTickRandomly(this.drips);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(World world, int x, int y, int z, Random random) {
            if (this.drips) {
                Drips.particles(world, x, y, z, this, random);
            }
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            this.icons = new IIcon[this.textures.length];
            for (int i = 0; i < this.icons.length; i++) {
                this.icons[i] = register.registerIcon(FutureOld.MOD_ID + ":" + this.textures[i]);
            }
        }

        /** 26.3's item sprite: a spike hanging from above. */
        @Override
        @SideOnly(Side.CLIENT)
        public String getItemIconName() {
            return this.item == null ? null : FutureOld.MOD_ID + ":" + this.item;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            int index = Math.min(4, meta & 7) + ((meta & DOWN) != 0 ? 5 : 0);
            return this.icons[Math.min(index, this.icons.length - 1)];
        }

        @Override
        public int getRenderType() {
            return 1;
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
        public int damageDropped(int meta) {
            return 0;
        }

        /** 26.3's shapes: a tip is 6 pixels wide (11 high), then 8, 10, and 12 at the base. */
        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            int meta = world.getBlockMetadata(x, y, z);
            float r;
            float lo = 0.0F;
            float hi = 1.0F;
            switch (meta & 7) {
                case TIP:
                    r = 3.0F;
                    if ((meta & DOWN) != 0) {
                        lo = 5.0F / 16;
                    } else {
                        hi = 11.0F / 16;
                    }
                    break;
                case TIP_MERGE:
                    r = 3.0F;
                    break;
                case FRUSTUM:
                    r = 4.0F;
                    break;
                case MIDDLE:
                    r = 5.0F;
                    break;
                default:
                    r = 6.0F;
                    break;
            }
            setBlockBounds((8.0F - r) / 16, lo, (8.0F - r) / 16, (8.0F + r) / 16, hi, (8.0F + r) / 16);
        }

        @Override
        public void setBlockBoundsForItemRender() {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            setBlockBoundsBasedOnState(world, x, y, z);
            return super.getCollisionBoundingBoxFromPool(world, x, y, z);
        }

        @Override
        public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            setBlockBoundsBasedOnState(world, x, y, z);
            return super.getSelectedBoundingBoxFromPool(world, x, y, z);
        }

        boolean isSpike(IBlockAccess world, int x, int y, int z, boolean down) {
            return world.getBlock(x, y, z) == this && ((world.getBlockMetadata(x, y, z) & DOWN) != 0) == down;
        }

        /** Held from its base: by a solid face, or by a spike pointing the same way. */
        private boolean supported(IBlockAccess world, int x, int y, int z, boolean down) {
            int by = down ? y + 1 : y - 1;
            return isSpike(world, x, by, z, down)
                || solidSide(world, x, by, z, down ? ForgeDirection.DOWN : ForgeDirection.UP);
        }

        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            if (world.isRemote) {
                return;
            }
            if ((world.getBlockMetadata(x, y, z) & DOWN) != 0 && !canStay(world, x, y, z)) {
                fall(world, x, y, z);
            } else if (this.drips) {
                Drips.randomTick(world, x, y, z, this, random);
            }
        }

        /**
         * 26.3's spawnFallingStalactite: the stalactite from here down falls, block by block; its tip hurts what it
         * lands on, by the length of the stalactite (at least 6) per block fallen.
         */
        void fall(World world, int x, int y, int z) {
            for (int fy = y; isSpike(world, x, fy, z, true); fy--) {
                int meta = world.getBlockMetadata(x, fy, z);
                EntityFallingSpike e = new EntityFallingSpike(world, x, fy, z, this, meta);
                world.setBlockToAir(x, fy, z);
                boolean tip = (meta & 7) == TIP || (meta & 7) == TIP_MERGE;
                if (tip) {
                    int size = Math.max(1 + y - fy, 6);
                    e.hurtEntities(size, size);
                }
                world.spawnEntityInWorld(e);
                if (tip) {
                    break;
                }
            }
        }

        /**
         * Falling on the tip of a stalagmite: as 26.3, the fall counts 2.5 blocks more and twice (the entity's
         * calculateFallDamage: {@link FallDamage}).
         */
        @Override
        public void onFallenUpon(World world, int x, int y, int z, Entity e, float distance) {
            if (world.getBlockMetadata(x, y, z) == TIP && e instanceof EntityLivingBase) {
                int damage = FallDamage.calculate(e, distance + 2.5F, 2.0F);
                e.fallDistance = 0.0F;
                if (damage > 0) {
                    e.attackEntityFrom(BlockEvents.STALAGMITE, damage);
                }
            }
        }

        /** 26.3's PointedDripstoneBlock.calculateDripstoneThickness. */
        private int thickness(IBlockAccess world, int x, int y, int z, boolean down, boolean merge) {
            int ty = down ? y - 1 : y + 1;
            if (isSpike(world, x, ty, z, !down)) {
                return merge || (world.getBlockMetadata(x, ty, z) & 7) == TIP_MERGE ? TIP_MERGE : TIP;
            }
            if (!isSpike(world, x, ty, z, down)) {
                return TIP;
            }
            int front = world.getBlockMetadata(x, ty, z) & 7;
            if (front == TIP || front == TIP_MERGE) {
                return FRUSTUM;
            }
            return isSpike(world, x, down ? y + 1 : y - 1, z, down) ? MIDDLE : 4;
        }

        @Override
        public boolean canStay(World world, int x, int y, int z) {
            return supported(world, x, y, z, (world.getBlockMetadata(x, y, z) & DOWN) != 0);
        }

        @Override
        public boolean canPlaceBlockAt(World world, int x, int y, int z) {
            return super.canPlaceBlockAt(world, x, y, z)
                && (supported(world, x, y, z, false) || supported(world, x, y, z, true));
        }

        @Override
        public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
            // Hangs when set against a ceiling; set against a wall, stands if it can
            boolean down = side == 0 || side != 1 && !supported(world, x, y, z, false);
            if (down && !supported(world, x, y, z, true)) {
                down = false;
            }
            return (down ? DOWN : 0) | thickness(world, x, y, z, down, true);
        }

        @Override
        public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
            // A sneaking player keeps the tips apart, as in 26.3
            int meta = world.getBlockMetadata(x, y, z);
            if (placer.isSneaking() && (meta & 7) == TIP_MERGE) {
                world.setBlockMetadataWithNotify(x, y, z, meta & DOWN | TIP, 2);
            }
            reshape(world, x, y, z);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
            if (world.isRemote) {
                return;
            }
            int meta = world.getBlockMetadata(x, y, z);
            if (!canStay(world, x, y, z)) {
                if ((meta & DOWN) != 0) {
                    // A stalactite falls on its next tick, as 26.3 schedules it
                    world.scheduleBlockUpdate(x, y, z, this, 2);
                } else {
                    checkSupport(this, this, world, x, y, z);
                }
                return;
            }
            reshape(world, x, y, z);
        }

        /**
         * The thickness of every spike of the column through (x, y, z) at once, from the server only and with no
         * neighbor updates (a thickness concerns no other block), so the column changes in one go, not block after
         * block as 1.7.10's chained updates would show it.
         */
        private void reshape(World world, int x, int y, int z) {
            if (world.isRemote) {
                return;
            }
            int lo = y;
            int hi = y;
            while (hi - y < 64 && world.getBlock(x, hi + 1, z) == this) {
                hi++;
            }
            while (y - lo < 64 && world.getBlock(x, lo - 1, z) == this) {
                lo--;
            }
            // A thickness follows the next spike towards the tip: a few passes settle the column
            for (int pass = 0; pass < 4; pass++) {
                boolean changed = false;
                for (int yy = lo; yy <= hi; yy++) {
                    int meta = world.getBlockMetadata(x, yy, z);
                    int t = thickness(world, x, yy, z, (meta & DOWN) != 0, (meta & 7) == TIP_MERGE);
                    if (t != (meta & 7)) {
                        world.setBlockMetadataWithNotify(x, yy, z, meta & DOWN | t, 2);
                        changed = true;
                    }
                }
                if (!changed) {
                    break;
                }
            }
        }
    }

    /**
     * 26.4's icicle (IcicleBlock over SpeleothemBlock): a spike of ice ({@link Spike}: its shapes, support, thickness,
     * fall, landing sound by its sound type - block.icicle.land - and the stalagmite's tip), drawn from its 26.4 models
     * (BakedModels, keyed). 26.4 keeps attached in the state, set when it is placed at the start of its spike; here it
     * is the start of its spike as it stands (no block of a spike is ever put above its start). By random ticks: one not
     * at the start melts where water evaporates (the Nether), at a block light over 4, or over a block of
     * melts_icicle_above one or two down - a stalactite falls from it down (a tip only with air under it), any other
     * breaks with its drop; the start of a stalactite under packed ice, where it would not melt, 1 time in 87.9 grows
     * its free hanging tip (within 4 blocks) down by one, into air only and never merging with a stalagmite. A thrown
     * trident faster than 0.6 breaks it ({@link CaveBlocks#projectileHit}); pistons pop it. Not here: its drip of snow
     * dust (26.4's falling_dust particle, which 1.7.10 has not).
     */
    private static final class Icicle extends Spike implements BakedModels.Holder, BakedModels.Keyed {

        private static final float GROWTH_PROBABILITY_PER_RANDOM_TICK = 0.011377778F;
        private static final int MAX_GROWTH_LENGTH = 4;
        private static final int BREAKS_IF_ABOVE_LIGHT_LEVEL = 4;

        private final String name;

        Icicle(Spec.BlockSpec spec) {
            super(spec, Material.packedIce);
            this.name = spec.name;
            setTickRandomly(true);
        }

        @Override
        public String modelName() {
            return this.name;
        }

        /** The model of its meta, attached ('/a') at the start of its spike. */
        @Override
        public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
            int meta = world.getBlockMetadata(x, y, z);
            return new String[] { isStart(world, x, y, z, meta) ? meta + "/a" : String.valueOf(meta) };
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            super.registerBlockIcons(register);
            BakedModels.registerIcons(register);
        }

        /** Its particles: the sprite of its thickness (icicle_tip, _tip_merge, _frustum, _middle, _base). */
        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icons[Math.min(meta & 7, this.icons.length - 1)];
        }

        @Override
        public int getRenderType() {
            return BakedModels.renderType;
        }

        /** PushReaction.POPPED. */
        @Override
        public int getMobilityFlag() {
            return 1;
        }

        /** isStalactiteStartPos or isStalagmiteStartPos: no icicle behind its base. */
        private boolean isStart(IBlockAccess world, int x, int y, int z, int meta) {
            return world.getBlock(x, (meta & DOWN) != 0 ? y + 1 : y - 1, z) != this;
        }

        /** A falling tick (Spike's), else IcicleBlock.randomTick. */
        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            if (world.isRemote) {
                return;
            }
            int meta = world.getBlockMetadata(x, y, z);
            boolean down = (meta & DOWN) != 0;
            if (down && !canStay(world, x, y, z)) {
                fall(world, x, y, z);
                return;
            }
            if (!isStart(world, x, y, z, meta) && wouldMelt(world, x, y, z)) {
                int t = meta & 7;
                if (down && (t != TIP && t != TIP_MERGE || world.isAirBlock(x, y - 1, z))) {
                    fall(world, x, y, z);
                } else {
                    world.func_147480_a(x, y, z, true);
                }
            } else if (random.nextFloat() < GROWTH_PROBABILITY_PER_RANDOM_TICK && down) {
                grow(world, x, y, z);
            }
        }

        /** IcicleBlock.wouldMelt. */
        private static boolean wouldMelt(World world, int x, int y, int z) {
            List<String> melts = ice().melts_icicle_above;
            return world.provider.isHellWorld
                || world.getSavedLightValue(EnumSkyBlock.Block, x, y, z) > BREAKS_IF_ABOVE_LIGHT_LEVEL
                || ModBlocks.isAny(melts, world, x, y - 1, z)
                || ModBlocks.isAny(melts, world, x, y - 2, z);
        }

        /** SpeleothemBlock.isTip without the merged tip: of any speleothem. */
        private static boolean isTip(World world, int x, int y, int z) {
            return world.getBlock(x, y, z) instanceof Spike && (world.getBlockMetadata(x, y, z) & 7) == TIP;
        }

        /**
         * growStalactiteOrStalagmiteIfPossible from the start of a stalactite (IcicleBlock: under packed ice, where it
         * would not melt; down only; tips not merged).
         */
        private void grow(World world, int x, int y, int z) {
            if (world.getBlock(x, y + 1, z) != Blocks.packed_ice || wouldMelt(world, x, y, z)) {
                return;
            }
            // findTip: the tip along the stalactite, within its growth length
            int ty = y;
            if (!isTip(world, x, y, z)) {
                boolean found = false;
                for (int i = 1; i < MAX_GROWTH_LENGTH && !found; i++) {
                    ty = y - i;
                    if (isTip(world, x, ty, z)) {
                        found = true;
                    } else if (Height.isOutside(world, ty) || !isSpike(world, x, ty, z, true)) {
                        return;
                    }
                }
                if (!found) {
                    return;
                }
            }
            // isFreeHangingStalactite: a stalactite's tip, not in water
            if ((world.getBlockMetadata(x, ty, z) & DOWN) == 0 || Waterlog.isWaterlogged(world, x, ty, z)) {
                return;
            }
            // canTipGrow and grow: into air (no fluid); a stalagmite's tip there is never merged with
            int gy = ty - 1;
            if (!world.isAirBlock(x, gy, z)) {
                return;
            }
            world.setBlock(x, gy, z, this, DOWN | TIP, 3);
        }
    }

    /**
     * SpeleothemBlock.onProjectileHit of the icicle (the only speleothem the mod breaks so): a thrown trident faster
     * than 0.6, as its owner may (a player who may build, else mob griefing), breaks it with its drop.
     */
    public static void projectileHit(World world, int x, int y, int z, Entity projectile) {
        if (world.isRemote || !(world.getBlock(x, y, z) instanceof Icicle)
            || !(projectile instanceof EntityThrownTrident)) {
            return;
        }
        double speed = Math.sqrt(
            projectile.motionX * projectile.motionX + projectile.motionY * projectile.motionY
                + projectile.motionZ * projectile.motionZ);
        if (speed <= 0.6D) {
            return;
        }
        Entity owner = ((EntityThrownTrident) projectile).getOwner();
        boolean may = owner instanceof EntityPlayer ? ((EntityPlayer) owner).capabilities.allowEdit
            : owner == null || world.getGameRules()
                .getGameRuleBooleanValue("mobGriefing");
        if (may) {
            world.func_147480_a(x, y, z, true);
        }
    }

    /** 26.4's tags the ice blocks read (ice.json): melts_icicle_above, triggers_ambient_ice_crystal_sounds. */
    static final class Ice {

        List<String> melts_icicle_above = Collections.emptyList();
        List<String> triggers_ambient_ice_crystal_sounds = Collections.emptyList();
    }

    private static Ice ice;

    static Ice ice() {
        if (ice == null) {
            try (InputStream in = CaveBlocks.class.getResourceAsStream("/assets/futureold/ice.json")) {
                ice = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Ice.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("ice.json", e);
                ice = new Ice();
            }
        }
        return ice;
    }

    /**
     * 26.3's BuddingAmethystBlock.randomTick: one time in 5, a bud starts on a random face (in air, or in a water
     * source, which it then holds), or the bud there pointing away grows a size.
     */
    static void growBud(World world, int x, int y, int z, Random random) {
        if (random.nextInt(5) != 0) {
            return;
        }
        int face = random.nextInt(6);
        ForgeDirection d = ForgeDirection.getOrientation(face);
        int bx = x + d.offsetX;
        int by = y + d.offsetY;
        int bz = z + d.offsetZ;
        Block b = world.getBlock(bx, by, bz);
        int meta = world.getBlockMetadata(bx, by, bz);
        String[] sizes = { "small_amethyst_bud", "medium_amethyst_bud", "large_amethyst_bud", "amethyst_cluster" };
        Block next = null;
        boolean water = false;
        if (b.isAir(world, bx, by, bz)) {
            next = ModBlocks.get(sizes[0]);
        } else if (b == Blocks.water && meta == 0) {
            next = ModBlocks.get(sizes[0]);
            water = true;
        } else if (meta == face) {
            for (int i = 0; i < 3; i++) {
                if (b == ModBlocks.get(sizes[i])) {
                    next = ModBlocks.get(sizes[i + 1]);
                    water = Waterlog.isWaterlogged(world, bx, by, bz);
                }
            }
        }
        if (next != null) {
            world.setBlock(bx, by, bz, next, face, 3);
            if (water) {
                Waterlog.setWaterlogged(world, bx, by, bz);
            }
        }
    }

    /**
     * An amethyst bud or cluster growing out of a block: meta is the side it points to; drawn by the client. 26.4's ice
     * crystal (IceCrystalBlock over AbstractCrystalClusterBlock) is one too, of the cluster's shape: it drops itself,
     * pistons pop it, its item has a sprite of its own, and over packed ice (triggers_ambient_ice_crystal_sounds) it
     * rings 1 time in 250 of the client's display ticks (AmbientIceCrystalBlockSoundsPlayer).
     */
    private static final class Bud extends Block implements Supported {

        @SideOnly(Side.CLIENT)
        private IIcon icon;
        private final String texture;
        /** 26.3's height and inset of the shape, in pixels. */
        private final float height;
        private final float inset;

        private final Variants variants;
        private final boolean cluster;
        /** The ice crystal. */
        private final boolean crystal;
        private final String item;

        Bud(Spec.BlockSpec spec) {
            super(Material.glass);
            this.variants = new Variants(spec);
            this.cluster = "cluster".equals(spec.variants.get(0).special);
            this.crystal = "ice_crystal".equals(spec.variants.get(0).id);
            this.item = spec.variants.get(0).item;
            this.texture = Variants.sprites(spec.variants.get(0))[0];
            String id = spec.variants.get(0).id;
            this.height = id.startsWith("small") ? 3 : id.startsWith("medium") ? 4 : id.startsWith("large") ? 5 : 7;
            this.inset = id.startsWith("small") ? 4 : 3;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerBlockIcons(IIconRegister register) {
            this.icon = register.registerIcon(FutureOld.MOD_ID + ":" + this.texture);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIcon(int side, int meta) {
            return this.icon;
        }

        @Override
        public int getRenderType() {
            return budRenderType;
        }

        /** The ice crystal's item sprite (item/ice_crystal); a bud's item is its block's sprite. */
        @Override
        @SideOnly(Side.CLIENT)
        public String getItemIconName() {
            return this.item == null ? null : FutureOld.MOD_ID + ":" + this.item;
        }

        /** AmbientIceCrystalBlockSoundsPlayer.playAmbientIceCrystalSounds. */
        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(World world, int x, int y, int z, Random random) {
            if (this.crystal && random.nextInt(250) == 0
                && ModBlocks.isAny(ice().triggers_ambient_ice_crystal_sounds, world, x, y - 1, z)) {
                world.playSound(x, y, z, FutureOld.MOD_ID + ":block.ice_crystal.ambient", 1.0F, 1.0F, false);
            }
        }

        /** The ice crystal: PushReaction.POPPED. */
        @Override
        public int getMobilityFlag() {
            return this.crystal ? 1 : super.getMobilityFlag();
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
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            setBlockBoundsBasedOnState(world, x, y, z);
            return super.getCollisionBoundingBoxFromPool(world, x, y, z);
        }

        @Override
        public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
            setBlockBoundsBasedOnState(world, x, y, z);
            return super.getSelectedBoundingBoxFromPool(world, x, y, z);
        }

        @Override
        public void setBlockBoundsForItemRender() {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            float lo = this.inset / 16;
            float hi = 1.0F - lo;
            float h = this.height / 16;
            switch (world.getBlockMetadata(x, y, z) % 6) {
                case 0:
                    setBlockBounds(lo, 1.0F - h, lo, hi, 1.0F, hi);
                    break;
                case 1:
                    setBlockBounds(lo, 0.0F, lo, hi, h, hi);
                    break;
                case 2:
                    setBlockBounds(lo, lo, 1.0F - h, hi, hi, 1.0F);
                    break;
                case 3:
                    setBlockBounds(lo, lo, 0.0F, hi, hi, h);
                    break;
                case 4:
                    setBlockBounds(1.0F - h, lo, lo, 1.0F, hi, hi);
                    break;
                default:
                    setBlockBounds(0.0F, lo, lo, h, hi, hi);
                    break;
            }
        }

        /** 26.3: only silk touch takes a bud; a cluster gives 4 shards to a pickaxe (with fortune), else 2. */
        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
            if (this.crystal) {
                // Itself (survives_explosion)
                return super.getDrops(world, x, y, z, meta, fortune);
            }
            if (!this.cluster) {
                return new ArrayList<>();
            }
            EntityPlayer player = this.harvesters.get();
            ItemStack tool = player == null ? null : player.getCurrentEquippedItem();
            if (tool != null && tool.getItem()
                .getHarvestLevel(tool, "pickaxe") >= 0) {
                return this.variants.drops(this, meta, fortune, world.rand);
            }
            ArrayList<ItemStack> out = new ArrayList<>();
            out.add(ModItems.stack("amethyst_shard", 2));
            return out;
        }

        @Override
        public boolean canSilkHarvest(World world, EntityPlayer player, int x, int y, int z, int meta) {
            return this.variants.get(meta).silk;
        }

        @Override
        public int damageDropped(int meta) {
            return 0;
        }

        @Override
        public int onBlockPlaced(World world, int x, int y, int z, int side, float hx, float hy, float hz, int meta) {
            return side;
        }

        @Override
        public boolean canPlaceBlockAt(World world, int x, int y, int z) {
            if (!super.canPlaceBlockAt(world, x, y, z)) {
                return false;
            }
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                if (solidSide(world, x - d.offsetX, y - d.offsetY, z - d.offsetZ, d)) {
                    return true;
                }
            }
            return false;
        }

        /** Put against a face: that face must hold it (it is set facing out of it). */
        @Override
        public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
            ForgeDirection d = ForgeDirection.getOrientation(side);
            return super.canPlaceBlockAt(world, x, y, z)
                && solidSide(world, x - d.offsetX, y - d.offsetY, z - d.offsetZ, d);
        }

        @Override
        public boolean canStay(World world, int x, int y, int z) {
            ForgeDirection d = ForgeDirection.getOrientation(world.getBlockMetadata(x, y, z) % 6);
            return solidSide(world, x - d.offsetX, y - d.offsetY, z - d.offsetZ, d);
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
            checkSupport(this, this, world, x, y, z);
        }
    }

}
