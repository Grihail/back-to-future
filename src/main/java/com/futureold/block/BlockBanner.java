package com.futureold.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Facing;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Banners of every color, standing or on a wall; the tile keeps the pattern layers. */
public class BlockBanner extends BlockContainer implements ModBlocks.HasVariants {

    /** The items of the banners, by color. */
    static final Map<String, Item> ITEMS = new HashMap<>();
    /** 26.3's DyeColor texture colors (the flag's tint), white to black. */
    public static final int[] COLORS = { 0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
        0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21 };
    private static final String[] DYES = { "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black" };

    private final Variants variants;
    final boolean wall;

    BlockBanner(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.wall = spec.kind.equals("wall_banner");
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    public static Map<String, Item> itemsByColor() {
        return ITEMS;
    }

    public boolean isWall() {
        return this.wall;
    }

    public String color(int meta) {
        return this.variants.get(meta).special;
    }

    /** The flag's tint. */
    public int tint(int meta) {
        String c = color(meta);
        for (int i = 0; i < DYES.length; i++) {
            if (DYES[i].equals(c)) {
                return COLORS[i];
            }
        }
        return COLORS[0];
    }

    /** The way it faces, in degrees (0 south, 90 west). */
    public float yRot(int meta) {
        return this.wall ? (meta & 3) * 90.0F : (meta & 15) * 22.5F;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return this.variants.icon(meta, 0);
    }

    @Override
    public int getRenderType() {
        return -1;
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
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return null;
    }

    /** 26.3's shapes: a post, or the cloth against the wall. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        if (!this.wall) {
            setBlockBounds(4 * p, 0.0F, 4 * p, 12 * p, 1.0F, 12 * p);
            return;
        }
        int[] d = BlockModSign.DIRS[world.getBlockMetadata(x, y, z) & 3];
        float x0 = d[0] < 0 ? 14 * p : 0;
        float x1 = d[0] > 0 ? 2 * p : 1;
        float z0 = d[1] < 0 ? 14 * p : 0;
        float z1 = d[1] > 0 ? 2 * p : 1;
        setBlockBounds(x0, 0.0F, z0, x1, 12.5F * p, z1);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    private boolean canStay(World world, int x, int y, int z, int meta) {
        if (!this.wall) {
            return world.getBlock(x, y - 1, z)
                .getMaterial()
                .isSolid();
        }
        int[] d = BlockModSign.DIRS[meta & 3];
        return world.getBlock(x - d[0], y, z - d[1])
            .getMaterial()
            .isSolid();
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return false;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        if (!canStay(world, x, y, z, world.getBlockMetadata(x, y, z))) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    /** The banner's item with its layers. */
    ItemStack item(World world, int x, int y, int z) {
        ItemStack s = new ItemStack(ITEMS.get(color(world.getBlockMetadata(x, y, z))));
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? ((Tile) te).item(s) : s;
    }

    /** Dropped by breakBlock (its tile is still there), unless a creative player broke it. */
    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return null;
    }

