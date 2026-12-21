package com.futureold.block;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Copper chests: single or double, they age and get waxed like copper; a block on top keeps them shut. */
public class BlockCopperChest extends BlockContainer implements ModBlocks.HasVariants {

    static final int SINGLE = 0;
    static final int LEFT = 1;
    static final int RIGHT = 2;

    private final Variants variants;

    BlockCopperChest(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
    }

    @Override
    public Variants variants() {
        return this.variants;
    }

    /** The texture of the variant (entity/chest/<this>[_left|_right]). */
    public String texture(int meta) {
        return this.variants.get(meta).special;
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
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(Item item, CreativeTabs tab, List<ItemStack> list) {
        this.variants.subBlocks(item, list);
    }

    @Override
    public int damageDropped(int meta) {
        return this.variants.itemMeta(meta);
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
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        Copper.randomTick(world, x, y, z, random);
    }

    // ------------------------------------------------------------------ the two halves

    /** The way the front faces (south, west, north, east): x, z. */
    static int[] dir(int facing) {
        return BlockModSign.DIRS[facing & 3];
    }

    /** Where the other half of a chest is (its left partner is clockwise of the front, as 26.3's). */
    static int[] partner(int meta, int type) {
        int f = meta & 3;
        int[] d = dir(type == LEFT ? f + 1 : f + 3);
        return d;
    }

    static Tile tile(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? (Tile) te : null;
    }

    /** The tile of the other half, if it is still one. */
    static Tile other(IBlockAccess world, int x, int y, int z) {
        Tile t = tile(world, x, y, z);
        if (t == null || t.type == SINGLE) {
            return null;
        }
        int[] d = partner(world.getBlockMetadata(x, y, z), t.type);
        Tile o = tile(world, x + d[0], y, z + d[1]);
        return o != null && o.type == (t.type == LEFT ? RIGHT : LEFT) ? o : null;
    }

    /** The other half of a chest's tile, if any (the client's renderer). */
    public static Tile otherOf(Tile t) {
        return t.getWorldObj() == null ? null : other(t.getWorldObj(), t.xCoord, t.yCoord, t.zCoord);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        float p = 1.0F / 16;
        float x0 = p;
        float z0 = p;
        float x1 = 15 * p;
        float z1 = 15 * p;
        Tile t = tile(world, x, y, z);
        if (t != null && t.type != SINGLE) {
            int[] d = partner(world.getBlockMetadata(x, y, z), t.type);
            if (d[0] < 0) {
                x0 = 0;
            } else if (d[0] > 0) {
                x1 = 1;
            } else if (d[1] < 0) {
                z0 = 0;
            } else {
                z1 = 1;
            }
        }
        setBlockBounds(x0, 0.0F, z0, x1, 14 * p, z1);
    }

    /** Faces the placer; joins a single chest of the same copper and facing beside it, unless sneaking. */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int meta = this.variants.itemMeta(stack.getItemDamage()) | (look + 2) & 3;
        world.setBlockMetadataWithNotify(x, y, z, meta, 3);
        Tile t = tile(world, x, y, z);
        if (t == null || placer.isSneaking()) {
            return;
        }
        for (int type : new int[] { LEFT, RIGHT }) {
            int[] d = partner(meta, type);
            int ox = x + d[0];
            int oz = z + d[1];
            Tile o = tile(world, ox, y, oz);
            if (world.getBlock(ox, y, oz) == this && world.getBlockMetadata(ox, y, oz) == meta
                && o != null
                && o.type == SINGLE) {
                t.type = type;
                o.type = type == LEFT ? RIGHT : LEFT;
                t.sync();
                o.sync();
                return;
            }
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        Tile t = tile(world, x, y, z);
        if (t != null) {
            Tile o = other(world, x, y, z);
            if (o != null) {
                o.type = SINGLE;
                o.sync();
            }
            BlockBarrel.dropContents(world, x, y, z, t);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /** What the chest shows: one half's slots, or both (the left first). */
    static IInventory inventory(World world, int x, int y, int z) {
        Tile t = tile(world, x, y, z);
        if (t == null) {
            return null;
        }
        Tile o = other(world, x, y, z);
        if (o == null) {
            return t;
        }
        Tile left = t.type == LEFT ? t : o;
        Tile right = t.type == LEFT ? o : t;
        return new InventoryLargeChest("container.chestDouble", left, right);
    }

    /** The chest's inventory as the copper golem sees it, or null when it or its other half is blocked. */
    public static IInventory container(World world, int x, int y, int z) {
        Tile o = other(world, x, y, z);
        if (blocked(world, x, y, z) || o != null && blocked(world, o.xCoord, o.yCoord, o.zCoord)) {
            return null;
        }
        return inventory(world, x, y, z);
    }

    /** ChestBlock.getConnectedBlockPos: where the other half is, if it is still one. */
    public static int[] partnerPos(IBlockAccess world, int x, int y, int z) {
        Tile o = other(world, x, y, z);
        return o == null ? null : new int[] { o.xCoord, o.yCoord, o.zCoord };
    }

    /** Turns a copper block into a copper chest of its age, joining a matching single chest beside it. */
    public static void placeFromCopperBlock(World world, int x, int y, int z, int stage, int facing) {
        Block plain = ModBlocks.get("copper_chest");
        int[] fam = Copper.of(plain, ModBlocks.metaOf("copper_chest"));
        if (fam == null) {
            return;
        }
        stage &= 3;
        int type = SINGLE;
        Tile partner = null;
        for (int t : new int[] { LEFT, RIGHT }) {
            int[] d = partner(facing, t);
            Block nb = world.getBlock(x + d[0], y, z + d[1]);
            Tile o = tile(world, x + d[0], y, z + d[1]);
            if (nb instanceof BlockCopperChest && o != null
                && o.type == SINGLE
                && (world.getBlockMetadata(x + d[0], y, z + d[1]) & 3) == facing) {
                type = t;
                partner = o;
                break;
            }
        }
        if (partner != null) {
            int[] pe = Copper.of(partner.getBlockType(), partner.getBlockMetadata());
            if (pe != null) {
                stage = Math.min(stage, pe[1] & 3);
            }
        }
        world.setBlock(x, y, z, Copper.block(fam[0], stage), Copper.variantMeta(fam[0], stage) | facing, 2);
        if (partner != null) {
            int px = partner.xCoord, pz = partner.zCoord;
            int[] pe = Copper.of(world.getBlock(px, y, pz), world.getBlockMetadata(px, y, pz));
            if (pe != null && pe[1] != stage) {
                Copper.set(world, px, y, pz, stage);
            }
            Tile t = tile(world, x, y, z);
            Tile o = tile(world, px, y, pz);
            if (t != null && o != null) {
                t.type = type;
                o.type = type == LEFT ? RIGHT : LEFT;
                t.sync();
                o.sync();
            }
        }
    }

    /** ChestBlock.isChestBlockedAt: a block over it, or a cat sitting on it. */
    public static boolean blocked(World world, int x, int y, int z) {
        return world.getBlock(x, y + 1, z)
            .isNormalCube() || com.futureold.entity.EntityCat.sittingOn(world, x, y, z);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        if (world.isRemote) {
            return true;
        }
        Tile o = other(world, x, y, z);
        if (blocked(world, x, y, z) || o != null && blocked(world, o.xCoord, o.yCoord, o.zCoord)) {
            return true;
        }
        IInventory inv = inventory(world, x, y, z);
        if (inv != null) {
            player.displayGUIChest(inv);
            com.futureold.entity.PiglinAi.angerNearbyPiglins(player, true);
        }
        return true;
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return Container.calcRedstoneFromInventory(inventory(world, x, y, z));
    }

    /** The chest's slots, its half (single, left, right) and the lid. */
    public static class Tile extends TileInventory {

        public int type = SINGLE;
        /** The lid, open from 0 to 1 (client), as 26.3's ChestLidController. */
        public float openness;
        public float prevOpenness;

        @Override
        protected String name() {
            Block b = getBlockType();
            return b instanceof BlockCopperChest
                ? "tile.futureold." + ((BlockCopperChest) b).variants.get(getBlockMetadata()).id + ".name"
                : "container.chest";
        }

        void sync() {
            markDirty();
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }

        @Override
        public void updateEntity() {
            this.prevOpenness = this.openness;
            float target = this.viewers > 0 ? 1.0F : 0.0F;
            if (this.openness < target) {
                this.openness = Math.min(target, this.openness + 0.1F);
            } else if (this.openness > target) {
                this.openness = Math.max(target, this.openness - 0.1F);
            }
        }

        /** 26.3's sounds of the copper's age, from one half only (server). */
        @Override
        protected void changedViewers(boolean opened) {
            super.changedViewers(opened);
            if (this.worldObj == null || this.worldObj.isRemote || this.type == RIGHT) {
                return;
            }
            if (opened ? this.viewers != 1 : this.viewers != 0) {
                return;
            }
            String age = ((BlockCopperChest) getBlockType()).texture(getBlockMetadata());
            String sound = age.endsWith("weathered") ? "copper_chest_weathered"
                : age.endsWith("oxidized") ? "copper_chest_oxidized" : "copper_chest";
            this.worldObj.playSoundEffect(
                this.xCoord + 0.5D,
                this.yCoord + 0.5D,
                this.zCoord + 0.5D,
                FutureOld.MOD_ID + ":block." + sound + (opened ? ".open" : ".close"),
                0.5F,
                this.worldObj.rand.nextFloat() * 0.1F + 0.9F);
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setByte("Type", (byte) this.type);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.type = tag.getByte("Type");
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setByte("Type", (byte) this.type);
            tag.setByte("Viewers", (byte) this.viewers);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            this.type = packet.func_148857_g()
                .getByte("Type");
            this.viewers = packet.func_148857_g()
                .getByte("Viewers");
        }
    }

}
