package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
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

/** Shelf: shows three items, clicks swap them with the hand, powered shelves join into rows of up to three. */
public class BlockItemShelf extends BlockContainer
    implements ModBlocks.HasVariants, BakedModels.Holder, BakedModels.Keyed {

    static final String[] CHAIN = { "unconnected", "left", "center", "right" };

    private final Variants variants;
    private final String name;

    BlockItemShelf(Spec.BlockSpec spec, Material material) {
        super(material);
        this.variants = new Variants(spec);
        this.name = spec.name;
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
    public String[] modelKeys(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        TileEntity te = world.getTileEntity(x, y, z);
        Tile t = te instanceof Tile ? (Tile) te : null;
        return new String[] { meta + "/" + (t == null || !t.powered ? "off" : CHAIN[t.chain]) };
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.variants.registerIcons(register);
        BakedModels.registerIcons(register);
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
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** The way the front faces (x, z). */
    static int[] dir(int meta) {
        return BlockModSign.DIRS[meta & 3];
    }

    /** The way to the viewer's left, looking at the front. */
    static int[] left(int meta) {
        return BlockModSign.DIRS[(meta + 1) & 3];
    }

    /** 26.3's shape: the back board and the shelf's top and bottom, 5 pixels deep from the back. */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int[] d = dir(world.getBlockMetadata(x, y, z));
        float p = 1.0F / 16;
        float x0 = d[0] < 0 ? 11 * p : 0;
        float x1 = d[0] > 0 ? 5 * p : 1;
        float z0 = d[1] < 0 ? 11 * p : 0;
        float z1 = d[1] > 0 ? 5 * p : 1;
        setBlockBounds(x0, 0.0F, z0, x1, 1.0F, z1);
    }

    @Override
    public net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    /** The back board is a full face (26.3's shape): levers, torches and the like go on it. */
    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z,
        net.minecraftforge.common.util.ForgeDirection side) {
        int[] d = dir(world.getBlockMetadata(x, y, z));
        return side.offsetX == -d[0] && side.offsetZ == -d[1] && side.offsetY == 0;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, 0, 0, 1, 1, 1);
    }

    // ------------------------------------------------------------------ placing, power, joins

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int look = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, this.variants.itemMeta(stack.getItemDamage()) | (look + 2) & 3, 2);
        updatePower(world, x, y, z, false);
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block neighbor) {
        updatePower(world, x, y, z, true);
    }

    private void updatePower(World world, int x, int y, int z, boolean sound) {
        if (world.isRemote) {
            return;
        }
        Tile t = tile(world, x, y, z);
        boolean on = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (t == null || t.powered == on) {
            return;
        }
        t.powered = on;
        // Sent even when the joins stay as they are (a lone shelf), or the client keeps it joined
        t.sync();
        if (sound) {
            world.playSoundEffect(
                x + 0.5D,
                y + 0.5D,
                z + 0.5D,
                FutureOld.MOD_ID + ":block.shelf." + (on ? "activate" : "deactivate"),
                1.0F,
                1.0F);
        }
        rejoin(world, x, y, z);
    }

    static Tile tile(IBlockAccess world, int x, int y, int z) {
        TileEntity te = world.getTileEntity(x, y, z);
        return te instanceof Tile ? (Tile) te : null;
    }

    /** A powered shelf facing the same way. */
    private static boolean joins(World world, int x, int y, int z, int facing) {
        Tile t = tile(world, x, y, z);
        return t != null && world.getBlock(x, y, z) instanceof BlockItemShelf
            && (world.getBlockMetadata(x, y, z) & 3) == facing
            && t.powered;
    }

    /** Recomputes the joins of the row through this shelf: powered ones in threes, unpowered alone. */
    static void rejoin(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int f = meta & 3;
        int[] l = left(meta);
        // Back to the leftmost shelf of the row (powered or not), then along it
        int sx = x;
        int sz = z;
        for (int i = 0; i < 64 && world.getBlock(sx + l[0], y, sz + l[1]) instanceof BlockItemShelf
            && (world.getBlockMetadata(sx + l[0], y, sz + l[1]) & 3) == f; i++) {
            sx += l[0];
            sz += l[1];
        }
        List<Tile> run = new ArrayList<>();
        for (int i = 0; i < 128 && world.getBlock(sx, y, sz) instanceof BlockItemShelf
            && (world.getBlockMetadata(sx, y, sz) & 3) == f; i++) {
            Tile t = tile(world, sx, y, sz);
            if (t != null && joins(world, sx, y, sz, f)) {
                run.add(t);
            } else {
                assign(run);
                run.clear();
                if (t != null && t.chain != 0) {
                    t.chain = 0;
                    t.sync();
                }
            }
            sx -= l[0];
            sz -= l[1];
        }
        assign(run);
    }

    private static void assign(List<Tile> run) {
        for (int i = 0; i < run.size(); i += 3) {
            int n = Math.min(3, run.size() - i);
            for (int k = 0; k < n; k++) {
                int chain = n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2;
                Tile t = run.get(i + k);
                t.chain = chain;
                t.group = i;
                t.sync();
            }
        }
        // Lone powered shelves still need sending
        for (Tile t : run) {
            t.sync();
        }
    }

    /** The shelves joined with this one, from the viewer's left. */
    static List<Tile> joined(World world, int x, int y, int z) {
        List<Tile> out = new ArrayList<>();
        Tile t = tile(world, x, y, z);
        if (t == null) {
            return out;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int[] l = left(meta);
        int sx = x;
        int sz = z;
        Tile s = t;
        while (s.chain == 2 || s.chain == 3) {
            sx += l[0];
            sz += l[1];
            s = tile(world, sx, y, sz);
            if (s == null) {
                return out;
            }
        }
        for (int i = 0; i < 3 && s != null; i++) {
            out.add(s);
            if (s.chain == 0 || s.chain == 3) {
                break;
            }
            sx -= l[0];
            sz -= l[1];
            s = tile(world, sx, y, sz);
        }
        return out;
    }

    // ------------------------------------------------------------------ using it

    /** The third of the front clicked, from the viewer's left; -1 off the front. */
    static int slot(int meta, int side, float hx, float hz) {
        int[] d = dir(meta);
        int front = d[1] > 0 ? 3 : d[1] < 0 ? 2 : d[0] < 0 ? 4 : 5;
        if (side != front) {
            return -1;
        }
        float u;
        switch (meta & 3) {
            case 0:
                u = hx;
                break;
            case 2:
                u = 1 - hx;
                break;
            case 1:
                u = hz;
                break;
            default:
                u = 1 - hz;
                break;
        }
        return Math.min(2, Math.max(0, (int) (u * 3)));
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        int meta = world.getBlockMetadata(x, y, z);
        int slot = slot(meta, side, hx, hz);
        Tile t = tile(world, x, y, z);
        if (slot < 0 || t == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null && t.items[slot] == null && !t.powered) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        String sound;
        if (!t.powered) {
            ItemStack had = t.items[slot];
            t.items[slot] = held == null ? null : player.capabilities.isCreativeMode ? held.copy() : held;
            if (!player.capabilities.isCreativeMode || had != null) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, had);
            }
            sound = held == null ? "take_item" : had != null ? "single_swap" : "place_item";
            t.sync();
        } else {
            // The hotbar against the joined shelves' slots, 3 by 3
            List<Tile> shelves = joined(world, x, y, z);
            int h = 0;
            for (Tile s : shelves) {
                for (int i = 0; i < 3 && h < 9; i++, h++) {
                    ItemStack mine = player.inventory.getStackInSlot(h);
                    player.inventory.setInventorySlotContents(h, s.items[i]);
                    s.items[i] = mine;
                }
                s.sync();
            }
            sound = "multi_swap";
        }
        player.inventory.markDirty();
        // 1.7.10 doesn't resync other slots during a block click, so send the whole inventory
        if (player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            ((net.minecraft.entity.player.EntityPlayerMP) player).sendContainerToPlayer(player.inventoryContainer);
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.shelf." + sound, 1.0F, 1.0F);
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        Tile t = tile(world, x, y, z);
        if (t != null) {
            for (int i = 0; i < 3; i++) {
                if (t.items[i] != null) {
                    dropBlockAsItem(world, x, y, z, t.items[i]);
                    t.items[i] = null;
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
        if (!world.isRemote) {
            int[] l = left(meta);
            for (int s = -1; s <= 1; s += 2) {
                int nx = x + l[0] * s;
                int nz = z + l[1] * s;
                if (world.getBlock(nx, y, nz) instanceof BlockItemShelf) {
                    rejoin(world, nx, y, nz);
                }
            }
        }
    }

    /** The three items, the power and the join. */
    public static class Tile extends TileEntity {

        public final ItemStack[] items = new ItemStack[3];
        public boolean powered;
        /** 0 alone, 1 left, 2 center, 3 right. */
        public int chain;
        int group;

        @Override
        public boolean canUpdate() {
            return false;
        }

        void sync() {
            markDirty();
            if (this.worldObj != null) {
                this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            write(tag);
        }

        private void write(NBTTagCompound tag) {
            for (int i = 0; i < 3; i++) {
                if (this.items[i] != null) {
                    tag.setTag("Item" + i, this.items[i].writeToNBT(new NBTTagCompound()));
                }
            }
            tag.setBoolean("Powered", this.powered);
            tag.setByte("Chain", (byte) this.chain);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            read(tag);
        }

        private void read(NBTTagCompound tag) {
            for (int i = 0; i < 3; i++) {
                this.items[i] = tag.hasKey("Item" + i) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Item" + i))
                    : null;
            }
            this.powered = tag.getBoolean("Powered");
            this.chain = tag.getByte("Chain");
        }

        @Override
        public Packet getDescriptionPacket() {
            NBTTagCompound tag = new NBTTagCompound();
            write(tag);
            return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, tag);
        }

        @Override
        public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
            read(packet.func_148857_g());
            this.worldObj.markBlockRangeForRenderUpdate(
                this.xCoord,
                this.yCoord,
                this.zCoord,
                this.xCoord,
                this.yCoord,
                this.zCoord);
        }
    }

}