    @Override
    public void onBlockHarvested(World world, int x, int y, int z, int meta, EntityPlayer player) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (player.capabilities.isCreativeMode && te instanceof Tile) {
            ((Tile) te).noDrop = true;
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity te = world.getTileEntity(x, y, z);
        if (!world.isRemote && te instanceof Tile && !((Tile) te).noDrop) {
            dropBlockAsItem(world, x, y, z, ((Tile) te).item(new ItemStack(ITEMS.get(color(meta)))));
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public ItemStack getPickBlock(net.minecraft.util.MovingObjectPosition target, World world, int x, int y, int z) {
        return item(world, x, y, z);
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return ITEMS.get(color(world.getBlockMetadata(x, y, z)));
    }

    /** The banner's layers, for the renderer and the drop. */
    public static class Tile extends TileEntity {

        public List<BannerPatterns.Layer> layers = new ArrayList<>();
        /** The ominous banner's mark (OminousBanner). */
        public boolean ominous;
        boolean noDrop;

        /** The banner's item (of its color) with its layers and mark: what it drops and is picked as. */
        ItemStack item(ItemStack plain) {
            ItemStack s = BannerPatterns.with(plain, this.layers);
            return this.ominous ? OminousBanner.mark(s) : s;
        }

        @Override
        public boolean canUpdate() {
            return false;
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            BannerPatterns.write(tag, this.layers);
            if (this.ominous) {
                tag.setBoolean(OminousBanner.TAG, true);
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.layers = BannerPatterns.read(tag);
            this.ominous = tag.getBoolean(OminousBanner.TAG);
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            writeToNBT(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            readFromNBT(packet.func_148857_g());
        }
    }

    /** A banner of one color: on top of a block standing, turned to the placer, or on its side. */
    public static class ItemBanner extends Item {

        final String color;

        ItemBanner(String color) {
            this.color = color;
            setMaxStackSize(16);
            setTextureName(FutureOld.MOD_ID + ":" + color + "_banner");
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerIcons(IIconRegister register) {
            this.itemIcon = register.registerIcon("sign");
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return getUnlocalizedName();
        }

        /** The ominous banner's item_name (block.minecraft.ominous_banner); a custom name still comes first. */
        @Override
        public String getItemStackDisplayName(ItemStack stack) {
            return OminousBanner.isMarked(stack) ? StatCollector.translateToLocal(FutureOld.MOD_ID + ".ominous_banner")
                : super.getItemStackDisplayName(stack);
        }

        /** The ominous banner is uncommon. */
        @Override
        public net.minecraft.item.EnumRarity getRarity(ItemStack stack) {
            return OminousBanner.isMarked(stack) ? net.minecraft.item.EnumRarity.uncommon : super.getRarity(stack);
        }

        @Override
        public String getUnlocalizedName() {
            return ModBlocks.get(this.color + "_banner")
                .getUnlocalizedName();
        }

        /** 26.3's tooltip: the layers, each a line (its pattern in its color). */
        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
            // the ominous banner's tooltip_display hides its layers
            if (OminousBanner.isMarked(stack)) {
                return;
            }
            for (BannerPatterns.Layer l : BannerPatterns.of(stack)) {
                lines.add(
                    EnumChatFormatting.GRAY + StatCollector.translateToLocal(
                        FutureOld.MOD_ID + ".banner." + l.pattern + "." + BannerPatterns.COLOR_NAMES[l.color]));
            }
        }

        /** The banner's color, 0 to 15 (BannerPatterns.COLOR_NAMES). */
        public int colorIndex() {
            return java.util.Arrays.asList(BannerPatterns.COLOR_NAMES)
                .indexOf(this.color);
        }

        public int tint() {
            return ((BlockBanner) ModBlocks.get(this.color + "_banner")).tint(0);
        }

        @Override
        public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
            float hx, float hy, float hz) {
            if (side == 0 || !world.getBlock(x, y, z)
                .getMaterial()
                .isSolid()) {
                return false;
            }
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
            if (!world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z) || !player.canPlayerEdit(x, y, z, side, stack)) {
                return false;
            }
            Block block;
            int meta;
            if (side == 1) {
                block = ModBlocks.get(this.color + "_banner");
                meta = MathHelper.floor_double((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
            } else {
                block = ModBlocks.get(this.color + "_wall_banner");
                int f = side == 2 ? 2 : side == 3 ? 0 : side == 4 ? 1 : 3;
                meta = ModBlocks.metaOf(this.color + "_wall_banner") | f;
            }
            // Placed on both sides so the client's banner has its layers from the first frame
            world.setBlock(x, y, z, block, meta, 3);
            TileEntity te = world.getTileEntity(x, y, z);
            if (te instanceof Tile) {
                ((Tile) te).layers = new ArrayList<>(BannerPatterns.of(stack));
                ((Tile) te).ominous = OminousBanner.isMarked(stack);
            }
            stack.stackSize--;
            if (world.isRemote) {
                return true;
            }
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                block.stepSound.func_150496_b(),
                (block.stepSound.getVolume() + 1.0F) / 2.0F,
                block.stepSound.getPitch() * 0.8F);
            return true;
        }
    }

}
